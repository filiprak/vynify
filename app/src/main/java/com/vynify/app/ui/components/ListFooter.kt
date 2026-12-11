package com.vynify.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vynify.app.ui.theme.VynifyTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** End of an infinitely scrolling list: a spinner while the next page loads, or a retry line. */
@Composable
fun ListFooter(loading: Boolean, failed: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .then(if (failed) Modifier.clickable(onClick = onRetry) else Modifier)
            .padding(VynifyTheme.spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            failed -> Text("Couldn't load more. Tap to retry.", style = VynifyTheme.type.bodySmall, color = colors.error)
            loading -> CircularProgressIndicator(
                color = colors.textSecondary,
                strokeWidth = VynifyTheme.sizes.progressStroke,
                modifier = Modifier.size(VynifyTheme.sizes.iconSmall),
            )
        }
    }
}

/** Calls [onLoadMore] whenever the list is scrolled to within [threshold] items of its end. */
@Composable
fun LoadMoreEffect(listState: LazyListState, threshold: Int = 8, onLoadMore: () -> Unit) {
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            // Re-fires when a page arrives but the end is still in view
            if (info.totalItemsCount > 0 && last >= info.totalItemsCount - 1 - threshold) info.totalItemsCount else -1
        }
            .distinctUntilChanged()
            .filter { it >= 0 }
            .collect { load() }
    }
}
