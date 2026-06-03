// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.components.dialogs

import androidx.compose.runtime.mutableStateListOf

/**
 * Shared state for the asset / texture / item picker dialogs:
 *  - Recent — most-recently-picked, deduped + capped at [MAX_RECENT]
 *  - Favorites — user-toggled, unlimited
 *
 * Per-picker-kind ([Kind]) so the user's "favourite icons" don't show up
 * when they open the texture picker. Process-wide singleton so picks
 * persist across dialogs/files within the same IDE session.
 */
object AssetPickerSharedState {
    private const val MAX_RECENT = 16

    enum class Kind { ASSET, TEXTURE, ITEM }

    private val recents = mutableMapOf(
        Kind.ASSET to mutableStateListOf<String>(),
        Kind.TEXTURE to mutableStateListOf<String>(),
        Kind.ITEM to mutableStateListOf<String>(),
    )
    private val favorites = mutableMapOf(
        Kind.ASSET to mutableStateListOf<String>(),
        Kind.TEXTURE to mutableStateListOf<String>(),
        Kind.ITEM to mutableStateListOf<String>(),
    )

    fun recent(kind: Kind): List<String> = recents.getValue(kind)
    fun favorites(kind: Kind): List<String> = favorites.getValue(kind)

    fun pushRecent(kind: Kind, value: String) {
        val v = value.trim()
        if (v.isEmpty()) return
        val list = recents.getValue(kind)
        list.removeAll { it.equals(v, ignoreCase = true) }
        list.add(0, v)
        while (list.size > MAX_RECENT) list.removeAt(list.size - 1)
    }

    fun toggleFavorite(kind: Kind, value: String) {
        val v = value.trim()
        if (v.isEmpty()) return
        val list = favorites.getValue(kind)
        val existing = list.indexOfFirst { it.equals(v, ignoreCase = true) }
        if (existing >= 0) list.removeAt(existing) else list.add(0, v)
    }

    fun isFavorite(kind: Kind, value: String): Boolean =
        favorites.getValue(kind).any { it.equals(value.trim(), ignoreCase = true) }

    /** Test-only — also useful when the user signs out of a session. */
    fun clear() {
        recents.values.forEach { it.clear() }
        favorites.values.forEach { it.clear() }
    }
}

/** UI tab identifiers shared by every picker dialog. */
enum class AssetPickerTab(val label: String) {
    PROJECT("Project"),
    HYTALE("Hytale"),
    RECENT("Recent"),
    FAVORITES("Favorites"),
}
