// Copyright 2026 Hyve. All rights reserved.
package com.hyve.ui

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

/**
 * File type for Hytale .ui files.
 *
 * Extension-based matching is handled by the `extensions="ui"` attribute
 * in the `<fileType>` XML registration (hyve-ui.xml). No need for
 * FileTypeIdentifiableByVirtualFile — that causes conflicts when other
 * plugins also claim the .ui extension.
 */
object HyveUIFileType : LanguageFileType(HyveUILanguage.INSTANCE) {

    override fun getName(): String = "Hytale UI"

    override fun getDescription(): String = "Hytale UI file"

    override fun getDefaultExtension(): String = "ui"

    override fun getIcon(): Icon = IconLoader.getIcon("/icons/ui_file.svg", HyveUIFileType::class.java)
}
