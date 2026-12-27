package com.example.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class E2bSandboxInfo(
    val sandboxId: String,
    val envdAccessToken: String,
    val domain: String,
    val templateId: String
)

data class SandboxChartOutput(
    val title: String,
    val bitmap: Bitmap
)

data class SandboxExecutionResult(
    val provider: String,
    val sandboxId: String,
    val stdout: String,
    val stderr: String,
    val resultText: String,
    val error: String?,
    val charts: List<SandboxChartOutput> = emptyList(),
    val htmlOutputs: List<String> = emptyList(),
    val exitCode: Int = if (error == null) 0 else 1
) {
    fun toToolSummary(): String = buildString {
        appendLine("[$provider · Sandbox $sandboxId]")
        if (stdout.isNotBlank()) appendLine("STDOUT:\n${stdout.take(6000)}")
        if (resultText.isNotBlank()) appendLine("RESULT:\n${resultText.take(4000)}")
        if (stderr.isNotBlank()) appendLine("STDERR:\n${stderr.take(2500)}")
        if (!error.isNullOrBlank()) appendLine("ERROR:\n${error.take(2500)}")
        if (charts.isNotEmpty()) appendLine("CHARTS_GENERATED: ${charts.size} gráfico(s) PNG renderizado(s) para o usuário.")
        if (htmlOutputs.isNotEmpty()) appendLine("HTML_OUTPUTS: ${htmlOutputs.size} bloco(s) HTML interativo(s).")
        if (stdout.isBlank() && resultText.isBlank() && stderr.isBlank() && error.isNullOrBlank() && charts.isEmpty()) {
            appendLine("(Código executado com sucesso sem saída textual.)")
        }
    }.trim()
}

/**
 * REST client for E2B Firecracker microVM Cloud Sandboxes (Code Interpreter & Data Analysis).
 * Executes Python, JavaScript, TypeScript, R, Java, and Bash in real isolated cloud VMs
 * and captures stdout, stderr, return values, HTML outputs, and matplotlib/PNG charts.
 */
