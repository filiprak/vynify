package com.vynify.app.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One page from a search backend. */
data class Page<T>(val items: List<T>, val hasMore: Boolean)

/**
 * Results of one search, loaded a page at a time. Shared by the result list (infinite scroll)
 * and the playback queue (auto-next past the last loaded result), so loads are serialized and
 * both see the same items.
 */
class PagedList<T>(
    private val key: (T) -> String,
    /** Loads the page with the given 1-based number. */
    private val fetch: suspend (page: Int) -> Page<T>,
) {
    data class State<T>(val items: List<T> = emptyList(), val hasMore: Boolean = true)

    private val _state = MutableStateFlow(State<T>())
    val state: StateFlow<State<T>> = _state.asStateFlow()

    private val mutex = Mutex()
    private var nextPage = 1

    val items: List<T> get() = _state.value.items

    /** Loads the next page; returns whether new items were added. Throws on network errors. */
    suspend fun loadMore(): Boolean = mutex.withLock {
        val current = _state.value
        if (!current.hasMore) return false
        // Advance only on success, so a failed page is fetched again on retry
        val page = fetch(nextPage)
        nextPage++
        val seen = current.items.mapTo(HashSet(), key)
        val fresh = page.items.filter { seen.add(key(it)) }
        // A page of only duplicates with more to come still counts as progress
        _state.value = State(current.items + fresh, page.hasMore && page.items.isNotEmpty())
        fresh.isNotEmpty() || _state.value.hasMore
    }
}
