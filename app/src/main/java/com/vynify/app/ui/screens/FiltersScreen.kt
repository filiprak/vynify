package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.vynify.app.engine.discogs.DiscogsFilters
import com.vynify.app.engine.discogs.DiscogsSort
import com.vynify.app.engine.discogs.DiscogsTextFilter
import com.vynify.app.engine.discogs.YearMode
import com.vynify.app.ui.components.Chip
import com.vynify.app.ui.components.ChoiceDialog
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.PillButton
import com.vynify.app.ui.components.RadioGroup
import com.vynify.app.ui.components.SelectField
import com.vynify.app.ui.components.TextInput
import com.vynify.app.ui.components.TopBar
import com.vynify.app.ui.components.YearRangeField
import com.vynify.app.ui.theme.VynifyTheme

/** Callbacks of the Filters screen. */
data class FilterActions(
    val onGenreChange: (String?) -> Unit,
    val onFormatChange: (String?) -> Unit,
    val onSortChange: (DiscogsSort) -> Unit,
    val onYearModeChange: (YearMode) -> Unit,
    val onOpenCountryPicker: () -> Unit,
    /** A country picked from the list, or `null` for any country. */
    val onCountryChange: (String?) -> Unit,
    val onDismissCountryPicker: () -> Unit,
    val onClearYears: () -> Unit,
    val onReset: () -> Unit,
    /** Back or "Show results": the search runs again with the new filters. */
    val onClose: () -> Unit,
)

/** Every Discogs search filter of the Advanced tab, opened from its Filters button. */
@Composable
fun FiltersScreen(
    filters: DiscogsFilters,
    yearFrom: TextFieldState,
    yearTo: TextFieldState,
    textFilters: Map<DiscogsTextFilter, TextFieldState>,
    countryPickerOpen: Boolean,
    countryQuery: TextFieldState,
    actions: FilterActions,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current
    val active = filters.activeCount() > 0 || filters.sort != DiscogsSort.MOST_COLLECTED

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .swallowTouches()
            .systemBarsPadding()
            .imePadding(),
    ) {
        TopBar("Filters", actions.onClose) {
            if (active) IconAction(Icons.Rounded.RestartAlt, "Reset filters", actions.onReset)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screen, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            Section("Sort by") {
                ChipGroup(DiscogsSort.entries, selected = filters.sort, label = DiscogsSort::label, onSelect = actions.onSortChange)
            }
            Section("Genre") {
                ChipGroup(listOf(null) + DiscogsFilters.GENRES, filters.genre, { it ?: "Any genre" }, actions.onGenreChange)
            }
            Section("Years") {
                RadioGroup(YearMode.entries, filters.yearMode, YearMode::label, actions.onYearModeChange)
                YearRangeField(
                    from = yearFrom,
                    to = yearTo,
                    single = filters.yearMode == YearMode.SINGLE,
                    onClear = actions.onClearYears,
                )
            }
            Section("Country") {
                SelectField(
                    value = filters.text[DiscogsTextFilter.COUNTRY],
                    placeholder = "Any country",
                    onClick = actions.onOpenCountryPicker,
                    onClear = { textFilters.getValue(DiscogsTextFilter.COUNTRY).clearText() },
                )
            }
            MainTextFilters.forEach { filter ->
                Section(filter.label) {
                    TextInput(state = textFilters.getValue(filter), placeholder = filter.hint)
                }
            }
            Section("Format") {
                ChipGroup(listOf(null) + DiscogsFilters.FORMATS, filters.format, { it ?: "Any format" }, actions.onFormatChange)
            }
            Section("Details") {
                val last = DiscogsTextFilter.entries.last()
                DiscogsTextFilter.entries.forEach { filter ->
                    // These have their own sections higher up
                    if (filter == DiscogsTextFilter.COUNTRY || filter in MainTextFilters) return@forEach
                    TextInput(
                        state = textFilters.getValue(filter),
                        placeholder = filter.hint,
                        label = filter.label,
                        imeAction = if (filter == last) ImeAction.Done else ImeAction.Next,
                        onDone = { keyboard?.hide() },
                    )
                }
            }
        }
        PillButton(
            "Show results",
            onClick = actions.onClose,
            modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.screen, vertical = spacing.md),
        )
    }

    if (countryPickerOpen) {
        ChoiceDialog(
            title = "Country",
            query = countryQuery,
            options = DiscogsFilters.countriesMatching(countryQuery.text.toString()),
            selected = filters.text[DiscogsTextFilter.COUNTRY],
            anyLabel = "Any country",
            onSelect = actions.onCountryChange,
            onDismiss = actions.onDismissCountryPicker,
        )
    }
}

/** Text filters with their own sections below Country, in this order; the rest are Details. */
private val MainTextFilters = listOf(DiscogsTextFilter.TRACK, DiscogsTextFilter.ARTIST, DiscogsTextFilter.STYLE)

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.md)) {
        Text(title, style = VynifyTheme.type.title, color = VynifyTheme.colors.textPrimary)
        content()
    }
}

@Composable
private fun <T> ChipGroup(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm),
    ) {
        options.forEach { option -> Chip(label(option), selected = option == selected, onClick = { onSelect(option) }) }
    }
}
