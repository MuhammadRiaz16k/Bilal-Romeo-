package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiArchitectRepository
import com.example.data.IconStorageHelper
import com.example.data.ProjectRepository
import com.example.data.WebsiteInspectorService
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.model.WebAppProject
import com.example.ui.ArchitectScreen
import com.example.ui.AuthScreen
import com.example.ui.BuilderViewModel
import com.example.ui.ExportDialog
import com.example.ui.ProjectsScreen
import com.example.ui.StudioScreen
import com.example.ui.StudioTab
import com.example.ui.WebViewSimulatorScreen
import com.example.ui.theme.Web2ApkTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    private var shortcutLaunchProject by mutableStateOf<WebAppProject?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        shortcutLaunchProject = extractShortcutProject(intent)

        setContent {
            Web2ApkTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val shortcutProject = shortcutLaunchProject
                    if (shortcutProject != null) {
                        WebViewSimulatorScreen(
                            project = shortcutProject,
                            customIconBitmap = null,
                            onClose = { shortcutLaunchProject = null }
                        )
                    } else {
                        AppNavigation()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractShortcutProject(intent)?.let { shortcutLaunchProject = it }
    }

    private fun extractShortcutProject(intent: Intent?): WebAppProject? {
        if (intent?.action != IconStorageHelper.ACTION_LAUNCH_WEBAPP) return null
        val url = intent.getStringExtra(IconStorageHelper.EXTRA_URL) ?: return null
        return WebAppProject(
            appName = intent.getStringExtra(IconStorageHelper.EXTRA_APP_NAME) ?: "Web App",
            websiteUrl = url,
            themeColorHex = intent.getStringExtra(IconStorageHelper.EXTRA_THEME_COLOR) ?: "#06B6D4",
            splashBgColorHex = intent.getStringExtra(IconStorageHelper.EXTRA_SPLASH_COLOR) ?: "#0F172A",
            showNavigationBar = intent.getBooleanExtra(IconStorageHelper.EXTRA_SHOW_NAV, true),
            showSplashScreen = intent.getBooleanExtra(IconStorageHelper.EXTRA_SHOW_SPLASH, true),
            fullscreenMode = intent.getBooleanExtra(IconStorageHelper.EXTRA_FULLSCREEN, false),
            enablePullToRefresh = intent.getBooleanExtra(IconStorageHelper.EXTRA_PULL_REFRESH, true),
            enableJavaScript = intent.getBooleanExtra(IconStorageHelper.EXTRA_JS_ENABLED, true),
            enableDomStorage = intent.getBooleanExtra(IconStorageHelper.EXTRA_DOM_STORAGE, true),
            customCss = intent.getStringExtra(IconStorageHelper.EXTRA_CUSTOM_CSS).orEmpty(),
            customJs = intent.getStringExtra(IconStorageHelper.EXTRA_CUSTOM_JS).orEmpty()
        )
    }
}

@Composable
fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedStudioShell(currentUserId = user.uid)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthenticatedStudioShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BuilderViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BuilderViewModel(
                    repository = ProjectRepository(db),
                    aiRepository = AiArchitectRepository(),
                    inspectorService = WebsiteInspectorService(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val draftProject by viewModel.draftProject.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val inspectState by viewModel.inspectState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val customIconBitmap by viewModel.customIconBitmap.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isPreviewOpen by viewModel.isPreviewOpen.collectAsStateWithLifecycle()
    val isExportOpen by viewModel.isExportOpen.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    if (isPreviewOpen) {
        WebViewSimulatorScreen(
            project = draftProject.validatedForSave(),
            customIconBitmap = customIconBitmap,
            onClose = { viewModel.closePreview() }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    actions = {
                        IconButton(
                            onClick = {
                                signOut(credentialManager, scope)
                            },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = stringResource(R.string.sign_out)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        StudioNavItems(
                            activeTab = activeTab,
                            onSelectTab = viewModel::selectTab
                        ).forEach { item ->
                            NavigationBarItem(
                                selected = activeTab == item.tab,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeTab == item.tab) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        StudioNavItems(
                            activeTab = activeTab,
                            onSelectTab = viewModel::selectTab
                        ).forEach { item ->
                            NavigationRailItem(
                                selected = activeTab == item.tab,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeTab == item.tab) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (activeTab) {
                        StudioTab.STUDIO -> StudioScreen(
                            project = draftProject,
                            customIconBitmap = customIconBitmap,
                            inspectState = inspectState,
                            isSaving = isSaving,
                            onUpdateProject = viewModel::updateDraft,
                            onInspectWebsite = viewModel::inspectWebsite,
                            onSaveProject = viewModel::saveCurrentProject,
                            onOpenPreview = { viewModel.openPreview() },
                            onOpenExport = { viewModel.openExport() },
                            onPinShortcut = {
                                val res = IconStorageHelper.pinWebAppShortcut(
                                    context,
                                    draftProject.validatedForSave(),
                                    customIconBitmap
                                )
                                res.onSuccess { viewModel.showStatusMessage(it) }
                                    .onFailure { err ->
                                        viewModel.showStatusMessage(
                                            err.localizedMessage ?: "Shortcut pinning unsupported."
                                        )
                                    }
                            },
                            onPickIconUri = { uri -> viewModel.pickCustomIcon(context, uri) },
                            onClearIcon = viewModel::clearCustomIcon
                        )
                        StudioTab.PROJECTS -> ProjectsScreen(
                            projectsState = projectsState,
                            onCreateNew = { viewModel.startNewProject(context) },
                            onEditProject = { project -> viewModel.loadProject(context, project) },
                            onPreviewProject = { project -> viewModel.openPreview(project) },
                            onExportProject = { project -> viewModel.openExport(project) },
                            onDeleteProject = viewModel::deleteProject
                        )
                        StudioTab.ARCHITECT -> ArchitectScreen(
                            project = draftProject.validatedForSave(),
                            aiState = aiState,
                            onRunAudit = viewModel::runArchitectureAudit,
                            onGenerateInjection = viewModel::generateCustomInjection,
                            onApplyBundle = { bundle ->
                                viewModel.applyAiBundleToDraft(bundle)
                                viewModel.selectTab(StudioTab.STUDIO)
                            }
                        )
                    }
                }
            }
        }
    }

    if (isExportOpen) {
        ExportDialog(
            project = draftProject.validatedForSave(),
            customIconBitmap = customIconBitmap,
            onExportSuccess = { msg ->
                viewModel.markProjectExported()
                viewModel.showStatusMessage(msg)
            },
            onDismiss = { viewModel.closeExport() }
        )
    }
}

private data class NavItemSpec(
    val tab: StudioTab,
    val label: String,
    val selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    val unselectedIcon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun StudioNavItems(
    activeTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit
): List<NavItemSpec> = listOf(
    NavItemSpec(
        tab = StudioTab.STUDIO,
        label = stringResource(R.string.nav_studio),
        selectedIcon = Icons.Filled.Build,
        unselectedIcon = Icons.Outlined.Build
    ),
    NavItemSpec(
        tab = StudioTab.PROJECTS,
        label = stringResource(R.string.nav_projects),
        selectedIcon = Icons.Filled.FolderCopy,
        unselectedIcon = Icons.Outlined.FolderCopy
    ),
    NavItemSpec(
        tab = StudioTab.ARCHITECT,
        label = stringResource(R.string.nav_architect),
        selectedIcon = Icons.Filled.Psychology,
        unselectedIcon = Icons.Outlined.Psychology
    )
)
