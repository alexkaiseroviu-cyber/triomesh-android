package com.triomesh.android.engine

/**
 * JNI facade over the vendored C++17 TRIOMESH engine (`engine/include/triomesh/engine.h`).
 *
 * The engine is the single source of mesh geometry truth on every TRIOMESH
 * platform. It allocates vertex/index snapshots that the caller must release;
 * this facade copies every snapshot into managed arrays immediately so no
 * engine memory escapes the call.
 *
 * A handle is created once per activity and closed in `onDestroy`. Engine
 * operations are internally synchronised, so the GL thread may read meshes
 * while the UI thread mutates the scene.
 */
class TriomeshEngine private constructor(private var handle: Long) : AutoCloseable {

    private val handleLock = Any()

    /** Returns the mesh metadata the engine reports for [objectId], or null. */
    fun meshInfo(objectId: Long): MeshInfo? = withHandle { h ->
        val values = nativeMeshInfo(h, objectId) ?: return@withHandle null
        if (values.size < 4) return@withHandle null
        MeshInfo(
            objectId = values[0],
            primitiveCode = values[1].toInt(),
            vertexCount = values[2].toInt(),
            faceCount = values[3].toInt()
        )
    }

    /** Returns the validated snapshot for a scene object, or null. */
    fun meshBuffers(objectId: Long): MeshBuffers? = readBuffers { h -> nativeMeshBuffers(h, objectId) }

    /** Returns the validated snapshot for a primitive that is not in the scene, or null. */
    fun primitiveBuffers(kind: PrimitiveKind): MeshBuffers? =
        readBuffers { h -> nativePrimitiveBuffers(h, kind.code) }

    private inline fun <T> withHandle(block: (Long) -> T?): T? = synchronized(handleLock) {
        if (handle == 0L) null else block(handle)
    }

    private inline fun readBuffers(read: (Long) -> Array<Any>?): MeshBuffers? = withHandle { h ->
        val arrays = read(h) ?: return@withHandle null
        if (arrays.size < 2) return@withHandle null
        val vertices = arrays[0] as? FloatArray ?: return@withHandle null
        val indices = arrays[1] as? IntArray ?: return@withHandle null
        MeshBuffers(vertices, indices)
    }

    fun addPrimitive(kind: PrimitiveKind, name: String): Long =
        withHandle { h -> nativeAddPrimitive(h, kind.code, name) } ?: NO_OBJECT

    fun removeObject(objectId: Long): Boolean =
        withHandle { h -> nativeRemoveObject(h, objectId) } ?: false

    fun objectCount(): Long = withHandle { h -> nativeObjectCount(h) } ?: 0L

    override fun close() {
        synchronized(handleLock) {
            val current = handle
            handle = 0L
            if (current != 0L) nativeDestroy(current)
        }
    }

    data class MeshInfo(
        val objectId: Long,
        val primitiveCode: Int,
        val vertexCount: Int,
        val faceCount: Int
    )

    data class MeshBuffers(val interleavedVertices: FloatArray, val indices: IntArray) {
        val vertexCount: Int get() = interleavedVertices.size / FLOATS_PER_VERTEX
        val indexCount: Int get() = indices.size
    }

    enum class PrimitiveKind(val code: Int, val projectName: String, val label: String) {
        BOX(1, "box", "Cube"),
        SPHERE(2, "sphere", "Sphere"),
        CONE(3, "cone", "Cone");

        companion object {
            fun fromProjectName(value: String?): PrimitiveKind? = when (value?.lowercase()) {
                "box", "cube" -> BOX
                "sphere" -> SPHERE
                "cone" -> CONE
                else -> null
            }
        }
    }

    companion object {
        const val NO_OBJECT = -1L
        const val FLOATS_PER_VERTEX = 6
        private const val LIBRARY = "triomesh_bridge"

        /** True when the native bridge library was loaded from the APK. */
        val isAvailable: Boolean by lazy {
            runCatching { System.loadLibrary(LIBRARY) }.isSuccess
        }

        fun create(): TriomeshEngine? {
            if (!isAvailable) return null
            val handle = nativeCreate()
            return if (handle == 0L) null else TriomeshEngine(handle)
        }

        fun abiVersion(): Int = if (isAvailable) nativeAbiVersion() else -1

        fun projectFormatVersion(): Int = if (isAvailable) nativeProjectFormatVersion() else -1

        @JvmStatic
        private external fun nativeAbiVersion(): Int

        @JvmStatic
        private external fun nativeProjectFormatVersion(): Int

        @JvmStatic
        private external fun nativeCreate(): Long

        @JvmStatic
        private external fun nativeDestroy(handle: Long)

        @JvmStatic
        private external fun nativeAddPrimitive(handle: Long, primitive: Int, name: String): Long

        @JvmStatic
        private external fun nativeRemoveObject(handle: Long, objectId: Long): Boolean

        @JvmStatic
        private external fun nativeObjectCount(handle: Long): Long

        @JvmStatic
        private external fun nativeMeshInfo(handle: Long, objectId: Long): LongArray?

        @JvmStatic
        private external fun nativeMeshBuffers(handle: Long, objectId: Long): Array<Any>?

        @JvmStatic
        private external fun nativePrimitiveBuffers(handle: Long, primitive: Int): Array<Any>?
    }
}
