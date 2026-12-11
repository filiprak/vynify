package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.vynify.app.ui.theme.VynifyTheme

/** One destination of [BottomNavBar]. */
data class NavItem(val label: String, val icon: ImageVector)

/**
 * Top-level navigation pinned to the bottom edge: icon over label, accent on the selected item,
 * hairline above. Deliberately unlike [Chip], which is for filters.
 */
@Composable
fun BottomNavBar(items: List<NavItem>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    val sizes = VynifyTheme.sizes
    Column(modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(sizes.divider).background(colors.outline))
        Row(Modifier.fillMaxWidth().height(sizes.bottomNavHeight).selectableGroup()) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val tint = if (selected) colors.accent else colors.textTertiary
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .height(sizes.bottomNavHeight)
                        .selectable(selected = selected, role = Role.Tab) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(sizes.icon))
                    Spacer(Modifier.height(VynifyTheme.spacing.xs))
                    Text(item.label, style = VynifyTheme.type.caption, color = tint, maxLines = 1)
                }
            }
        }
    }
}
