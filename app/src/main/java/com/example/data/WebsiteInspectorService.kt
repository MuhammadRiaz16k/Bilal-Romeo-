package com.example.data

import com.example.model.WebsiteInspectResult
import com.example.model.isValidHexColor
import com.example.model.normalizeWebsiteUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

class WebsiteInspectorService {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun inspectWebsite(rawUrl: String): Result<WebsiteInspectResult> = withContext(Dispatchers.IO) {
        try {
            val normalizedUrl = normalizeWebsiteUrl(rawUrl)
            val request = Request.Builder()
                .url(normalizedUrl)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val statusCode = response.code
                val bodyString = response.body?.string()?.take(200_000).orEmpty()

                val title = TITLE_REGEX.find(bodyString)?.groupValues?.getOrNull(1)
                    ?.let(::decodeBasicHtmlEntities)
                    ?.trim()
                    .orEmpty()

                val description = extractMetaContent(bodyString, "description")
                    ?: extractMetaProperty(bodyString, "og:description")
                    ?: ""

                val themeColorRaw = extractMetaContent(bodyString, "theme-color")?.trim()
                val themeColorHex = themeColorRaw?.takeIf { isValidHexColor(it) }?.uppercase()

                val faviconHref = extractFaviconHref(bodyString)
                val faviconUrl = resolveUrl(finalUrl, faviconHref)
                val hasViewport = VIEWPORT_REGEX.containsMatchIn(bodyString)

                Result.success(
                    WebsiteInspectResult(
                        finalUrl = finalUrl,
                        statusCode = statusCode,
                        title = title,
                        description = decodeBasicHtmlEntities(description).trim(),
                        themeColorHex = themeColorHex,
                        faviconUrl = faviconUrl,
                        usesHttps = finalUrl.startsWith("https://", ignoreCase = true),
                        hasViewportMeta = hasViewport
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractMetaContent(html: String, name: String): String? {
        val pattern1 = Regex(
            """<meta[^>]*name\s*=\s*["']${Regex.escape(name)}["'][^>]*content\s*=\s*["']([^"']*)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        val pattern2 = Regex(
            """<meta[^>]*content\s*=\s*["']([^"']*)["'][^>]*name\s*=\s*["']${Regex.escape(name)}["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        return pattern1.find(html)?.groupValues?.getOrNull(1)
            ?: pattern2.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractMetaProperty(html: String, property: String): String? {
        val pattern = Regex(
            """<meta[^>]*property\s*=\s*["']${Regex.escape(property)}["'][^>]*content\s*=\s*["']([^"']*)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        return pattern.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractFaviconHref(html: String): String? {
        val pattern1 = Regex(
            """<link[^>]*rel\s*=\s*["'][^"']*icon[^"']*["'][^>]*href\s*=\s*["']([^"']+)["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        val pattern2 = Regex(
            """<link[^>]*href\s*=\s*["']([^"']+)["'][^>]*rel\s*=\s*["'][^"']*icon[^"']*["'][^>]*>""",
            RegexOption.IGNORE_CASE
        )
        return pattern1.find(html)?.groupValues?.getOrNull(1)
            ?: pattern2.find(html)?.groupValues?.getOrNull(1)
    }

    private fun resolveUrl(baseUrl: String, relative: String?): String? {
        if (relative.isNullOrBlank()) return null
        return try {
            URI(baseUrl).resolve(relative.trim()).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeBasicHtmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
    }

    private companion object {
        val TITLE_REGEX = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val VIEWPORT_REGEX = Regex("""<meta[^>]*name\s*=\s*["']viewport["']""", RegexOption.IGNORE_CASE)
    }
}
