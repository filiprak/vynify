package com.vynify.app.engine.discogs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscogsQueryTest {
    @Test
    fun sendsEveryFilterAndTheOrder() {
        val filters = DiscogsFilters(genre = "Rock", format = "Vinyl", sort = DiscogsSort.OLDEST)
            .withText(DiscogsTextFilter.STYLE, " Grunge ")
            .withText(DiscogsTextFilter.CATNO, "DGCD-24425")
        val params = DiscogsQuery(" nirvana ", filters, 1990..1999).params()
        assertEquals(
            listOf(
                "q" to "nirvana", "genre" to "Rock", "format" to "Vinyl", "year" to "1990-1999",
                "style" to "Grunge", "catno" to "DGCD-24425", "sort" to "year", "sort_order" to "asc",
            ),
            params,
        )
    }

    @Test
    fun singleYearAndBestMatchOrder() {
        val params = DiscogsQuery("", DiscogsFilters(sort = DiscogsSort.RELEVANCE), 1977..1977).params()
        assertEquals(listOf("year" to "1977"), params)
    }

    @Test
    fun blankTextClearsAFilter() {
        val filters = DiscogsFilters().withText(DiscogsTextFilter.LABEL, "Sub Pop").withText(DiscogsTextFilter.LABEL, "  ")
        assertTrue(filters.text.isEmpty())
        assertEquals(0, filters.activeCount())
    }

    @Test
    fun orderAloneIsNothingToSearchFor() {
        assertTrue(DiscogsQuery(" ", DiscogsFilters(sort = DiscogsSort.NEWEST), null).isBlank)
        assertFalse(DiscogsQuery("", DiscogsFilters().withText(DiscogsTextFilter.COUNTRY, "Japan"), null).isBlank)
        assertFalse(DiscogsQuery("", DiscogsFilters(format = "CD"), null).isBlank)
    }

    @Test
    fun summarizesActiveFilters() {
        assertEquals("", DiscogsFilters(sort = DiscogsSort.NEWEST).summary())
        val filters = DiscogsFilters(genre = "Rock", format = "Vinyl", yearFrom = "1990", yearTo = "1999")
            .withText(DiscogsTextFilter.LABEL, "Sub Pop")
            .withText(DiscogsTextFilter.STYLE, "Grunge")
        assertEquals("Rock · 1990–1999 · Vinyl · Grunge · Sub Pop", filters.summary())
        assertEquals("1977", DiscogsFilters(yearFrom = "1977", yearTo = "1977").summary())
        assertEquals("1980–", DiscogsFilters(yearFrom = "1980").summary())
        assertEquals("–1969", DiscogsFilters(yearTo = "1969").summary())
    }

    @Test
    fun singleYearModeUsesOnlyTheFirstField() {
        val single = DiscogsFilters(yearFrom = "1977", yearTo = "1985", yearMode = YearMode.SINGLE)
        assertEquals(YearInput.Valid(1977..1977), single.years(maxYear = 2026))
        assertEquals("1977", single.summary())
        assertEquals(YearInput.Valid(1977..1985), single.copy(yearMode = YearMode.RANGE).years(maxYear = 2026))

        val onlyTo = DiscogsFilters(yearTo = "1985", yearMode = YearMode.SINGLE)
        assertEquals(YearInput.Valid(null), onlyTo.years(maxYear = 2026))
        assertEquals("", onlyTo.summary())
        assertEquals(0, onlyTo.activeCount())
    }

    @Test
    fun countriesMatchingPutsPrefixMatchesFirst() {
        assertEquals(DiscogsFilters.COUNTRIES, DiscogsFilters.countriesMatching("  "))
        val us = DiscogsFilters.countriesMatching("us")
        assertEquals(listOf("US", "USA & Canada", "USSR"), us.take(3))
        assertTrue("Australia" in us && "Austria" in us)
        assertEquals(listOf("Japan"), DiscogsFilters.countriesMatching("JAP"))
        assertTrue(DiscogsFilters.countriesMatching("zz").isEmpty())
    }

    @Test
    fun countsYearsAsOneFilter() {
        assertEquals(3, DiscogsFilters(genre = "Jazz", yearFrom = "1960", yearTo = "1969").withText(DiscogsTextFilter.ARTIST, "Davis").activeCount())
    }
}
