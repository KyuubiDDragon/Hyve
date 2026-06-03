// Copyright 2026 Hyve. All rights reserved.
package com.hyve.common.startup

import com.intellij.ide.ui.LafManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val HYVE_THEME_ID = "Hyve Dark"

/**
 * Counteracts IntelliJ's built-in auto-apply behaviour for `themeProvider`
 * extensions. Whenever a plugin ships a `<themeProvider>`, the platform
 * silently switches the user's theme on first activation
 * (`LafAndEditorColorSchemeDynamicPluginListener`). There is no flag to
 * suppress this, so we detect it post-startup and revert.
 *
 * Previous revisions also prompted the user with a "Would you like to use
 * the KyuubiSoft dark theme?" balloon. That was noisy and got removed —
 * the theme is still installed and selectable via Settings → Appearance,
 * but the user picks it explicitly instead of being asked at every project
 * open.
 */
class HyveThemeRecommendationActivity : ProjectActivity {

    override suspend fun execute(project: Project) {
        val laf = LafManager.getInstance()

        // If our bundled theme is active but the user never chose it, the
        // platform auto-applied it on plugin install. Revert to Darcula
        // (the theme's parent) silently.
        if (laf.currentUIThemeLookAndFeel?.id == HYVE_THEME_ID) {
            val darcula = laf.installedThemes.find { it.id == "Darcula" }
            if (darcula != null) {
                withContext(Dispatchers.EDT) {
                    laf.setCurrentLookAndFeel(darcula, true)
                    laf.updateUI()
                }
            }
        }
    }
}
