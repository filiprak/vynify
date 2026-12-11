package com.vynify.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vynify.app.engine.Track
import com.vynify.app.ui.state.AlbumUiState
import com.vynify.app.ui.state.PlayerViewModel
import com.vynify.app.ui.state.SearchViewModel
import com.vynify.app.ui.state.SettingsViewModel
import com.vynify.app.ui.theme.VynifyTheme

@Composable
fun AppRoot(
    searchViewModel: SearchViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel(),
) {
    val search by searchViewModel.state.collectAsStateWithLifecycle()
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val hasTrack = player.track != null
    // Last opened album; plain holder (not state), only read during the exit animation
    val lastAlbum = remember { arrayOfNulls<AlbumUiState>(1) }

    // The most recently declared enabled handler wins: Now Playing, then Settings, then the album
    BackHandler(enabled = search.album != null) { searchViewModel.closeAlbum() }
    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    BackHandler(enabled = expanded) { expanded = false }

    val spacing = VynifyTheme.spacing
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val miniPlayerSpace = if (hasTrack) VynifyTheme.sizes.miniPlayerHeight + spacing.lg else 0.dp
    val contentPadding = PaddingValues(
        top = insets.calculateTopPadding(),
        bottom = insets.calculateBottomPadding() + miniPlayerSpace,
    )
    val play = { track: Track -> playerViewModel.play(track, searchViewModel.sequenceFor(track)) }

    Box(Modifier.fillMaxSize().background(VynifyTheme.colors.background)) {
        SearchScreen(
            state = search,
            query = searchViewModel.query,
            yearFrom = searchViewModel.yearFrom,
            yearTo = searchViewModel.yearTo,
            currentTrack = player.track,
            actions = SearchActions(
                onSubmit = searchViewModel::submit,
                onRetry = searchViewModel::retry,
                onTabChange = searchViewModel::onTabChange,
                onGenreChange = searchViewModel::onGenreChange,
                onClearYears = searchViewModel::clearYears,
                onLoadMore = searchViewModel::loadMore,
                onRetryLoadMore = searchViewModel::retryLoadMore,
                onTrackClick = play,
                onAlbumClick = searchViewModel::openAlbum,
                onShuffleFavorites = { searchViewModel.shuffleFavorites(playerViewModel::play) },
                onOpenSettings = { settingsOpen = true },
            ),
            contentPadding = contentPadding,
        )

        AnimatedVisibility(
            visible = search.album != null,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            // Keep showing the album while it slides out
            val album = search.album?.also { lastAlbum[0] = it } ?: lastAlbum[0] ?: return@AnimatedVisibility
            AlbumScreen(
                state = album,
                currentTrack = player.track,
                isFavorite = album.album.id in search.favoriteIds,
                onToggleFavorite = { searchViewModel.toggleFavorite(album.album) },
                onBack = searchViewModel::closeAlbum,
                onRetry = searchViewModel::retryAlbum,
                onTrackClick = play,
                contentPadding = contentPadding,
            )
        }

        MiniPlayer(
            state = player,
            onExpand = { expanded = true },
            onPlayPause = playerViewModel::togglePlayPause,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = spacing.sm),
        )

        AnimatedVisibility(
            visible = settingsOpen,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            val settingsViewModel: SettingsViewModel = viewModel()
            val settings by settingsViewModel.state.collectAsStateWithLifecycle()
            SettingsScreen(
                state = settings,
                token = settingsViewModel.token,
                onBack = { settingsOpen = false },
                onSave = settingsViewModel::save,
                onRemove = settingsViewModel::remove,
                onCheckUpdate = settingsViewModel::checkForUpdate,
                onDownloadUpdate = settingsViewModel::downloadUpdate,
                onInstallUpdate = settingsViewModel::install,
            )
        }

        AnimatedVisibility(
            visible = expanded && hasTrack,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            NowPlayingScreen(
                state = player,
                onCollapse = { expanded = false },
                onPlayPause = playerViewModel::togglePlayPause,
                onSeek = playerViewModel::seekTo,
                onSeekBy = playerViewModel::seekBy,
                onToggleLoop = playerViewModel::toggleLoop,
            )
        }
    }
}
