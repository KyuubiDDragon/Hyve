// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.composer.codegen

import com.kyuubisoft.hytaleui.composer.model.ElementDefinition
import com.kyuubisoft.hytaleui.composer.model.FillMode
import com.kyuubisoft.hytaleui.composer.model.applyTo
import com.kyuubisoft.hytaleui.core.domain.UIDocument
import com.kyuubisoft.hytaleui.core.domain.elements.UIElement
import com.kyuubisoft.hytaleui.core.domain.properties.PropertyMap
import com.kyuubisoft.hytaleui.core.id.ElementId
import com.kyuubisoft.hytaleui.core.id.ElementType
import com.kyuubisoft.hytaleui.core.result.Result
import com.kyuubisoft.hytaleui.exporter.UIExporter

/**
 * Bridge between the Composer's [ElementDefinition] slot-model and the
 * core [UIExporter] document-model. Lets the Composer preview render the
 * exact bytes the file save would write, instead of running through a
 * second, drift-prone formatter ([CodeGenerator]).
 *
 * Flow:
 *  1. Build a skeleton [UIElement] from the slot type/id.
 *  2. Apply the slot values via [applyTo] — same code path the editor
 *     uses to commit Composer edits back to the canvas, so the preview
 *     and the canvas can never disagree.
 *  3. Wrap into a tiny [UIDocument] (imports lifted from `$alias`
 *     references, no styles, no comments) and run through [UIExporter].
 *
 * Falls back to [CodeGenerator.generateUiCode] when [UIExporter] fails —
 * this happens for unfinished slots whose values don't yet parse cleanly
 * (e.g., half-typed numbers); the legacy generator is more permissive.
 */
object ComposerCodeBridge {
    private val exporter = UIExporter()

    fun preview(element: ElementDefinition): String {
        val skeleton = UIElement(
            type = ElementType(element.type.value),
            id = if (element.id.isNotBlank()) ElementId(element.id) else null,
            properties = PropertyMap.empty(),
        )
        val withProps = element.applyTo(skeleton)
        val imports = collectImports(element)
        val doc = UIDocument(
            imports = imports,
            styles = emptyMap(),
            root = withProps,
        )
        val result = exporter.export(doc)
        return when (result) {
            is Result.Success -> result.value
            is Result.Failure -> CodeGenerator.generateUiCode(element)
        }
    }

    /**
     * Pull `$alias` references out of slot values so the exported preview
     * lists them as import declarations — matches what the file save would
     * do once those imports are present in the document.
     */
    private fun collectImports(element: ElementDefinition): Map<com.kyuubisoft.hytaleui.core.id.ImportAlias, String> {
        val out = LinkedHashMap<com.kyuubisoft.hytaleui.core.id.ImportAlias, String>()
        for (slot in element.slots) {
            if (slot.fillMode != FillMode.IMPORT) continue
            val value = slot.value.trim()
            if (!value.startsWith("$")) continue
            val dot = value.indexOf('.')
            val alias = if (dot > 0) value.substring(1, dot) else value.substring(1)
            if (alias.isBlank()) continue
            out.putIfAbsent(com.kyuubisoft.hytaleui.core.id.ImportAlias(alias), "$alias.ui")
        }
        return out
    }
}
