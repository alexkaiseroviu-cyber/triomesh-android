package com.triomesh.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.triomesh.android.engine.TriomeshEngine
import com.triomesh.android.model.ProjectFormatException
import com.triomesh.android.model.SceneDocument
import com.triomesh.android.model.SceneObject
import com.triomesh.android.model.Vec3
import com.triomesh.android.persistence.ProjectStore
import com.triomesh.android.viewport.RenderObject
import com.triomesh.android.viewport.SceneFrame
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlin.math.max

/**
 * Editing state for the Android workspace.
 *
 * The document is the source of truth; the native engine is mirrored from it so
 * a restore, an undo, or a failed engine call can never leave the two out of
 * step.
 */
class StudioState private constructor(private val store: ProjectStore?) : AutoCloseable {

    var engine: TriomeshEngine? = TriomeshEngine.create()
        private set

    var document by mutableStateOf(SceneDocument())
        private set

    var selectedId by mutableStateOf<String?>(null)
        private set

    var status by mutableStateOf("")
        private set

    private var generation = 0
    private val engineIds = HashMap<String, Long>()
    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var pendingTransform: Snapshot? = null
    private var restoreFailed = false

    val engineAvailable: Boolean get() = engine != null
    val objectCount: Int get() = document.objects.size
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val abiVersion: Int get() = TriomeshEngine.abiVersion()

    init {
        restore()
    }

    fun selected(): SceneObject? = document.objects.firstOrNull { it.id == selectedId }

    fun select(objectId: String?) {
        if (objectId != null && document.objects.none { it.id == objectId }) return
        if (selectedId == objectId) return
        selectedId = objectId
        document = document.copy(selectedObjectId = objectId)
        generation++
    }

    fun addPrimitive(kind: TriomeshEngine.PrimitiveKind) {
        if (document.objects.size >= SceneDocument.MAX_OBJECTS) {
            status = "Object limit of ${SceneDocument.MAX_OBJECTS} reached"
            return
        }
        val ordinal = document.objects.count { it.kind == kind } + 1
        val sceneObject = SceneObject(
            id = UUID.randomUUID().toString(),
            name = "${kind.label} $ordinal",
            kind = kind,
            position = defaultPosition(document.objects.size)
        )
        commit(document.objects + sceneObject, sceneObject.id)
        status = "Added ${sceneObject.name}"
    }

    fun deleteSelected() {
        val target = selected() ?: run {
            status = "Select an object to delete"
            return
        }
        val remaining = document.objects.filterNot { it.id == target.id }
        val nextSelection = remaining.firstOrNull()?.id
        commit(remaining, nextSelection)
        status = "Deleted ${target.name}"
    }

    fun renameSelected(name: String) {
        val target = selected() ?: return
        val trimmed = name.take(80)
        if (trimmed == target.name) return
        document = document.copy(
            objects = document.objects.map {
                if (it.id == target.id) it.copy(name = trimmed) else it
            },
            modifiedAt = Instant.now().toString()
        )
        generation++
    }

    fun setPosition(axis: Int, value: Float) {
        val target = selected() ?: return
        if (!value.isFinite()) return
        beginTransform()
        val position = when (axis) {
            0 -> target.position.copy(x = value)
            1 -> target.position.copy(y = value)
            else -> target.position.copy(z = value)
        }
        updateObject(target.copy(position = position))
    }

    fun setUniformScale(value: Float) {
        val target = selected() ?: return
        if (!value.isFinite()) return
        beginTransform()
        val clamped = value.coerceIn(SceneObject.MIN_SCALE, 4f)
        updateObject(target.copy(scale = Vec3(clamped, clamped, clamped)))
    }

    fun toggleVisibility() {
        val target = selected() ?: return
        val next = document.objects.map {
            if (it.id == target.id) it.copy(visible = !it.visible) else it
        }
        commit(next, target.id)
        status = if (target.visible) "Hid ${target.name}" else "Showed ${target.name}"
    }

    /** Records one undo entry for a slider drag that is in progress. */
    fun beginTransform() {
        if (pendingTransform == null) {
            pendingTransform = Snapshot(document.objects, selectedId)
        }
    }

    /** Closes a slider drag, publishing the single undo entry it produced. */
    fun commitTransform() {
        val snapshot = pendingTransform ?: return
        pendingTransform = null
        if (snapshot.objects == document.objects) return
        pushUndo(snapshot)
    }

    fun undo() {
        commitTransform()
        val snapshot = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(Snapshot(document.objects, selectedId))
        restoreSnapshot(snapshot)
        status = "Undo"
    }

    fun redo() {
        commitTransform()
        val snapshot = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(Snapshot(document.objects, selectedId))
        restoreSnapshot(snapshot)
        status = "Redo"
    }

