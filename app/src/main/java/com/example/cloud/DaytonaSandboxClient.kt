package com.example.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DaytonaSandboxInfo(
    val id: String,
    val state: String,
    val language: String,
    val createdAt: String = ""
)

data class DaytonaFileEntry(
    val name: String,
    val isDir: Boolean,
    val size: Long = 0L
)

/**
 * REST client for Daytona Cloud Sandboxes (Codex Cloud, multi-language execution,
 * persistent Linux workspaces, shell terminal, filesystem, and Git operations).
 */
class DaytonaSandboxClient(
    private val http: OkHttpClient = defaultHttpClient
) {
    companion object {
        private const val API_BASE = "https://app.daytona.io/api"
        private const val TOOLBOX_PROXY = "https://proxy.app.daytona.io/toolbox"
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
            val sandboxes = listSandboxes(apiKey)
            "OK (Daytona Cloud · ${sandboxes.size} sandbox(es))"
        }
    }

    suspend fun listSandboxes(apiKey: String): List<DaytonaSandboxInfo> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        require(clean.isNotBlank()) { "Chave Daytona não configurada." }
        val req = Request.Builder()
            .url("$API_BASE/sandbox")
            .header("Authorization", "Bearer $clean")
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Daytona HTTP ${res.code}: ${raw.take(220)}")
            val arr = if (raw.trimStart().startsWith("[")) JSONArray(raw)
            else JSONObject(raw).optJSONArray("items") ?: JSONObject(raw).optJSONArray("data") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DaytonaSandboxInfo(
                            id = obj.optString("id"),
                            state = obj.optString("state", "unknown"),
                            language = obj.optString("language", "python"),
                            createdAt = obj.optString("createdAt", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun createSandbox(
        apiKey: String,
        language: String = "python",
        autoStopIntervalMin: Int = 15
    ): DaytonaSandboxInfo = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        require(clean.isNotBlank()) { "Chave Daytona não configurada." }
        val payload = JSONObject()
            .put("language", language.lowercase().ifBlank { "python" })
            .put("autoStopInterval", autoStopIntervalMin)

        val req = Request.Builder()
            .url("$API_BASE/sandbox")
            .header("Authorization", "Bearer $clean")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val created = http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Daytona create HTTP ${res.code}: ${raw.take(260)}")
            val obj = JSONObject(raw)
            DaytonaSandboxInfo(
                id = obj.getString("id"),
                state = obj.optString("state", "creating"),
                language = obj.optString("language", language),
                createdAt = obj.optString("createdAt", "")
            )
        }

        // Wait briefly until sandbox is started if needed
        var current = created
        repeat(15) {
            if (current.state.equals("started", ignoreCase = true) ||
                current.state.equals("running", ignoreCase = true)
            ) {
                return@withContext current
            }
            delay(800)
            current = runCatching { getSandbox(clean, created.id) }.getOrDefault(current)
        }
        current
    }

    suspend fun getSandbox(apiKey: String, sandboxId: String): DaytonaSandboxInfo = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$API_BASE/sandbox/$sandboxId")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Daytona get HTTP ${res.code}")
            val obj = JSONObject(raw)
            DaytonaSandboxInfo(
                id = obj.optString("id", sandboxId),
                state = obj.optString("state", "started"),
                language = obj.optString("language", "python"),
                createdAt = obj.optString("createdAt", "")
            )
        }
    }

    suspend fun runCode(
        apiKey: String,
        sandboxId: String,
        code: String,
        language: String = "python",
        timeoutSeconds: Int = 60
    ): SandboxExecutionResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("code", code)
            .put("language", language.lowercase().ifBlank { "python" })
            .put("timeout", timeoutSeconds)

        val req = Request.Builder()
            .url("$TOOLBOX_PROXY/$sandboxId/process/code-run")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                // Fallback to shell execution if code-run endpoint is unavailable for this language
                return@withContext executeCommand(
                    apiKey = apiKey,
                    sandboxId = sandboxId,
                    command = buildFallbackShellCommand(code, language)
                )
            }
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject().put("result", raw)
            val exitCode = obj.optInt("exitCode", 0)
            val output = obj.optString("result", raw)
            SandboxExecutionResult(
                provider = "Daytona Cloud",
                sandboxId = sandboxId,
                stdout = if (exitCode == 0) output else "",
                stderr = if (exitCode != 0) output else "",
                resultText = output,
                error = if (exitCode != 0) "Exit code $exitCode: $output" else null,
                exitCode = exitCode
            )
        }
    }

    suspend fun executeCommand(
        apiKey: String,
        sandboxId: String,
        command: String,
        cwd: String? = null,
        timeoutSeconds: Int = 60
    ): SandboxExecutionResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("command", command)
            .put("timeout", timeoutSeconds)
        if (!cwd.isNullOrBlank()) payload.put("cwd", cwd)

        val req = Request.Builder()
            .url("$TOOLBOX_PROXY/$sandboxId/process/execute")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                throw IllegalStateException("Daytona exec HTTP ${res.code}: ${raw.take(260)}")
            }
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject().put("result", raw)
            val exitCode = obj.optInt("exitCode", 0)
            val output = obj.optString("result", obj.optString("stdout", raw))
            SandboxExecutionResult(
                provider = "Daytona Cloud",
                sandboxId = sandboxId,
                stdout = output,
                stderr = obj.optString("stderr", ""),
                resultText = output,
                error = if (exitCode != 0) "Exit code $exitCode" else null,
                exitCode = exitCode
            )
        }
    }

    suspend fun writeFile(
        apiKey: String,
        sandboxId: String,
        remotePath: String,
        content: String
    ) = withContext(Dispatchers.IO) {
        val encodedPath = URLEncoder.encode(remotePath, "UTF-8")
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                remotePath.substringAfterLast('/'),
                content.toByteArray(Charsets.UTF_8).toRequestBody("application/octet-stream".toMediaType())
            )
            .build()
        val req = Request.Builder()
            .url("$TOOLBOX_PROXY/$sandboxId/files/upload?path=$encodedPath")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(body)
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                // Safe shell write fallback via base64
                val b64 = android.util.Base64.encodeToString(content.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                val safePath = remotePath.replace("'", "'\"'\"'")
                executeCommand(apiKey, sandboxId, "mkdir -p \"\$(dirname '$safePath')\" && printf '%s' '$b64' | base64 -d > '$safePath'")
            }
        }
    }

    suspend fun listFiles(
        apiKey: String,
        sandboxId: String,
        path: String = "."
    ): List<DaytonaFileEntry> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(path, "UTF-8")
        val req = Request.Builder()
            .url("$TOOLBOX_PROXY/$sandboxId/files?path=$encoded")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val ls = executeCommand(apiKey, sandboxId, "ls -la \"$path\"")
                return@withContext ls.stdout.lines().drop(1).mapNotNull { line ->
                    val name = line.trim().substringAfterLast(' ').trim()
                    if (name.isBlank() || name == "." || name == "..") null
                    else DaytonaFileEntry(name = name, isDir = line.startsWith("d"))
                }
            }
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    add(
                        DaytonaFileEntry(
                            name = item.optString("name"),
                            isDir = item.optBoolean("isDir", false),
                            size = item.optLong("size", 0L)
                        )
                    )
                }
            }
        }
    }

    suspend fun deleteSandbox(apiKey: String, sandboxId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$API_BASE/sandbox/$sandboxId")
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .delete()
                .build()
            http.newCall(req).execute().close()
        }
    }

    private fun buildFallbackShellCommand(code: String, language: String): String {
        val b64 = android.util.Base64.encodeToString(code.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
        return when (language.lowercase()) {
            "javascript", "js", "node" -> "printf '%s' '$b64' | base64 -d > /tmp/mimo_run.js && node /tmp/mimo_run.js"
            "typescript", "ts" -> "printf '%s' '$b64' | base64 -d > /tmp/mimo_run.ts && npx --yes tsx /tmp/mimo_run.ts"
            "bash", "sh", "shell" -> "printf '%s' '$b64' | base64 -d | bash"
            else -> "printf '%s' '$b64' | base64 -d > /tmp/mimo_run.py && python3 /tmp/mimo_run.py"
        }
    }
}
