package com.vynify.app.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import com.vynify.app.settings.Playlist
import com.vynify.app.ui.components.AppDialog
import com.vynify.app.ui.components.PillButton
import com.vynify.app.ui.components.TextInput
import com.vynify.app.ui.components.TrackRow
import com.vynify.app.ui.state.PlaylistDialog
import com.vynify.app.ui.theme.VynifyTheme

/** Callbacks of the playlist dialogs. */
data class PlaylistDialogActions(
    val onPick: (Playlist) -> Unit,
    val onNew: (PlaylistDialog.AddTo) -> Unit,
    val onConfirmName: () -> Unit,
    val onConfirmDelete: () -> Unit,
    val onDismiss: () -> Unit,
)

/** Shows [dialog]: pick a playlist, name one (new or renamed), or confirm a delete. */
@Composable
fun PlaylistDialogs(
    dialog: PlaylistDialog?,
    playlists: List<Playlist>,
    name: TextFieldState,
    actions: PlaylistDialogActions,
) {
    when (dialog) {
        null -> Unit
        is PlaylistDialog.AddTo -> AppDialog(
            "Add ${dialog.what} to",
            actions.onDismiss,
            buttons = {
                PillButton("Cancel", actions.onDismiss, primary = false)
                PillButton("New playlist", { actions.onNew(dialog) })
            },
        ) {
            LazyColumn(Modifier.heightIn(max = VynifyTheme.sizes.dialogList)) {
                items(playlists, key = { it.id }) { playlist ->
                    val count = playlist.tracks.size
                    TrackRow(
                        title = playlist.name,
                        subtitle = "$count ${if (count == 1) "song" else "songs"}",
                        durationSec = 0,
                        artworkUrl = playlist.tracks.firstNotNullOfOrNull { it.thumbnailUrl },
                        isCurrent = false,
                        onClick = { actions.onPick(playlist) },
                    )
                }
            }
        }
        is PlaylistDialog.Create, is PlaylistDialog.Rename -> {
            val create = dialog is PlaylistDialog.Create
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            AppDialog(
                if (create) "New playlist" else "Rename playlist",
                actions.onDismiss,
                buttons = {
                    PillButton("Cancel", actions.onDismiss, primary = false)
                    PillButton(
                        if (create) "Create" else "Save",
                        actions.onConfirmName,
                        enabled = name.text.isNotBlank(),
                    )
                },
            ) {
                TextInput(
                    state = name,
                    placeholder = "Playlist name",
                    imeAction = ImeAction.Done,
                    onDone = actions.onConfirmName,
                    focusRequester = focus,
                    modifier = Modifier.padding(horizontal = VynifyTheme.spacing.lg),
                )
            }
        }
        is PlaylistDialog.Delete -> AppDialog(
            "Delete “${dialog.name}”?",
            actions.onDismiss,
            buttons = {
                PillButton("Cancel", actions.onDismiss, primary = false)
                PillButton("Delete", actions.onConfirmDelete)
            },
        )
    }
}
