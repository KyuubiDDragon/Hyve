// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.intellij.codeInsight.template.TemplateActionContext
import com.intellij.codeInsight.template.TemplateContextType
import com.kyuubisoft.hytaleui.KyuubiSoftHytaleUIFileType

/**
 * Live-template context for `.ui` files. Registered in plugin.xml so the
 * Editor's live-template engine only expands the Hytale snippets when the
 * caret sits in a `.ui` file. Without a context type the templates would
 * either show up in every language (bad) or in none (also bad).
 *
 * Matches the `HYTALE_UI` ID referenced from
 * `resources/liveTemplates/HytaleUI.xml`.
 */
class HytaleUITemplateContext : TemplateContextType("HYTALE_UI", "Hytale UI") {
    override fun isInContext(templateActionContext: TemplateActionContext): Boolean {
        return templateActionContext.file.fileType == KyuubiSoftHytaleUIFileType
    }
}
