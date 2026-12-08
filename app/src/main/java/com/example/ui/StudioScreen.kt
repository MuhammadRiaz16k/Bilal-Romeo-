package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.IconStorageHelper
import com.example.model.OrientationMode
import com.example.model.WebAppProject
import com.example.model.derivePackageNameFromUrl
import com.example.model.isValidHexColor
import com.example.model.isValidPackageName
import com.example.ui.theme.JetBrainsMonoFamily

private val THEME_SWATCHES = listOf("#06B6D4", "#10B981", "#3B82F6", "#F59E0B", "#EF4444", "#EC4899")
private val SPLASH_SWATCHES = listOf("#0F172A", "#111827", "#042F2E", "#1E1B4B", "#FFFFFF")

@Composable
fun StudioScreen(
    project: WebAppProject,
    customIconBitmap: Bitmap?,
    inspectState: InspectUiState,
    isSaving: Boolean,
    onUpdateProject: ((WebAppProject) -> WebAppProject) -> Unit,
    onInspectWebsite: () -> Unit,
    onSaveProject: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenExport: () -> Unit,
    onPinShortcut: () -> Unit,
    onPickIconUri: (Uri) -> Unit,
    onClearIcon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onPickIconUri(uri) }
    )

    val previewBitmap = remember(customIconBitmap, project.appName, project.themeColorHex, project.splashBgColorHex) {
        customIconBitmap ?: IconStorageHelper.generateDefaultBrandIcon(project, 192)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Live App Card + Primary Launch Actions
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Configured app icon preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.appName.ifBlank { "My Web App" },
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = project.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${project.versionName} (${project.versionCode}) • ${if (project.id.isBlank()) "Draft" else "Cloud Synced"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenPreview,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("live_preview_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.live_preview), maxLines = 1)
                        }
                        Button(
                            onClick = onOpenExport,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_apk_button")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Build APK", maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onPinShortcut,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pin_shortcut_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.pin_shortcut), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onSaveProject,
                            enabled = !isSaving,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_project_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (project.id.isBlank()) "Save App" else "Update", maxLines = 1)
                        }
                    }
                }
            }

            // 2. Website URL & Live Probe
            SectionCard(title = "1. Target Website") {
                OutlinedTextField(
                    value = project.websiteUrl,
                    onValueChange = { url -> onUpdateProject { it.copy(websiteUrl = url) } },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://yourwebsite.com") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    trailingIcon = {
                        IconButton(
                            onClick = onInspectWebsite,
                            modifier = Modifier.testTag("inspect_site_icon_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Inspect website")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("website_url_input")
                )

                Spacer(Modifier.height(10.dp))

                FilledTonalButton(
                    onClick = onInspectWebsite,
                    enabled = inspectState !is InspectUiState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("inspect_site_button")
                ) {
                    if (inspectState is InspectUiState.Loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Inspecting Live Site...")
                    } else {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect Website & Auto-Configure")
                    }
                }

                when (inspectState) {
                    is InspectUiState.Success -> {
                        val info = inspectState.result
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (info.usesHttps) Icons.Default.Https else Icons.Default.Http,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "HTTP ${info.statusCode} • ${if (info.hasViewportMeta) "Mobile Ready" else "Desktop Layout"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (info.title.isNotBlank()) {
                                    Text(
                                        text = "Title: ${info.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    is InspectUiState.Error -> {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = inspectState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> Unit
                }
            }

            // 3. App Identity, Icon & Colors
            SectionCard(title = "2. App Identity & Branding") {
                OutlinedTextField(
                    value = project.appName,
                    onValueChange = { name -> onUpdateProject { it.copy(appName = name.take(30)) } },
                    label = { Text("App Name (${project.appName.length}/30)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_name_input")
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = project.packageName,
                    onValueChange = { pkg -> onUpdateProject { it.copy(packageName = pkg.lowercase()) } },
                    label = { Text("Package Name (Application ID)") },
                    singleLine = true,
                    isError = project.packageName.isNotBlank() && !isValidPackageName(project.packageName),
                    supportingText = {
                        if (project.packageName.isNotBlank() && !isValidPackageName(project.packageName)) {
                            Text("Use reverse-DNS lowercase, e.g. com.company.myapp")
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                onUpdateProject { it.copy(packageName = derivePackageNameFromUrl(it.websiteUrl)) }
                            }
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Derive package name from URL")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("package_name_input")
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = project.versionName,
                        onValueChange = { v -> onUpdateProject { it.copy(versionName = v.take(20)) } },
                        label = { Text("Version Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = project.versionCode.toString(),
                        onValueChange = { raw ->
                            val parsed = raw.filter { it.isDigit() }.toLongOrNull() ?: 1L
                            onUpdateProject { it.copy(versionCode = parsed.coerceIn(1L, 999_999L)) }
                        },
                        label = { Text("Version Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pick_icon_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick App Icon")
                    }
                    if (customIconBitmap != null) {
                        TextButton(onClick = onClearIcon) {
                            Text("Reset Icon")
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Brand Accent Color", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
                ColorSwatchRow(
                    swatches = THEME_SWATCHES,
                    selectedHex = project.themeColorHex,
                    onSelect = { hex -> onUpdateProject { it.copy(themeColorHex = hex) } }
                )

                Spacer(Modifier.height(14.dp))
                Text("Splash Screen Background", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
                ColorSwatchRow(
                    swatches = SPLASH_SWATCHES,
                    selectedHex = project.splashBgColorHex,
                    onSelect = { hex -> onUpdateProject { it.copy(splashBgColorHex = hex) } }
                )
            }

            // 4. WebView Capabilities & Orientation
            SectionCard(title = "3. WebView Features & Native Controls") {
                FeatureToggleRow(
                    label = "Enable JavaScript",
                    checked = project.enableJavaScript,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(enableJavaScript = checked) } }
                )
                FeatureToggleRow(
                    label = "DOM Storage & Local Cache",
                    checked = project.enableDomStorage,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(enableDomStorage = checked) } }
                )
                FeatureToggleRow(
                    label = "Pull-to-Refresh Gesture",
                    checked = project.enablePullToRefresh,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(enablePullToRefresh = checked) } }
                )
                FeatureToggleRow(
                    label = "File Upload & Photo Chooser",
                    checked = project.enableFileUpload,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(enableFileUpload = checked) } }
                )
                FeatureToggleRow(
                    label = "Open External Domains in Browser",
                    checked = project.enableExternalLinksInBrowser,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(enableExternalLinksInBrowser = checked) } }
                )
                FeatureToggleRow(
                    label = "Show Launch Splash Screen",
                    checked = project.showSplashScreen,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(showSplashScreen = checked) } }
                )
                FeatureToggleRow(
                    label = "Native Bottom Navigation Bar",
                    checked = project.showNavigationBar,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(showNavigationBar = checked) } }
                )
                FeatureToggleRow(
                    label = "Pinch-to-Zoom Controls",
                    checked = project.enableZoomControls,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(enableZoomControls = checked) } }
                )
                FeatureToggleRow(
                    label = "Immersive Fullscreen Mode",
                    checked = project.fullscreenMode,
                    onCheckedChange = { checked -> onUpdateProject { it.copy(fullscreenMode = checked) } }
                )

                Spacer(Modifier.height(10.dp))
                Text("Screen Orientation", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OrientationMode.entries.forEach { mode ->
                        FilterChip(
                            selected = project.orientationMode == mode.name,
                            onClick = { onUpdateProject { it.copy(orientationMode = mode.name) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }

            // 5. Custom CSS / JS Injection & Offline Screen
            SectionCard(title = "4. Custom CSS, JavaScript & Offline Fallback") {
                OutlinedTextField(
                    value = project.customCss,
                    onValueChange = { css -> onUpdateProject { it.copy(customCss = css.take(8000)) } },
                    label = { Text("Injected CSS (or use AI Architect tab)") },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = project.customJs,
                    onValueChange = { js -> onUpdateProject { it.copy(customJs = js.take(8000)) } },
                    label = { Text("Injected JavaScript") },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = project.customUserAgent,
                    onValueChange = { ua -> onUpdateProject { it.copy(customUserAgent = ua.take(300)) } },
                    label = { Text("Custom User-Agent (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = project.offlineMessage,
                    onValueChange = { msg -> onUpdateProject { it.copy(offlineMessage = msg.take(300)) } },
                    label = { Text("Offline Fallback Message") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun ColorSwatchRow(
    swatches: List<String>,
    selectedHex: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { hex ->
            val color = Color(IconStorageHelper.parseAndroidColor(hex, 0xFF06B6D4.toInt()))
            val selected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected color $hex",
                        tint = if (hex.equals("#FFFFFF", ignoreCase = true)) Color.Black else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = if (isValidHexColor(selectedHex)) selectedHex.uppercase() else "#06B6D4",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun FeatureToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
}
