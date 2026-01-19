package com.example.notes

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

/**
 * Factory for creating the Notes tool window.
 * Implements DumbAware to ensure the tool window is available even during indexing.
 */
class NotesToolWindowFactory : ToolWindowFactory, DumbAware {

    /**
     * Tool window should always be available, regardless of project state.
     */
    override fun shouldBeAvailable(project: Project): Boolean = true

    /**
     * Create the tool window content.
     */
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val notesPanel = NotesPanel(project)
        val content = ContentFactory.getInstance().createContent(
            notesPanel.getComponent(),
            null,
            false
        )
        toolWindow.contentManager.addContent(content)
    }
}
