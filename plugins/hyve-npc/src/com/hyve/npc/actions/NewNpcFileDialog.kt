package com.hyve.npc.actions

import com.hyve.npc.model.RoleType
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import javax.swing.JComponent

/**
 * Dialog for creating a new NPC role file.
 * Prompts for file name and role type.
 */
class NewNpcFileDialog(project: Project) : DialogWrapper(project) {

    private val nameField = JBTextField("NewRole")
    private val typeCombo = ComboBox(arrayOf(
        "Variant",
        "Abstract Template",
        "Generic Template",
        "Component"
    ))

    init {
        title = "New NPC Role File"
        init()
    }

    override fun createCenterPanel(): JComponent {
        return FormBuilder.createFormBuilder()
            .addLabeledComponent("File name:", nameField)
            .addLabeledComponent("Role type:", typeCombo)
            .panel
    }

    override fun getPreferredFocusedComponent(): JComponent = nameField

    val fileName: String
        get() {
            val name = nameField.text.trim()
            return if (name.endsWith(".json", ignoreCase = true)) name else "$name.json"
        }

    val roleType: RoleType
        get() = when (typeCombo.selectedIndex) {
            0 -> RoleType.VARIANT
            1 -> RoleType.ABSTRACT
            2 -> RoleType.GENERIC
            3 -> RoleType.COMPONENT
            else -> RoleType.VARIANT
        }
}
