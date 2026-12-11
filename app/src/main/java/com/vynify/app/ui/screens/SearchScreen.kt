package com.vynify.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.vynify.app.engine.Album
import com.vynify.app.engine.Track
import com.vynify.app.engine.discogs.DiscogsApi
import com.vynify.app.ui.components.Chip
import com.vynify.app.ui.components.EmptyState
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.ListFooter
import com.vynify.app.ui.components.LoadMoreEffect
import com.vynify.app.ui.components.SearchField
import com.vynify.app.ui.components.TrackRow
import com.vynify.app.ui.components.PillButton
import com.vynify.app.ui.components.TabBar
import com.vynify.app.ui.components.YearRangeField
import com.vynify.app.ui.state.AdvancedFilters
import com.vynify.app.ui.state.SearchTab
import com.vynify.app.ui.state.SearchUiState
import com.vynify.app.ui.theme.VynifyTheme

/** Callbacks of the search screen, grouped to keep the signature readable. */
data class SearchActions(
    val onSubmit: () -> Unit,
    val onRetry: () -> Unit,
    val onTabChange: (SearchTab) -> Unit,
    val onGenreChange: (String?) -> Unit,
    val onClearYears: () -> Unit,
    val onLoadMore: () -> Unit,
    val onRetryLoadMore: () -> Unit,
    val onTrackClick: (Track) -> Unit,
    val onAlbumClick: (Album) -> Unit,
    val onShuffleFavorites: () -> Unit,
    val onOpenSettings: () -> Unit,
)

@Composable
fun SearchScreen(
    state: SearchUiState,
    query: TextFieldState,
    yearFrom: TextFieldState,
    yearTo: TextFieldState,
    currentTrack: Track?,
    actions: SearchActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val advanced = state.tab == SearchTab.ADVANCED
    val favorites = state.tab == SearchTab.FAVORITES
    val needsToken = (advanced || favorites) && !state.hasDiscogsToken

    Column(modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Row(
            Modifier.fillMaxWidth().padding(start = spacing.screen, end = spacing.xs, top = spacing.lg, bottom = spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Search",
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
                SearchTab.ADVANCED -> "Artist, album or keyword"
                SearchTab.FAVORITES -> "Filter your favorites"
                SearchTab.SONGS, SearchTab.VIDEOS -> "What do you want to play?"
            },
            modifier = Modifier.padding(horizontal = spacing.screen),
        )
        TabBar(
            labels = SearchTab.entries.map { it.label },
            selectedIndex = state.tab.ordinal,
            onSelect = { actions.onTabChange(SearchTab.entries[it]) },
            modifier = Modifier.padding(top = spacing.sm),
        )
        if (advanced && state.hasDiscogsToken) {
            AdvancedFiltersPanel(state.filters, yearFrom, yearTo, actions)
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                needsToken ->
                    EmptyState(
                        "Connect Discogs",
                        "Advanced search and favorites use the Discogs catalog. Add your personal access token in Settings.",
                        Modifier.align(Alignment.Center),
                        actionLabel = "Open settings",
                        onAction = actions.onOpenSettings,
                    )
                favorites -> FavoritesList(state, currentTrack, actions, contentPadding)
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
                            "Pick a genre or a range of years, or type an artist or album.",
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

@Composable
private fun AdvancedFiltersPanel(
    filters: AdvancedFilters,
    yearFrom: TextFieldState,
    yearTo: TextFieldState,
    actions: SearchActions,
) {
    val spacing = VynifyTheme.spacing
    LazyRow(
        contentPadding = PaddingValues(horizontal = spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = Modifier.padding(top = spacing.md),
    ) {
        item {
            Chip("Any genre", selected = filters.genre == null, onClick = { actions.onGenreChange(null) })
        }
        items(DiscogsApi.GENRES) { genre ->
            Chip(genre, selected = filters.genre == genre, onClick = { actions.onGenreChange(genre) })
        }
    }
    YearRangeField(
        from = yearFrom,
        to = yearTo,
        onClear = actions.onClearYears,
        modifier = Modifier.padding(start = spacing.screen, end = spacing.xs, top = spacing.sm),
    )
}

/** Favorite albums with a shuffle button; albums open like search results. */
@Composable
private fun FavoritesList(
    state: SearchUiState,
    currentTrack: Track?,
    actions: SearchActions,
    contentPadding: PaddingValues,
) {
    val spacing = VynifyTheme.spacing
    val colors = VynifyTheme.colors
    if (state.favoriteIds.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                "No favorites yet",
                "Open an album from Advanced search and tap the heart to keep it here.",
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + spacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "shuffle") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                PillButton(
                    if (state.shuffleLoading) "Picking a track…" else "Shuffle play",
                    onClick = actions.onShuffleFavorites,
                    enabled = !state.shuffleLoading,
                )
                val count = state.favoriteIds.size
                Text(
                    "Random tracks from $count ${if (count == 1) "album" else "albums"}",
                    style = VynifyTheme.type.caption,
                    color = colors.textSecondary,
                )
            }
            state.shuffleError?.let {
                Text(
                    it,
                    style = VynifyTheme.type.bodySmall,
                    color = colors.error,
                    modifier = Modifier.padding(horizontal = spacing.screen),
                )
            }
        }
        items(state.favorites, key = { it.id }) { album ->
            AlbumRow(album, currentTrack, onClick = { actions.onAlbumClick(album) })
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
        if (state.tab == SearchTab.ADVANCED) {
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
