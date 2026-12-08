package com.example.ai

import android.util.Log
import com.example.model.WebAppProject
import com.example.model.WebsiteInspectResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "AiArchitectRepo"
private const val PRIMARY_TIMEOUT_MS = 40_000L
private const val FALLBACK_TIMEOUT_MS = 20_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ParsedInjectionBundle(
    val css: String,
    val js: String,
    val notes: String
)

class AiArchitectRepository {
    // Primary model uses gemini-4-carbon with ThinkingLevel.HIGH and NO maxOutputTokens as required.
    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = content {
                text(
                    "You are a senior Android WebView and Google Play Store Architect. " +
                        "Help creators convert websites into high-quality, policy-compliant Android apps. " +
                        "Be concise, practical, and technically accurate."
                )
            }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    "You are a senior Android WebView and Google Play Store Architect. " +
                        "Help creators convert websites into high-quality, policy-compliant Android apps. " +
                        "Be concise, practical, and technically accurate."
                )
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary gemini-4-carbon timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary gemini-4-carbon transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamArchitectureAudit(
        project: WebAppProject,
        inspectResult: WebsiteInspectResult?
    ): Flow<String> = flow {
        val prompt = buildString {
            appendLine("Perform a deep Android Web-to-APK Architecture & Google Play Store Readiness Audit for this project:")
            appendLine("- App Name: ${project.appName}")
            appendLine("- Package Name: ${project.packageName}")
            appendLine("- Target URL: ${project.websiteUrl}")
            appendLine("- JavaScript: ${project.enableJavaScript}, DOM Storage: ${project.enableDomStorage}")
            appendLine("- Pull-to-Refresh: ${project.enablePullToRefresh}, File Upload: ${project.enableFileUpload}")
            appendLine("- External Browser Routing: ${project.enableExternalLinksInBrowser}, Nav Bar: ${project.showNavigationBar}")
            appendLine("- Splash Screen: ${project.showSplashScreen}, Fullscreen: ${project.fullscreenMode}")
            if (inspectResult != null) {
                appendLine("- Live Probe Status: HTTP ${inspectResult.statusCode}, HTTPS=${inspectResult.usesHttps}, Viewport=${inspectResult.hasViewportMeta}, Title='${inspectResult.title}'")
            }
            appendLine()
            appendLine("Provide:")
            appendLine("1. Play Store Approval Risk Check (how to avoid 'Repetitive Content / Thin WebView' rejection).")
            appendLine("2. Recommended WebView & Native UX upgrades for this specific site.")
            appendLine("3. Security & deep-linking recommendations (OAuth popups, WhatsApp/UPI/tel schemes, HTTPS).")
            appendLine("4. Free APK build checklist (GitHub Actions CI release signing vs local Gradle).")
        }

        val accumulated = StringBuilder()
        runWithFallback { model ->
            accumulated.clear()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("AI Architect returned an empty response.")
        }
    }

    fun streamCustomInjection(
        project: WebAppProject,
        userRequest: String
    ): Flow<String> = flow {
        val prompt = buildString {
            appendLine("Target Website: ${project.websiteUrl} (App: ${project.appName})")
            appendLine("Existing Custom CSS length: ${project.customCss.length} chars")
            appendLine("Existing Custom JS length: ${project.customJs.length} chars")
            appendLine()
            appendLine("User Customization Request:")
            appendLine(userRequest.trim())
            appendLine()
            appendLine("Generate production-safe CSS and JavaScript to inject into the Android WebView on page load.")
            appendLine("You MUST format your final output using these exact section markers so the app can auto-apply them:")
            appendLine("===CSS_START===")
            appendLine("/* clean CSS rules only, or empty if none needed */")
            appendLine("===CSS_END===")
            appendLine("===JS_START===")
            appendLine("// safe IIFE JavaScript only, or empty if none needed")
            appendLine("===JS_END===")
            appendLine("===NOTES_START===")
            appendLine("Short explanation of what the injected code does and any WebView/Play Store tips.")
            appendLine("===NOTES_END===")
        }

        val accumulated = StringBuilder()
        runWithFallback { model ->
            accumulated.clear()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("AI Architect returned an empty response.")
        }
    }

    companion object {
        fun parseInjectionBundle(rawText: String): ParsedInjectionBundle? {
            val css = extractBetween(rawText, "===CSS_START===", "===CSS_END===")
            val js = extractBetween(rawText, "===JS_START===", "===JS_END===")
            val notes = extractBetween(rawText, "===NOTES_START===", "===NOTES_END===")
            if (css == null && js == null) return null
            return ParsedInjectionBundle(
                css = css.orEmpty().trim(),
                js = js.orEmpty().trim(),
                notes = notes.orEmpty().trim()
            )
        }

        private fun extractBetween(source: String, startTag: String, endTag: String): String? {
            val startIdx = source.indexOf(startTag)
            if (startIdx == -1) return null
            val contentStart = startIdx + startTag.length
            val endIdx = source.indexOf(endTag, startIndex = contentStart)
            if (endIdx == -1) return null
            return source.substring(contentStart, endIdx)
        }
    }
}
