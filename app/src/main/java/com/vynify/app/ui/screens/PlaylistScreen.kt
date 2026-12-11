package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vynify.app.engine.Track
import com.vynify.app.settings.Playlist
import com.vynify.app.ui.components.Artwork
import com.vynify.app.ui.components.EmptyState
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.PillButton
import com.vynify.app.ui.components.TopBar
import com.vynify.app.ui.components.TrackRow
import com.vynify.app.ui.theme.VynifyTheme

/** Callbacks of the playlist screen. */
data class PlaylistActions(
    val onBack: () -> Unit,
    val onPlay: (Track) -> Unit,
    val onShuffle: () -> Unit,
    val onRemove: (Track) -> Unit,
    val onRename: () -> Unit,
    val onDelete: () -> Unit,
)

/** A playlist opened from the Playlists tab: play in order or shuffled, remove tracks, rename, delete. */
@Composable
fun PlaylistScreen(
    playlist: Playlist,
    currentTrack: Track?,
    actions: PlaylistActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val count = playlist.tracks.size

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .swallowTouches()
            .statusBarsPadding(),
    ) {
        TopBar(playlist.name, actions.onBack) {
            IconAction(Icons.Rounded.Edit, "Rename playlist", actions.onRename)
            IconAction(Icons.Rounded.Delete, "Delete playlist", actions.onDelete)
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + spacing.sm),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Artwork(
                        playlist.tracks.firstNotNullOfOrNull { it.thumbnailUrl },
                        VynifyTheme.sizes.albumArtwork,
                        shape = VynifyTheme.shapes.artworkLarge,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(playlist.name, style = VynifyTheme.type.headline, color = colors.textPrimary, maxLines = 3)
                        Text(
                            "$count ${if (count == 1) "song" else "songs"}",
                            style = VynifyTheme.type.caption,
                            color = colors.textTertiary,
                        )
                    }
                }
                if (count > 0) {
                    Row(
                        Modifier.padding(horizontal = spacing.screen, vertical = spacing.sm),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        PillButton("Play", onClick = { actions.onPlay(playlist.tracks.first()) })
                        PillButton("Shuffle", onClick = actions.onShuffle, primary = false)
                    }
                }
            }
            if (count == 0) {
                item(key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = spacing.xl)) {
                        EmptyState(
                            "This playlist is empty",
                            "Add songs with the + button on any search result or album track.",
                        )
                    }
                }
            }
            items(playlist.tracks, key = { it.id }) { track ->
                TrackRow(
                    title = track.title,
                    subtitle = track.artist,
                    durationSec = track.durationSec,
                    artworkUrl = track.thumbnailUrl,
                    isCurrent = track.id == currentTrack?.id,
                    onClick = { actions.onPlay(track) },
                    trailing = {
                        IconAction(
                            Icons.Rounded.Close,
                            "Remove from playlist",
                            { actions.onRemove(track) },
                            size = VynifyTheme.sizes.iconSmall,
                        )
                    },
                )
            }
        }
    }
}
