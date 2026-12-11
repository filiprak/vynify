package com.vynify.app.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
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
import com.vynify.app.engine.ShuffleSequence
import com.vynify.app.engine.Source
import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackSequence
import com.vynify.app.engine.discogs.DiscogsApi
import com.vynify.app.engine.discogs.DiscogsAuthException
import com.vynify.app.engine.discogs.DiscogsQuery
import com.vynify.app.engine.discogs.DiscogsRateLimitException
import com.vynify.app.engine.discogs.YearInput
import com.vynify.app.settings.FavoritesStore
import com.vynify.app.settings.SettingsStore
import java.time.Year
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchTab(val label: String) {
    SONGS("Songs"),
    VIDEOS("Videos"),
    ADVANCED("Advanced"),
    FAVORITES("Favorites"),
}

/** Advanced (Discogs) filters; null means any. */
data class AdvancedFilters(val genre: String? = null, val years: IntRange? = null)

data class AlbumUiState(
    val album: Album,
    val tracks: List<Track> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
)

data class SearchUiState(
    val tab: SearchTab = SearchTab.SONGS,
    val filters: AdvancedFilters = AdvancedFilters(),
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
    /** The album opened from the Advanced results or favorites. */
    val album: AlbumUiState? = null,
    /** Favorite albums matching the search field. */
    val favorites: List<Album> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    /** Picking the first track of a favorites shuffle. */
    val shuffleLoading: Boolean = false,
    val shuffleError: String? = null,
) {
    val isEmpty: Boolean get() = if (tab == SearchTab.ADVANCED) albums.isEmpty() else tracks.isEmpty()
}

class SearchViewModel : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState(hasDiscogsToken = SettingsStore.discogsToken.value.isNotBlank()))
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    /** Text of the search field; owned here so it survives configuration changes. */
    val query = TextFieldState()

    /** Advanced year filter fields; either may be left empty. */
    val yearFrom = TextFieldState()
    val yearTo = TextFieldState()

    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null
    private var albumJob: Job? = null
    private var shuffleJob: Job? = null

    /** The current search's results, shared with the playback queue for auto-next. */
    private var trackList: PagedList<Track>? = null
    private var albumList: PagedList<Album>? = null
    /** Results the opened album came from (a newer search may have replaced [albumList]). */
    private var openedFrom: PagedList<Album>? = null

    init {
        // Live search as you type, debounced so we don't hit the network on every keystroke
        viewModelScope.launch {
            snapshotFlow { query.text.toString().trim() }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    // Discogs allows 60 requests a minute, so wait a little longer there
                    search(debounceMs = if (_state.value.tab == SearchTab.ADVANCED) 800 else 450)
                }
        }
        // Year fields: search once both hold whole years (or are empty)
        viewModelScope.launch {
            snapshotFlow { YearInput.parse(yearFrom.text.toString(), yearTo.text.toString(), Year.now().value) }
                .filterIsInstance<YearInput.Valid>()
                .map { it.years }
                .distinctUntilChanged()
                .drop(1)
                .collect { years ->
                    _state.update { it.copy(filters = it.filters.copy(years = years)) }
                    search(debounceMs = 600)
                }
        }
        // Favorites, filtered by the search field
        viewModelScope.launch {
            combine(FavoritesStore.albums, snapshotFlow { query.text.toString().trim() }) { albums, text ->
                albums to albums.filter {
                    text.isEmpty() || it.title.contains(text, ignoreCase = true) || it.artist.contains(text, ignoreCase = true)
                }
            }.collect { (all, shown) ->
                _state.update { it.copy(favorites = shown, favoriteIds = all.mapTo(HashSet()) { a -> a.id }) }
            }
        }
        viewModelScope.launch {
            SettingsStore.discogsToken.map { it.isNotBlank() }.distinctUntilChanged().drop(1).collect { has ->
                _state.update { it.copy(hasDiscogsToken = has) }
                if (_state.value.tab == SearchTab.ADVANCED) search(debounceMs = 0)
            }
        }
    }

    fun onTabChange(tab: SearchTab) {
        if (tab == _state.value.tab) return
        _state.update { it.copy(tab = tab) }
        search(debounceMs = 0)
    }

    fun onGenreChange(genre: String?) {
        _state.update { it.copy(filters = it.filters.copy(genre = genre)) }
        search(debounceMs = 0)
    }

    /** Clears both year fields: any year. */
    fun clearYears() {
        yearFrom.clearText()
        yearTo.clearText()
    }

    fun toggleFavorite(album: Album) = FavoritesStore.toggle(album)

    /** Starts a favorites shuffle; [play] receives the first track and the shuffle sequence. */
    fun shuffleFavorites(play: (Track, TrackSequence) -> Unit) {
        if (_state.value.shuffleLoading) return
        val sequence = ShuffleSequence({ FavoritesStore.albums.value }, DiscogsApi::tracklist)
        shuffleJob = viewModelScope.launch {
            _state.update { it.copy(shuffleLoading = true, shuffleError = null) }
            try {
                val first = sequence.first()
                if (first == null) {
                    _state.update { it.copy(shuffleError = "Couldn't load tracks from your favorites. Try again.") }
                } else {
                    play(first, sequence)
                }
            } finally {
                _state.update { it.copy(shuffleLoading = false) }
            }
        }
    }

    fun submit() = search(debounceMs = 0)

    fun retry() = search(debounceMs = 0)

    private fun search(debounceMs: Long) {
        searchJob?.cancel()
        loadMoreJob?.cancel()
        val text = query.text.toString().trim()
        val tab = _state.value.tab
        val filters = _state.value.filters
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
        if (tab == SearchTab.FAVORITES) return reset(null) // filtered locally, see init
        val idle = when (tab) {
            SearchTab.ADVANCED -> !_state.value.hasDiscogsToken ||
                (text.isEmpty() && filters.genre == null && filters.years == null)
            SearchTab.SONGS, SearchTab.VIDEOS, SearchTab.FAVORITES -> text.isEmpty()
        }
        if (idle) return reset(null)

        searchJob = viewModelScope.launch {
            delay(debounceMs)
            _state.update { it.copy(loading = true, error = null, loadMoreFailed = false) }
            val label = when (tab) {
                SearchTab.ADVANCED -> listOfNotNull(
                    text.takeIf { it.isNotEmpty() }?.let { "“$it”" },
                    filters.genre,
                    filters.years?.let { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" },
                ).joinToString(" · ")
                SearchTab.SONGS, SearchTab.VIDEOS, SearchTab.FAVORITES -> "“$text”"
            }
            try {
                if (tab == SearchTab.ADVANCED) {
                    val query = DiscogsQuery(text, filters.genre, filters.years)
                    val list = PagedList(Album::id) { page -> DiscogsApi.search(query, page) }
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
        val list: PagedList<*> = (if (s.tab == SearchTab.ADVANCED) albumList else trackList) ?: return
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
        openedFrom = if (_state.value.tab == SearchTab.FAVORITES) {
            val favorites = _state.value.favorites
            PagedList(Album::id) { Page(favorites, hasMore = false) }
        } else {
            albumList
        }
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
    is org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException ->
        message?.takeIf { it.isNotBlank() } ?: "This track isn't available."
    is org.schabi.newpipe.extractor.exceptions.ReCaptchaException ->
        "YouTube is rate-limiting requests. Try again in a moment."
    else -> "Something went wrong. Try again."
}
