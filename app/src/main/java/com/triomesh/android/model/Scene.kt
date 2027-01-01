package com.triomesh.android.model

import com.triomesh.android.engine.TriomeshEngine

/**
 * Scene model for the `triomesh-project` v1 envelope shared with the iOS and
 * desktop apps. Object ids are stable UUID strings; the native engine's
 * numeric ids are runtime-only and never persisted.
 */
data class Vec3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
    val isFinite: Boolean
        get() = x.isFinite() && y.isFinite() && z.isFinite()
}

data class SceneObject(
    val id: String,
    val name: String,
    val kind: TriomeshEngine.PrimitiveKind,
    val position: Vec3 = Vec3(0f, 0.9f, 0f),
    val rotation: Vec3 = Vec3(),
    val scale: Vec3 = Vec3(1f, 1f, 1f),
    val visible: Boolean = true,
    val color: String = DEFAULT_COLOR
) {
    /** Uniform scale factor used by the viewport, the inspector, and picking. */
    val uniformScale: Float get() = scale.x

    companion object {
        const val DEFAULT_COLOR = "#A0A0A2"
        const val MAX_SCALE = 100f
        const val MIN_SCALE = 0.01f
    }
}

data class SceneDocument(
    val name: String = "Untitled Project",
    val selectedObjectId: String? = null,
    val modifiedAt: String = "",
    val objects: List<SceneObject> = emptyList()
) {
    fun selected(): SceneObject? = objects.firstOrNull { it.id == selectedObjectId }

    fun indexOf(objectId: String): Int = objects.indexOfFirst { it.id == objectId }

    companion object {
        const val FORMAT = "triomesh-project"
        const val VERSION = 1
        const val MAX_OBJECTS = 128
    }
}
