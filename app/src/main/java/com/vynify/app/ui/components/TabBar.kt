package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.vynify.app.ui.theme.VynifyTheme

/**
 * Top-level tabs: text labels with an accent underline under the selected one, over a hairline.
 * Deliberately unlike [Chip], which is for filters.
 */
@Composable
fun TabBar(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val sizes = VynifyTheme.sizes
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Column(
                    Modifier
                        .width(IntrinsicSize.Max)
                        .heightIn(min = sizes.touchTarget)
                        .clickable(role = Role.Tab) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        label,
                        style = VynifyTheme.type.body,
                        color = if (selected) colors.textPrimary else colors.textTertiary,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(spacing.sm))
                    if (selected) {
                        Box(
                            Modifier.fillMaxWidth().height(sizes.tabIndicator)
                                .clip(VynifyTheme.shapes.pill).background(colors.accent),
                        )
                    } else {
                        Spacer(Modifier.height(sizes.tabIndicator))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(sizes.divider).background(colors.outline))
    }
}
