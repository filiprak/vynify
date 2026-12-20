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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.vynify.app.settings.Playlist
import com.vynify.app.ui.state.AlbumUiState
import com.vynify.app.ui.components.BottomNavBar
import com.vynify.app.ui.components.NavItem
import com.vynify.app.ui.components.Notice
import com.vynify.app.ui.state.LogsViewModel
import com.vynify.app.ui.state.PlayerViewModel
import com.vynify.app.ui.state.PlaylistsViewModel
import com.vynify.app.ui.state.SearchTab
import com.vynify.app.ui.state.SearchViewModel
import com.vynify.app.ui.state.SettingsViewModel
import com.vynify.app.ui.theme.VynifyTheme

private val navItems = SearchTab.entries.map { tab ->
    NavItem(
        tab.label,
        when (tab) {
            SearchTab.DISCOGS -> Icons.Rounded.Album
            SearchTab.SONGS -> Icons.Rounded.MusicNote
            SearchTab.VIDEOS -> Icons.Rounded.SmartDisplay
            SearchTab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
        },
    )
}

@Composable
fun AppRoot(
    searchViewModel: SearchViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel(),
    playlistsViewModel: PlaylistsViewModel = viewModel(),
) {
    val search by searchViewModel.state.collectAsStateWithLifecycle()
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    val playlists by playlistsViewModel.state.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var logsOpen by rememberSaveable { mutableStateOf(false) }
    val hasTrack = player.track != null
    // Last opened album / playlist; plain holders (not state), only read during the exit animation
    val lastAlbum = remember { arrayOfNulls<AlbumUiState>(1) }
    val lastPlaylist = remember { arrayOfNulls<Playlist>(1) }
    val closeFilters = {
        filtersOpen = false
        searchViewModel.applyFilters()
    }

    // The most recently declared enabled handler wins: Now Playing, then Settings, then the rest
    BackHandler(enabled = search.album != null) { searchViewModel.closeAlbum() }
    BackHandler(enabled = playlists.opened != null) { playlistsViewModel.close() }
    BackHandler(enabled = filtersOpen) { closeFilters() }
    BackHandler(enabled = settingsOpen) { settingsOpen = false }
    BackHandler(enabled = logsOpen) { logsOpen = false }
    BackHandler(enabled = expanded) { expanded = false }

    val spacing = VynifyTheme.spacing
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val miniPlayerSpace = if (hasTrack) VynifyTheme.sizes.miniPlayerHeight + spacing.lg else 0.dp
    val navBarSpace = VynifyTheme.sizes.bottomNavHeight + VynifyTheme.sizes.divider
    val contentPadding = PaddingValues(
        top = insets.calculateTopPadding(),
        bottom = insets.calculateBottomPadding() + navBarSpace + miniPlayerSpace,
    )
    // A destination opens at its root: close an album or playlist opened on top
    val selectTab = { tab: SearchTab ->
        searchViewModel.closeAlbum()
        playlistsViewModel.close()
        searchViewModel.onTabChange(tab)
    }
    val play = { track: Track -> playerViewModel.play(track, searchViewModel.sequenceFor(track)) }
    val addOne = { track: Track -> playlistsViewModel.addToPlaylist(listOf(track)) }

    Box(Modifier.fillMaxSize().background(VynifyTheme.colors.background)) {
        SearchScreen(
            state = search,
            query = searchViewModel.queryFor(search.tab),
            currentTrack = player.track,
            actions = SearchActions(
                onSubmit = searchViewModel::submit,
                onRetry = searchViewModel::retry,
                onOpenFilters = { filtersOpen = true },
                onLoadMore = searchViewModel::loadMore,
                onRetryLoadMore = searchViewModel::retryLoadMore,
                onTrackClick = play,
                onAlbumClick = searchViewModel::openAlbum,
                onAddToPlaylist = addOne,
                onPlaylistClick = playlistsViewModel::open,
                onNewPlaylist = { playlistsViewModel.newPlaylist() },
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
                onAddAlbum = { playlistsViewModel.addToPlaylist(album.tracks) },
                onAddTrack = addOne,
                onBack = searchViewModel::closeAlbum,
                onRetry = searchViewModel::retryAlbum,
                onTrackClick = play,
                contentPadding = contentPadding,
            )
        }

        AnimatedVisibility(
            visible = playlists.opened != null,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            val playlist = playlists.opened?.also { lastPlaylist[0] = it } ?: lastPlaylist[0] ?: return@AnimatedVisibility
            PlaylistScreen(
                playlist = playlist,
                currentTrack = player.track,
                actions = PlaylistActions(
                    onBack = playlistsViewModel::close,
                    onPlay = { track -> playerViewModel.play(track, playlistsViewModel.sequence(playlist)) },
                    onShuffle = { playlistsViewModel.shuffle(playlist, playerViewModel::play) },
                    onRemove = { track -> playlistsViewModel.removeTrack(playlist, track) },
                    onRename = { playlistsViewModel.rename(playlist) },
                    onDelete = { playlistsViewModel.delete(playlist) },
                ),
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
                .padding(bottom = navBarSpace + spacing.sm),
        )

        BottomNavBar(
            items = navItems,
            selectedIndex = search.tab.ordinal,
            onSelect = { selectTab(SearchTab.entries[it]) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        AnimatedVisibility(
            visible = filtersOpen,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            FiltersScreen(
                filters = search.filters,
                yearFrom = searchViewModel.yearFrom,
                yearTo = searchViewModel.yearTo,
                textFilters = searchViewModel.textFilters,
                countryPickerOpen = search.countryPickerOpen,
                countryQuery = searchViewModel.countryQuery,
                actions = FilterActions(
                    onGenreChange = searchViewModel::onGenreChange,
                    onFormatChange = searchViewModel::onFormatChange,
                    onSortChange = searchViewModel::onSortChange,
                    onYearModeChange = searchViewModel::onYearModeChange,
                    onOpenCountryPicker = searchViewModel::openCountryPicker,
                    onCountryChange = searchViewModel::onCountryChange,
                    onDismissCountryPicker = searchViewModel::dismissCountryPicker,
                    onClearYears = searchViewModel::clearYears,
                    onReset = searchViewModel::resetFilters,
                    onClose = closeFilters,
                ),
            )
        }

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
                onReportIssue = settingsViewModel::reportIssue,
                onViewLog = { logsOpen = true },
                onClearLog = settingsViewModel::askClearLog,
                onConfirmClearLog = settingsViewModel::clearLog,
                onDismissClearLog = settingsViewModel::dismissClearLog,
                onNormalizeVolume = settingsViewModel::setNormalizeVolume,
            )
        }

        AnimatedVisibility(
            visible = logsOpen,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            val logsViewModel: LogsViewModel = viewModel()
            val logs by logsViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { logsViewModel.refresh() }
            LogsScreen(
                state = logs,
                query = logsViewModel.query,
                onLevelChange = logsViewModel::onLevelChange,
                onRefresh = logsViewModel::refresh,
                onCopy = logsViewModel::copy,
                onBack = { logsOpen = false },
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
                onNext = playerViewModel::skipNext,
                onPrevious = playerViewModel::skipPrevious,
                onToggleLoop = playerViewModel::toggleLoop,
                onToggleShuffle = playerViewModel::toggleShuffle,
                onAddToPlaylist = { player.track?.let(addOne) },
            )
        }

        playlists.notice?.let {
            Notice(
                it,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = navBarSpace + miniPlayerSpace + spacing.lg),
            )
        }

        PlaylistDialogs(
            dialog = playlists.dialog,
            playlists = playlists.playlists,
            name = playlistsViewModel.name,
            actions = PlaylistDialogActions(
                onPick = playlistsViewModel::pick,
                onNew = { playlistsViewModel.newPlaylist(it.tracks) },
                onConfirmName = playlistsViewModel::confirmName,
                onConfirmDelete = playlistsViewModel::confirmDelete,
                onDismiss = playlistsViewModel::dismissDialog,
            ),
        )
    }
}
