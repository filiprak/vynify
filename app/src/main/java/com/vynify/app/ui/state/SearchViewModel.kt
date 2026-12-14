package com.vynify.app.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.engine.Album
import com.vynify.app.engine.AlbumSequence
import com.vynify.app.engine.ListSequence
import com.vynify.app.engine.MusicEngine
import com.vynify.app.engine.NoMatchException
import com.vynify.app.engine.Origin
import com.vynify.app.engine.Page
import com.vynify.app.engine.PagedList
import com.vynify.app.engine.Source
import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackSequence
import com.vynify.app.engine.discogs.DiscogsApi
import com.vynify.app.engine.discogs.DiscogsAuthException
import com.vynify.app.engine.discogs.DiscogsFilters
import com.vynify.app.engine.discogs.DiscogsQuery
import com.vynify.app.engine.discogs.DiscogsRateLimitException
import com.vynify.app.engine.discogs.DiscogsSort
import com.vynify.app.engine.discogs.DiscogsTextFilter
import com.vynify.app.engine.discogs.YearInput
import com.vynify.app.engine.discogs.YearMode
import com.vynify.app.settings.FiltersStore
import com.vynify.app.settings.Playlist
import com.vynify.app.settings.PlaylistStore
import com.vynify.app.settings.SettingsStore
import java.time.Year
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Bottom navigation destinations, in display order. */
enum class SearchTab(val label: String) {
    DISCOGS("Discogs"),
    SONGS("YT Music"),
    VIDEOS("YT Videos"),
    PLAYLISTS("Playlists"),
}

data class AlbumUiState(
    val album: Album,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
)

data class SearchUiState(
    val tab: SearchTab = SearchTab.DISCOGS,
    /** Advanced (Discogs) filters, edited on the Filters screen. */
    val filters: DiscogsFilters = DiscogsFilters(),
    /** Songs / Videos results. */
    val tracks: List<Track> = emptyList(),
    /** Advanced results. */
    val albums: List<Album> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val error: String? = null,
    /** Describes the search the results belong to, or null before the first search. */
    val searchedLabel: String? = null,
    val hasDiscogsToken: Boolean = false,
    /** The album opened from the Advanced results. */
    val album: AlbumUiState? = null,
    /** Playlists whose name matches the search field. */
    val playlists: List<Playlist> = emptyList(),
    /** The Filters screen's country picker is open. */
    val countryPickerOpen: Boolean = false,
    val hasPlaylists: Boolean = false,
) {
    val isEmpty: Boolean get() = if (tab == SearchTab.DISCOGS) albums.isEmpty() else tracks.isEmpty()
}

class SearchViewModel : ViewModel() {
    private val _state = MutableStateFlow(
        SearchUiState(
            hasDiscogsToken = SettingsStore.discogsToken.value.isNotBlank(),
            filters = FiltersStore.filters,
        )
    )
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    /** Text of the search field; owned here so it survives configuration changes. */
    val query = TextFieldState()

    /** Text of the Playlists tab's field: a separate filter, so it never touches the music search. */
    val playlistQuery = TextFieldState()

    /** The search field shown on [tab]. */
    fun queryFor(tab: SearchTab): TextFieldState = if (tab == SearchTab.PLAYLISTS) playlistQuery else query

    /** Advanced year filter fields; either may be left empty. Restored from the last session. */
    val yearFrom = TextFieldState(FiltersStore.filters.yearFrom)
    val yearTo = TextFieldState(FiltersStore.filters.yearTo)

    /** The free-text Advanced filters, restored from the last session. */
    val textFilters: Map<DiscogsTextFilter, TextFieldState> =
        DiscogsTextFilter.entries.associateWith { TextFieldState(FiltersStore.filters.text[it].orEmpty()) }

    /** Text that narrows the country picker's list. */
    val countryQuery = TextFieldState()

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var albumJob: Job? = null

    /** The current search's results, shared with the playback queue for auto-next. */
    private var trackList: PagedList<Track>? = null
    private var albumList: PagedList<Album>? = null
    /** Results the opened album came from (a newer search may have replaced [albumList]). */
    private var openedFrom: PagedList<Album>? = null
    /** The last Advanced search started, so closing the filters only searches after a change. */
    private var lastAdvanced: DiscogsQuery? = null

