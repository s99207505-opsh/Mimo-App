package com.example.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.model.WebSearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CloudSearchHit(
    val title: String,
    val url: String,
    val snippet: String,
    val markdown: String = ""
) {
    fun toWebSource(): WebSearchSource {
        val domain = runCatching { URI(url).host.orEmpty().lowercase().removePrefix("www.") }.getOrDefault("")
        return WebSearchSource(
            title = title.ifBlank { domain.ifBlank { url } },
            domain = domain,
            uri = url,
            faviconUrl = if (domain.isNotBlank()) "https://www.google.com/s2/favicons?domain=$domain&sz=64" else ""
        )
    }
}

data class BrowserbaseSession(
    val id: String,
    val connectUrl: String,
    val liveViewUrl: String = "",
    val status: String = "RUNNING"
)

data class SmartScrapeResult(
    val ok: Boolean,
    val url: String,
    val title: String,
    val markdown: String,
    val links: List<String>,
    val strategy: String,
    val screenshotBitmap: Bitmap? = null,
    val pdfBase64: String? = null,
    val error: String? = null
)

/**
 * REST client for Browserbase (https://api.browserbase.com/v1):
 * - POST /v1/search (fast web search with excerpts)
 * - POST /v1/fetch (fast markdown extraction)
 * - POST /v1/sessions + GET /v1/sessions/{id}/debug (cloud Chromium with embeddable Live View URL!)
 */
class BrowserbaseClient(
    private val http: OkHttpClient = defaultHttpClient
) {
    companion object {
        private const val BASE_URL = "https://api.browserbase.com/v1"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(110, TimeUnit.SECONDS)
            .build()
    }

    suspend fun ping(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = apiKey.trim()
            require(clean.isNotBlank()) { "Chave Browserbase vazia." }
            val req = Request.Builder()
                .url("$BASE_URL/sessions")
                .header("X-BB-API-Key", clean)
                .get()
                .build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Browserbase HTTP ${res.code}")
                "OK (Browserbase Cloud conectado)"
            }
        }
    }

    suspend fun search(
        apiKey: String,
        query: String,
        numResults: Int = 5
    ): List<CloudSearchHit> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("query", query.trim().take(400))
            .put("numResults", numResults.coerceIn(1, 12))
            .put("excerpts", true)

        val req = Request.Builder()
            .url("$BASE_URL/search")
            .header("X-BB-API-Key", apiKey.trim())
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Browserbase Search HTTP ${res.code}: ${raw.take(220)}")
            val results = JSONObject(raw).optJSONArray("results") ?: JSONArray()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val url = item.optString("url").trim()
                    if (url.isBlank()) continue
                    val excerpts = item.optJSONArray("excerpts")?.let { arr ->
                        (0 until arr.length()).joinToString("\n") { arr.optString(it) }
                    }.orEmpty()
                    add(
                        CloudSearchHit(
                            title = item.optString("title", url),
                            url = url,
                            snippet = excerpts.ifBlank { item.optString("snippet", item.optString("description", "")) }.take(1200)
                        )
                    )
                }
            }
        }
    }

    suspend fun fetchMarkdown(
        apiKey: String,
        url: String
    ): SmartScrapeResult = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("url", url.trim())
            .put("format", "markdown")
            .put("allowRedirects", true)

        val req = Request.Builder()
            .url("$BASE_URL/fetch")
            .header("X-BB-API-Key", apiKey.trim())
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return@withContext SmartScrapeResult(
                    ok = false, url = url, title = url, markdown = "", links = emptyList(),
                    strategy = "browserbase-fetch", error = "HTTP ${res.code}: ${raw.take(200)}"
                )
            }
            val obj = JSONObject(raw)
            val content = obj.optString("content", "")
            SmartScrapeResult(
                ok = content.isNotBlank(),
                url = url,
                title = url,
                markdown = content.take(18_000),
                links = emptyList(),
                strategy = "browserbase-fetch"
            )
        }
    }

    suspend fun createLiveSession(apiKey: String): BrowserbaseSession = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$BASE_URL/sessions")
            .header("X-BB-API-Key", apiKey.trim())
            .header("Content-Type", "application/json")
            .post("{}".toRequestBody(JSON_MEDIA))
            .build()

        val baseSession = http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Browserbase Session HTTP ${res.code}: ${raw.take(220)}")
            val obj = JSONObject(raw)
            BrowserbaseSession(
                id = obj.getString("id"),
                connectUrl = obj.optString("connectUrl", ""),
                status = obj.optString("status", "RUNNING")
            )
        }

        val liveUrl = runCatching { getLiveViewUrl(apiKey, baseSession.id) }.getOrDefault("")
        baseSession.copy(liveViewUrl = liveUrl)
    }

    suspend fun getLiveViewUrl(apiKey: String, sessionId: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$BASE_URL/sessions/$sessionId/debug")
            .header("X-BB-API-Key", apiKey.trim())
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@withContext ""
            val obj = JSONObject(res.body?.string().orEmpty())
            obj.optString("debuggerFullscreenUrl").ifBlank { obj.optString("debuggerUrl") }
        }
    }

    suspend fun releaseSession(apiKey: String, sessionId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$BASE_URL/sessions/$sessionId")
                .header("X-BB-API-Key", apiKey.trim())
                .header("Content-Type", "application/json")
                .post(JSONObject().put("status", "REQUEST_RELEASE").toString().toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().close()
        }
    }
}

/**
 * REST client for Browserless (https://production-sfo.browserless.io):
 * - POST /smart-scrape (cascading HTTP -> stealth Chromium -> actions -> markdown, links, screenshot, PDF)
 * - POST /search (web/news/images search with optional page scraping)
 * - POST /screenshot (live webpage PNG capture)
 * - POST /pdf (webpage or HTML -> PDF generation)
 */
