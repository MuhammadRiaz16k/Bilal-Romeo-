package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.model.WebAppProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object IconStorageHelper {
    const val ACTION_LAUNCH_WEBAPP = "com.example.ACTION_LAUNCH_WEBAPP"
    const val EXTRA_URL = "extra_url"
    const val EXTRA_APP_NAME = "extra_app_name"
    const val EXTRA_THEME_COLOR = "extra_theme_color"
    const val EXTRA_SPLASH_COLOR = "extra_splash_color"
    const val EXTRA_SHOW_NAV = "extra_show_nav"
    const val EXTRA_SHOW_SPLASH = "extra_show_splash"
    const val EXTRA_FULLSCREEN = "extra_fullscreen"
    const val EXTRA_PULL_REFRESH = "extra_pull_refresh"
    const val EXTRA_JS_ENABLED = "extra_js_enabled"
    const val EXTRA_DOM_STORAGE = "extra_dom_storage"
    const val EXTRA_CUSTOM_CSS = "extra_custom_css"
    const val EXTRA_CUSTOM_JS = "extra_custom_js"

    private fun iconsDir(context: Context): File =
        File(context.filesDir, "icons").apply { mkdirs() }

    suspend fun savePickedIcon(context: Context, key: String, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: return@withContext null
                val scaled = scaleCenterCrop(raw, 512)
                if (raw !== scaled) raw.recycle()
                val outFile = File(iconsDir(context), "${key.ifBlank { "draft" }}.png")
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                scaled
            } catch (_: Exception) {
                null
            }
        }

    suspend fun loadSavedIcon(context: Context, key: String): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val file = File(iconsDir(context), "${key.ifBlank { "draft" }}.png")
                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
            } catch (_: Exception) {
                null
            }
        }

    fun generateDefaultBrandIcon(project: WebAppProject, sizePx: Int = 512): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgColor = parseAndroidColor(project.splashBgColorHex, 0xFF0F172A.toInt())
        val accentColor = parseAndroidColor(project.themeColorHex, 0xFF06B6D4.toInt())

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)

        val inset = sizePx * 0.14f
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 40
        }
        canvas.drawRoundRect(
            RectF(inset, inset, sizePx - inset, sizePx - inset),
            sizePx * 0.22f,
            sizePx * 0.22f,
            badgePaint
        )

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.045f
        }
        canvas.drawRoundRect(
            RectF(inset, inset, sizePx - inset, sizePx - inset),
            sizePx * 0.22f,
            sizePx * 0.22f,
            borderPaint
        )

        val initials = project.appName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "WA" }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = sizePx * 0.34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val textY = sizePx / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(initials, sizePx / 2f, textY, textPaint)

        return bitmap
    }

    fun toPngBytes(bitmap: Bitmap, sizePx: Int, roundMask: Boolean): ByteArray {
        val scaled = scaleCenterCrop(bitmap, sizePx)
        val output = if (roundMask) maskCircle(scaled) else scaled
        val baos = ByteArrayOutputStream()
        output.compress(Bitmap.CompressFormat.PNG, 100, baos)
        if (output !== bitmap && output !== scaled) output.recycle()
        if (scaled !== bitmap) scaled.recycle()
        return baos.toByteArray()
    }

    private fun scaleCenterCrop(source: Bitmap, sizePx: Int): Bitmap {
        val minDim = minOf(source.width, source.height)
        val xOffset = (source.width - minDim) / 2
        val yOffset = (source.height - minDim) / 2
        val cropped = Bitmap.createBitmap(source, xOffset, yOffset, minDim, minDim)
        val scaled = Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
        if (cropped !== source && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun maskCircle(source: Bitmap): Bitmap {
        val size = minOf(source.width, source.height)
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, size, size)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, rect, rect, paint)
        return result
    }

    fun parseAndroidColor(hex: String, fallback: Int): Int {
        return try {
            android.graphics.Color.parseColor(hex.trim())
        } catch (_: Exception) {
            fallback
        }
    }

    fun pinWebAppShortcut(
        context: Context,
        project: WebAppProject,
        customBitmap: Bitmap?
    ): Result<String> {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return Result.failure(
                IllegalStateException("Home screen pinned shortcuts are not supported by the current launcher.")
            )
        }
        return try {
            val shortcutId = "webapp_${project.packageName}_${project.websiteUrl.hashCode()}"
            val iconBitmap = customBitmap ?: generateDefaultBrandIcon(project, 256)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = ACTION_LAUNCH_WEBAPP
                putExtra(EXTRA_URL, project.websiteUrl)
                putExtra(EXTRA_APP_NAME, project.appName)
                putExtra(EXTRA_THEME_COLOR, project.themeColorHex)
                putExtra(EXTRA_SPLASH_COLOR, project.splashBgColorHex)
                putExtra(EXTRA_SHOW_NAV, project.showNavigationBar)
                putExtra(EXTRA_SHOW_SPLASH, project.showSplashScreen)
                putExtra(EXTRA_FULLSCREEN, project.fullscreenMode)
                putExtra(EXTRA_PULL_REFRESH, project.enablePullToRefresh)
                putExtra(EXTRA_JS_ENABLED, project.enableJavaScript)
                putExtra(EXTRA_DOM_STORAGE, project.enableDomStorage)
                putExtra(EXTRA_CUSTOM_CSS, project.customCss)
                putExtra(EXTRA_CUSTOM_JS, project.customJs)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
                .setShortLabel(project.appName.take(25))
                .setLongLabel(project.appName.take(30))
                .setIcon(IconCompat.createWithBitmap(iconBitmap))
                .setIntent(launchIntent)
                .build()

            val accepted = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            if (accepted) {
                Result.success("Shortcut prompt sent to your launcher for ${project.appName}.")
            } else {
                Result.failure(IllegalStateException("Launcher declined pin shortcut request."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
