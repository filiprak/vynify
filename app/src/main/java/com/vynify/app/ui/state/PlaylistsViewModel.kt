package com.vynify.app.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.engine.PlaylistSequence
import com.vynify.app.engine.ShuffleSequence
import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackSequence
import com.vynify.app.settings.Playlist
import com.vynify.app.settings.PlaylistStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A dialog of the playlist flows. */
sealed interface PlaylistDialog {
    /** Pick the playlist [tracks] go into; [what] names them ("“Song”", "12 songs"). */
    data class AddTo(val tracks: List<Track>, val what: String) : PlaylistDialog

    /** Name a new playlist; [tracks] are added to it once created. */
    data class Create(val tracks: List<Track>) : PlaylistDialog

    data class Rename(val playlistId: String) : PlaylistDialog

    data class Delete(val playlistId: String, val name: String) : PlaylistDialog
}

data class PlaylistsUiState(
    val playlists: List<Playlist> = emptyList(),
    /** The playlist opened from the Playlists tab. */
    val opened: Playlist? = null,
    val dialog: PlaylistDialog? = null,
    /** Short confirmation, e.g. "Added 12 songs to Road trip". */
    val notice: String? = null,
)

/** Playlists: the opened one, adding and removing tracks, and the dialogs for it. */
class PlaylistsViewModel : ViewModel() {
    /** Name typed in the create / rename dialog. */
    val name = TextFieldState()

    private val openedId = MutableStateFlow<String?>(null)
    private val dialog = MutableStateFlow<PlaylistDialog?>(null)
    private val notice = MutableStateFlow<String?>(null)
    private var noticeJob: Job? = null

    val state: StateFlow<PlaylistsUiState> =
        combine(PlaylistStore.playlists, openedId, dialog, notice) { playlists, id, dialog, notice ->
            PlaylistsUiState(playlists, playlists.firstOrNull { it.id == id }, dialog, notice)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, PlaylistsUiState(PlaylistStore.playlists.value))

    fun open(playlist: Playlist) {
        openedId.value = playlist.id
    }

    fun close() {
        openedId.value = null
    }

    /** Asks which playlist [tracks] go into. */
    fun addToPlaylist(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val what = tracks.singleOrNull()?.let { "“${it.title}”" } ?: "${tracks.size} songs"
        // With no playlist yet there's nothing to pick: go straight to naming one
        dialog.value = if (PlaylistStore.playlists.value.isEmpty()) createDialog(tracks) else PlaylistDialog.AddTo(tracks, what)
    }

    fun newPlaylist(tracks: List<Track> = emptyList()) {
        dialog.value = createDialog(tracks)
    }

    private fun createDialog(tracks: List<Track>): PlaylistDialog {
        name.clearText()
        return PlaylistDialog.Create(tracks)
    }

    /** Puts the pending tracks into [playlist]. */
    fun pick(playlist: Playlist) {
        val pending = dialog.value as? PlaylistDialog.AddTo ?: return
        dialog.value = null
        addTracks(playlist, pending.tracks)
    }

    /** Creates or renames, from the name dialog. */
    fun confirmName() {
        val text = name.text.toString().trim()
        if (text.isEmpty()) return
        when (val d = dialog.value) {
            is PlaylistDialog.Create -> {
                val playlist = PlaylistStore.create(text)
                dialog.value = null
                if (d.tracks.isEmpty()) showNotice("Created $text") else addTracks(playlist, d.tracks)
            }
            is PlaylistDialog.Rename -> {
                PlaylistStore.rename(d.playlistId, text)
                dialog.value = null
            }
            else -> Unit
        }
    }

    fun rename(playlist: Playlist) {
        name.setTextAndPlaceCursorAtEnd(playlist.name)
        dialog.value = PlaylistDialog.Rename(playlist.id)
    }

    fun delete(playlist: Playlist) {
        dialog.value = PlaylistDialog.Delete(playlist.id, playlist.name)
    }

    fun confirmDelete() {
        val d = dialog.value as? PlaylistDialog.Delete ?: return
        PlaylistStore.delete(d.playlistId)
        dialog.value = null
    }

    fun dismissDialog() {
        dialog.value = null
    }

    fun removeTrack(playlist: Playlist, track: Track) = PlaylistStore.remove(playlist.id, track.id)

    /** Plays on through the playlist in order, following edits made while it plays. */
    fun sequence(playlist: Playlist): TrackSequence = PlaylistSequence { tracksOf(playlist.id) }

    /** Starts a shuffle of [playlist]; [play] receives the first track and the sequence. */
    fun shuffle(playlist: Playlist, play: (Track, TrackSequence) -> Unit) {
        val sequence = ShuffleSequence({ tracksOf(playlist.id) })
        viewModelScope.launch { sequence.first()?.let { play(it, sequence) } }
    }

    private fun tracksOf(id: String): List<Track> = PlaylistStore.get(id)?.tracks.orEmpty()

    private fun addTracks(playlist: Playlist, tracks: List<Track>) {
        val added = PlaylistStore.add(playlist.id, tracks)
        showNotice(
            when {
                added == 0 -> "Already in ${playlist.name}"
                added == 1 -> "Added to ${playlist.name}"
                else -> "Added $added songs to ${playlist.name}"
            }
        )
    }

    private fun showNotice(text: String) {
        noticeJob?.cancel()
        notice.value = text
        noticeJob = viewModelScope.launch {
            delay(NOTICE_MS)
            notice.value = null
        }
    }

    private companion object {
        const val NOTICE_MS = 2_500L
    }
}
