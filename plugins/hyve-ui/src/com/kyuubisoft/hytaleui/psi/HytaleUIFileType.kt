// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.psi

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.psi.tree.IFileElementType
import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUILanguage

/**
 * PSI-side file element type. Distinct from the existing
 * [com.kyuubisoft.hytaleui.KyuubiSoftHytaleUIFileType] (which is the
 * `LanguageFileType` registered for `.ui` extensions) — this one is the
 * PSI tree's root node identifier, consumed by [HytaleUIParserDefinition].
 */
val HYTALE_UI_FILE = IFileElementType("HYTALE_UI_FILE", KyuubiSoftHytaleUILanguage.INSTANCE)
