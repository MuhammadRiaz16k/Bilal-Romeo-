package com.example.data

import android.content.Context
import android.graphics.Bitmap
import com.example.model.GeneratedFileEntry
import com.example.model.OrientationMode
import com.example.model.WebAppProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ApkProjectGenerator {

    fun generateProjectFiles(project: WebAppProject): List<GeneratedFileEntry> {
        val clean = project.validatedForSave()
        val packagePath = clean.packageName.replace('.', '/')

        return listOf(
            GeneratedFileEntry(
                path = "app/src/main/java/$packagePath/MainActivity.kt",
                content = buildMainActivityKt(clean)
            ),
            GeneratedFileEntry(
                path = "app/src/main/AndroidManifest.xml",
                content = buildManifestXml(clean)
            ),
            GeneratedFileEntry(
                path = "app/build.gradle.kts",
                content = buildAppGradleKts(clean)
            ),
            GeneratedFileEntry(
                path = ".github/workflows/build-apk.yml",
                content = buildGitHubActionsYaml(clean)
            ),
            GeneratedFileEntry(
                path = "app/src/main/assets/offline.html",
                content = buildOfflineHtml(clean)
            ),
            GeneratedFileEntry(
                path = "app/src/main/res/values/strings.xml",
                content = buildStringsXml(clean)
            ),
            GeneratedFileEntry(
                path = "app/src/main/res/values/colors.xml",
                content = buildColorsXml(clean)
            ),
            GeneratedFileEntry(
                path = "app/src/main/res/values/themes.xml",
                content = buildThemesXml(clean)
            ),
            GeneratedFileEntry(
                path = "app/proguard-rules.pro",
                content = "# Keep WebView JS bridge methods if added later\n-keepattributes *Annotation*\n"
            ),
            GeneratedFileEntry(
                path = "build.gradle.kts",
                content = buildRootGradleKts()
            ),
            GeneratedFileEntry(
                path = "settings.gradle.kts",
                content = buildSettingsGradleKts(clean)
            ),
            GeneratedFileEntry(
                path = "gradle.properties",
                content = "org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\nkotlin.code.style=official\nandroid.nonTransitiveRClass=true\n"
            ),
            GeneratedFileEntry(
                path = "gradle/wrapper/gradle-wrapper.properties",
                content = "distributionBase=GRADLE_USER_HOME\ndistributionPath=wrapper/dists\ndistributionUrl=https\\://services.gradle.org/distributions/gradle-8.11.1-bin.zip\nzipStoreBase=GRADLE_USER_HOME\nzipStorePath=wrapper/dists\n"
            ),
            GeneratedFileEntry(
                path = "README.md",
                content = buildReadmeMd(clean)
            )
        )
    }

    suspend fun writeProjectZip(
        context: Context,
        project: WebAppProject,
        customIconBitmap: Bitmap?,
        outputStream: OutputStream
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val clean = project.validatedForSave()
            val textFiles = generateProjectFiles(clean)
            val baseIcon = customIconBitmap ?: IconStorageHelper.generateDefaultBrandIcon(clean, 512)
            val densities = listOf(
                "mdpi" to 48,
                "hdpi" to 72,
                "xhdpi" to 96,
                "xxhdpi" to 144,
                "xxxhdpi" to 192
            )

            var entryCount = 0
            ZipOutputStream(outputStream.buffered()).use { zip ->
                for (file in textFiles) {
                    zip.putNextEntry(ZipEntry(file.path))
                    zip.write(file.content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    entryCount++
                }

                for ((density, sizePx) in densities) {
                    val squarePng = IconStorageHelper.toPngBytes(baseIcon, sizePx, roundMask = false)
                    zip.putNextEntry(ZipEntry("app/src/main/res/mipmap-$density/ic_launcher.png"))
                    zip.write(squarePng)
                    zip.closeEntry()
                    entryCount++

                    val roundPng = IconStorageHelper.toPngBytes(baseIcon, sizePx, roundMask = true)
                    zip.putNextEntry(ZipEntry("app/src/main/res/mipmap-$density/ic_launcher_round.png"))
                    zip.write(roundPng)
                    zip.closeEntry()
                    entryCount++
                }
            }
            if (customIconBitmap == null) {
                baseIcon.recycle()
            }
            Result.success(entryCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createShareableZipFile(
        context: Context,
        project: WebAppProject,
        customIconBitmap: Bitmap?
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = project.appName.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "webapp" }
            val outFile = File(exportsDir, "${safeName}_apk_project.zip")
            FileOutputStream(outFile).use { fos ->
                writeProjectZip(context, project, customIconBitmap, fos).getOrThrow()
            }
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "\\'")

    private fun escapeKotlinString(input: String): String =
        input.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("$", "\\$")
            .replace("\n", "\\n")
            .replace("\r", "")

    private fun buildSettingsGradleKts(p: WebAppProject): String = """
        pluginManagement {
            repositories {
                google()
                mavenCentral()
                gradlePluginPortal()
            }
        }
        dependencyResolutionManagement {
            repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
            repositories {
                google()
                mavenCentral()
            }
        }
        rootProject.name = "${escapeKotlinString(p.appName)}"
        include(":app")
    """.trimIndent() + "\n"

    private fun buildRootGradleKts(): String = """
        plugins {
            id("com.android.application") version "8.7.3" apply false
            id("org.jetbrains.kotlin.android") version "2.0.21" apply false
        }
    """.trimIndent() + "\n"

    private fun buildAppGradleKts(p: WebAppProject): String = """
        plugins {
            id("com.android.application")
            id("org.jetbrains.kotlin.android")
        }

        android {
            namespace = "${p.packageName}"
            compileSdk = 35

            defaultConfig {
                applicationId = "${p.packageName}"
                minSdk = 24
                targetSdk = 35
                versionCode = ${p.versionCode}
                versionName = "${escapeKotlinString(p.versionName)}"
            }

            buildTypes {
                release {
                    isMinifyEnabled = true
                    proguardFiles(
                        getDefaultProguardFile("proguard-android-optimize.txt"),
                        "proguard-rules.pro"
                    )
                }
            }

            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            kotlinOptions {
                jvmTarget = "17"
            }
        }

        dependencies {
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.appcompat:appcompat:1.7.0")
            implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
        }
    """.trimIndent() + "\n"

    private fun buildManifestXml(p: WebAppProject): String {
        val orientationAttr = OrientationMode.fromRaw(p.orientationMode).manifestValue?.let {
            "\n            android:screenOrientation=\"$it\""
        } ?: ""
        val cleartextAttr = if (p.websiteUrl.startsWith("http://", ignoreCase = true)) {
            "\n        android:usesCleartextTraffic=\"true\""
        } else {
            ""
        }
        return """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">

                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

                <application
                    android:allowBackup="true"
                    android:icon="@mipmap/ic_launcher"
                    android:roundIcon="@mipmap/ic_launcher_round"
                    android:label="@string/app_name"
                    android:supportsRtl="true"$cleartextAttr
                    android:theme="@style/Theme.WebApp">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true"
                        android:configChanges="orientation|screenSize|keyboardHidden"$orientationAttr>
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent() + "\n"
    }

    private fun buildStringsXml(p: WebAppProject): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <string name="app_name">${escapeXml(p.appName)}</string>
        </resources>
    """.trimIndent() + "\n"

    private fun buildColorsXml(p: WebAppProject): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <color name="brand_primary">${p.themeColorHex}</color>
            <color name="splash_bg">${p.splashBgColorHex}</color>
        </resources>
    """.trimIndent() + "\n"

    private fun buildThemesXml(p: WebAppProject): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <style name="Theme.WebApp" parent="Theme.AppCompat.DayNight.NoActionBar">
                <item name="android:statusBarColor">@color/splash_bg</item>
                <item name="android:navigationBarColor">@color/splash_bg</item>
            </style>
        </resources>
    """.trimIndent() + "\n"

    private fun buildOfflineHtml(p: WebAppProject): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>Offline</title>
          <style>
            body {
              margin: 0; font-family: -apple-system, BlinkMacSystemFont, sans-serif;
              background: ${p.splashBgColorHex}; color: #F8FAFC;
              display: flex; align-items: center; justify-content: center;
              min-height: 100vh; text-align: center; padding: 24px;
            }
            .card {
              max-width: 360px; background: rgba(255,255,255,0.06);
              border-radius: 20px; padding: 28px; border: 1px solid rgba(255,255,255,0.12);
            }
            h2 { margin-top: 0; font-size: 20px; }
            p { opacity: 0.85; line-height: 1.5; font-size: 14px; }
            button {
              margin-top: 16px; background: ${p.themeColorHex}; color: #0B1120;
              border: none; padding: 12px 24px; border-radius: 12px;
              font-weight: 700; font-size: 15px; cursor: pointer;
            }
          </style>
        </head>
        <body>
          <div class="card">
            <h2>${escapeXml(p.appName)}</h2>
            <p>${escapeXml(p.offlineMessage)}</p>
            <button onclick="window.location.href='${escapeXml(p.websiteUrl)}'">Retry Connection</button>
          </div>
        </body>
        </html>
    """.trimIndent() + "\n"

    private fun buildMainActivityKt(p: WebAppProject): String {
        val targetHost = try {
            java.net.URI(p.websiteUrl).host.orEmpty().lowercase()
        } catch (_: Exception) {
            ""
        }
        return """
package ${p.packageName}

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var splashOverlay: LinearLayout
    private lateinit var progressBar: ProgressBar
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        filePathCallback?.onReceiveValue(uris.toTypedArray())
        filePathCallback = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        swipeRefresh = SwipeRefreshLayout(this).apply {
            isEnabled = ${p.enablePullToRefresh}
        }

        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = ${p.enableJavaScript}
                domStorageEnabled = ${p.enableDomStorage}
                builtInZoomControls = ${p.enableZoomControls}
                displayZoomControls = false
                loadWithOverviewMode = true
                useWideViewPort = true
                cacheMode = WebSettings.LOAD_DEFAULT
                val ua = "${escapeKotlinString(p.customUserAgent)}"
                if (ua.isNotBlank()) userAgentString = ua
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (scheme !in listOf("http", "https")) {
                        return try {
                            startActivity(Intent(Intent.ACTION_VIEW, uri))
                            true
                        } catch (_: Exception) {
                            true
                        }
                    }
                    val routeExternal = ${p.enableExternalLinksInBrowser}
                    val allowedHost = "${escapeKotlinString(targetHost)}"
                    val host = uri.host?.lowercase().orEmpty()
                    if (routeExternal && allowedHost.isNotBlank() && !host.endsWith(allowedHost)) {
                        return try {
                            startActivity(Intent(Intent.ACTION_VIEW, uri))
                            true
                        } catch (_: Exception) {
                            false
                        }
                    }
                    return false
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    swipeRefresh.isRefreshing = false
                    splashOverlay.animate().alpha(0f).setDuration(260).withEndAction {
                        splashOverlay.visibility = View.GONE
                    }.start()
                    injectCustomAssets(view)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        swipeRefresh.isRefreshing = false
                        view?.loadUrl("file:///android_asset/offline.html")
                    }
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressBar.progress = newProgress
                    progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (!${p.enableFileUpload}) return false
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = filePathCallback
                    fileChooserLauncher.launch("*/*")
                    return true
                }
            }
        }

        swipeRefresh.addView(webView)
        swipeRefresh.setOnRefreshListener { webView.reload() }
        root.addView(swipeRefresh)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        root.addView(progressBar, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, 10, Gravity.TOP
        ))

        splashOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("${p.splashBgColorHex}"))
            visibility = if (${p.showSplashScreen}) View.VISIBLE else View.GONE
            addView(TextView(this@MainActivity).apply {
                text = "${escapeKotlinString(p.appName)}"
                textSize = 24f
                setTextColor(Color.WHITE)
            })
        }
        root.addView(splashOverlay)

        setContentView(root)
        if (${p.fullscreenMode}) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                window.insetsController?.let {
                    it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        webView.loadUrl("${escapeKotlinString(p.websiteUrl)}")
    }

    private fun injectCustomAssets(view: WebView?) {
        val css = "${escapeKotlinString(p.customCss)}"
        if (css.isNotBlank()) {
            val cssScript = "(function(){var s=document.createElement('style');s.innerHTML=`" +
                css.replace("`", "\\`") +
                "`;document.head.appendChild(s);})();"
            view?.evaluateJavascript(cssScript, null)
        }
        val js = "${escapeKotlinString(p.customJs)}"
        if (js.isNotBlank()) {
            view?.evaluateJavascript(js, null)
        }
    }
}
        """.trimIndent() + "\n"
    }

    private fun buildGitHubActionsYaml(p: WebAppProject): String = """
        name: Build Free Android APK

        on:
          push:
            branches: [ "main", "master" ]
          workflow_dispatch:

        jobs:
          build-apk:
            runs-on: ubuntu-latest
            steps:
              - name: Checkout Project
                uses: actions/checkout@v4

              - name: Set up JDK 17
                uses: actions/setup-java@v4
                with:
                  java-version: '17'
                  distribution: 'temurin'

              - name: Setup Gradle
                uses: gradle/actions/setup-gradle@v4
                with:
                  gradle-version: '8.11.1'

              - name: Build Debug APK
                run: gradle assembleDebug

              - name: Upload APK Artifact
                uses: actions/upload-artifact@v4
                with:
                  name: ${p.appName.lowercase().replace(Regex("[^a-z0-9]+"), "-")}-debug-apk
                  path: app/build/outputs/apk/debug/*.apk
    """.trimIndent() + "\n"

    private fun buildReadmeMd(p: WebAppProject): String = """
        # ${p.appName}

        Generated with **Web2APK Studio**.

        - **Target Website:** ${p.websiteUrl}
        - **Package Name:** `${p.packageName}`
        - **Version:** `${p.versionName}` (`${p.versionCode}`)

        ## Option 1: Free Cloud APK Build (No Android Studio Needed)
        1. Create a free repository on GitHub and upload this extracted folder.
        2. Open the **Actions** tab and run **Build Free Android APK**.
        3. Download the compiled `.apk` directly from **Artifacts**.

        ## Option 2: Build Locally
        Open this folder in Android Studio or run:
        ```bash
        gradle assembleDebug
        ```
        Output APK: `app/build/outputs/apk/debug/app-debug.apk`
    """.trimIndent() + "\n"
}
