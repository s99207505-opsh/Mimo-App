package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import com.google.firebase.auth.FirebaseAuth
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

internal const val SHARED_LIMIT = "O limite compartilhado do Mimo foi atingido. Tente mais tarde ou use Minhas APIs."
internal const val MODEL_UNAVAILABLE = "O modelo está fora de serviço"
internal const val CREDITS_EXHAUSTED = "Seus créditos acabaram, esperar 24h para reiniciar"

internal data class CreditBalance(val owner: Boolean, val configured: Boolean, val remaining: Int,
                                 val images: Int, val reset: Long, val providerUnavailable: Boolean = false,
                                 val sharedRemaining: Int = 40, val sharedImages: Int = 2) {
    fun limitMessage() = if (remaining <= 0) CREDITS_EXHAUSTED
        else "Limite para este pedido. Restam $remaining créditos e $images imagem(ns). ${renewal()}"

    fun renewal() = if (reset == 0L) "A janela de 24 h começa no primeiro uso."
        else "Renova em " + SimpleDateFormat("dd/MM 'às' HH:mm", Locale.getDefault()).format(Date(reset))
}

internal class MimoServer(context: Context) {
    private val personal by lazy { PersonalApis(context.applicationContext) }
    private suspend fun selected(image: Boolean) = withContext(Dispatchers.IO) {
        try { personal.read().selected(image) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { error("Não foi possível ler suas APIs. Confira Configurações → Minhas APIs.") }
    }
    suspend fun usesPersonal(image: Boolean) = selected(image) != null
    private suspend fun generate(body: JSONObject, event: (JSONObject) -> Unit) {
        val choice = selected(body.getString("kind") == "image")
        if (choice != null) PersonalClient.generate(choice, body, event)
        else request("generate", body, event)
    }

    private val tokenFile = File(context.noBackupFilesDir, "mimo_pair_v1")
    companion object {
        private const val URL = "https://br-divine-butterfly-bom4c5xd-mimo.compute.c-11.us-east-2.aws.neon.tech/"
        private val client = OkHttpClient.Builder().retryOnConnectionFailure(false)
            .followRedirects(false).followSslRedirects(false).callTimeout(155, TimeUnit.SECONDS)
            .readTimeout(143, TimeUnit.SECONDS).build()

        @Synchronized private fun device(file: File): String {
            if (!file.exists()) {
                val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
                file.writeText(bytes.joinToString("") { "%02x".format(it.toInt() and 255) })
            }
            return file.readText()
        }
    }

    private suspend fun request(path: String, body: JSONObject, event: (JSONObject) -> Unit = {}): CreditBalance =
        withContext(Dispatchers.IO) {
            val chat = path == "generate" || path == "status"
            val offline = if (chat) MODEL_UNAVAILABLE else "Sem conexão com o servidor Mimo."
            val user = FirebaseAuth.getInstance().currentUser
                ?.takeUnless { it.isAnonymous } ?: error("Entre com o Google para continuar.")
            val idToken = user.getIdToken(false).await().token ?: error("Entre novamente com o Google.")
            val call = client.newCall(Request.Builder().url(URL + path)
                .header("Authorization", "Bearer $idToken")
                .header("X-Mimo-Device", device(tokenFile))
                .post(body.toString().toRequestBody("application/json".toMediaType())).build())
            val cancel = launch(start = CoroutineStart.UNDISPATCHED) {
                try { awaitCancellation() } finally { call.cancel() }
            }
            try {
                call.execute().use { response ->
                    val source = response.body?.source() ?: error(offline)
                    while (true) {
                        ensureActive()
                        val line = source.readUtf8Line() ?: break
                        val obj = JSONObject(line)
                        val balance = CreditBalance(obj.optBoolean("owner"), obj.optBoolean("configured"),
                            obj.optInt("remaining"), obj.optInt("images"), obj.optLong("reset"), obj.optBoolean("providerUnavailable"),
                            obj.optInt("sharedRemaining", 40), obj.optInt("sharedImages", 2))
                        if (!obj.isNull("error")) error(when (obj.optString("error")) {
                            "auth" -> "Sessão inválida. Entre novamente com o Google."
                            "setup" -> MODEL_UNAVAILABLE
                            "shared_limit" -> SHARED_LIMIT
                            "limit" -> balance.limitMessage()
                            "busy" -> "Aguarde o pedido em andamento."
                            "key", "permission" -> "Confira a chave do servidor e o acesso ao modelo Gemini."
                            "model", "generation", "empty", "offline" -> if (chat) MODEL_UNAVAILABLE else "Não foi possível validar o modelo."
                            "quota" -> if (chat) MODEL_UNAVAILABLE else "A cota da API Gemini foi atingida."
                            "size" -> "O anexo é grande demais."
                            else -> "O Mimo não conseguiu concluir o pedido. Confira o saldo antes de tentar novamente."
                        })
                        if (obj.has("remaining") && (path != "generate" || obj.optBoolean("done"))) return@withContext balance
                        event(obj)
                    }
                    error(offline)
                }
            } catch (e: IOException) {
                ensureActive()
                error(offline)
            } catch (e: org.json.JSONException) {
                ensureActive()
                error(offline)
            } finally {
                cancel.cancel()
            }
        }

    suspend fun balance() = request("status", JSONObject())
    private fun photo(bitmap: Bitmap?): String? {
        if (bitmap == null) return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        require(out.size() <= 2400000) { "Reduza o tamanho da imagem." }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    suspend fun image(prompt: String, bitmap: Bitmap?) = withContext(Dispatchers.IO) {
        var result: Bitmap? = null
        generate(JSONObject().put("kind","image").put("prompt",prompt)
            .put("photo",photo(bitmap))) { row ->
            if (row.has("image")) {
                val bytes = Base64.decode(row.getString("image"), Base64.DEFAULT)
                result = BitmapFactory.decodeByteArray(bytes,0,bytes.size)
            }
        }
        result ?: error(MODEL_UNAVAILABLE)
    }

    suspend fun reply(history: List<ChatMessage>, prompt: String, bitmap: Bitmap?, file: String?,
        name: String?, mode: AssistantMode, instructions: String, voice: Boolean, search: Boolean,
        onUpdate: (AiStreamUpdate) -> Unit): AiStreamResult = withContext(Dispatchers.IO) {
        val kind = when {
            mode.isThinkModel -> "thinking"
            mode.isFlashModel -> "flash"
            else -> "pro"
        }
        val recent = JSONArray()
        history.takeLast(24).forEach { recent.put(JSONObject().put("role",it.role).put("text",it.text)) }
        val body = JSONObject().put("kind",kind).put("prompt",prompt).put("history",recent)
            .put("file",file).put("name",name).put("photo",photo(bitmap))
            .put("voice",voice).put("search",search).put("instructions",mode.systemGuidance+"\n"+instructions)
        val text = StringBuilder()
        val stages = mutableListOf<String>()
        val start = android.os.SystemClock.elapsedRealtime()
        fun seconds() = ((android.os.SystemClock.elapsedRealtime()-start)/1000).toInt()
        generate(body) { row ->
            if (row.has("stage")) stages.add(row.getString("stage") +
                if (row.has("report")) "\n" + row.getString("report") else "")
            text.append(row.optString("text"))
            onUpdate(AiStreamUpdate(text.toString(),"",emptyList(),activeCommands=listOf(mode.label),
                isSearching=false,thinkingDurationSeconds=seconds(),work=stages.toList()))
        }
        check(text.isNotBlank()) { MODEL_UNAVAILABLE }
        AiStreamResult(text.toString(),"",emptyList(),activeCommands=listOf(mode.label),
            thinkingDurationSeconds=seconds(),work=stages.toList())
    }
}
