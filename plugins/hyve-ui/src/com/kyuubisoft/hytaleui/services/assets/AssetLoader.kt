package com.kyuubisoft.hytaleui.services.assets

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.intellij.openapi.diagnostic.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Path
import java.util.zip.ZipFile

/**
 * Loads textures and assets from Hytale's Assets.zip file.
 *
 * Features:
 * - Lazy loading of textures on demand
 * - LRU cache to limit memory usage
 * - Thread-safe access via coroutines
 * - Graceful fallback for missing assets
 *
 * Usage:
 * ```kotlin
 * val loader = AssetLoader(Path.of("D:/Roaming/.../Assets.zip"))
 * val texture = loader.loadTexture("Common/UI/Icons/shop_icon.png")
 * ```
 */
class AssetLoader(
    private val assetsZipPath: Path,
    private val projectResourcesPath: Path? = null,
    /**
     * Directory of the currently opened `.ui` file. Used to resolve texture
     * paths that are *relative* to the file (e.g. `"../../Textures/X.png"`).
     * Mod textures typically live next to — not inside — a shared asset root,
     * so this is the only way to find them without an explicit search root.
     */
    private val uiFileDirectory: Path? = null,
    private val maxCacheSize: Int = 100
) {
    private var zipFile: ZipFile? = null
    private val zipMutex = Mutex()

    // LRU cache for loaded textures
    private val textureCache = object : LinkedHashMap<String, ImageBitmap>(
        maxCacheSize, 0.75f, true
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > maxCacheSize
        }
    }
    private val cacheMutex = Mutex()

    // Track failed loads to avoid repeated attempts
    private val failedPaths = mutableSetOf<String>()
    private val failedMutex = Mutex()

    /**
     * Check if the assets ZIP file exists and is readable.
     */
    val isAvailable: Boolean
        get() = assetsZipPath.toFile().let { it.exists() && it.canRead() && it.extension == "zip" }

    /**
     * Check if textures can be loaded from any source (ZIP or project resources).
     */
    val canLoadTextures: Boolean
        get() = isAvailable || (projectResourcesPath != null && projectResourcesPath.toFile().exists())

    /**
     * Get the path to the assets ZIP file.
     */
    val zipPath: Path get() = assetsZipPath

    /**
     * Get the project resources path (if set).
     */
    val projectPath: Path? get() = projectResourcesPath

    /**
     * Load a texture from the assets ZIP.
     *
     * @param relativePath Path relative to the ZIP root (e.g., "Common/UI/Icons/icon.png")
     * @return The loaded ImageBitmap, or null if not found
     */
    suspend fun loadTexture(relativePath: String): ImageBitmap? = withContext(Dispatchers.IO) {
        // Normalize path separators
        val normalizedPath = relativePath.replace('\\', '/')

        // Check if this path previously failed
        failedMutex.withLock {
            if (normalizedPath in failedPaths) {
                return@withContext null
            }
        }

        // Check cache first
        cacheMutex.withLock {
            textureCache[normalizedPath]?.let {
                return@withContext it
            }
        }

        // Resolve relative to the .ui file's own directory first.
        // Mod textures are referenced like `"../../Textures/X.png"` relative
        // to the .ui file, not to any shared asset root, so this lookup has
        // to happen before ZIP/project-resources fallbacks.
        val uiRelativeBitmap = loadRelativeToUiFile(normalizedPath)
        if (uiRelativeBitmap != null) {
            cacheMutex.withLock { textureCache[normalizedPath] = uiRelativeBitmap }
            return@withContext uiRelativeBitmap
        }

        // Try project resources first (mod assets override vanilla)
        val projectBitmap = loadFromProjectResources(normalizedPath)
        if (projectBitmap != null) {
            cacheMutex.withLock { textureCache[normalizedPath] = projectBitmap }
            return@withContext projectBitmap
        }

        // Resolve relative `../` segments so references like "../Common/X.png"
        // match canonical ZIP entries. The collapsed form is tried *first*, but
        // the raw form is kept as a fallback in case a ZIP entry happens to
        // include literal `../` in its name.
        val collapsedPath = collapseRelativeSegments(normalizedPath)

        // Build @2x high-DPI variants. Hytale ships UI textures in Assets.zip
        // exclusively as `Name@2x.png` — the plain `Name.png` is usually absent.
        // Without this, every vanilla UI background fails to load when the user
        // has only Assets.zip (no extracted Client/ folder).
        val pathVariants = linkedSetOf(collapsedPath, normalizedPath)
            .flatMap { listOf(it, insertAt2xSuffix(it)) }
            .distinct()

        // Load from ZIP (fall through to on-disk Client/ folder if ZIP not open)
        try {
            val zip = getOrOpenZip()

            var entry: java.util.zip.ZipEntry? = null
            var matchedZipPath: String? = null
            if (zip != null) {
                // Prefix ladder — try each variant under every documented prefix.
                // - "" : direct path
                // - assets/ : common top-level in some builds
                // - Common/ : shared assets (Icons/ItemsGenerated)
                // - Client/*, Client/Data/Game/* : client-only assets
                // - Client/Data/Game/Interface/* : UI textures referenced in .ui files
                // - Client/Data/Game/Interface/Common/* : templates resolve relative to their source dir
                val prefixes = listOf(
                    "", "assets/",
                    "Common/", "assets/Common/",
                    "Client/", "assets/Client/",
                    "Client/Data/Game/", "assets/Client/Data/Game/",
                    "Client/Data/Game/Interface/", "assets/Client/Data/Game/Interface/",
                    "Client/Data/Game/Interface/Common/", "assets/Client/Data/Game/Interface/Common/"
                )

                outer@ for (variant in pathVariants) {
                    if (variant.isBlank()) continue
                    for (prefix in prefixes) {
                        val tryPath = "$prefix$variant"
                        val hit = zip.getEntry(tryPath)
                        if (hit != null) {
                            entry = hit
                            matchedZipPath = tryPath
                            break@outer
                        }
                    }
                }
            }

            // If not found in ZIP, try loading from Client folder on disk
            if (entry == null) {
                val clientDir = assetsZipPath.parent?.resolve("Client")
                if (clientDir != null) {
                    // Same prefix ladder as the ZIP search, but rooted at Client/.
                    // Uses the pre-built `pathVariants` (collapsed + @2x) so that
                    // relative references and high-DPI textures both resolve here.
                    val clientSubPrefixes = listOf(
                        "",
                        "Data/Game/",
                        "Data/",
                        "Data/Game/Interface/",
                        "Data/Game/Interface/Common/"
                    )

                    for (variant in pathVariants) {
                        if (variant.isBlank()) continue
                        for (sub in clientSubPrefixes) {
                            val file = clientDir.resolve("$sub$variant").toFile()
                            if (file.exists() && file.canRead()) {
                                try {
                                    val bytes = file.readBytes()
                                    val skiaImage = Image.makeFromEncoded(bytes)
                                    val bitmap = skiaImage.toComposeImageBitmap()

                                    cacheMutex.withLock {
                                        textureCache[normalizedPath] = bitmap
                                    }

                                    return@withContext bitmap
                                } catch (_: Exception) {
                                    // Continue trying other paths
                                }
                            }
                        }
                    }
                }

                LOG.warn("Texture not found: $normalizedPath (tried ZIP + Client folder)")
                failedMutex.withLock { failedPaths.add(normalizedPath) }
                return@withContext null
            }

            val bytes = zip!!.getInputStream(entry).use { it.readBytes() }
            val skiaImage = Image.makeFromEncoded(bytes)
            val bitmap = skiaImage.toComposeImageBitmap()

            // Cache the result
            cacheMutex.withLock {
                textureCache[normalizedPath] = bitmap
            }

            bitmap
        } catch (e: Exception) {
            LOG.warn("Texture load failed: $normalizedPath", e)
            failedMutex.withLock { failedPaths.add(normalizedPath) }
            null
        }
    }

    /**
     * Read raw bytes from a file in the assets ZIP.
     *
     * @param relativePath Path relative to the ZIP root (e.g., "Server/Item/Items/Sword.json")
     * @return The file contents as bytes, or null if not found
     */
    suspend fun readBytes(relativePath: String): ByteArray? = withContext(Dispatchers.IO) {
        val normalizedPath = relativePath.replace('\\', '/')

        try {
            val zip = getOrOpenZip()
            if (zip != null) {
                val entry = zip.getEntry(normalizedPath)
                    ?: zip.getEntry("assets/$normalizedPath")
                if (entry != null) {
                    return@withContext zip.getInputStream(entry).use { it.readBytes() }
                }
            }

            // Fall back to disk (same as loadTexture)
            val clientDir = assetsZipPath.parent?.resolve("Client")
            if (clientDir != null) {
                // Try paths relative to the install root
                val possiblePaths = listOf(
                    assetsZipPath.parent.resolve(normalizedPath),
                    clientDir.resolve(normalizedPath.removePrefix("Client/")),
                    assetsZipPath.parent.resolve(normalizedPath.removePrefix("assets/"))
                )
                for (path in possiblePaths) {
                    val file = path.toFile()
                    if (file.exists() && file.canRead()) {
                        return@withContext file.readBytes()
                    }
                }
            }

            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Read a text file from the assets ZIP.
     *
     * @param relativePath Path relative to the ZIP root
     * @return The file contents as string, or null if not found
     */
    suspend fun readText(relativePath: String): String? {
        return readBytes(relativePath)?.toString(Charsets.UTF_8)
    }

    /**
     * Check if a texture exists in the assets ZIP without loading it.
     *
     * @param relativePath Path relative to the ZIP root
     * @return True if the entry exists
     */
    suspend fun hasTexture(relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val normalizedPath = relativePath.replace('\\', '/')

        try {
            val zip = getOrOpenZip() ?: return@withContext false
            zip.getEntry(normalizedPath) != null || zip.getEntry("assets/$normalizedPath") != null
        } catch (_: Exception) {
            false
        }
    }

    /**
     * List all entries in a directory within the ZIP.
     *
     * @param directoryPath Path to the directory (e.g., "Common/UI/Icons")
     * @return List of entry names in the directory
     */
    suspend fun listDirectory(directoryPath: String): List<String> = withContext(Dispatchers.IO) {
        val normalizedPath = directoryPath.replace('\\', '/').trimEnd('/')

        try {
            val zip = getOrOpenZip() ?: return@withContext emptyList()

            zip.entries().toList()
                .filter { entry ->
                    val name = entry.name
                    name.startsWith("$normalizedPath/") || name.startsWith("assets/$normalizedPath/")
                }
                .map { entry ->
                    entry.name.removePrefix("assets/").removePrefix("$normalizedPath/")
                }
                .filter { it.isNotEmpty() && !it.contains('/') } // Only direct children
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Clear the texture cache.
     */
    suspend fun clearCache() {
        cacheMutex.withLock {
            textureCache.clear()
        }
        failedMutex.withLock {
            failedPaths.clear()
        }
    }

    /**
     * Insert an `@2x` suffix before the file extension.
     * `"Foo.png"` → `"Foo@2x.png"`; `"Foo"` (no extension) → `"Foo@2x"`.
     */
    private fun insertAt2xSuffix(path: String): String {
        val slash = path.lastIndexOf('/')
        val fileStart = slash + 1
        val dot = path.indexOf('.', fileStart)
        return if (dot < 0) "$path@2x"
        else path.substring(0, dot) + "@2x" + path.substring(dot)
    }

    /**
     * Collapse `.` and `..` segments in a path. Leading `..` that would escape
     * the root are dropped (ZIP entries have no notion of "above root").
     * `"Foo/../Common/X.png"` → `"Common/X.png"`.
     */
    private fun collapseRelativeSegments(path: String): String {
        if (!path.contains("./")) return path
        val parts = path.split('/')
        val stack = ArrayDeque<String>()
        for (p in parts) {
            when (p) {
                "", "." -> { /* skip */ }
                ".." -> if (stack.isNotEmpty()) stack.removeLast()
                else -> stack.addLast(p)
            }
        }
        return stack.joinToString("/")
    }

    /**
     * Close the ZIP file and release resources.
     */
    suspend fun close() {
        zipMutex.withLock {
            zipFile?.close()
            zipFile = null
        }
        clearCache()
    }

    /**
     * Resolve a texture path relative to the currently open `.ui` file's
     * directory. Handles `../` segments and `@2x` high-DPI variants.
     *
     * Returns null if [uiFileDirectory] is not set or no matching file exists.
     */
    private fun loadRelativeToUiFile(normalizedPath: String): ImageBitmap? {
        val base = uiFileDirectory ?: return null

        val candidates = linkedSetOf(normalizedPath, insertAt2xSuffix(normalizedPath))
        for (candidate in candidates) {
            try {
                val resolved = base.resolve(candidate).normalize()
                val file = resolved.toFile()
                if (file.exists() && file.canRead()) {
                    val bytes = file.readBytes()
                    val skiaImage = Image.makeFromEncoded(bytes)
                    return skiaImage.toComposeImageBitmap()
                }
            } catch (_: Exception) {
                // Try next candidate
            }
        }
        return null
    }

    /**
     * Try to load a texture from the project's resources/ folder.
     * Returns null if projectResourcesPath is not set or the file is not found.
     */
    private fun loadFromProjectResources(normalizedPath: String): ImageBitmap? {
        val resPath = projectResourcesPath ?: return null
        if (!resPath.toFile().exists()) return null

        // Build @2x variant path
        val at2xPath = if (normalizedPath.contains('.')) {
            val dotIndex = normalizedPath.lastIndexOf('.')
            normalizedPath.substring(0, dotIndex) + "@2x" + normalizedPath.substring(dotIndex)
        } else {
            normalizedPath + "@2x"
        }

        // Try direct path, then Common/ prefix, then @2x variants of each
        val candidates = listOf(
            resPath.resolve(normalizedPath),
            resPath.resolve("Common/$normalizedPath"),
            resPath.resolve(at2xPath),
            resPath.resolve("Common/$at2xPath")
        )

        for (candidate in candidates) {
            val file = candidate.toFile()
            if (file.exists() && file.canRead()) {
                try {
                    val bytes = file.readBytes()
                    val skiaImage = Image.makeFromEncoded(bytes)
                    return skiaImage.toComposeImageBitmap()
                } catch (_: Exception) {
                    // Continue trying other paths
                }
            }
        }
        return null
    }

    /**
     * Get the open ZIP file or open it if not already open.
     */
    private suspend fun getOrOpenZip(): ZipFile? = zipMutex.withLock {
        if (zipFile == null) {
            val file = assetsZipPath.toFile()
            if (!file.exists() || !file.canRead()) {
                return@withLock null
            }

            try {
                zipFile = ZipFile(file)
            } catch (e: Exception) {
                LOG.warn("Failed to open Assets.zip at ${file.path}", e)
                return@withLock null
            }
        }
        zipFile
    }

    companion object {
        private val LOG = Logger.getInstance(AssetLoader::class.java)

        // Supported image extensions
        val SUPPORTED_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "bmp")

        /**
         * Check if a path is a supported image file.
         */
        fun isSupportedImage(path: String): Boolean {
            val extension = path.substringAfterLast('.', "").lowercase()
            return extension in SUPPORTED_EXTENSIONS
        }
    }
}

/**
 * Result of an asset load operation.
 */
sealed class AssetLoadResult {
    data class Success(val bitmap: ImageBitmap) : AssetLoadResult()
    data class NotFound(val path: String) : AssetLoadResult()
    data class Error(val path: String, val message: String) : AssetLoadResult()
    object ZipNotAvailable : AssetLoadResult()
}
