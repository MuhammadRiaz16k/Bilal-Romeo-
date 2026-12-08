package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiArchitectRepository
import com.example.ai.ParsedInjectionBundle
import com.example.data.IconStorageHelper
import com.example.data.ProjectRepository
import com.example.data.WebsiteInspectorService
import com.example.model.WebAppProject
import com.example.model.WebsiteInspectResult
import com.example.model.deriveAppNameFromTitle
import com.example.model.derivePackageNameFromUrl
import com.example.model.normalizeWebsiteUrl
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Success(val projects: List<WebAppProject>) : ProjectsUiState
    data class Error(val message: String) : ProjectsUiState
}

sealed interface InspectUiState {
    data object Idle : InspectUiState
    data object Loading : InspectUiState
    data class Success(val result: WebsiteInspectResult) : InspectUiState
    data class Error(val message: String) : InspectUiState
}

sealed interface AiArchitectUiState {
    data object Idle : AiArchitectUiState
    data class Thinking(val isAudit: Boolean) : AiArchitectUiState
    data class Streaming(val text: String, val isAudit: Boolean) : AiArchitectUiState
    data class Success(
        val text: String,
        val isAudit: Boolean,
        val parsedBundle: ParsedInjectionBundle? = null
    ) : AiArchitectUiState
    data class Error(val message: String) : AiArchitectUiState
}

enum class StudioTab {
    STUDIO,
    PROJECTS,
    ARCHITECT
}

