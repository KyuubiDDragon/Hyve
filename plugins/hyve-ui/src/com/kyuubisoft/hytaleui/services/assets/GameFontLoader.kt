package com.kyuubisoft.hytaleui.services.assets

import androidx.compose.ui.text.font.FontFamily
import com.intellij.openapi.diagnostic.Logger
import java.io.File
import java.nio.file.Files

/**
 * Loads Hytale game fonts from Assets.zip and provides FontFamily objects
 * for accurate text measurement and rendering.
 *
 * Font .ttf files live at Client/Data/Shared/Fonts/{name}.ttf inside Assets.zip.
 */
class GameFontLoader(private val assetLoader: AssetLoader) {

    private val fontFamilyCache = java.util.concurrent.ConcurrentHashMap<String, FontFamily>()

    /** Temp files holding extracted .ttf bytes; kept alive for the FontFamily lifetime. */
    private val tempFontFiles = java.util.concurrent.ConcurrentHashMap<String, File>()

    /**
     * Get a Compose FontFamily for a game font name.
     * Loads the .ttf from Assets.zip on first access, caches for reuse.
     */
    suspend fun getFontFamily(fontName: String, bold: Boolean = false): FontFamily {
        val ttfFilename = resolveTtfFilename(fontName, bold)
        fontFamilyCache[ttfFilename]?.let { return it }

        val zipPath = fontZipPath(ttfFilename)
        LOG.info("Loading font: $ttfFilename from $zipPath")
        val bytes = assetLoader.readBytes(zipPath)
        val family = if (bytes != null) {
            try {
                val tempFile = Files.createTempFile("hyve-font-", "-$ttfFilename").toFile()
                tempFile.deleteOnExit()
                tempFile.writeBytes(bytes)
                tempFontFiles[ttfFilename] = tempFile
                val loaded = FontFamily(androidx.compose.ui.text.platform.Font(tempFile))
                LOG.info("Font loaded successfully: $ttfFilename (${bytes.size} bytes)")
                loaded
            } catch (e: Exception) {
                LOG.warn("Font loading failed for $ttfFilename: ${e.message}", e)
                fallbackFontFamily(fontName)
            }
        } else {
            LOG.warn("Font bytes not found: $zipPath (readBytes returned null)")
            fallbackFontFamily(fontName)
        }

        fontFamilyCache[ttfFilename] = family
        return family
    }

    /**
     * Synchronous cache lookup for pre-warmed fonts.
     * Returns null if the font hasn't been loaded yet.
     */
    fun getCachedFontFamily(fontName: String, bold: Boolean = false): FontFamily? {
        val ttfFilename = resolveTtfFilename(fontName, bold)
        return fontFamilyCache[ttfFilename]
    }

    private fun fallbackFontFamily(fontName: String): FontFamily = when (fontName.lowercase()) {
        "secondary" -> FontFamily.Serif
        "monospace" -> FontFamily.Monospace
        else -> FontFamily.SansSerif
    }

    companion object {
        private val LOG = Logger.getInstance(GameFontLoader::class.java)
        private const val FONT_PATH_PREFIX = "Client/Data/Shared/Fonts/"

        private val FONT_MAP = mapOf(
            "default" to "NunitoSans-Regular.ttf",
            "primary" to "NunitoSans-Regular.ttf",
            "" to "NunitoSans-Regular.ttf",
            "secondary" to "Lexend-Bold.ttf",
            "monospace" to "NotoMono-Regular.ttf"
        )

        private val BOLD_MAP = mapOf(
            "default" to "NunitoSans-SemiBold.ttf",
            "primary" to "NunitoSans-SemiBold.ttf",
            "" to "NunitoSans-SemiBold.ttf"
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
