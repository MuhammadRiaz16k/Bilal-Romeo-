package com.example.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.ApkProjectGenerator
import com.example.model.WebAppProject
import com.example.ui.theme.JetBrainsMonoFamily
import kotlinx.coroutines.launch

@Composable
fun ExportDialog(
    project: WebAppProject,
    customIconBitmap: Bitmap?,
    onExportSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val generatedFiles = remember(project) { ApkProjectGenerator.generateProjectFiles(project) }
    var selectedFileIndex by remember { mutableIntStateOf(0) }
    var isExporting by remember { mutableStateOf(false) }
    var localStatus by remember { mutableStateOf<String?>(null) }

    val safeZipName = remember(project.appName) {
        val base = project.appName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "webapp" }
        "${base}_apk_project.zip"
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri ->
            if (uri != null) {
                scope.launch {
                    isExporting = true
                    val result = try {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            ApkProjectGenerator.writeProjectZip(context, project, customIconBitmap, os)
                        } ?: Result.failure(IllegalStateException("Could not open destination file."))
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                    isExporting = false
                    result.onSuccess { count ->
                        val msg = "Exported $count files to $safeZipName!"
                        localStatus = msg
                        onExportSuccess(msg)
                    }.onFailure { err ->
                        localStatus = err.localizedMessage ?: "Export failed."
                    }
                }
            }
        }
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = Icons.Default.Build,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Free Android APK Project Bundle",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${project.appName} (${project.packageName})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "How to get your free .APK in 2 minutes:",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "1. Save or Share the generated ZIP below.\n" +
                                "2. Upload it to a free GitHub repository — the bundled .github/workflows/build-apk.yml builds your installable app-debug.apk in the cloud for free!\n" +
                                "3. Or open directly in Android Studio and click Build > Build APK(s).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Text(
                    text = "Generated Source Files (${generatedFiles.size} + 10 mipmap PNG icons)",
                    style = MaterialTheme.typography.labelMedium
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    generatedFiles.take(7).forEachIndexed { index, file ->
                        val shortName = file.path.substringAfterLast('/')
                        FilterChip(
                            selected = selectedFileIndex == index,
                            onClick = { selectedFileIndex = index },
                            label = { Text(shortName) }
                        )
                    }
                }

                val activeFile = generatedFiles[selectedFileIndex.coerceIn(generatedFiles.indices)]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 230.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = activeFile.path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = activeFile.content,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                    }
                }

                if (localStatus != null) {
                    Text(
                        text = localStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { createDocumentLauncher.launch(safeZipName) },
                        enabled = !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_zip_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save ZIP")
                    }

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                isExporting = true
                                val res = ApkProjectGenerator.createShareableZipFile(
                                    context,
                                    project,
                                    customIconBitmap
                                )
                                isExporting = false
                                res.onSuccess { file ->
                                    val shareUri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/zip"
                                        putExtra(Intent.EXTRA_STREAM, shareUri)
                                        putExtra(Intent.EXTRA_SUBJECT, "${project.appName} Android APK Project")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share APK Project ZIP"))
                                    onExportSuccess("Prepared $safeZipName for sharing!")
                                }.onFailure { err ->
                                    localStatus = err.localizedMessage ?: "Failed to create shareable ZIP."
                                }
                            }
                        },
                        enabled = !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_zip_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share ZIP")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}
