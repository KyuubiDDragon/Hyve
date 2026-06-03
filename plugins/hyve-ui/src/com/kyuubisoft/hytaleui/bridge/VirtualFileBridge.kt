// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.bridge

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.vfs.VirtualFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

/**
 * Bridge between IntelliJ VirtualFile and file operations.
 *
 * Provides thread-safe read/write operations that integrate properly
 * with IntelliJ's virtual file system.
 */
object VirtualFileBridge {

    /**
     * Read file content synchronously (must be called on appropriate thread).
     *
     * VFS reads must run inside a Read Action — otherwise IntelliJ throws
     * `IndexNotReadyException` (or worse, returns a half-built byte array)
     * when the indexer is still warming up after IDE startup. We wrap the
     * call in `runReadAction` so this is safe to call from a pooled-thread
     * `executeOnPooledThread` block. ReadAction is reentrant — calling it
     * from inside another already-held read action is a cheap no-op.
     */
    fun readContentSync(file: VirtualFile): String {
        return ApplicationManager.getApplication().runReadAction<String> {
            String(file.contentsToByteArray(), StandardCharsets.UTF_8)
        }
    }

    /**
     * Read file content asynchronously using coroutines.
     */
    suspend fun readContent(file: VirtualFile): String = readAction {
        String(file.contentsToByteArray(), StandardCharsets.UTF_8)
    }

    /**
     * Write content to file asynchronously.
     */
    suspend fun writeContent(file: VirtualFile, content: String) {
        withContext(Dispatchers.EDT) {
            ApplicationManager.getApplication().runWriteAction {
                file.setBinaryContent(content.toByteArray(StandardCharsets.UTF_8))
            }
        }
    }

    /**
     * Write content to file synchronously (must be called from write action).
     */
    fun writeContentSync(file: VirtualFile, content: String) {
        ApplicationManager.getApplication().runWriteAction {
            file.setBinaryContent(content.toByteArray(StandardCharsets.UTF_8))
        }
    }

    /**
     * Get the file's parent directory path.
     */
    fun getParentPath(file: VirtualFile): String? {
        return file.parent?.path
    }

    /**
     * Check if file exists and is valid.
     */
    fun isValid(file: VirtualFile): Boolean {
        return file.isValid && file.exists()
    }
}
