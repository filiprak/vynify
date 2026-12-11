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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vynify.app.engine.Track
import com.vynify.app.ui.components.Artwork
import com.vynify.app.ui.components.EmptyState
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.TopBar
import com.vynify.app.ui.components.TrackRow
import com.vynify.app.ui.state.AlbumUiState
import com.vynify.app.ui.theme.VynifyTheme

/** A Discogs album opened from the Advanced results or favorites: cover, details, tracklist, heart. */
@Composable
fun AlbumScreen(
    state: AlbumUiState,
    currentTrack: Track?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onTrackClick: (Track) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val album = state.album

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .swallowTouches()
            .statusBarsPadding(),
    ) {
        TopBar(album.title, onBack) {
            IconAction(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (isFavorite) "Remove from favorites" else "Add to favorites",
                onToggleFavorite,
                selected = isFavorite,
            )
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
                        album.coverUrl ?: album.thumbnailUrl,
                        VynifyTheme.sizes.albumArtwork,
                        shape = VynifyTheme.shapes.artworkLarge,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        Text(album.title, style = VynifyTheme.type.headline, color = colors.textPrimary, maxLines = 3)
                        Text(album.artist, style = VynifyTheme.type.body, color = colors.textSecondary, maxLines = 2)
                        Text(
                            listOfNotNull(album.year?.toString(), album.genres.takeIf { it.isNotEmpty() }?.joinToString(", "))
                                .joinToString(" • "),
                            style = VynifyTheme.type.caption,
                            color = colors.textTertiary,
                        )
                    }
                }
            }
            when {
                state.loading -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(spacing.xxl), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = colors.textSecondary,
                            strokeWidth = VynifyTheme.sizes.progressStroke,
                            modifier = Modifier.size(VynifyTheme.sizes.icon),
                        )
                    }
                }
                state.error != null -> item(key = "error") {
                    EmptyState(
                        "Couldn't load the tracklist",
                        state.error,
                        Modifier.padding(vertical = spacing.xl),
                        isError = true,
                        actionLabel = "Try again",
                        onAction = onRetry,
                    )
                }
                state.tracks.isEmpty() -> item(key = "empty") {
                    EmptyState("No tracks listed", "Discogs has no tracklist for this album.", Modifier.padding(vertical = spacing.xl))
                }
                else -> items(state.tracks, key = { it.id }) { track ->
                    TrackRow(
                        title = track.title,
                        subtitle = track.artist,
                        durationSec = track.durationSec,
                        artworkUrl = track.thumbnailUrl,
                        isCurrent = track.id == currentTrack?.id,
                        onClick = { onTrackClick(track) },
                    )
                }
            }
        }
    }
}
