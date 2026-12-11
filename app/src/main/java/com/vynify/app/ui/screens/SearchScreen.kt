package com.vynify.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import com.vynify.app.engine.Album
import com.vynify.app.engine.Track
import com.vynify.app.ui.components.Chip
import com.vynify.app.ui.components.EmptyState
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.ListFooter
import com.vynify.app.ui.components.LoadMoreEffect
import com.vynify.app.ui.components.SearchField
import com.vynify.app.ui.components.TrackRow
import com.vynify.app.ui.components.PillButton
import com.vynify.app.settings.Playlist
import com.vynify.app.ui.state.SearchTab
import com.vynify.app.ui.state.SearchUiState
import com.vynify.app.ui.theme.VynifyTheme

/** Callbacks of the search screen, grouped to keep the signature readable. */
data class SearchActions(
    val onSubmit: () -> Unit,
    val onRetry: () -> Unit,
    val onOpenFilters: () -> Unit,
    val onLoadMore: () -> Unit,
    val onRetryLoadMore: () -> Unit,
    val onTrackClick: (Track) -> Unit,
    val onAlbumClick: (Album) -> Unit,
    val onAddToPlaylist: (Track) -> Unit,
    val onPlaylistClick: (Playlist) -> Unit,
    val onNewPlaylist: () -> Unit,
    val onOpenSettings: () -> Unit,
)

@Composable
fun SearchScreen(
    state: SearchUiState,
    query: TextFieldState,
    currentTrack: Track?,
    actions: SearchActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val advanced = state.tab == SearchTab.DISCOGS
    val playlists = state.tab == SearchTab.PLAYLISTS
    val needsToken = advanced && !state.hasDiscogsToken

    Column(modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Row(
            Modifier.fillMaxWidth().padding(start = spacing.screen, end = spacing.xs, top = spacing.lg, bottom = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                state.tab.label,
                style = VynifyTheme.type.display,
                color = VynifyTheme.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            IconAction(Icons.Rounded.Settings, "Settings", actions.onOpenSettings)
        }
        SearchField(
            state = query,
            onSearch = {
                keyboard?.hide()
                actions.onSubmit()
            },
            placeholder = when (state.tab) {
                SearchTab.DISCOGS -> "Artist, album or keyword"
                SearchTab.PLAYLISTS -> "Find a playlist"
                SearchTab.SONGS, SearchTab.VIDEOS -> "What do you want to play?"
            },
            modifier = Modifier.padding(horizontal = spacing.screen),
        )
        if (advanced && state.hasDiscogsToken) {
            FiltersBar(state, actions.onOpenFilters)
        }
        Spacer(Modifier.height(spacing.lg))

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                needsToken ->
                    EmptyState(
                        "Connect Discogs",
                        "Browsing the Discogs catalog needs your personal access token. Add it in Settings.",
                        Modifier.align(Alignment.Center),
                        actionLabel = "Open settings",
                        onAction = actions.onOpenSettings,
                    )
                playlists -> PlaylistList(state, actions, contentPadding)
                state.error != null && state.isEmpty ->
                    EmptyState(
                        "Couldn't search",
                        state.error,
                        Modifier.align(Alignment.Center),
                        isError = true,
                        actionLabel = "Try again",
                        onAction = actions.onRetry,
                    )
                state.searchedLabel == null && !state.loading ->
                    if (advanced) {
                        EmptyState(
                            "Dig through the crates",
                            "Open Filters to pick a genre, style, format or years, or type an artist or album.",
                            Modifier.align(Alignment.Center),
                        )
                    } else {
                        EmptyState(
                            "Play what you love",
                            "Search songs from YouTube Music or any video from YouTube.",
                            Modifier.align(Alignment.Center),
                        )
                    }
                !state.loading && state.isEmpty ->
                    EmptyState(
                        "No results for ${state.searchedLabel}",
                        if (advanced) "Try fewer filters or other words." else "Check the spelling or try other words.",
                        Modifier.align(Alignment.Center),
                    )
                else -> ResultList(state, currentTrack, actions, contentPadding, onRowClick = { focus.clearFocus() })
            }
            if (state.loading) {
                LinearProgressIndicator(
                    color = VynifyTheme.colors.accent,
                    trackColor = VynifyTheme.colors.background,
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                )
            }
        }
    }
}

