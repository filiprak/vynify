package com.vynify.app.ui.screens

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/** For screens drawn over the search list: keep taps from reaching the rows beneath. */
internal fun Modifier.swallowTouches(): Modifier =
    pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
