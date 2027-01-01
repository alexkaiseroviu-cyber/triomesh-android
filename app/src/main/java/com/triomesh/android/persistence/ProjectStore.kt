package com.triomesh.android.persistence

import com.triomesh.android.model.ProjectCodec
import com.triomesh.android.model.ProjectFormatException
import com.triomesh.android.model.SceneDocument
import java.io.File
import java.io.IOException

/**
 * Autosave store for the current workspace. Writes are atomic so an interrupted
 * save can never leave a truncated project behind.
 */
class ProjectStore(private val directory: File) {

    private val projectFile = File(directory, FILE_NAME)

    val path: String get() = projectFile.absolutePath

    /** Returns the stored document, or null when nothing has been saved yet. */
    @Throws(IOException::class, ProjectFormatException::class)
    fun load(): SceneDocument? {
        if (!projectFile.isFile) return null
        val raw = projectFile.readText()
        if (raw.isBlank()) throw ProjectFormatException("Project file is empty")
        return ProjectCodec.decode(raw)
    }

    @Throws(IOException::class)
    fun save(document: SceneDocument) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Could not create project directory ${directory.absolutePath}")
        }
        val temporary = File(directory, "$FILE_NAME.tmp")
        try {
            val bytes = ProjectCodec.encode(document).toByteArray(Charsets.UTF_8)
            temporary.outputStream().use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
        } catch (error: IOException) {
            temporary.delete()
            throw error
        }
        if (!temporary.renameTo(projectFile)) {
            // POSIX rename on app-private storage atomically replaces an existing file.
            // The backup path is only used when the platform refuses replacement.
            val backup = File(directory, "$FILE_NAME.bak")
            if (projectFile.exists() && !projectFile.renameTo(backup)) {
                temporary.delete()
                throw IOException("Could not preserve ${projectFile.absolutePath}")
            }
            if (!temporary.renameTo(projectFile)) {
                if (backup.exists()) backup.renameTo(projectFile)
                temporary.delete()
                throw IOException("Could not commit ${projectFile.absolutePath}")
            }
            backup.delete()
        }
    }

    private companion object {
        const val FILE_NAME = "workspace.triomesh"
    }
}
