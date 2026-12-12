package com.example.ui.viewmodel

import com.example.BuildConfig
import com.example.data.local.SonoraPreferences
import com.example.data.local.UpdatePrefs
import com.example.data.network.ApkInspectionResult
import com.example.data.network.FetchedReleasePayload
import com.example.data.network.GitHubRateLimitException
import com.example.data.network.GitHubUpdateChecker
import com.example.data.network.UpdateInstallBusEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class InAppUpdateCoordinator(
    private val scope: CoroutineScope,
    private val preferences: SonoraPreferences,
    private val updateChecker: GitHubUpdateChecker,
    private val updatePrefsFlow: StateFlow<UpdatePrefs>
) {
    private val _updateCheckState = MutableStateFlow<UpdateCheckUiState>(UpdateCheckUiState.Idle)
    val updateCheckState: StateFlow<UpdateCheckUiState> = _updateCheckState.asStateFlow()

    private val _updateDialogState = MutableStateFlow<UpdateDialogUiState?>(null)
    val updateDialogState: StateFlow<UpdateDialogUiState?> = _updateDialogState.asStateFlow()

    private val _openUnknownSourcesNonce = MutableStateFlow(0L)
    val openUnknownSourcesNonce: StateFlow<Long> = _openUnknownSourcesNonce.asStateFlow()

    private var autoUpdateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var latestReleasePayload: FetchedReleasePayload? = null
    private var pendingInstallApkFile: File? = null

    fun handleInstallBusEvent(event: UpdateInstallBusEvent) {
        val current = _updateDialogState.value ?: return
        when (event) {
            is UpdateInstallBusEvent.PendingUserAction -> {
                _updateDialogState.value = current.copy(phase = UpdateInstallPhase.AwaitingSystemConfirm)
            }
            UpdateInstallBusEvent.Success -> {
                pendingInstallApkFile = null
                _updateDialogState.value = null
            }
            UpdateInstallBusEvent.Aborted -> {
                _updateDialogState.value = current.copy(phase = UpdateInstallPhase.Available)
            }
            is UpdateInstallBusEvent.Failure -> {
                _updateDialogState.value = current.copy(
                    phase = UpdateInstallPhase.Error(event.message, allowRetry = true)
                )
            }
        }
    }

    suspend fun cleanupCachedApksAndMaybeCheckOnLaunch() {
        withContext(Dispatchers.IO) {
            runCatching {
                GitHubUpdateChecker.cleanupCachedUpdateApks(
                    context = preferences.appContext,
                    installedVersionCode = BuildConfig.VERSION_CODE.toLong()
                )
            }
        }
        maybeCheckForUpdatesOnLaunch()
    }

    fun maybeCheckForUpdatesOnLaunch() {
        if (autoUpdateCheckJob?.isActive == true ||
            _updateCheckState.value is UpdateCheckUiState.Checking ||
            _updateDialogState.value != null
        ) {
            return
        }
        autoUpdateCheckJob = scope.launch {
            val prefs = runCatching { preferences.getUpdatePrefs() }.getOrNull() ?: return@launch
            val nowMs = System.currentTimeMillis()
            if (!SonoraPreferences.shouldRunAutomaticUpdateCheck(
                    autoCheckEnabled = prefs.autoCheckOnLaunch,
                    lastCheckAtMs = prefs.lastCheckAtMs,
                    nowMs = nowMs
                )
            ) {
                return@launch
            }
            runCatching { preferences.setLastUpdateCheckAtMs(nowMs) }
            updateChecker.fetchLatestReleaseWithMeta()
                .onSuccess { payload ->
                    val newer = GitHubUpdateChecker.isRemoteVersionNewer(
                        remoteTag = payload.release.tagName,
                        currentVersionName = BuildConfig.VERSION_NAME
                    )
                    val skipped = SonoraPreferences.isTagSkipped(
                        remoteTag = payload.release.tagName,
                        skippedTag = prefs.skippedTag
                    )
                    if (newer && !skipped) {
                        latestReleasePayload = payload
                        _updateCheckState.value = UpdateCheckUiState.UpdateAvailable(payload.release)
                        _updateDialogState.value = UpdateDialogUiState(
                            release = payload.release,
                            expectedSha256 = payload.apkSha256,
                            expectedSizeBytes = payload.apkSizeBytes,
                            phase = UpdateInstallPhase.Available
                        )
                    }
                }
                .onFailure {
                    // Manejo silencioso en inicio ante errores de red o límite 403 de GitHub
                }
        }
    }

    fun checkForUpdates() {
        if (_updateCheckState.value is UpdateCheckUiState.Checking) return
        scope.launch {
            _updateCheckState.value = UpdateCheckUiState.Checking
            runCatching { preferences.setLastUpdateCheckAtMs(System.currentTimeMillis()) }
            updateChecker.fetchLatestReleaseWithMeta()
                .onSuccess { payload ->
                    val newer = GitHubUpdateChecker.isRemoteVersionNewer(
                        remoteTag = payload.release.tagName,
                        currentVersionName = BuildConfig.VERSION_NAME
                    )
                    if (newer) {
                        latestReleasePayload = payload
                        _updateCheckState.value = UpdateCheckUiState.UpdateAvailable(payload.release)
                        _updateDialogState.value = UpdateDialogUiState(
                            release = payload.release,
                            expectedSha256 = payload.apkSha256,
                            expectedSizeBytes = payload.apkSizeBytes,
                            phase = UpdateInstallPhase.Available
                        )
                    } else {
                        _updateCheckState.value = UpdateCheckUiState.UpToDate(BuildConfig.VERSION_NAME)
                    }
                }
                .onFailure { err ->
                    val msg = if (err is GitHubRateLimitException) {
                        err.message ?: "Límite temporal de GitHub alcanzado. Inténtalo más tarde."
                    } else {
                        err.localizedMessage ?: "No se pudo comprobar actualizaciones."
                    }
                    _updateCheckState.value = UpdateCheckUiState.Error(msg)
                }
        }
    }

    fun openUpdateDialog() {
        val payload = latestReleasePayload
        if (payload != null) {
            _updateDialogState.value = UpdateDialogUiState(
                release = payload.release,
                expectedSha256 = payload.apkSha256,
                expectedSizeBytes = payload.apkSizeBytes,
                phase = UpdateInstallPhase.Available
            )
            return
        }
        val available = _updateCheckState.value as? UpdateCheckUiState.UpdateAvailable ?: return
        _updateDialogState.value = UpdateDialogUiState(
            release = available.release,
            phase = UpdateInstallPhase.Available
        )
    }

    fun dismissUpdateDialogLater() {
        if (_updateDialogState.value?.phase is UpdateInstallPhase.Downloading) {
            cancelUpdateDownload(closeDialog = true)
            return
        }
        _updateDialogState.value = null
    }

    fun skipCurrentUpdateVersion() {
        val tag = _updateDialogState.value?.release?.tagName.orEmpty()
        updateDownloadJob?.cancel()
        pendingInstallApkFile = null
        _updateDialogState.value = null
        if (_updateCheckState.value is UpdateCheckUiState.UpdateAvailable) {
            _updateCheckState.value = UpdateCheckUiState.Idle
        }
        if (tag.isNotBlank()) {
            scope.launch {
                preferences.setSkippedUpdateTag(tag)
            }
        }
    }

    fun startInAppUpdate(bypassWifiCheck: Boolean = false) {
        val current = _updateDialogState.value ?: return
        val apkUrl = current.release.apkDownloadUrl?.takeIf { it.isNotBlank() }
        if (apkUrl == null) {
            _updateDialogState.value = current.copy(
                phase = UpdateInstallPhase.Error(
                    message = "Este lanzamiento no incluye un archivo APK descargable.",
                    allowRetry = false
                )
            )
            return
        }

        val appContext = preferences.appContext
        if (updatePrefsFlow.value.wifiOnlyDownload && !bypassWifiCheck && !GitHubUpdateChecker.isWifiConnected(appContext)) {
            _updateDialogState.value = current.copy(phase = UpdateInstallPhase.ConfirmMobileData)
            return
        }

        updateDownloadJob?.cancel()
        pendingInstallApkFile = null
        updateDownloadJob = scope.launch {
            _updateDialogState.value = current.copy(
                phase = UpdateInstallPhase.Downloading(0f, 0L, current.expectedSizeBytes)
            )
            val targetDir = GitHubUpdateChecker.updatesCacheDir(appContext)
            val fileName = GitHubUpdateChecker.safeApkFileName(current.release.tagName)
            val downloadResult = updateChecker.downloadApkWithResume(
                url = apkUrl,
                targetDir = targetDir,
                fileName = fileName,
                expectedSha256 = current.expectedSha256,
                expectedSizeBytes = current.expectedSizeBytes
            ) { downloaded, total ->
                val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                _updateDialogState.update { state ->
                    if (state == null || state.release.tagName != current.release.tagName) state
                    else state.copy(phase = UpdateInstallPhase.Downloading(progress, downloaded, total))
                }
            }

            downloadResult
                .onFailure { err ->
                    withContext(Dispatchers.IO) {
                        GitHubUpdateChecker.deleteAllCachedUpdateFiles(appContext)
                    }
                    _updateDialogState.update { state ->
                        state?.copy(
                            phase = UpdateInstallPhase.Error(
                                message = err.localizedMessage ?: "No se pudo descargar la actualización.",
                                allowRetry = true
                            )
                        )
                    }
                }
                .onSuccess { apkFile ->
                    _updateDialogState.update { state ->
                        state?.copy(phase = UpdateInstallPhase.Verifying)
                    }
                    val inspection = withContext(Dispatchers.IO) {
                        GitHubUpdateChecker.inspectDownloadedApk(appContext, apkFile)
                    }
                    when (inspection) {
                        ApkInspectionResult.SignatureMismatch -> {
                            withContext(Dispatchers.IO) { apkFile.delete() }
                            _updateDialogState.update { state ->
                                state?.copy(
                                    phase = UpdateInstallPhase.SignatureMismatch(current.release.htmlUrl)
                                )
                            }
                        }
                        is ApkInspectionResult.VersionNotNewer -> {
                            withContext(Dispatchers.IO) { apkFile.delete() }
                            _updateDialogState.update { state ->
                                state?.copy(
                                    phase = UpdateInstallPhase.Error(
                                        message = "El APK descargado (${inspection.downloadedVersionCode}) no es más reciente que el instalado (${inspection.installedVersionCode}).",
                                        allowRetry = false
                                    )
                                )
                            }
                        }
                        is ApkInspectionResult.Invalid -> {
                            withContext(Dispatchers.IO) { apkFile.delete() }
                            _updateDialogState.update { state ->
                                state?.copy(
                                    phase = UpdateInstallPhase.Error(
                                        message = inspection.message,
                                        allowRetry = true
                                    )
                                )
                            }
                        }
                        is ApkInspectionResult.Valid -> {
                            pendingInstallApkFile = apkFile
                            proceedWithInstallIfPermitted(autoPromptSettings = true)
                        }
                    }
                }
        }
    }

    fun proceedWithInstallIfPermitted(autoPromptSettings: Boolean = true) {
        val current = _updateDialogState.value ?: return
        val apkFile = pendingInstallApkFile
        if (apkFile == null || !apkFile.exists()) {
            _updateDialogState.value = current.copy(
                phase = UpdateInstallPhase.Error("No se encontró el archivo APK descargado.", allowRetry = true)
            )
            return
        }
        val appContext = preferences.appContext
        if (!GitHubUpdateChecker.canRequestPackageInstalls(appContext)) {
            _updateDialogState.value = current.copy(
                phase = UpdateInstallPhase.NeedsUnknownSourcesPermission
            )
            if (autoPromptSettings) {
                _openUnknownSourcesNonce.value = System.nanoTime()
            }
            return
        }

        scope.launch {
            _updateDialogState.update { state ->
                state?.copy(phase = UpdateInstallPhase.Installing)
            }
            GitHubUpdateChecker.installApkViaPackageInstaller(appContext, apkFile)
                .onFailure { err ->
                    _updateDialogState.update { state ->
                        state?.copy(
                            phase = UpdateInstallPhase.Error(
                                message = err.localizedMessage ?: "No se pudo iniciar la instalación.",
                                allowRetry = true
                            )
                        )
                    }
                }
        }
    }

    fun requestUnknownSourcesSettings() {
        _openUnknownSourcesNonce.value = System.nanoTime()
    }

    fun onReturnedFromUnknownSourcesSettings() {
        val current = _updateDialogState.value ?: return
        if (current.phase !is UpdateInstallPhase.NeedsUnknownSourcesPermission) return
        if (GitHubUpdateChecker.canRequestPackageInstalls(preferences.appContext)) {
            proceedWithInstallIfPermitted(autoPromptSettings = false)
        }
    }

    fun cancelUpdateDownload(closeDialog: Boolean = false) {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        pendingInstallApkFile = null
        scope.launch(Dispatchers.IO) {
            GitHubUpdateChecker.deleteAllCachedUpdateFiles(preferences.appContext)
        }
        if (closeDialog) {
            _updateDialogState.value = null
        } else {
            _updateDialogState.update { state ->
                state?.copy(phase = UpdateInstallPhase.Available)
            }
        }
    }
}
