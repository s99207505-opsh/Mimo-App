package com.example.data.repository

import android.util.Base64
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal object PersonalClient {
    private val http = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(160, TimeUnit.SECONDS)
        .readTimeout(145, TimeUnit.SECONDS).build()
    private fun json(o: JSONObject) = o.toString().toRequestBody("application/json".toMediaType())
    private fun text(value: String) = JSONObject().put("text", value)
    private fun array(vararg values: Any) = JSONArray().also { a -> values.forEach { a.put(it) } }

    private suspend fun <T> exchange(provider: AiProvider, key: String, path: String,
        body: RequestBody?, read: (ResponseBody) -> T): T = withContext(Dispatchers.IO) {
        require(key.length in 15..512 && key.all { it.code in 33..126 }) { "Confira a chave." }
        val req = Request.Builder().url(provider.base + path)
        if (provider == AiProvider.GEMINI) req.header("x-goog-api-key", key)
        else req.header("Authorization", "Bearer $key")
        if (body != null) req.post(body)
        val call = http.newCall(req.build())
        val cancel = launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            call.execute().use { res ->
                check(res.isSuccessful) {
                    when (res.code) {
                        401, 403 -> "Confira a chave e as permissões em ${provider.title}."
                        402, 429 -> "Saldo ou limite da API pessoal atingido. Selecione outra API em Configurações."
                        400, 404, 422 -> "Confira a chave, o modelo e o tipo de anexo em ${provider.title}."
                        else -> MODEL_UNAVAILABLE
                    }
                }
                read(res.body ?: error(MODEL_UNAVAILABLE))
            }
        } catch (e: IOException) {
            ensureActive()
            error(MODEL_UNAVAILABLE)
        } catch (e: org.json.JSONException) {
            error("Resposta inesperada de ${provider.title}.")
        } finally { cancel.cancel() }
    }

    internal fun accepts(provider: AiProvider, model: String, image: Boolean): Boolean {
        if (!model.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:/-]{0,159}")) || ".." in model) return false
        if (provider == AiProvider.GEMINI && !model.matches(Regex("gemini-[A-Za-z0-9._-]+"))) return false
        if (image) return when (provider) {
            AiProvider.GEMINI -> "image" in model || "nano-banana" in model
            AiProvider.OPENAI -> model.startsWith("gpt-image-") || model == "chatgpt-image-latest"
            else -> false
        }
        if (provider == AiProvider.OPENAI && !Regex("^(gpt-|o[134]|chatgpt-)").containsMatchIn(model)) return false
        return listOf("image","nano-banana","embedding","tts","transcribe","realtime","audio","whisper","moderation","live-","-live","computer-use","codex","-search-").none { it in model }
    }

    suspend fun models(provider: AiProvider, key: String, image: Boolean): List<String> {
        val google = provider == AiProvider.GEMINI
        return exchange(provider, key, if (google) "/models?pageSize=1000" else "/models", null) { body ->
            val list = JSONObject(body.string()).getJSONArray(if (google) "models" else "data")
            buildList<String> {
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val id = if (google) item.optString("name").removePrefix("models/") else item.optString("id")
                    if (google && item.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") != true) continue
                    if (accepts(provider,id,image)) add(id)
                }
            }.distinct().sortedDescending().also { check(it.isNotEmpty()) { "Nenhum modelo compatível para esta chave." } }
        }
    }

    private fun googleParts(prompt: String, photo: String): JSONArray {
        val parts = array(text(prompt))
        if (photo.isNotEmpty()) parts.put(JSONObject().put("inlineData", JSONObject()
            .put("mimeType","image/jpeg").put("data",photo)))
        return parts
    }

    private fun turn(role: String, parts: JSONArray) = JSONObject().put("role",role).put("parts",parts)
    private fun message(role: String, content: Any) = JSONObject().put("role",role).put("content",content)
    private fun googleResult(obj: JSONObject) = obj.optJSONArray("candidates")?.optJSONObject(0)
        ?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()

    private suspend fun image(api: PersonalApi, prompt: String, photo: String): String {
        val google = api.provider == AiProvider.GEMINI
        val path: String
        val body: RequestBody
        if (google) {
            path = "/models/${api.model}:generateContent"
            body = json(JSONObject().put("contents",array(turn("user",googleParts(prompt,photo))))
                .put("generationConfig",JSONObject().put("responseModalities",array("IMAGE")).put("candidateCount",1)))
        } else if (photo.isEmpty()) {
            path = "/images/generations"
            body = json(JSONObject().put("model",api.model).put("prompt",prompt).put("n",1))
        } else {
            path = "/images/edits"
            body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("model",api.model).addFormDataPart("prompt",prompt)
                .addFormDataPart("image","reference.jpg",Base64.decode(photo,Base64.DEFAULT)
                    .toRequestBody("image/jpeg".toMediaType())).build()
        }
        return exchange(api.provider,api.key,path,body) { response ->
            val obj = JSONObject(response.string())
            if (!google) obj.getJSONArray("data").getJSONObject(0).getString("b64_json")
            else {
                val parts = googleResult(obj)
                (0 until parts.length()).firstNotNullOfOrNull { index ->
                    parts.getJSONObject(index).takeUnless { it.optBoolean("thought") }
                        ?.optJSONObject("inlineData")?.takeIf { it.optString("mimeType").startsWith("image/") }
                        ?.getString("data")
                } ?: error(MODEL_UNAVAILABLE)
            }
        }
    }

    internal fun visibleText(obj: JSONObject, google: Boolean): String {
        if (!google) return obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
            ?.opt("content") as? String ?: ""
        val parts = googleResult(obj)
        return buildString {
            for (i in 0 until parts.length()) {
                val part = parts.getJSONObject(i)
                if (!part.optBoolean("thought")) append(part.optString("text"))
            }
        }
    }

    suspend fun generate(api: PersonalApi, input: JSONObject, emit: (JSONObject) -> Unit) {
        val kind = input.getString("kind")
        check(accepts(api.provider,api.model,kind=="image")) { "Escolha um modelo compatível." }
        val photo = input.optString("photo")
        var prompt = input.getString("prompt").take(8000)
        if (kind=="image") {
            emit(JSONObject().put("image",image(api,prompt,photo)))
            return
        }
        val google = api.provider == AiProvider.GEMINI
        val history = input.getJSONArray("history")
        val messages = JSONArray()
        val system = ("Você é o Mimo. " + input.optString("instructions").take(1800)) +
            (if (kind=="thinking") "\nQuando útil, inclua um breve resumo do método e das verificações na resposta, sem raciocínio privado." else "") +
            (if (input.optBoolean("voice")) "\nSeja breve para leitura em voz alta." else "")
        if (!google) messages.put(message("system",system))
        var left = 16000
        val recent = mutableListOf<JSONObject>()
        for (i in history.length()-1 downTo 0) {
            val item = history.getJSONObject(i)
            val reply = item.optString("role") == "model"
            val value = item.optString("text").takeLast(left)
            if (value.isNotBlank()) recent.add(if (google) turn(if (reply) "model" else "user",array(text(value)))
                else message(if (reply) "assistant" else "user",value))
            left -= value.length
            if (left == 0) break
        }
        recent.asReversed().forEach { messages.put(it) }
        val file = input.optString("file").take(12000)
        if (file.isNotBlank()) prompt += "\nAnexo para leitura: " + input.optString("name").take(100) + "\n" + file
        val path: String
        val body: JSONObject
        val limit = when (kind) { "thinking" -> 3500; "pro" -> 2200; else -> 1200 }
        if (google) {
            path = "/models/${api.model}:streamGenerateContent?alt=sse"
            messages.put(turn("user",googleParts(prompt,photo)))
            body = JSONObject().put("contents",messages).put("systemInstruction",JSONObject().put("parts",array(text(system))))
                .put("generationConfig",JSONObject().put("maxOutputTokens",limit))
            if (input.optBoolean("search") && !input.optBoolean("voice"))
                body.put("tools",array(JSONObject().put("googleSearch",JSONObject())))
        } else {
            path = "/chat/completions"
            if (photo.isBlank()) messages.put(message("user",prompt))
            else messages.put(message("user",array(text(prompt).put("type","text"),
                JSONObject().put("type","image_url").put("image_url",JSONObject().put("url","data:image/jpeg;base64,$photo")))))
            body = JSONObject().put("model",api.model).put("messages",messages).put("stream",true)
                .put(if (api.provider==AiProvider.OPENAI) "max_completion_tokens" else "max_tokens",limit)
        }
        emit(JSONObject().put("stage","$api · ${recent.size} mensagens de contexto"))
        if (!google && input.optBoolean("search")) emit(JSONObject().put("stage","Sem busca na web nesta API pessoal"))
        exchange(api.provider,api.key,path,json(body)) { response ->
            val source = response.source()
            var started = false
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data == "[DONE]") break
                if (data.isBlank()) continue
                val obj = JSONObject(data)
                if (obj.has("error")) error(MODEL_UNAVAILABLE)
                val delta = visibleText(obj,google)
                if (delta.isEmpty()) continue
                if (!started) emit(JSONObject().put("stage","Recebendo resposta · ${api.provider.title}"))
                started = true
                emit(text(delta))
            }
            check(started) { MODEL_UNAVAILABLE }
        }
    }
}
