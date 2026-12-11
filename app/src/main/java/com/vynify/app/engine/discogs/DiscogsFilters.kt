package com.vynify.app.engine.discogs

/** Result order of the Advanced search; [sort] / [order] as Discogs' search expects them. */
enum class DiscogsSort(val label: String, val sort: String?, val order: String?) {
    MOST_COLLECTED("Most collected", "have", "desc"),
    MOST_WANTED("Most wanted", "want", "desc"),
    NEWEST("Newest", "year", "desc"),
    OLDEST("Oldest", "year", "asc"),
    TITLE("Title A–Z", "title", "asc"),
    RELEVANCE("Best match", null, null),
}

/** Free-text filters of Discogs' database search, by their query parameter. */
enum class DiscogsTextFilter(val param: String, val label: String, val hint: String) {
    ARTIST("artist", "Artist", "e.g. Nirvana"),
    RELEASE_TITLE("release_title", "Album title", "e.g. Nevermind"),
    TITLE("title", "Artist – album", "e.g. Nirvana - Nevermind"),
    TRACK("track", "Track", "e.g. Smells Like Teen Spirit"),
    STYLE("style", "Style", "e.g. Grunge, Deep House"),
    COUNTRY("country", "Country", "e.g. UK, Japan"),
    LABEL("label", "Label", "e.g. Sub Pop"),
    CREDIT("credit", "Credit", "e.g. Butch Vig"),
    ANV("anv", "Artist name variation", "e.g. Kurt Cobain"),
    CATNO("catno", "Catalog number", "e.g. DGCD-24425"),
    BARCODE("barcode", "Barcode", "e.g. 720642442524"),
    SUBMITTER("submitter", "Submitted by", "Discogs username"),
    CONTRIBUTOR("contributor", "Contributor", "Discogs username"),
}

/**
 * Everything the Advanced search filters on except the search text. Years are kept as typed,
 * so the fields come back the same after a restart; [YearInput] turns them into a range.
 */
data class DiscogsFilters(
    val genre: String? = null,
    val format: String? = null,
    val yearFrom: String = "",
    val yearTo: String = "",
    /** Only non-blank, trimmed values. */
    val text: Map<DiscogsTextFilter, String> = emptyMap(),
    val sort: DiscogsSort = DiscogsSort.MOST_COLLECTED,
) {
    /** Filters that narrow the results (the order doesn't count). */
    fun activeCount(): Int =
        listOfNotNull(genre, format).size + text.size + if (yearFrom.isNotBlank() || yearTo.isNotBlank()) 1 else 0

    /** Short preview of the active filters, e.g. "Rock · 1990–1999 · Vinyl · Grunge"; empty if none. */
    fun summary(): String {
        val from = yearFrom.trim()
        val to = yearTo.trim()
        val years = when {
            from.isEmpty() && to.isEmpty() -> null
            from == to -> from
            else -> "$from–$to"
        }
        return listOfNotNull(genre, years, format)
            .plus(DiscogsTextFilter.entries.mapNotNull { text[it] })
            .joinToString(" · ")
    }

    fun withText(filter: DiscogsTextFilter, value: String): DiscogsFilters {
        val clean = value.trim()
        return copy(text = if (clean.isEmpty()) text - filter else text + (filter to clean))
    }

    companion object {
        /** Discogs' top-level genres, as its `genre` filter expects them. */
        val GENRES = listOf(
            "Rock", "Electronic", "Pop", "Hip Hop", "Funk / Soul", "Jazz", "Blues", "Reggae", "Latin",
            "Folk, World, & Country", "Classical", "Stage & Screen", "Brass & Military", "Children's",
            "Non-Music",
        )

        /** Common values of the `format` filter: media and release kinds. */
        val FORMATS = listOf(
            "Vinyl", "LP", "EP", "Single", "Album", "Compilation", "CD", "Cassette", "File",
            "Box Set", "Shellac", "Reel-To-Reel", "8-Track Cartridge", "Minidisc", "DVD",
        )
    }
}

/** One Advanced search: the search field's text, the filters and their resolved year range. */
data class DiscogsQuery(val text: String, val filters: DiscogsFilters, val years: IntRange?) {
    /** True when nothing narrows the search, so there is nothing to look for yet. */
    val isBlank: Boolean
        get() = text.isBlank() && years == null && filters.genre == null && filters.format == null &&
            filters.text.isEmpty()

    /** Query parameters for `/database/search`, without type and paging. */
    fun params(): List<Pair<String, String>> = buildList {
        if (text.isNotBlank()) add("q" to text.trim())
        filters.genre?.let { add("genre" to it) }
        filters.format?.let { add("format" to it) }
        years?.let { add("year" to if (it.first == it.last) "${it.first}" else "${it.first}-${it.last}") }
        DiscogsTextFilter.entries.forEach { f -> filters.text[f]?.let { add(f.param to it) } }
        filters.sort.sort?.let { add("sort" to it) }
        filters.sort.order?.let { add("sort_order" to it) }
    }

    /** Short description of the search, e.g. "“nirvana” · Rock · 1990–1999 · Vinyl". */
    fun label(): String = listOfNotNull(
        text.trim().takeIf { it.isNotEmpty() }?.let { "“$it”" },
        filters.genre,
        years?.let { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" },
        filters.format,
    ).plus(DiscogsTextFilter.entries.mapNotNull { filters.text[it] }).joinToString(" · ")
}
