// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hyve.common.compose.HyveShapes
import com.hyve.common.compose.HyveSpacing
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Text

/**
 * Compact tab-bar for asset / texture / item picker dialogs. Renders the
 * four [AssetPickerTab]s as clickable chips; the active tab gets the
 * focused-outline accent so it reads as the current view at a glance.
 *
 * Caller owns the active-tab state. The bar is a thin presentation layer
 * — no internal state — so the same instance can be reused across dialogs
 * with different filtering behaviour underneath.
 */
@Composable
fun AssetPickerTabBar(
    active: AssetPickerTab,
    onSelect: (AssetPickerTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = HyveSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(HyveSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (tab in AssetPickerTab.values()) {
            val isActive = tab == active
            val bg = if (isActive)
                JewelTheme.globalColors.outlines.focused.copy(alpha = 0.18f)
            else
                JewelTheme.globalColors.panelBackground
            Box(
                modifier = Modifier
                    .clip(HyveShapes.card)
                    .background(bg)
                    .clickable { onSelect(tab) }
                    .padding(horizontal = HyveSpacing.sm, vertical = 4.dp),
            ) {
                Text(
                    text = tab.label,
                    color = if (isActive)
                        JewelTheme.globalColors.outlines.focused
                    else
                        JewelTheme.globalColors.text.normal,
                )
            }
        }
    }
}
