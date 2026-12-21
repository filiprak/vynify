package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.vynify.app.ui.components.AppDialog
import com.vynify.app.ui.components.PillButton
import com.vynify.app.ui.components.SecretField
import com.vynify.app.ui.components.SwitchRow
import com.vynify.app.ui.components.TopBar
import com.vynify.app.ui.state.ReportStatus
import com.vynify.app.ui.state.SettingsUiState
import com.vynify.app.ui.state.TokenStatus
import com.vynify.app.ui.state.UpdateStatus
import com.vynify.app.ui.theme.VynifyTheme
import kotlin.math.roundToInt

private const val DISCOGS_DEVELOPERS_URL = "https://www.discogs.com/settings/developers"

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    token: TextFieldState,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onReportIssue: () -> Unit,
    onViewLog: () -> Unit,
    onClearLog: () -> Unit,
    onConfirmClearLog: () -> Unit,
    onDismissClearLog: () -> Unit,
    onNormalizeVolume: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current
    val save = {
        keyboard?.hide()
        onSave()
    }

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .swallowTouches()
            .systemBarsPadding(),
    ) {
        TopBar("Settings", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = spacing.screen, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text("Discogs", style = VynifyTheme.type.title, color = colors.textPrimary)
            Text(
                buildAnnotatedString {
                    append("The Discogs tab browses the Discogs catalog and needs a personal access token. Sign in at ")
                    withLink(
                        LinkAnnotation.Url(
                            DISCOGS_DEVELOPERS_URL,
                            TextLinkStyles(SpanStyle(color = colors.textPrimary, textDecoration = TextDecoration.Underline)),
                        )
                    ) { append("discogs.com/settings/developers") }
                    append(", choose “Generate new token” and paste it here. It is stored only on this device.")
                },
                style = VynifyTheme.type.bodySmall,
                color = colors.textSecondary,
            )
            SecretField(token, placeholder = "Personal access token", onDone = save)
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                PillButton("Save", onClick = save)
                if (state.saved) PillButton("Remove", onClick = onRemove, primary = false)
            }
            val (status, isError) = when (val s = state.tokenStatus) {
                TokenStatus.None -> "Not connected." to false
                TokenStatus.Checking -> "Checking token…" to false
                is TokenStatus.Valid -> "Connected as ${s.username}." to false
                is TokenStatus.Invalid -> s.message to true
            }
            Text(status, style = VynifyTheme.type.bodySmall, color = if (isError) colors.error else colors.textSecondary)

            Spacer(Modifier.height(spacing.lg))
            Text("Playback", style = VynifyTheme.type.title, color = colors.textPrimary)
            SwitchRow(
                "Normalize volume",
                checked = state.normalizeVolume,
                onCheckedChange = onNormalizeVolume,
                description = "Plays every track, YouTube Music song or video, at the same standard " +
                    "volume, using YouTube's loudness data, so the level doesn't jump between them.",
            )

            Spacer(Modifier.height(spacing.lg))
            UpdatesSection(state, onCheckUpdate, onDownloadUpdate, onInstallUpdate)

            Spacer(Modifier.height(spacing.lg))
            ReportSection(state.reportStatus, onReportIssue, onViewLog, onClearLog)
        }
    }

    if (state.confirmClearLog) {
        AppDialog(
            "Clear the log?",
            onDismissClearLog,
            buttons = {
                PillButton("Cancel", onDismissClearLog, primary = false)
                PillButton("Clear", onConfirmClearLog)
            },
        ) {
            Text(
                "Deletes the diagnostic log. A problem you report afterwards won't include what happened before.",
                style = VynifyTheme.type.bodySmall,
                color = VynifyTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = VynifyTheme.spacing.lg),
            )
        }
    }
}

/** "Updates": installed version and check → download → install of the newest GitHub build. */
@Composable
private fun UpdatesSection(
    state: SettingsUiState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    val colors = VynifyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.md)) {
        Text("Updates", style = VynifyTheme.type.title, color = colors.textPrimary)
        Text("Installed version ${state.versionName}", style = VynifyTheme.type.bodySmall, color = colors.textSecondary)
        if (!state.updatesSupported) {
            Text(
                "Updates install the release app, so they are off in debug builds.",
                style = VynifyTheme.type.bodySmall,
                color = colors.textTertiary,
            )
            return
        }
        when (val s = state.updateStatus) {
            UpdateStatus.Idle, UpdateStatus.UpToDate, is UpdateStatus.Failed ->
                PillButton("Check for updates", onClick = onCheck)
            UpdateStatus.Checking -> PillButton("Checking…", onClick = {}, enabled = false)
            is UpdateStatus.Available ->
                PillButton("Download ${s.update.versionName} (${formatMegabytes(s.update.sizeBytes)})", onClick = onDownload)
            is UpdateStatus.Downloading ->
                PillButton("Downloading… ${(s.progress * 100).roundToInt()}%", onClick = {}, enabled = false)
            is UpdateStatus.ReadyToInstall -> PillButton("Install ${s.update.versionName}", onClick = onInstall)
        }
        val (message, isError) = when (val s = state.updateStatus) {
            UpdateStatus.UpToDate -> "You have the newest version." to false
            is UpdateStatus.Available -> "A newer version is available." to false
            is UpdateStatus.ReadyToInstall ->
                if (state.needsInstallPermission) {
                    "Allow Vynify to install apps in the screen that opened, then tap Install again." to false
                } else {
                    "Downloaded. Android will ask you to confirm the update." to false
                }
            is UpdateStatus.Failed -> s.message to true
            else -> null to false
        }
        message?.let {
            Text(it, style = VynifyTheme.type.bodySmall, color = if (isError) colors.error else colors.textSecondary)
        }
    }
}

/** "Report a problem": a pre-filled GitHub issue with the anonymous diagnostic log. */
@Composable
private fun ReportSection(status: ReportStatus, onReport: () -> Unit, onView: () -> Unit, onClear: () -> Unit) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        Text("Report a problem", style = VynifyTheme.type.title, color = colors.textPrimary)
        Text(
            "Opens a new GitHub issue with the app version, your Android version and phone model, " +
                "and a log of recent playback errors. The log never contains song titles, searches, " +
                "links, IP addresses or tokens; a failing track appears only by its YouTube video id. " +
                "You can read and edit everything before you submit it (needs a GitHub account).",
            style = VynifyTheme.type.bodySmall,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            PillButton(
                if (status == ReportStatus.Preparing) "Preparing…" else "Report issue",
                onClick = onReport,
                enabled = status != ReportStatus.Preparing,
            )
            PillButton("View log", onClick = onView, primary = false)
            PillButton("Clear log", onClick = onClear, primary = false)
        }
        val (message, isError) = when (status) {
            is ReportStatus.Opened ->
                if (status.copied) {
                    "The log was too long for the link, so the issue has its newest part. The full log " +
                        "is on the clipboard: paste it into the issue if it helps." to false
                } else {
                    "Opened in your browser." to false
                }
            ReportStatus.Cleared -> "Log cleared." to false
            is ReportStatus.Failed -> status.message to true
            else -> null to false
        }
        message?.let {
            Text(it, style = VynifyTheme.type.bodySmall, color = if (isError) colors.error else colors.textSecondary)
        }
    }
}

private fun formatMegabytes(bytes: Long): String = "%.1f MB".format(bytes / 1_000_000.0)