class BrowserlessClient(
    private val http: OkHttpClient = defaultHttpClient
) {
    companion object {
        private const val BASE_URL = "https://production-sfo.browserless.io"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(95, TimeUnit.SECONDS)
            .callTimeout(115, TimeUnit.SECONDS)
            .build()
    }

    private fun authedUrl(path: String, token: String): String {
        val encoded = URLEncoder.encode(token.trim(), "UTF-8")
        val sep = if ('?' in path) '&' else '?'
        return "$BASE_URL$path${sep}token=$encoded"
    }

    suspend fun ping(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val res = smartScrape(
                token = token,
                url = "https://example.com",
                formats = listOf("markdown")
            )
            check(res.ok) { res.error ?: "Falha na conexão Browserless" }
            "OK (Browserless conectado · estratégia ${res.strategy})"
        }
    }

    suspend fun smartScrape(
        token: String,
        url: String,
        formats: List<String> = listOf("markdown", "links"),
        actions: JSONArray? = null,
        onlyMainContent: Boolean = true,
        blockAds: Boolean = true
    ): SmartScrapeResult = withContext(Dispatchers.IO) {
        val fmtArray = JSONArray().also { arr -> formats.forEach { arr.put(it) } }
        val payload = JSONObject()
            .put("url", url.trim())
            .put("formats", fmtArray)
            .put("onlyMainContent", onlyMainContent)
            .put("blockAds", blockAds)
        if (actions != null && actions.length() > 0) {
            payload.put("actions", actions)
        }

        val req = Request.Builder()
            .url(authedUrl("/smart-scrape", token))
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                return@withContext SmartScrapeResult(
                    ok = false, url = url, title = url, markdown = "", links = emptyList(),
                    strategy = "error", error = "Browserless HTTP ${res.code}: ${raw.take(220)}"
                )
            }
            val obj = JSONObject(raw)
            val ok = obj.optBoolean("ok", true)
            val meta = obj.optJSONObject("metadata")
            val title = meta?.optString("title").orEmpty().ifBlank { url }
            val markdown = obj.optString("markdown").ifBlank { obj.optString("rawText", "") }.take(20_000)
            val linksArr = obj.optJSONArray("links")
            val links = buildList {
                if (linksArr != null) {
                    for (i in 0 until minOf(linksArr.length(), 25)) {
                        val l = linksArr.optString(i).trim()
                        if (l.isNotBlank()) add(l)
                    }
                }
            }
            val shotB64 = obj.optString("screenshot", "")
            val bitmap = if (shotB64.isNotBlank() && shotB64 != "null") {
                runCatching {
                    val bytes = Base64.decode(shotB64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            } else null
            val pdfB64 = obj.optString("pdf", "").takeIf { it.isNotBlank() && it != "null" }

            SmartScrapeResult(
                ok = ok,
                url = url,
                title = title,
                markdown = markdown,
                links = links,
                strategy = obj.optString("strategy", "browser"),
                screenshotBitmap = bitmap,
                pdfBase64 = pdfB64,
                error = if (!ok) obj.optString("message", "Falha ao ler página") else null
            )
        }
    }

    suspend fun search(
        token: String,
        query: String,
        limit: Int = 3,
        lang: String = "pt",
        scrapeMarkdown: Boolean = false
    ): List<CloudSearchHit> = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("query", query.trim().take(400))
            .put("limit", limit.coerceIn(1, 5))
            .put("lang", lang)
        if (scrapeMarkdown) {
            payload.put(
                "scrapeOptions",
                JSONObject()
                    .put("formats", JSONArray().put("markdown"))
                    .put("onlyMainContent", true)
            )
        }

        val req = Request.Builder()
            .url(authedUrl("/search", token))
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IllegalStateException("Browserless Search HTTP ${res.code}: ${raw.take(220)}")
            val data = JSONObject(raw).optJSONObject("data") ?: JSONObject()
            val web = data.optJSONArray("web") ?: JSONArray()
            buildList {
                for (i in 0 until web.length()) {
                    val item = web.optJSONObject(i) ?: continue
                    val u = item.optString("url").trim()
                    if (u.isBlank()) continue
                    add(
                        CloudSearchHit(
                            title = item.optString("title", u),
                            url = u,
                            snippet = item.optString("description", "").take(800),
                            markdown = item.optString("markdown", "").take(6000)
                        )
                    )
                }
            }
        }
    }

    suspend fun captureScreenshot(
        token: String,
        url: String,
        fullPage: Boolean = false
    ): Bitmap = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("url", url.trim())
            .put(
                "options",
                JSONObject()
                    .put("type", "png")
                    .put("fullPage", fullPage)
            )
        val req = Request.Builder()
            .url(authedUrl("/screenshot", token))
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("Browserless Screenshot HTTP ${res.code}")
            }
            val bytes = res.body?.bytes() ?: error("Screenshot vazio")
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("PNG inválido")
        }
    }

    suspend fun renderPdfBytes(
        token: String,
        url: String? = null,
        html: String? = null
    ): ByteArray = withContext(Dispatchers.IO) {
        val payload = JSONObject()
        if (!url.isNullOrBlank()) payload.put("url", url.trim())
        else if (!html.isNullOrBlank()) payload.put("html", html)
        else error("Informe url ou html para gerar PDF.")

        val req = Request.Builder()
            .url(authedUrl("/pdf", token))
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Browserless PDF HTTP ${res.code}")
            res.body?.bytes() ?: error("PDF vazio")
        }
    }
}