    fun renderFrame(): SceneFrame {
        val objects = document.objects
            .filter { it.visible }
            .map { sceneObject ->
                RenderObject(
                    id = sceneObject.id,
                    kind = sceneObject.kind,
                    position = sceneObject.position,
                    rotation = sceneObject.rotation,
                    uniformScale = max(sceneObject.uniformScale, SceneObject.MIN_SCALE),
                    colorRgb = parseColor(sceneObject.color),
                    selected = sceneObject.id == selectedId
                )
            }
        return SceneFrame(generation, objects)
    }

    fun saveNow() {
        val store = store ?: return
        try {
            val snapshot = document.copy(
                selectedObjectId = selectedId,
                modifiedAt = Instant.now().toString()
            )
            store.save(snapshot)
            document = snapshot
            restoreFailed = false
            status = "Saved"
        } catch (error: IOException) {
            status = "Save failed: ${error.message}"
        }
    }

    fun saveForLifecycle() {
        if (restoreFailed) return
        saveNow()
    }

    override fun close() {
        saveForLifecycle()
        engine?.close()
        engine = null
    }

    private fun restore() {
        val loaded = try {
            store?.load()
        } catch (error: ProjectFormatException) {
            restoreFailed = true
            status = "Saved project could not be read: ${error.message}"
            null
        } catch (error: IOException) {
            restoreFailed = true
            status = "Saved project could not be read: ${error.message}"
            null
        }

        if (loaded != null) {
            document = loaded
            selectedId = loaded.selectedObjectId ?: loaded.objects.firstOrNull()?.id
            syncEngine()
            status = "Restored ${loaded.objects.size} object(s)"
            return
        }
        if (restoreFailed) return
        seedDefaultScene()
    }

    private fun seedDefaultScene() {
        val starter = SceneObject(
            id = UUID.randomUUID().toString(),
            name = "Cube 1",
            kind = TriomeshEngine.PrimitiveKind.BOX,
            position = Vec3(0f, 0.9f, 0f)
        )
        document = SceneDocument(
            name = "Untitled Project",
            selectedObjectId = starter.id,
            modifiedAt = Instant.now().toString(),
            objects = listOf(starter)
        )
        selectedId = starter.id
        syncEngine()
        status = if (engine == null) "Native engine unavailable" else "New workspace"
    }

    private fun commit(next: List<SceneObject>, nextSelection: String?) {
        commitTransform()
        pushUndo(Snapshot(document.objects, selectedId))
        document = document.copy(
            objects = next,
            selectedObjectId = nextSelection,
            modifiedAt = Instant.now().toString()
        )
        selectedId = nextSelection
        syncEngine()
        generation++
    }

    private fun updateObject(updated: SceneObject) {
        document = document.copy(
            objects = document.objects.map { if (it.id == updated.id) updated else it },
            modifiedAt = Instant.now().toString()
        )
        generation++
    }

    private fun pushUndo(snapshot: Snapshot) {
        undoStack.addLast(snapshot)
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun restoreSnapshot(snapshot: Snapshot) {
        document = document.copy(
            objects = snapshot.objects,
            selectedObjectId = snapshot.selection,
            modifiedAt = Instant.now().toString()
        )
        selectedId = snapshot.selection
        syncEngine()
        generation++
    }

    private fun syncEngine() {
        val engine = engine ?: return
        val live = document.objects.map { it.id }.toSet()
        val stale = engineIds.keys.filterNot { live.contains(it) }
        for (id in stale) {
            val engineId = engineIds.remove(id) ?: continue
            engine.removeObject(engineId)
        }
        for (sceneObject in document.objects) {
            if (engineIds.containsKey(sceneObject.id)) continue
            val engineId = engine.addPrimitive(sceneObject.kind, sceneObject.name)
            if (engineId != TriomeshEngine.NO_OBJECT) {
                engineIds[sceneObject.id] = engineId
            }
        }
    }

    private fun defaultPosition(index: Int): Vec3 {
        val column = (index % 3) - 1
        val row = (index / 3) % 2
        return Vec3(column * 1.9f, 0.9f + row * 1.9f, 0f)
    }

    private fun parseColor(value: String): Int {
        val hex = value.trim().removePrefix("#")
        val parsed = hex.toIntOrNull(16)
        return if (hex.length == 6 && parsed != null) {
            parsed and 0xFFFFFF
        } else {
            DEFAULT_COLOR_RGB
        }
    }

    private data class Snapshot(val objects: List<SceneObject>, val selection: String?)

    companion object {
        private const val MAX_UNDO = 50
        private const val DEFAULT_COLOR_RGB = 0xA0A0A2

        fun create(context: Context): StudioState {
            val directory = File(context.filesDir, "triomesh")
            return StudioState(ProjectStore(directory))
        }
    }
}