class BuilderViewModel(
    private val repository: ProjectRepository,
    private val aiRepository: AiArchitectRepository,
    private val inspectorService: WebsiteInspectorService,
    private val currentUserId: String
) : ViewModel() {

    val projectsState: StateFlow<ProjectsUiState> = repository.observeProjects(currentUserId)
        .map<List<WebAppProject>, ProjectsUiState> { ProjectsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing projects", rootError)
            emit(ProjectsUiState.Error(rootError.message ?: "Failed to load projects"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ProjectsUiState.Loading
        )

    private val _activeTab = MutableStateFlow(StudioTab.STUDIO)
    val activeTab: StateFlow<StudioTab> = _activeTab.asStateFlow()

    private val _draftProject = MutableStateFlow(WebAppProject())
    val draftProject: StateFlow<WebAppProject> = _draftProject.asStateFlow()

    private val _inspectState = MutableStateFlow<InspectUiState>(InspectUiState.Idle)
    val inspectState: StateFlow<InspectUiState> = _inspectState.asStateFlow()

    private val _aiState = MutableStateFlow<AiArchitectUiState>(AiArchitectUiState.Idle)
    val aiState: StateFlow<AiArchitectUiState> = _aiState.asStateFlow()

    private val _customIconBitmap = MutableStateFlow<Bitmap?>(null)
    val customIconBitmap: StateFlow<Bitmap?> = _customIconBitmap.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isPreviewOpen = MutableStateFlow(false)
    val isPreviewOpen: StateFlow<Boolean> = _isPreviewOpen.asStateFlow()

    private val _isExportOpen = MutableStateFlow(false)
    val isExportOpen: StateFlow<Boolean> = _isExportOpen.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var aiJob: Job? = null

    fun selectTab(tab: StudioTab) {
        _activeTab.value = tab
    }

    fun openPreview(project: WebAppProject? = null) {
        if (project != null) {
            _draftProject.value = project
        }
        _isPreviewOpen.value = true
    }

    fun closePreview() {
        _isPreviewOpen.value = false
    }

    fun openExport(project: WebAppProject? = null) {
        if (project != null) {
            _draftProject.value = project
        }
        _isExportOpen.value = true
    }

    fun closeExport() {
        _isExportOpen.value = false
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showStatusMessage(message: String) {
        _statusBanner.value = message
    }

    fun updateDraft(transform: (WebAppProject) -> WebAppProject) {
        _draftProject.value = transform(_draftProject.value)
    }

    fun startNewProject(context: Context) {
        _draftProject.value = WebAppProject()
        _inspectState.value = InspectUiState.Idle
        _customIconBitmap.value = null
        _activeTab.value = StudioTab.STUDIO
        viewModelScope.launch {
            _customIconBitmap.value = IconStorageHelper.loadSavedIcon(context, "draft")
        }
    }

    fun loadProject(context: Context, project: WebAppProject) {
        _draftProject.value = project
        _inspectState.value = InspectUiState.Idle
        _activeTab.value = StudioTab.STUDIO
        viewModelScope.launch {
            _customIconBitmap.value = IconStorageHelper.loadSavedIcon(context, project.id.ifBlank { "draft" })
        }
    }

    fun pickCustomIcon(context: Context, uri: Uri) {
        viewModelScope.launch {
            val key = _draftProject.value.id.ifBlank { "draft" }
            val bitmap = IconStorageHelper.savePickedIcon(context, key, uri)
            if (bitmap != null) {
                _customIconBitmap.value = bitmap
                _statusBanner.value = "Custom app icon applied!"
            } else {
                _statusBanner.value = "Could not decode selected image."
            }
        }
    }

    fun clearCustomIcon() {
        _customIconBitmap.value = null
        _statusBanner.value = "Reverted to auto-generated monogram icon."
    }

    fun inspectWebsite() {
        val rawUrl = _draftProject.value.websiteUrl
        viewModelScope.launch {
            _inspectState.value = InspectUiState.Loading
            val normalized = normalizeWebsiteUrl(rawUrl)
            _draftProject.value = _draftProject.value.copy(websiteUrl = normalized)
            inspectorService.inspectWebsite(normalized)
                .onSuccess { info ->
                    _inspectState.value = InspectUiState.Success(info)
                    val current = _draftProject.value
                    val updatedName = if (current.id.isBlank() && current.appName == "My Web App") {
                        deriveAppNameFromTitle(info.title, info.finalUrl)
                    } else {
                        current.appName
                    }
                    val updatedPkg = if (current.id.isBlank() && current.packageName == "com.web2apk.example") {
                        derivePackageNameFromUrl(info.finalUrl)
                    } else {
                        current.packageName
                    }
                    val updatedColor = if (current.id.isBlank() && !info.themeColorHex.isNullOrBlank()) {
                        info.themeColorHex
                    } else {
                        current.themeColorHex
                    }
                    _draftProject.value = current.copy(
                        websiteUrl = info.finalUrl,
                        appName = updatedName,
                        packageName = updatedPkg,
                        themeColorHex = updatedColor
                    )
                }
                .onFailure { err ->
                    _inspectState.value = InspectUiState.Error(
                        err.localizedMessage ?: "Failed to inspect website."
                    )
                }
        }
    }

    fun saveCurrentProject() {
        viewModelScope.launch {
            _isSaving.value = true
            val current = _draftProject.value.validatedForSave()
            _draftProject.value = current
            val result = if (current.id.isBlank()) {
                repository.createProject(current).map { newId ->
                    _draftProject.value = current.copy(id = newId, userId = currentUserId)
                }
            } else {
                repository.updateProject(current)
            }
            _isSaving.value = false
            result
                .onSuccess {
                    _statusBanner.value = "Saved '${current.appName}' to cloud!"
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to save project."
                }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onSuccess {
                    if (_draftProject.value.id == projectId) {
                        _draftProject.value = WebAppProject()
                    }
                    _statusBanner.value = "Project deleted."
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to delete project."
                }
        }
    }

    fun markProjectExported() {
        val current = _draftProject.value
        if (current.id.isBlank()) return
        viewModelScope.launch {
            repository.incrementExportCount(current.id)
                .onSuccess {
                    _draftProject.value = current.copy(exportCount = current.exportCount + 1L)
                }
        }
    }

    fun runArchitectureAudit() {
        aiJob?.cancel()
        val project = _draftProject.value.validatedForSave()
        val inspectResult = (_inspectState.value as? InspectUiState.Success)?.result
        aiJob = viewModelScope.launch {
            _aiState.value = AiArchitectUiState.Thinking(isAudit = true)
            var latestText = ""
            try {
                aiRepository.streamArchitectureAudit(project, inspectResult).collect { accumulated ->
                    latestText = accumulated
                    _aiState.value = AiArchitectUiState.Streaming(accumulated, isAudit = true)
                }
                if (latestText.isNotBlank()) {
                    _aiState.value = AiArchitectUiState.Success(latestText, isAudit = true)
                } else {
                    _aiState.value = AiArchitectUiState.Error("AI returned an empty audit.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI architecture audit failed", e)
                _aiState.value = AiArchitectUiState.Error(
                    e.localizedMessage ?: "AI Architect request failed."
                )
            }
        }
    }

    fun generateCustomInjection(userPrompt: String) {
        if (userPrompt.isBlank()) return
        aiJob?.cancel()
        val project = _draftProject.value.validatedForSave()
        aiJob = viewModelScope.launch {
            _aiState.value = AiArchitectUiState.Thinking(isAudit = false)
            var latestText = ""
            try {
                aiRepository.streamCustomInjection(project, userPrompt).collect { accumulated ->
                    latestText = accumulated
                    _aiState.value = AiArchitectUiState.Streaming(accumulated, isAudit = false)
                }
                if (latestText.isNotBlank()) {
                    val bundle = AiArchitectRepository.parseInjectionBundle(latestText)
                    _aiState.value = AiArchitectUiState.Success(
                        text = latestText,
                        isAudit = false,
                        parsedBundle = bundle
                    )
                } else {
                    _aiState.value = AiArchitectUiState.Error("AI returned empty output.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI custom injection failed", e)
                _aiState.value = AiArchitectUiState.Error(
                    e.localizedMessage ?: "AI Architect request failed."
                )
            }
        }
    }

    fun applyAiBundleToDraft(bundle: ParsedInjectionBundle) {
        val current = _draftProject.value
        val mergedCss = listOf(current.customCss.trim(), bundle.css.trim())
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
            .take(8000)
        val mergedJs = listOf(current.customJs.trim(), bundle.js.trim())
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
            .take(8000)
        _draftProject.value = current.copy(customCss = mergedCss, customJs = mergedJs)
        _statusBanner.value = "Applied AI CSS & JS injection to '${current.appName}'!"
    }

    private companion object {
        const val TAG = "BuilderVM"
    }
}