    init {
        // Discogs opens first: show results for the filters kept from the last session
        search(debounceMs = 0)
        // Live search as you type, debounced so we don't hit the network on every keystroke
        viewModelScope.launch {
            snapshotFlow { query.text.toString().trim() }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    // Discogs allows 60 requests a minute, so wait a little longer there
                    search(debounceMs = if (_state.value.tab == SearchTab.DISCOGS) 800 else 450)
                }
        }
        // Filter fields: kept in the state and saved as they are typed; searched when the
        // Filters screen closes
        viewModelScope.launch {
            snapshotFlow {
                Triple(
                    yearFrom.text.toString(),
                    yearTo.text.toString(),
                    textFilters.mapValues { it.value.text.toString() },
                )
            }.distinctUntilChanged().collect { (from, to, text) ->
                updateFilters { f ->
                    text.entries.fold(f.copy(yearFrom = from.trim(), yearTo = to.trim())) { acc, (k, v) -> acc.withText(k, v) }
                }
            }
        }
        // Playlists, filtered by their own search field
        viewModelScope.launch {
            combine(PlaylistStore.playlists, snapshotFlow { playlistQuery.text.toString().trim() }) { all, text ->
                all to all.filter { text.isEmpty() || it.name.contains(text, ignoreCase = true) }
            }.collect { (all, shown) ->
                _state.update { it.copy(playlists = shown, hasPlaylists = all.isNotEmpty()) }
            }
        }
        viewModelScope.launch {
            SettingsStore.discogsToken.map { it.isNotBlank() }.distinctUntilChanged().drop(1).collect { has ->
                _state.update { it.copy(hasDiscogsToken = has) }
                if (_state.value.tab == SearchTab.DISCOGS) search(debounceMs = 0)
            }
        }
    }

    fun onTabChange(tab: SearchTab) {
        if (tab == _state.value.tab) return
        _state.update { it.copy(tab = tab) }
        search(debounceMs = 0)
    }

    fun onGenreChange(genre: String?) = updateFilters { it.copy(genre = genre) }

    fun onFormatChange(format: String?) = updateFilters { it.copy(format = format) }

    fun onSortChange(sort: DiscogsSort) = updateFilters { it.copy(sort = sort) }

    fun onYearModeChange(mode: YearMode) = updateFilters { it.copy(yearMode = mode) }

    fun openCountryPicker() {
        countryQuery.clearText()
        _state.update { it.copy(countryPickerOpen = true) }
    }

    fun dismissCountryPicker() = _state.update { it.copy(countryPickerOpen = false) }

    /** A country picked from the list, or `null` for any country. */
    fun onCountryChange(country: String?) {
        textFilters.getValue(DiscogsTextFilter.COUNTRY).setTextAndPlaceCursorAtEnd(country.orEmpty())
        dismissCountryPicker()
    }

    /** Clears both year fields: any year. */
    fun clearYears() {
        yearFrom.clearText()
        yearTo.clearText()
    }

    /** Back to no filters and the default order. */
    fun resetFilters() {
        clearYears()
        textFilters.values.forEach { it.clearText() }
        updateFilters { DiscogsFilters() }
    }

    /** The Filters screen closed: search again if the filters changed. */
    fun applyFilters() {
        if (_state.value.tab == SearchTab.DISCOGS && advancedQuery() != lastAdvanced) search(debounceMs = 0)
    }

    private fun updateFilters(change: (DiscogsFilters) -> DiscogsFilters) {
        _state.update { it.copy(filters = change(it.filters)) }
        FiltersStore.save(_state.value.filters)
    }

    /** The Advanced search for the current text and filters; years still being typed are ignored. */
    private fun advancedQuery(): DiscogsQuery {
        val filters = _state.value.filters
        val years = (filters.years(Year.now().value) as? YearInput.Valid)?.years
        return DiscogsQuery(query.text.toString().trim(), filters, years)
    }

    fun submit() = search(debounceMs = 0)

    fun retry() = search(debounceMs = 0)

    private fun search(debounceMs: Long) {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        val text = query.text.toString().trim()
        val tab = _state.value.tab
        val advanced = advancedQuery()
        lastAdvanced = advanced.takeIf { tab == SearchTab.DISCOGS }
        val reset = { label: String? ->
            trackList = null
            albumList = null
            _state.update {
                it.copy(
                    tracks = emptyList(), albums = emptyList(), loading = false, loadingMore = false,
                    canLoadMore = false, loadMoreFailed = false, error = null, searchedLabel = label,
                )
            }
        }
        val idle = when (tab) {
            SearchTab.PLAYLISTS -> true // filtered locally, see init
            SearchTab.DISCOGS -> !_state.value.hasDiscogsToken || advanced.isBlank
            SearchTab.SONGS, SearchTab.VIDEOS -> text.isEmpty()
        }
        if (idle) return reset(null)

        searchJob = viewModelScope.launch {
            delay(debounceMs)
            _state.update { it.copy(loading = true, error = null, loadMoreFailed = false) }
            val label = if (tab == SearchTab.DISCOGS) advanced.label() else "“$text”"
            try {
                if (tab == SearchTab.DISCOGS) {
                    val list = PagedList(Album::id) { page -> DiscogsApi.search(advanced, page) }
                    list.loadMore()
                    trackList = null
                    albumList = list
                    _state.update { it.copy(tracks = emptyList(), loading = false, searchedLabel = label) }
                    list.state.collect { s -> _state.update { it.copy(albums = s.items, canLoadMore = s.hasMore) } }
                } else {
                    val source = if (tab == SearchTab.SONGS) Source.MUSIC else Source.VIDEOS
                    val list = MusicEngine.searchPaged(text, source)
                    list.loadMore()
                    albumList = null
                    trackList = list
                    _state.update { it.copy(albums = emptyList(), loading = false, searchedLabel = label) }
                    list.state.collect { s -> _state.update { it.copy(tracks = s.items, canLoadMore = s.hasMore) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reset(label)
                _state.update { it.copy(error = e.userMessage()) }
            }
        }
    }

    /** Infinite scroll: called when the list nears its end. */
    fun loadMore() {
        val s = _state.value
        if (s.loading || s.loadingMore || !s.canLoadMore) return
        val list: PagedList<*> = (if (s.tab == SearchTab.DISCOGS) albumList else trackList) ?: return
        loadMoreJob = viewModelScope.launch {
            _state.update { it.copy(loadingMore = true, loadMoreFailed = false) }
            try {
                list.loadMore()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loadMoreFailed = true) }
            } finally {
                _state.update { it.copy(loadingMore = false) }
            }
        }
    }

    fun retryLoadMore() {
        _state.update { it.copy(loadMoreFailed = false) }
        loadMore()
    }

    fun openAlbum(album: Album) {
        albumJob?.cancel()
        // Playing on from an album continues through the list it was opened from
        openedFrom = albumList
        _state.update { it.copy(album = AlbumUiState(album)) }
        albumJob = viewModelScope.launch {
            try {
                val tracks = DiscogsApi.tracklist(album)
                _state.update { it.copy(album = it.album?.copy(tracks = tracks, loading = false)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(album = it.album?.copy(loading = false, error = e.userMessage())) }
            }
        }
    }

    fun retryAlbum() = _state.value.album?.let { openAlbum(it.album) }

    fun closeAlbum() {
        albumJob?.cancel()
        _state.update { it.copy(album = null) }
    }

    /** What plays after [track]: the rest of the results it was picked from. */
    fun sequenceFor(track: Track): TrackSequence? = when (track.origin) {
        Origin.YOUTUBE -> trackList?.let(::ListSequence)
        Origin.DISCOGS -> {
            val album = _state.value.album?.album
            val albums = openedFrom ?: album?.let { single ->
                PagedList(Album::id) { Page(listOf(single), hasMore = false) }
            }
            albums?.let { AlbumSequence(it, DiscogsApi::tracklist) }
        }
    }
}

internal fun Throwable.userMessage(): String = when (this) {
    is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
        "Check your internet connection and try again."
    is DiscogsAuthException -> message ?: "Check your Discogs token in Settings."
    is DiscogsRateLimitException -> "Discogs is rate-limiting requests. Try again in a minute."
    is NoMatchException -> message ?: "Couldn't find this song on YouTube."
    is PlaybackTimeoutException -> message ?: "Loading took too long. Try again."
    is org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException ->
        message?.takeIf { it.isNotBlank() } ?: "This track isn't available."
    is org.schabi.newpipe.extractor.exceptions.ReCaptchaException ->
        "YouTube is rate-limiting requests. Try again in a moment."
    else -> "Something went wrong. Try again."
}
