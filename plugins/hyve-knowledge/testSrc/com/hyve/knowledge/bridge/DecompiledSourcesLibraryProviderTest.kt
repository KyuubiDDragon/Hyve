// Copyright 2026 Hyve. All rights reserved.
package com.hyve.knowledge.bridge

import org.junit.Assert.*
import org.junit.Test

class DecompiledSourcesLibraryProviderTest {

    @Test
    fun `presentationName includes version slug when set`() {
        val name = DecompiledSourcesLibraryProvider.presentationName(
            activeVersion = "pre-release-0.4.2-abc1234",
            customPath = "",
        )
        assertEquals("Hytale Decompiled Sources (pre-release-0.4.2-abc1234)", name)
    }

    @Test
    fun `presentationName omits version for legacy unversioned`() {
        val name = DecompiledSourcesLibraryProvider.presentationName(
            activeVersion = "",
            customPath = "",
        )
        assertEquals("Hytale Decompiled Sources", name)
    }

    @Test
    fun `presentationName omits version when custom path is set`() {
        val name = DecompiledSourcesLibraryProvider.presentationName(
            activeVersion = "pre-release-0.4.2-abc1234",
            customPath = "/custom/path",
        )
        assertEquals("Hytale Decompiled Sources", name)
    }
}