/** "Filters" button with the number of active filters, then a preview of them and the result order. */
@Composable
private fun FiltersBar(state: SearchUiState, onOpen: () -> Unit) {
    val spacing = VynifyTheme.spacing
    val count = state.filters.activeCount()
    Row(
        Modifier.fillMaxWidth().padding(start = spacing.screen, end = spacing.screen, top = spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Chip(if (count > 0) "Filters · $count" else "Filters", selected = count > 0, onClick = onOpen, icon = Icons.Rounded.Tune)
        val summary = state.filters.summary()
        val sort = state.filters.sort.label.lowercase()
        Text(
            if (summary.isEmpty()) "Sorted by $sort" else "$summary · $sort",
            style = VynifyTheme.type.caption,
            color = VynifyTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The user's playlists, with a button to start a new one. */
@Composable
private fun PlaylistList(state: SearchUiState, actions: SearchActions, contentPadding: PaddingValues) {
    val spacing = VynifyTheme.spacing
    if (!state.hasPlaylists) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                "No playlists yet",
                "Create one, then add songs with the + button on any result, or whole albums from Discogs.",
                actionLabel = "New playlist",
                onAction = actions.onNewPlaylist,
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + spacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "new") {
            PillButton(
                "New playlist",
                onClick = actions.onNewPlaylist,
                primary = false,
                modifier = Modifier.padding(horizontal = spacing.screen, vertical = spacing.md),
            )
        }
        items(state.playlists, key = { it.id }) { playlist ->
            val count = playlist.tracks.size
            TrackRow(
                title = playlist.name,
                subtitle = "Playlist • $count ${if (count == 1) "song" else "songs"}",
                durationSec = 0,
                artworkUrl = playlist.tracks.firstNotNullOfOrNull { it.thumbnailUrl },
                isCurrent = false,
                onClick = { actions.onPlaylistClick(playlist) },
            )
        }
    }
}

@Composable
private fun AlbumRow(album: Album, currentTrack: Track?, onClick: () -> Unit) {
    TrackRow(
        title = album.title,
        subtitle = listOfNotNull("Album", album.artist.ifBlank { null }, album.year?.toString()).joinToString(" • "),
        durationSec = 0,
        artworkUrl = album.thumbnailUrl ?: album.coverUrl,
        isCurrent = album.id == currentTrack?.albumId,
        onClick = onClick,
    )
}

@Composable
private fun ResultList(
    state: SearchUiState,
    currentTrack: Track?,
    actions: SearchActions,
    contentPadding: PaddingValues,
    onRowClick: () -> Unit,
) {
    val listState = rememberLazyListState()
    // A new search starts at the top
    LaunchedEffect(state.searchedLabel, state.tab) { listState.scrollToItem(0) }
    LoadMoreEffect(listState, onLoadMore = actions.onLoadMore)

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + VynifyTheme.spacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.tab == SearchTab.DISCOGS) {
            items(state.albums, key = { it.id }) { album ->
                AlbumRow(album, currentTrack, onClick = {
                    onRowClick()
                    actions.onAlbumClick(album)
                })
            }
        } else {
            val kind = if (state.tab == SearchTab.SONGS) "Song" else "Video"
            items(state.tracks, key = { it.id }) { track ->
                TrackRow(
                    title = track.title,
                    subtitle = listOf(kind, track.artist).filter { it.isNotBlank() }.joinToString(" • "),
                    durationSec = track.durationSec,
                    artworkUrl = track.thumbnailUrl,
                    isCurrent = track.id == currentTrack?.id,
                    onClick = {
                        onRowClick()
                        actions.onTrackClick(track)
                    },
                    trailing = { AddToPlaylistAction { actions.onAddToPlaylist(track) } },
                )
            }
        }
        if (state.canLoadMore || state.loadMoreFailed) {
            item(key = "footer") {
                ListFooter(loading = state.loadingMore || state.canLoadMore, failed = state.loadMoreFailed, onRetry = actions.onRetryLoadMore)
            }
        }
    }
}

/** The + action on a track row. */
@Composable
internal fun AddToPlaylistAction(onClick: () -> Unit) {
    IconAction(
        Icons.AutoMirrored.Rounded.PlaylistAdd,
        "Add to playlist",
        onClick,
        size = VynifyTheme.sizes.iconSmall,
    )
}