class E2bSandboxClient(
    private val http: OkHttpClient = defaultHttpClient
) {
    companion object {
        private const val API_BASE = "https://api.e2b.app"
        private const val DEFAULT_TEMPLATE = "code-interpreter-v1"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(150, TimeUnit.SECONDS)
            .build()
    }

    suspend fun ping(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = apiKey.trim()
            require(clean.isNotBlank()) { "Chave E2B vazia." }
            val req = Request.Builder()
                .url("$API_BASE/sandboxes")
                .header("X-API-Key", clean)
                .get()
                .build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("E2B HTTP ${res.code}")
                "OK (E2B Firecracker Cloud conectado)"
            }
        }
    }

    suspend fun createSandbox(
        apiKey: String,
        templateId: String = DEFAULT_TEMPLATE,
        timeoutSeconds: Int = 300
    ): E2bSandboxInfo = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        require(clean.isNotBlank()) { "Chave E2B não configurada." }

        val payload = JSONObject()
            .put("templateID", templateId)
            .put("timeout", timeoutSeconds)
            .put("allow_internet_access", true)

        val req = Request.Builder()
            .url("$API_BASE/sandboxes")
            .header("X-API-Key", clean)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("E2B createSandbox HTTP ${res.code}: ${raw.take(260)}")
            }
            val obj = JSONObject(raw)
            E2bSandboxInfo(
                sandboxId = obj.getString("sandboxID"),
                envdAccessToken = obj.optString("envdAccessToken", ""),
                domain = obj.optString("domain", "").ifBlank { "e2b.app" },
                templateId = obj.optString("templateID", templateId)
            )
        }
    }

    suspend fun uploadTextFile(
        sandbox: E2bSandboxInfo,
        remotePath: String,
        content: String
    ) = withContext(Dispatchers.IO) {
        val encodedPath = URLEncoder.encode(remotePath, "UTF-8")
        val url = "https://49983-${sandbox.sandboxId}.${sandbox.domain}/files?path=$encodedPath"
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                remotePath.substringAfterLast('/'),
                content.toByteArray(Charsets.UTF_8).toRequestBody("application/octet-stream".toMediaType())
            )
            .build()
        val reqBuilder = Request.Builder().url(url).post(body)
        if (sandbox.envdAccessToken.isNotBlank()) {
            reqBuilder.header("X-Access-Token", sandbox.envdAccessToken)
        }
        http.newCall(reqBuilder.build()).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("E2B upload HTTP ${res.code}")
            }
        }
    }

    suspend fun executeCode(
        sandbox: E2bSandboxInfo,
        code: String,
        language: String = "python"
    ): SandboxExecutionResult = withContext(Dispatchers.IO) {
        val url = "https://49999-${sandbox.sandboxId}.${sandbox.domain}/execute"
        val payload = JSONObject()
            .put("code", code)
            .put("language", language.lowercase().ifBlank { "python" })

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
        if (sandbox.envdAccessToken.isNotBlank()) {
            reqBuilder.header("X-Access-Token", sandbox.envdAccessToken)
        }

        val stdout = StringBuilder()
        val stderr = StringBuilder()
        val resultText = StringBuilder()
        val charts = mutableListOf<SandboxChartOutput>()
        val htmlOutputs = mutableListOf<String>()
        var errorMsg: String? = null

        http.newCall(reqBuilder.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("E2B execute HTTP ${res.code}: ${raw.take(300)}")
            }
            raw.lineSequence().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEach
                val item = runCatching { JSONObject(trimmed) }.getOrNull() ?: return@forEach
                when (item.optString("type")) {
                    "stdout" -> stdout.append(item.optString("text"))
                    "stderr" -> stderr.append(item.optString("text"))
                    "error" -> {
                        val name = item.optString("name", "Error")
                        val value = item.optString("value", "")
                        val tb = item.optString("traceback", "")
                        errorMsg = buildString {
                            append("$name: $value")
                            if (tb.isNotBlank()) append("\n$tb")
                        }.trim()
                    }
                    "result" -> {
                        val txt = item.optString("text")
                        if (txt.isNotBlank()) {
                            if (resultText.isNotEmpty()) resultText.append("\n")
                            resultText.append(txt)
                        }
                        val pngB64 = item.optString("png")
                        if (pngB64.isNotBlank()) {
                            runCatching {
                                val bytes = Base64.decode(pngB64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                                    charts.add(SandboxChartOutput(title = "Gráfico gerado (E2B)", bitmap = bmp))
                                }
                            }
                        }
                        val html = item.optString("html")
                        if (html.isNotBlank()) {
                            htmlOutputs.add(html)
                        }
                    }
                }
            }
        }

        SandboxExecutionResult(
            provider = "E2B Code Interpreter",
            sandboxId = sandbox.sandboxId,
            stdout = stdout.toString().trim(),
            stderr = stderr.toString().trim(),
            resultText = resultText.toString().trim(),
            error = errorMsg,
            charts = charts,
            htmlOutputs = htmlOutputs
        )
    }

    suspend fun killSandbox(apiKey: String, sandboxId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$API_BASE/sandboxes/$sandboxId")
                .header("X-API-Key", apiKey.trim())
                .delete()
                .build()
            http.newCall(req).execute().close()
        }
    }

    suspend fun runCodeOneShot(
        apiKey: String,
        code: String,
        language: String = "python",
        attachedFiles: Map<String, String> = emptyMap(),
        keepAliveSandbox: E2bSandboxInfo? = null
    ): Pair<E2bSandboxInfo, SandboxExecutionResult> {
        val sandbox = keepAliveSandbox ?: createSandbox(apiKey)
        attachedFiles.forEach { (name, content) ->
            val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "attachment.txt" }
            runCatching { uploadTextFile(sandbox, "/home/user/$safeName", content) }
        }
        val result = executeCode(sandbox, code, language)
        return sandbox to result
    }
}
