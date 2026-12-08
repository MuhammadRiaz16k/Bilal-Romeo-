package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.net.URI

enum class OrientationMode(val label: String, val manifestValue: String?) {
    UNSPECIFIED("Auto Rotate", null),
    PORTRAIT("Portrait Lock", "portrait"),
    LANDSCAPE("Landscape Lock", "landscape");

    companion object {
        fun fromRaw(raw: String): OrientationMode =
            entries.firstOrNull { it.name == raw } ?: UNSPECIFIED
    }
}

@Keep
@IgnoreExtraProperties
data class WebAppProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val appName: String = "My Web App",
    val websiteUrl: String = "https://example.com",
    val packageName: String = "com.web2apk.example",
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val themeColorHex: String = "#06B6D4",
    val splashBgColorHex: String = "#0F172A",
    val enableJavaScript: Boolean = true,
    val enableDomStorage: Boolean = true,
    val enablePullToRefresh: Boolean = true,
    val enableZoomControls: Boolean = false,
    val enableFileUpload: Boolean = true,
    val enableExternalLinksInBrowser: Boolean = true,
    val showNavigationBar: Boolean = true,
    val showSplashScreen: Boolean = true,
    val fullscreenMode: Boolean = false,
    val orientationMode: String = OrientationMode.UNSPECIFIED.name,
    val customUserAgent: String = "",
    val customCss: String = "",
    val customJs: String = "",
    val offlineMessage: String = "No internet connection. Please check your network and tap Retry.",
    val exportCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun validatedForSave(): WebAppProject {
        val cleanName = appName.trim().ifBlank { "My Web App" }.take(30)
        val cleanUrl = normalizeWebsiteUrl(websiteUrl).take(500)
        val cleanPkg = if (isValidPackageName(packageName.trim())) {
            packageName.trim().take(120)
        } else {
            derivePackageNameFromUrl(cleanUrl)
        }
        val cleanVersionName = versionName.trim().ifBlank { "1.0.0" }.take(20)
        val cleanVersionCode = versionCode.coerceIn(1L, 999_999L)
        val cleanTheme = normalizeHexColor(themeColorHex, "#06B6D4")
        val cleanSplash = normalizeHexColor(splashBgColorHex, "#0F172A")
        val cleanOrientation = OrientationMode.fromRaw(orientationMode).name
        return copy(
            appName = cleanName,
            websiteUrl = cleanUrl,
            packageName = cleanPkg,
            versionName = cleanVersionName,
            versionCode = cleanVersionCode,
            themeColorHex = cleanTheme,
            splashBgColorHex = cleanSplash,
            orientationMode = cleanOrientation,
            customUserAgent = customUserAgent.trim().take(300),
            customCss = customCss.take(8000),
            customJs = customJs.take(8000),
            offlineMessage = offlineMessage.trim().take(300),
            exportCount = exportCount.coerceIn(0L, 1_000_000L)
        )
    }

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val clean = validatedForSave()
        return mapOf(
            "userId" to ownerUid,
            "appName" to clean.appName,
            "websiteUrl" to clean.websiteUrl,
            "packageName" to clean.packageName,
            "versionName" to clean.versionName,
            "versionCode" to clean.versionCode,
            "themeColorHex" to clean.themeColorHex,
            "splashBgColorHex" to clean.splashBgColorHex,
            "enableJavaScript" to clean.enableJavaScript,
            "enableDomStorage" to clean.enableDomStorage,
            "enablePullToRefresh" to clean.enablePullToRefresh,
            "enableZoomControls" to clean.enableZoomControls,
            "enableFileUpload" to clean.enableFileUpload,
            "enableExternalLinksInBrowser" to clean.enableExternalLinksInBrowser,
            "showNavigationBar" to clean.showNavigationBar,
            "showSplashScreen" to clean.showSplashScreen,
            "fullscreenMode" to clean.fullscreenMode,
            "orientationMode" to clean.orientationMode,
            "customUserAgent" to clean.customUserAgent,
            "customCss" to clean.customCss,
            "customJs" to clean.customJs,
            "offlineMessage" to clean.offlineMessage,
            "exportCount" to clean.exportCount,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun toUpdateMap(): Map<String, Any> {
        val clean = validatedForSave()
        return mapOf(
            "appName" to clean.appName,
            "websiteUrl" to clean.websiteUrl,
            "packageName" to clean.packageName,
            "versionName" to clean.versionName,
            "versionCode" to clean.versionCode,
            "themeColorHex" to clean.themeColorHex,
            "splashBgColorHex" to clean.splashBgColorHex,
            "enableJavaScript" to clean.enableJavaScript,
            "enableDomStorage" to clean.enableDomStorage,
            "enablePullToRefresh" to clean.enablePullToRefresh,
            "enableZoomControls" to clean.enableZoomControls,
            "enableFileUpload" to clean.enableFileUpload,
            "enableExternalLinksInBrowser" to clean.enableExternalLinksInBrowser,
            "showNavigationBar" to clean.showNavigationBar,
            "showSplashScreen" to clean.showSplashScreen,
            "fullscreenMode" to clean.fullscreenMode,
            "orientationMode" to clean.orientationMode,
            "customUserAgent" to clean.customUserAgent,
            "customCss" to clean.customCss,
            "customJs" to clean.customJs,
            "offlineMessage" to clean.offlineMessage,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

data class WebsiteInspectResult(
    val finalUrl: String,
    val statusCode: Int,
    val title: String,
    val description: String,
    val themeColorHex: String?,
    val faviconUrl: String?,
    val usesHttps: Boolean,
    val hasViewportMeta: Boolean
)

data class GeneratedFileEntry(
    val path: String,
    val content: String
)

private val PACKAGE_REGEX = Regex("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$")
private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")

fun isValidPackageName(pkg: String): Boolean =
    pkg.length in 3..120 && PACKAGE_REGEX.matches(pkg)

fun isValidHexColor(hex: String): Boolean =
    HEX_COLOR_REGEX.matches(hex.trim())

fun normalizeHexColor(hex: String, fallback: String): String {
    val trimmed = hex.trim()
    val withHash = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
    return if (HEX_COLOR_REGEX.matches(withHash)) withHash.uppercase() else fallback
}

fun normalizeWebsiteUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return "https://example.com"
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

fun derivePackageNameFromUrl(url: String): String {
    val host = try {
        URI(normalizeWebsiteUrl(url)).host?.lowercase().orEmpty()
    } catch (_: Exception) {
        ""
    }
    val cleanSegment = host
        .removePrefix("www.")
        .split(".")
        .firstOrNull { it.isNotBlank() }
        .orEmpty()
        .replace(Regex("[^a-z0-9]"), "")
        .ifBlank { "webapp" }
        .let { if (it.first().isDigit()) "app$it" else it }
        .take(24)
    return "com.web2apk.$cleanSegment"
}

fun deriveAppNameFromTitle(title: String, url: String): String {
    val cleaned = title
        .replace(Regex("\\s+[-|:]\\s+.*$"), "")
        .trim()
    if (cleaned.isNotBlank()) return cleaned.take(30)
    val host = try {
        URI(normalizeWebsiteUrl(url)).host?.removePrefix("www.") ?: "Web App"
    } catch (_: Exception) {
        "Web App"
    }
    val label = host.substringBefore('.').replaceFirstChar { it.uppercase() }
    return label.ifBlank { "Web App" }.take(30)
}
