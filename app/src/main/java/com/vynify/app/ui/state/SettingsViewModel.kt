package com.vynify.app.ui.state

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.BuildConfig
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.IssueReport
import com.vynify.app.engine.discogs.DiscogsApi
import com.vynify.app.settings.SettingsStore
import com.vynify.app.update.AppUpdate
import com.vynify.app.update.AppUpdater
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Result of checking the saved Discogs token. */
sealed interface TokenStatus {
    data object None : TokenStatus
    data object Checking : TokenStatus
    data class Valid(val username: String) : TokenStatus
    data class Invalid(val message: String) : TokenStatus
}

/** Self-update from GitHub releases. */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val update: AppUpdate) : UpdateStatus
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateStatus
    data class ReadyToInstall(val update: AppUpdate, val apk: File) : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

/** "Report a problem": opening a pre-filled GitHub issue. */
sealed interface ReportStatus {
    data object Idle : ReportStatus
    data object Preparing : ReportStatus
    /** [copied]: the log didn't fit in the link, so the whole log is on the clipboard. */
    data class Opened(val copied: Boolean) : ReportStatus
    data object Cleared : ReportStatus
    data class Failed(val message: String) : ReportStatus
}

data class SettingsUiState(
    val tokenStatus: TokenStatus = TokenStatus.None,
    val saved: Boolean = false,
    val versionName: String = BuildConfig.VERSION_NAME,
    val updateStatus: UpdateStatus = UpdateStatus.Idle,
    /** Debug builds have their own package id, so a release APK would not update them. */
    val updatesSupported: Boolean = !BuildConfig.DEBUG,
    /** Shown after sending the user to allow installs from Vynify. */
    val needsInstallPermission: Boolean = false,
    val reportStatus: ReportStatus = ReportStatus.Idle,
    /** "Clear log" was tapped: ask before deleting the diagnostic log. */
    val confirmClearLog: Boolean = false,
    val normalizeVolume: Boolean = true,
)

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    /** The token being edited; starts with the saved one. */
    val token = TextFieldState(SettingsStore.discogsToken.value)

    private val _state = MutableStateFlow(
        SettingsUiState(
            saved = SettingsStore.discogsToken.value.isNotBlank(),
            normalizeVolume = SettingsStore.normalizeVolume.value,
        )
    )
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var updateJob: Job? = null

    init {
        if (SettingsStore.discogsToken.value.isNotBlank()) check(SettingsStore.discogsToken.value)
    }

    /** Saves the entered token and checks it against Discogs. */
    fun save() {
        val value = token.text.toString().trim()
        SettingsStore.setDiscogsToken(value)
        _state.update { it.copy(saved = value.isNotEmpty()) }
        if (value.isEmpty()) {
            checkJob?.cancel()
            _state.update { it.copy(tokenStatus = TokenStatus.None) }
        } else {
            check(value)
        }
    }

    fun setNormalizeVolume(enabled: Boolean) {
        SettingsStore.setNormalizeVolume(enabled)
        _state.update { it.copy(normalizeVolume = enabled) }
    }

    fun remove() {
        token.clearText()
        save()
    }

    fun checkForUpdate() {
        updateJob?.cancel()
        _state.update { it.copy(updateStatus = UpdateStatus.Checking) }
        updateJob = viewModelScope.launch {
            val status = try {
                val latest = AppUpdater.latest()
                when {
                    latest == null -> UpdateStatus.Failed("No published build found.")
                    AppUpdater.isNewer(latest) -> UpdateStatus.Available(latest)
                    else -> UpdateStatus.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateStatus.Failed(e.userMessage())
            }
            _state.update { it.copy(updateStatus = status) }
        }
    }

    fun downloadUpdate() {
        val update = (_state.value.updateStatus as? UpdateStatus.Available)?.update ?: return
        updateJob?.cancel()
        _state.update { it.copy(updateStatus = UpdateStatus.Downloading(update, 0f)) }
        updateJob = viewModelScope.launch {
            val status = try {
                val apk = AppUpdater.download(getApplication(), update) { progress ->
                    _state.update { it.copy(updateStatus = UpdateStatus.Downloading(update, progress)) }
                }
                UpdateStatus.ReadyToInstall(update, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateStatus.Failed(e.userMessage())
            }
            _state.update { it.copy(updateStatus = status) }
            if (status is UpdateStatus.ReadyToInstall) install()
        }
    }

    /** Opens the system installer; first asks the user to allow installs from Vynify if needed. */
    fun install() {
        val ready = _state.value.updateStatus as? UpdateStatus.ReadyToInstall ?: return
        val context = getApplication<Application>()
        if (!AppUpdater.canInstall(context)) {
            _state.update { it.copy(needsInstallPermission = true) }
            context.startActivity(AppUpdater.allowInstallsIntent(context))
            return
        }
        _state.update { it.copy(needsInstallPermission = false) }
        context.startActivity(AppUpdater.installIntent(context, ready.apk))
    }

    /** Opens a new GitHub issue pre-filled with device info and the diagnostic log. */
    fun reportIssue() {
        if (_state.value.reportStatus == ReportStatus.Preparing) return
        _state.update { it.copy(reportStatus = ReportStatus.Preparing) }
        viewModelScope.launch {
            val context = getApplication<Application>()
            val device = listOf(
                "Vynify ${BuildConfig.VERSION_NAME} (NewPipe Extractor ${BuildConfig.EXTRACTOR_VERSION})",
                "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}",
            )
            val log = DiagLog.read()
            val link = IssueReport.link("Problem report (Vynify ${BuildConfig.VERSION_NAME})", device, log)
            if (link.truncated) {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Vynify log", IssueReport.fullText(device, log)))
            }
            val status = try {
                context.startActivity(Intent(Intent.ACTION_VIEW, link.url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                ReportStatus.Opened(copied = link.truncated)
            } catch (_: ActivityNotFoundException) {
                ReportStatus.Failed("No browser found to open GitHub.")
            }
            _state.update { it.copy(reportStatus = status) }
        }
    }

    fun askClearLog() {
        _state.update { it.copy(confirmClearLog = true) }
    }

    fun dismissClearLog() {
        _state.update { it.copy(confirmClearLog = false) }
    }

    fun clearLog() {
        DiagLog.clear()
        _state.update { it.copy(confirmClearLog = false, reportStatus = ReportStatus.Cleared) }
    }

    private fun check(value: String) {
        checkJob?.cancel()
        _state.update { it.copy(tokenStatus = TokenStatus.Checking) }
        checkJob = viewModelScope.launch {
            val status = try {
                TokenStatus.Valid(DiscogsApi.identity(value))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TokenStatus.Invalid(e.userMessage())
            }
            _state.update { it.copy(tokenStatus = status) }
        }
    }
}
