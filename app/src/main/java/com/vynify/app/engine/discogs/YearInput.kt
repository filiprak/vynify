package com.vynify.app.engine.discogs

/** What the From / To year fields currently say. */
sealed interface YearInput {
    /** Something is typed that isn't a whole year yet (e.g. "19"): don't search yet. */
    data object Incomplete : YearInput

    /** A usable filter; `null` means any year. */
    data class Valid(val years: IntRange?) : YearInput

    companion object {
        /** Earliest year a filter can start at; an open "to" year counts from here. */
        const val MIN_YEAR = 1800

        /**
         * Parses the two fields. Either may be empty (open-ended), and they may be entered in
         * either order. A year must have four digits and lie between [MIN_YEAR] and [maxYear].
         */
        fun parse(from: String, to: String, maxYear: Int): YearInput {
            val a = from.trim()
            val b = to.trim()
            val fromYear = if (a.isEmpty()) null else a.toYear(maxYear) ?: return Incomplete
            val toYear = if (b.isEmpty()) null else b.toYear(maxYear) ?: return Incomplete
            return Valid(
                when {
                    fromYear == null && toYear == null -> null
                    fromYear == null -> MIN_YEAR..toYear!!
                    toYear == null -> fromYear..maxYear
                    else -> minOf(fromYear, toYear)..maxOf(fromYear, toYear)
                }
            )
        }

        private fun String.toYear(maxYear: Int): Int? =
            takeIf { length == 4 }?.toIntOrNull()?.takeIf { it in MIN_YEAR..maxYear }
    }
}
