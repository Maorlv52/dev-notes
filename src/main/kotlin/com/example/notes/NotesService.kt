package com.example.notes

import com.intellij.ide.scratch.ScratchFileService
import com.intellij.ide.scratch.ScratchRootType
import com.intellij.lang.Language
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.runWriteAction
import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile

enum class NoteType(val extension: String, val languageId: String) {
    PLAIN_TEXT("txt", "TEXT"),
    MARKDOWN("md", "Markdown")
}

/**
 * Application-level service for managing Notes as scratch files.
 * Uses JetBrains ScratchFileService as the backend - no custom storage.
 */
@Service(Service.Level.APP)
class NotesService {

    private val listeners = mutableListOf<() -> Unit>()

    /**
     * Get all txt and md scratch files, sorted alphabetically by name.
     */
    fun getAllNotes(): List<VirtualFile> {
        val scratchRoot = ScratchFileService.getInstance()
            .getRootPath(ScratchRootType.getInstance())
            ?: return emptyList()

        val rootDir = LocalFileSystem.getInstance()
            .refreshAndFindFileByPath(scratchRoot)
            ?: return emptyList()

        return rootDir.children
            .filter { file ->
                file.isValid && !file.isDirectory &&
                    (file.extension.equals("md", ignoreCase = true) ||
                     file.extension.equals("txt", ignoreCase = true))
            }
            .sortedBy { it.nameWithoutExtension.lowercase() }
    }

    /**
     * Create a new scratch file with the given title and type.
     * Returns the created VirtualFile or null if creation failed.
     */
    fun createNote(project: Project, title: String, noteType: NoteType): VirtualFile? {
        val sanitizedTitle = sanitizeFilename(title)
        if (sanitizedTitle.isBlank()) return null

        val fileName = "$sanitizedTitle.${noteType.extension}"

        // Check if file already exists with same name (any extension)
        val existing = getAllNotes().find {
            it.nameWithoutExtension.equals(sanitizedTitle, ignoreCase = true)
        }
        if (existing != null) return null

        val language = Language.findLanguageByID(noteType.languageId)
            ?: Language.ANY

        val file = ScratchRootType.getInstance().createScratchFile(
            project,
            fileName,
            language,
            ""
        )

        if (file != null) {
            notifyListeners()
        }
        return file
    }

    /**
     * Delete a note (scratch file).
     */
    fun deleteNote(note: VirtualFile): Boolean {
        return try {
            runWriteAction {
                note.delete(this)
            }
            notifyListeners()
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Rename a note (scratch file). Preserves the original file extension.
     * Returns the renamed VirtualFile or null if rename failed.
     */
    fun renameNote(note: VirtualFile, newTitle: String): VirtualFile? {
        val sanitizedTitle = sanitizeFilename(newTitle)
        if (sanitizedTitle.isBlank()) return null

        val extension = note.extension ?: "txt"
        val newFileName = "$sanitizedTitle.$extension"

        // Check if a file with the new name already exists
        val existing = getAllNotes().find {
            it.nameWithoutExtension.equals(sanitizedTitle, ignoreCase = true) && it != note
        }
        if (existing != null) return null

        return try {
            runWriteAction {
                note.rename(this, newFileName)
            }
            notifyListeners()
            note
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Get note title from VirtualFile (filename without extension).
     */
    fun getNoteTitle(note: VirtualFile): String = note.nameWithoutExtension

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyListeners() {
        listeners.forEach { it.invoke() }
    }

    private fun sanitizeFilename(name: String): String {
        return name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
    }

    companion object {
        fun getInstance(): NotesService {
            return ApplicationManager.getApplication().getService(NotesService::class.java)
        }
    }
}
