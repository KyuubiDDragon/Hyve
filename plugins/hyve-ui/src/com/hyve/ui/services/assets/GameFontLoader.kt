package com.hyve.ui.services.assets

import androidx.compose.ui.text.font.FontFamily

/**
 * Loads Hytale game fonts from Assets.zip and provides FontFamily objects
 * for accurate text measurement and rendering.
 *
 * Font .ttf files live at Client/Data/Shared/Fonts/{name}.ttf inside Assets.zip.
 */
class GameFontLoader(private val assetLoader: AssetLoader) {

    private val fontFamilyCache = mutableMapOf<String, FontFamily>()

    companion object {
        private const val FONT_PATH_PREFIX = "Client/Data/Shared/Fonts/"

        private val FONT_MAP = mapOf(
            "default" to "NunitoSans-Regular.ttf",
            "primary" to "NunitoSans-Regular.ttf",
            "" to "NunitoSans-Regular.ttf",
            "secondary" to "Lexend-Bold.ttf",
            "monospace" to "NotoMono-Regular.ttf"
        )

        private val BOLD_MAP = mapOf(
            "default" to "NunitoSans-Bold.ttf",
            "primary" to "NunitoSans-Bold.ttf",
            "" to "NunitoSans-Bold.ttf"
        )

        /**
         * Resolve a game font name + bold flag to the .ttf filename.
         * Pure function — no I/O, no Assets.zip access.
         */
        fun resolveTtfFilename(fontName: String, bold: Boolean): String {
            val key = fontName.lowercase()
            if (bold) {
                BOLD_MAP[key]?.let { return it }
            }
            return FONT_MAP[key] ?: "NunitoSans-Regular.ttf"
        }

        /** Full ZIP path for a .ttf filename. */
        fun fontZipPath(ttfFilename: String): String = "$FONT_PATH_PREFIX$ttfFilename"
    }
}
