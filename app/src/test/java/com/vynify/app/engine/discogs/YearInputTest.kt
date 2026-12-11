package com.vynify.app.engine.discogs

import org.junit.Assert.assertEquals
import org.junit.Test

class YearInputTest {
    private fun parse(from: String, to: String) = YearInput.parse(from, to, maxYear = 2026)

    @Test
    fun emptyFieldsMeanAnyYear() = assertEquals(YearInput.Valid(null), parse("", " "))

    @Test
    fun openEndedRanges() {
        assertEquals(YearInput.Valid(1970..2026), parse("1970", ""))
        assertEquals(YearInput.Valid(YearInput.MIN_YEAR..1979), parse("", "1979"))
    }

    @Test
    fun rangesInEitherOrder() {
        assertEquals(YearInput.Valid(1970..1979), parse("1970", "1979"))
        assertEquals(YearInput.Valid(1970..1979), parse("1979", "1970"))
        assertEquals(YearInput.Valid(1975..1975), parse("1975", "1975"))
    }

    @Test
    fun partOrOutOfRangeYearsWaitForMoreInput() {
        assertEquals(YearInput.Incomplete, parse("19", ""))
        assertEquals(YearInput.Incomplete, parse("1970", "197"))
        assertEquals(YearInput.Incomplete, parse("1200", ""))
        assertEquals(YearInput.Incomplete, parse("", "2099"))
    }
}
