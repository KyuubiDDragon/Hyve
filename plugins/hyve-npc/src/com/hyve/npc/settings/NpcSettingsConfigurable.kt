package com.hyve.npc.settings

import com.hyve.common.settings.HytaleInstallPath
import com.hyve.npc.extract.NpcRolesExtractTask
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBRadioButton
import com.intellij.util.ui.FormBuilder
import java.awt.FlowLayout
import java.nio.file.Files
import javax.swing.ButtonGroup
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * Settings panel for NPC editor configuration under Tools > Hyve > NPC.
 */
class NpcSettingsConfigurable : SearchableConfigurable {

    companion object {
        const val ID = "hyve.npc.settings"
    }

    private var mainPanel: JPanel? = null
    private var installRadio: JBRadioButton? = null
    private var customRadio: JBRadioButton? = null
    private var customPathField: TextFieldWithBrowseButton? = null
    private var statusLabel: JBLabel? = null

    override fun getId(): String = ID

    override fun getDisplayName(): String = "NPC"

    override fun createComponent(): JComponent {
        val settings = NpcSettings.getInstance()
        val state = settings.state

        installRadio = JBRadioButton("Hytale install directory").apply {
            isSelected = state.rolesMode == RolesMode.HYTALE_INSTALL
        }

        customRadio = JBRadioButton("Custom directory").apply {
            isSelected = state.rolesMode == RolesMode.CUSTOM
        }

        ButtonGroup().apply {
            add(installRadio)
            add(customRadio)
        }

        // Show resolved path for install mode
        val resolvedPath = HytaleInstallPath.npcRolesPath()?.toString() ?: "(not detected)"
        val resolvedLabel = JBLabel(
            "<html><font size='-2' color='gray'>Resolved: $resolvedPath</font></html>"
        )

        customPathField = TextFieldWithBrowseButton().apply {
            text = state.customRolesPath
            isEnabled = state.rolesMode == RolesMode.CUSTOM
            addBrowseFolderListener(
                null,
                FileChooserDescriptorFactory.createSingleFolderDescriptor()
                    .withTitle("Select NPC Roles Directory")
                    .withDescription("Choose the directory containing NPC role JSON files")
            )
        }

        // Enable/disable custom path field based on radio selection
        installRadio!!.addActionListener { customPathField!!.isEnabled = false; updateStatus() }
        customRadio!!.addActionListener { customPathField!!.isEnabled = true; updateStatus() }

        statusLabel = JBLabel()
        updateStatus()

        val buttonsPanel = JPanel(FlowLayout(FlowLayout.LEFT, 5, 0)).apply {
            add(JButton("Extract from Assets.zip").apply {
                addActionListener { extractRoles() }
            })
            add(JButton("Refresh").apply {
                addActionListener { updateStatus() }
            })
        }

        mainPanel = FormBuilder.createFormBuilder()
            .addComponent(JBLabel("<html><b>NPC Roles Directory</b></html>"))
            .addComponent(installRadio!!)
            .addComponent(resolvedLabel)
            .addComponent(customRadio!!)
            .addLabeledComponent("    Path:", customPathField!!)
            .addSeparator()
            .addComponent(statusLabel!!)
            .addComponent(buttonsPanel)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        return mainPanel!!
    }

    private fun updateStatus() {
        val dir = resolveCurrentDirectory()
        if (dir != null && Files.isDirectory(dir)) {
            val count = dir.toFile().walkTopDown()
                .filter { it.isFile && it.extension == "json" }
                .count()
            statusLabel?.text = "<html><font color='#6A8759'>$count NPC files found</font></html>"
        } else {
            statusLabel?.text = "<html><font color='#CC7832'>Roles directory not found</font></html>"
        }
    }

    private fun resolveCurrentDirectory(): java.nio.file.Path? {
        return if (installRadio?.isSelected == true) {
            HytaleInstallPath.npcRolesPath()
        } else {
            val pathStr = customPathField?.text ?: ""
            if (pathStr.isBlank()) null else java.nio.file.Paths.get(pathStr)
        }
    }

    private fun extractRoles() {
        val assetsZip = HytaleInstallPath.assetsZipPath() ?: return
        val targetDir = resolveCurrentDirectory() ?: HytaleInstallPath.npcRolesPath() ?: return

        val project = ProjectManager.getInstance().openProjects.firstOrNull() ?: return
        NpcRolesExtractTask(
            project = project,
            assetsZipPath = assetsZip,
            targetDirectory = targetDir,
            onComplete = { com.intellij.openapi.application.ApplicationManager.getApplication().invokeLater { updateStatus() } }
        ).queue()
    }

    override fun isModified(): Boolean {
        val settings = NpcSettings.getInstance()
        val currentMode = if (installRadio?.isSelected == true) RolesMode.HYTALE_INSTALL else RolesMode.CUSTOM
        if (currentMode != settings.state.rolesMode) return true
        if ((customPathField?.text ?: "") != settings.state.customRolesPath) return true
        return false
    }

    override fun apply() {
        val settings = NpcSettings.getInstance()
        settings.loadState(NpcSettings.State().apply {
            rolesMode = if (installRadio?.isSelected == true) RolesMode.HYTALE_INSTALL else RolesMode.CUSTOM
            customRolesPath = customPathField?.text ?: ""
        })
    }

    override fun reset() {
        val state = NpcSettings.getInstance().state
        installRadio?.isSelected = state.rolesMode == RolesMode.HYTALE_INSTALL
        customRadio?.isSelected = state.rolesMode == RolesMode.CUSTOM
        customPathField?.text = state.customRolesPath
        customPathField?.isEnabled = state.rolesMode == RolesMode.CUSTOM
        updateStatus()
    }
}
