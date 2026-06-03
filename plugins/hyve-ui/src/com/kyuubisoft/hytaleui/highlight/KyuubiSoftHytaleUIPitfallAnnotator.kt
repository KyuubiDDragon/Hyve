// Copyright 2026 Hyve. All rights reserved.
package com.kyuubisoft.hytaleui.highlight

import com.kyuubisoft.hytaleui.parser.HytalePitfallChecker
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiFile

/**
 * Brings the [HytalePitfallChecker] catalogue into the IntelliJ editor as
 * squiggly underlines + Problems-panel entries + intention quick-fixes.
 *
 * Hyve does not (yet) register a `ParserDefinition` for `.ui`, so we can't
 * annotate via PSI. `ExternalAnnotator` is the right fit: it gets the raw
 * `PsiFile` text, runs the checker off the EDT, then hops back to apply.
 */
class KyuubiSoftHytaleUIPitfallAnnotator : ExternalAnnotator<String, List<HytalePitfallChecker.PitfallIssue>>() {

    override fun collectInformation(file: PsiFile, editor: Editor, hasErrors: Boolean): String =
        file.text

    override fun collectInformation(file: PsiFile): String = file.text

    override fun doAnnotate(collectedInfo: String?): List<HytalePitfallChecker.PitfallIssue> {
        val source = collectedInfo ?: return emptyList()
        return HytalePitfallChecker.check(source)
    }

    override fun apply(file: PsiFile, annotationResult: List<HytalePitfallChecker.PitfallIssue>, holder: AnnotationHolder) {
        val docLength = file.textLength
        for (issue in annotationResult) {
            val start = issue.startOffset.coerceIn(0, docLength)
            val end = issue.endOffset.coerceIn(start, docLength)
            val severity = when (issue.severity) {
                HytalePitfallChecker.Severity.ERROR -> HighlightSeverity.ERROR
                HytalePitfallChecker.Severity.WARNING -> HighlightSeverity.WARNING
                HytalePitfallChecker.Severity.INFO -> HighlightSeverity.WEAK_WARNING
            }
            holder.newAnnotation(severity, issue.message)
                .range(TextRange(start, end))
                .needsUpdateOnTyping(true)
                .create()
        }
    }
}
