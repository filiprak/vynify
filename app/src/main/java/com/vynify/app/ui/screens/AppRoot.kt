package com.vynify.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vynify.app.ui.state.PlayerViewModel
import com.vynify.app.ui.state.SearchViewModel
import com.vynify.app.ui.theme.VynifyTheme

@Composable
fun AppRoot(
    searchViewModel: SearchViewModel = viewModel(),
    playerViewModel: PlayerViewModel = viewModel(),
) {
    val search by searchViewModel.state.collectAsStateWithLifecycle()
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hasTrack = player.track != null

    BackHandler(enabled = expanded) { expanded = false }

    val spacing = VynifyTheme.spacing
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val miniPlayerSpace = if (hasTrack) VynifyTheme.sizes.miniPlayerHeight + spacing.lg else 0.dp

    Box(Modifier.fillMaxSize().background(VynifyTheme.colors.background)) {
        SearchScreen(
            state = search,
            query = searchViewModel.query,
            currentTrackUrl = player.track?.url,
            onSubmit = searchViewModel::submit,
            onSourceChange = searchViewModel::onSourceChange,
            onTrackClick = playerViewModel::play,
            contentPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                bottom = insets.calculateBottomPadding() + miniPlayerSpace,
            ),
        )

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
            )
        }
    }
}

