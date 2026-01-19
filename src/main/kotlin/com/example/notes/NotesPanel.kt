package com.example.notes

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.*
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBRadioButton
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextField
import java.awt.BorderLayout
import java.awt.event.KeyAdapter
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*

/**
 * Notes tool window panel - a lightweight navigator for Markdown scratch files.
 * Clicking a note opens it in the main IDE editor.
 */
class NotesPanel(private val project: Project) : Disposable {

    private val notesService = NotesService.getInstance()
    private val mainPanel: SimpleToolWindowPanel
    private val notesList: JBList<VirtualFile>
    private val notesListModel: DefaultListModel<VirtualFile>

    private val notesChangeListener: () -> Unit = {
        ApplicationManager.getApplication().invokeLater {
            refreshNotesList()
        }
    }

    init {
        mainPanel = SimpleToolWindowPanel(true, true)

        // Create the notes list
        notesListModel = DefaultListModel()
        notesList = JBList(notesListModel)
        notesList.selectionMode = ListSelectionModel.SINGLE_SELECTION
        notesList.cellRenderer = NotesListCellRenderer()

        // Double-click to open note in editor
        notesList.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) {
                    val selectedNote = notesList.selectedValue
                    if (selectedNote != null) {
                        openNoteInEditor(selectedNote)
                    }
                }
            }
        })

        // Enter key to open note
        notesList.addKeyListener(object : KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if (e.keyCode == KeyEvent.VK_ENTER) {
                    val selectedNote = notesList.selectedValue
                    if (selectedNote != null) {
                        openNoteInEditor(selectedNote)
                    }
                }
            }
        })

        // Layout: toolbar at top, list fills the rest
        val contentPanel = JPanel(BorderLayout())
        contentPanel.add(createToolbar(), BorderLayout.NORTH)
        contentPanel.add(JBScrollPane(notesList), BorderLayout.CENTER)

        mainPanel.setContent(contentPanel)

        // Load initial notes
        refreshNotesList()

        // Register for notes changes
        notesService.addListener(notesChangeListener)

        Disposer.register(this) {
            notesService.removeListener(notesChangeListener)
        }
    }

    private fun createToolbar(): JComponent {
        val actionGroup = DefaultActionGroup().apply {
            add(AddNoteAction())
            add(DeleteNoteAction())
            add(RenameNoteAction())
            addSeparator()
            add(RefreshAction())
        }

        val toolbar = ActionManager.getInstance()
            .createActionToolbar("NotesToolbar", actionGroup, true)
        toolbar.targetComponent = mainPanel
        return toolbar.component
    }

    private fun openNoteInEditor(note: VirtualFile) {
        if (note.isValid) {
            FileEditorManager.getInstance(project).openFile(note, true)
        }
    }

    private fun refreshNotesList() {
        val selectedPath = notesList.selectedValue?.path
        notesListModel.clear()
        notesService.getAllNotes().forEach { notesListModel.addElement(it) }

        // Restore selection if the note still exists
        if (selectedPath != null) {
            for (i in 0 until notesListModel.size()) {
                if (notesListModel.getElementAt(i).path == selectedPath) {
                    notesList.selectedIndex = i
                    break
                }
            }
        }
    }

    fun getComponent(): JComponent = mainPanel

    override fun dispose() {
        // Nothing to dispose
    }

    // ===== Actions =====

    private inner class AddNoteAction : AnAction("Add Note", "Create a new note", AllIcons.General.Add) {
        override fun actionPerformed(e: AnActionEvent) {
            val dialog = NewNoteDialog(project)
            if (dialog.showAndGet()) {
                val title = dialog.noteTitle
                val noteType = dialog.noteType
                if (!title.isNullOrBlank() && noteType != null) {
                    val note = notesService.createNote(project, title, noteType)
                    if (note != null) {
                        refreshNotesList()
                        // Select and open the new note
                        for (i in 0 until notesListModel.size()) {
                            if (notesListModel.getElementAt(i).path == note.path) {
                                notesList.selectedIndex = i
                                openNoteInEditor(note)
                                break
                            }
                        }
                    } else {
                        Messages.showErrorDialog(
                            project,
                            "A note with this title already exists.",
                            "Cannot Create Note"
                        )
                    }
                }
            }
        }
    }

    private class NewNoteDialog(project: Project) : DialogWrapper(project) {
        private val titleField = JBTextField()
        private val txtRadio = JBRadioButton("Plain Text (.txt)")
        private val mdRadio = JBRadioButton("Markdown (.md)")
        private val buttonGroup = ButtonGroup()

        val noteTitle: String? get() = titleField.text?.trim()?.takeIf { it.isNotBlank() }
        val noteType: NoteType? get() = when {
            txtRadio.isSelected -> NoteType.PLAIN_TEXT
            mdRadio.isSelected -> NoteType.MARKDOWN
            else -> null
        }

        init {
            title = "New Note"
            setOKButtonText("Create")
            buttonGroup.add(txtRadio)
            buttonGroup.add(mdRadio)

            // Update OK button state when selection or text changes
            val updateOkAction = {
                isOKActionEnabled = noteType != null && !noteTitle.isNullOrBlank()
            }
            txtRadio.addActionListener { updateOkAction() }
            mdRadio.addActionListener { updateOkAction() }
            titleField.document.addDocumentListener(object : javax.swing.event.DocumentListener {
                override fun insertUpdate(e: javax.swing.event.DocumentEvent?) = updateOkAction()
                override fun removeUpdate(e: javax.swing.event.DocumentEvent?) = updateOkAction()
                override fun changedUpdate(e: javax.swing.event.DocumentEvent?) = updateOkAction()
            })

            init()
            isOKActionEnabled = false
        }

        override fun createCenterPanel(): JComponent {
            val panel = JPanel()
            panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
            panel.border = BorderFactory.createEmptyBorder(10, 10, 10, 10)

            val typeLabel = JLabel("What type of note do you want to create?")
            typeLabel.alignmentX = JComponent.LEFT_ALIGNMENT
            panel.add(typeLabel)
            panel.add(Box.createVerticalStrut(8))

            txtRadio.alignmentX = JComponent.LEFT_ALIGNMENT
            mdRadio.alignmentX = JComponent.LEFT_ALIGNMENT
            panel.add(txtRadio)
            panel.add(mdRadio)
            panel.add(Box.createVerticalStrut(16))

            val titleLabel = JLabel("Note title:")
            titleLabel.alignmentX = JComponent.LEFT_ALIGNMENT
            panel.add(titleLabel)
            panel.add(Box.createVerticalStrut(4))

            titleField.alignmentX = JComponent.LEFT_ALIGNMENT
            titleField.maximumSize = java.awt.Dimension(Int.MAX_VALUE, titleField.preferredSize.height)
            panel.add(titleField)

            return panel
        }

        override fun getPreferredFocusedComponent(): JComponent = titleField
    }

    private inner class DeleteNoteAction : AnAction("Delete Note", "Delete the selected note", AllIcons.General.Remove) {
        override fun actionPerformed(e: AnActionEvent) {
            val selectedNote = notesList.selectedValue ?: return
            val confirm = Messages.showYesNoDialog(
                project,
                "Are you sure you want to delete '${notesService.getNoteTitle(selectedNote)}'?",
                "Delete Note",
                Messages.getQuestionIcon()
            )
            if (confirm == Messages.YES) {
                // Close the file if it's open in editor
                if (selectedNote.isValid) {
                    FileEditorManager.getInstance(project).closeFile(selectedNote)
                }
                notesService.deleteNote(selectedNote)
                refreshNotesList()
            }
        }

        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = notesList.selectedValue != null
        }

        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
    }

    private inner class RenameNoteAction : AnAction("Rename Note", "Rename the selected note", AllIcons.Actions.Edit) {
        override fun actionPerformed(e: AnActionEvent) {
            val selectedNote = notesList.selectedValue ?: return
            val currentTitle = notesService.getNoteTitle(selectedNote)
            val newTitle = Messages.showInputDialog(
                project,
                "Enter new title:",
                "Rename Note",
                null,
                currentTitle,
                null
            )
            if (!newTitle.isNullOrBlank() && newTitle != currentTitle) {
                // Close the old file if open
                if (selectedNote.isValid) {
                    FileEditorManager.getInstance(project).closeFile(selectedNote)
                }

                val renamedNote = notesService.renameNote(selectedNote, newTitle)
                if (renamedNote != null) {
                    refreshNotesList()
                    // Open the renamed file
                    openNoteInEditor(renamedNote)
                } else {
                    Messages.showErrorDialog(
                        project,
                        "A note with this title already exists.",
                        "Cannot Rename Note"
                    )
                }
            }
        }

        override fun update(e: AnActionEvent) {
            e.presentation.isEnabled = notesList.selectedValue != null
        }

        override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.EDT
    }

    private inner class RefreshAction : AnAction("Refresh", "Refresh notes list", AllIcons.Actions.Refresh) {
        override fun actionPerformed(e: AnActionEvent) {
            refreshNotesList()
        }
    }

    /**
     * Cell renderer that displays the note title with appropriate file type icon.
     */
    private inner class NotesListCellRenderer : DefaultListCellRenderer() {
        override fun getListCellRendererComponent(
            list: JList<*>?,
            value: Any?,
            index: Int,
            isSelected: Boolean,
            cellHasFocus: Boolean
        ): java.awt.Component {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)
            if (value is VirtualFile) {
                text = notesService.getNoteTitle(value)
                icon = when {
                    value.extension.equals("md", ignoreCase = true) -> AllIcons.FileTypes.Manifest
                    else -> AllIcons.FileTypes.Text
                }
            }
            return this
        }
    }
}
