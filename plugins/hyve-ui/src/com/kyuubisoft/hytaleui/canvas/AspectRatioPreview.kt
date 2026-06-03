// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.canvas

import androidx.compose.runtime.mutableStateOf

/**
 * Currently-active preview aspect-ratio. The canvas reads this to set
 * the viewport indicator rectangle so anchors that reference Width/Height
 * percentages re-evaluate against the right size.
 *
 * Per-document would be more accurate (one mod targets PC-only, another
 * Steam-Deck), but a global override matches Figma's "device frame" pattern
 * and is enough for the common "what does this look like on ultrawide?"
 * check. Restored to FULL_HD on every editor open.
 */
object AspectRatioPreview {
    enum class Ratio(val label: String, val width: Int, val height: Int) {
        FULL_HD("16:9 (1080p)", 1920, 1080),
        QHD("16:9 (1440p)", 2560, 1440),
        FOUR_K("16:9 (4K)", 3840, 2160),
        ULTRAWIDE("21:9", 2560, 1080),
        SUPER_ULTRAWIDE("32:9", 3840, 1080),
        CLASSIC_4_3("4:3", 1600, 1200),
        STEAM_DECK("Steam Deck 16:10", 1280, 800),
        VERTICAL_PORTRAIT("Portrait 9:16", 1080, 1920),
    }

    private val _current = mutableStateOf(Ratio.FULL_HD)
    val current get() = _current.value

    fun set(ratio: Ratio) { _current.value = ratio }

    val all: List<Ratio> = Ratio.values().toList()
}
