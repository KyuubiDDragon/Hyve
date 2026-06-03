// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui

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
object KyuubiSoftHytaleUIFileType : LanguageFileType(KyuubiSoftHytaleUILanguage.INSTANCE) {

    // Cache the icon at class-load time. `IconLoader.getIcon` is internally
    // lazy but the file-type's `getIcon()` is called every time the IDE
    // refreshes a Project-View row; binding once avoids the repeated lookup.
    private val ICON: Icon = IconLoader.getIcon("/icons/ui_file.svg", KyuubiSoftHytaleUIFileType::class.java)

    override fun getName(): String = "Hytale UI"

    override fun getDescription(): String = "Hytale UI file"

    override fun getDefaultExtension(): String = "ui"

    override fun getIcon(): Icon = ICON
}
