package com.vynify.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import com.vynify.app.engine.discogs.DiscogsFilters
import com.vynify.app.engine.discogs.DiscogsSort
import com.vynify.app.engine.discogs.DiscogsTextFilter
import com.vynify.app.engine.discogs.YearMode

/** The Advanced search filters, kept across app restarts in app-private SharedPreferences. */
object FiltersStore {
    private const val KEY = "advanced_filters"

    private lateinit var prefs: SharedPreferences

    var filters: DiscogsFilters = DiscogsFilters()
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("filters", Context.MODE_PRIVATE)
        filters = prefs.getString(KEY, null)?.let { runCatching { decodeFilters(it) }.getOrNull() } ?: DiscogsFilters()
    }

    fun save(filters: DiscogsFilters) {
        if (filters == this.filters) return
        this.filters = filters
        prefs.edit { putString(KEY, encodeFilters(filters)) }
    }
}

internal fun encodeFilters(f: DiscogsFilters): String =
    JsonWriter.string().`object`()
        .apply { f.genre?.let { value("genre", it) } }
        .apply { f.format?.let { value("format", it) } }
        .value("yearFrom", f.yearFrom)
        .value("yearTo", f.yearTo)
        .value("yearMode", f.yearMode.name)
        .value("sort", f.sort.name)
        .`object`("text").apply { f.text.forEach { (k, v) -> value(k.name, v) } }.end()
        .end()
        .done()

internal fun decodeFilters(json: String): DiscogsFilters {
    val o = JsonParser.`object`().from(json)
    val text = o.getObject("text", JsonObject())
    return DiscogsFilters(
        genre = o.getString("genre", null),
        format = o.getString("format", null),
        yearFrom = o.getString("yearFrom", ""),
        yearTo = o.getString("yearTo", ""),
        yearMode = YearMode.entries.firstOrNull { it.name == o.getString("yearMode", "") } ?: YearMode.RANGE,
        text = DiscogsTextFilter.entries.mapNotNull { f ->
            text.getString(f.name, null)?.trim()?.takeIf { it.isNotEmpty() }?.let { f to it }
        }.toMap(),
        sort = DiscogsSort.entries.firstOrNull { it.name == o.getString("sort", "") } ?: DiscogsSort.MOST_COLLECTED,
    )
}
