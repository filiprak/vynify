package com.vynify.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.vynify.app.engine.Source
import com.vynify.app.engine.Track
import com.vynify.app.ui.components.Chip
import com.vynify.app.ui.components.EmptyState
import com.vynify.app.ui.components.SearchField
import com.vynify.app.ui.components.TrackRow
import com.vynify.app.ui.state.SearchUiState
import com.vynify.app.ui.theme.VynifyTheme

@Composable
fun SearchScreen(
    state: SearchUiState,
    query: TextFieldState,
    currentTrackUrl: String?,
    onSubmit: () -> Unit,
    onSourceChange: (Source) -> Unit,
    onTrackClick: (Track) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    Column(modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
        Text(
            "Search",
            style = VynifyTheme.type.display,
            color = VynifyTheme.colors.textPrimary,
            modifier = Modifier.padding(horizontal = spacing.screen, vertical = spacing.lg),
        )
        SearchField(
            state = query,
            onSearch = {
                keyboard?.hide()
                onSubmit()
            },
            modifier = Modifier.padding(horizontal = spacing.screen),
        )
        Row(
            Modifier.padding(horizontal = spacing.screen, vertical = spacing.md),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Source.entries.forEach { source ->
                Chip(source.label, selected = state.source == source, onClick = { onSourceChange(source) })
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                state.error != null && state.results.isEmpty() ->
                    EmptyState("Couldn't search", state.error, Modifier.align(Alignment.Center), isError = true)
                state.searchedQuery == null && !state.loading ->
                    EmptyState(
                        "Play what you love",
                        "Search songs from YouTube Music or any video from YouTube.",
                        Modifier.align(Alignment.Center),
                    )
                !state.loading && state.results.isEmpty() ->
                    EmptyState(
                        "No results for “${state.searchedQuery}”",
                        "Check the spelling or try other words.",
                        Modifier.align(Alignment.Center),
                    )
                else -> LazyColumn(
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + spacing.sm),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.results, key = { it.url }) { track ->
                        val kind = if (state.source == Source.MUSIC) "Song" else "Video"
                        TrackRow(
                            title = track.title,
                            subtitle = listOf(kind, track.artist).filter { it.isNotBlank() }.joinToString(" • "),
                            durationSec = track.durationSec,
                            artworkUrl = track.thumbnailUrl,
                            isCurrent = track.url == currentTrackUrl,
                            onClick = {
                                focus.clearFocus()
                                onTrackClick(track)
                            },
                        )
                    }
                }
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
