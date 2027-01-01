package com.triomesh.android.viewport

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.triomesh.android.engine.TriomeshEngine
import com.triomesh.android.model.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One object as the renderer sees it: engine-independent, immutable, thread safe. */
data class RenderObject(
    val id: String,
    val kind: TriomeshEngine.PrimitiveKind,
    val position: Vec3,
    val rotation: Vec3,
    val uniformScale: Float,
    val colorRgb: Int,
    val selected: Boolean
)

data class SceneFrame(val generation: Int, val objects: List<RenderObject>) {
    companion object {
        val Empty = SceneFrame(0, emptyList())
    }
}

/**
 * OpenGL ES 2.0 renderer that draws engine-generated mesh snapshots.
 *
 * Geometry comes from the native engine (`primitive_buffers`), never from a
 * hard-coded mesh, so the Android viewport draws exactly the same geometry the
 * iOS and desktop apps draw. Because every object of a given primitive shares
 * one snapshot, GPU buffers are cached per primitive kind.
 */
class SceneRenderer(private val engineProvider: () -> TriomeshEngine?) :
    GLSurfaceView.Renderer {

    @Volatile
    var frame: SceneFrame = SceneFrame.Empty

    @Volatile
    private var viewProjection: FloatArray = FloatArray(16)

    @Volatile
    private var viewportWidth: Int = 1

    @Volatile
    private var viewportHeight: Int = 1

    private var program = 0
    private var positionAttribute = 0
    private var normalAttribute = 0
    private var mvpUniform = 0
    private var normalMatrixUniform = 0
    private var colorUniform = 0
    private var lightDirectionUniform = 0
    private var selectedUniform = 0

    private val meshes = HashMap<TriomeshEngine.PrimitiveKind, GpuMesh>()

    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private val normalMatrix = FloatArray(9)

    @Volatile private var yawDegrees = 38f
    @Volatile private var pitchDegrees = 22f
    @Volatile private var distance = 5.5f

    fun orbit(deltaYaw: Float, deltaPitch: Float) {
        yawDegrees = (yawDegrees + deltaYaw) % 360f
        pitchDegrees = (pitchDegrees + deltaPitch).coerceIn(-85f, 85f)
    }

    fun zoomBy(delta: Float) {
        distance = (distance + delta).coerceIn(2.2f, 14f)
    }

    fun resetCamera() {
        yawDegrees = 38f
        pitchDegrees = 22f
        distance = 5.5f
    }

    /**
     * Returns the id of the nearest object under the given view coordinate, or
     * null. Uses the last frame's view-projection matrix, so it is safe to call
     * from the UI thread without touching GL state.
     */
    fun pick(screenX: Float, screenY: Float): String? {
        val current = frame
        if (current.objects.isEmpty()) return null
        val inverse = FloatArray(16)
        if (!Matrix.invertM(inverse, 0, viewProjection, 0)) return null

        val width = viewportWidth.toFloat()
        val height = viewportHeight.toFloat()
        if (width <= 0f || height <= 0f) return null

        val ndcX = 2f * screenX / width - 1f
        val ndcY = 1f - 2f * screenY / height
        val nearPoint = unproject(inverse, ndcX, ndcY, -1f) ?: return null
        val farPoint = unproject(inverse, ndcX, ndcY, 1f) ?: return null

        val direction = FloatArray(3) { farPoint[it] - nearPoint[it] }
        val length = sqrt(direction[0] * direction[0] + direction[1] * direction[1] +
            direction[2] * direction[2])
        if (length <= 0f) return null
        for (axis in 0..2) direction[axis] /= length

        var bestId: String? = null
        var bestDepth = Float.MAX_VALUE
        for (renderObject in current.objects) {
            val radius = DEFAULT_BOUNDS_RADIUS * renderObject.uniformScale
            val depth = intersectSphere(nearPoint, direction, renderObject.position, radius)
                ?: continue
            if (depth < bestDepth) {
                bestDepth = depth
                bestId = renderObject.id
            }
        }
        return bestId
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.031f, 0.035f, 0.043f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)

        program = buildProgram()
        positionAttribute = GLES20.glGetAttribLocation(program, "aPosition")
        normalAttribute = GLES20.glGetAttribLocation(program, "aNormal")
        mvpUniform = GLES20.glGetUniformLocation(program, "uMVP")
        normalMatrixUniform = GLES20.glGetUniformLocation(program, "uNormalMatrix")
        colorUniform = GLES20.glGetUniformLocation(program, "uColor")
        lightDirectionUniform = GLES20.glGetUniformLocation(program, "uLightDirection")
        selectedUniform = GLES20.glGetUniformLocation(program, "uSelected")

        meshes.clear()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projection, 0, 45f, aspect, 0.1f, 200f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val current = frame
        val engine = engineProvider()
        if (program == 0 || engine == null) {
            return
        }

        val yawRadians = Math.toRadians(yawDegrees.toDouble())
        val pitchRadians = Math.toRadians(pitchDegrees.toDouble())
        val eyeX = (distance * cos(pitchRadians) * sin(yawRadians)).toFloat()
        val eyeY = (distance * sin(pitchRadians)).toFloat()
        val eyeZ = (distance * cos(pitchRadians) * cos(yawRadians)).toFloat()

        Matrix.setLookAtM(view, 0, eyeX, eyeY, eyeZ, 0f, 0f, 0f, 0f, 1f, 0f)

        val camera = FloatArray(16)
        Matrix.multiplyMM(camera, 0, projection, 0, view, 0)
        viewProjection = camera.copyOf()

        GLES20.glUseProgram(program)
        GLES20.glEnableVertexAttribArray(positionAttribute)
        GLES20.glEnableVertexAttribArray(normalAttribute)
        GLES20.glUniform3f(lightDirectionUniform, LIGHT_X, LIGHT_Y, LIGHT_Z)

        for (renderObject in current.objects) {
            if (renderObject.uniformScale <= 0f) continue
            val mesh = meshFor(engine, renderObject.kind) ?: continue

            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, renderObject.position.x, renderObject.position.y,
                renderObject.position.z)
            Matrix.rotateM(model, 0, renderObject.rotation.z, 0f, 0f, 1f)
            Matrix.rotateM(model, 0, renderObject.rotation.y, 0f, 1f, 0f)
            Matrix.rotateM(model, 0, renderObject.rotation.x, 1f, 0f, 0f)
            Matrix.scaleM(model, 0, renderObject.uniformScale, renderObject.uniformScale,
                renderObject.uniformScale)

            Matrix.multiplyMM(mvp, 0, view, 0, model, 0)
            Matrix.multiplyMM(mvp, 0, projection, 0, mvp, 0)

            copyUpperLeft3x3(model, normalMatrix)
            GLES20.glUniformMatrix4fv(mvpUniform, 1, false, mvp, 0)
            GLES20.glUniformMatrix3fv(normalMatrixUniform, 1, false, normalMatrix, 0)
            GLES20.glUniform3f(
                colorUniform,
                ((renderObject.colorRgb shr 16) and 0xFF) / 255f,
                ((renderObject.colorRgb shr 8) and 0xFF) / 255f,
                (renderObject.colorRgb and 0xFF) / 255f
            )
            GLES20.glUniform1f(selectedUniform, if (renderObject.selected) 1f else 0f)

            mesh.vertices.position(0)
            GLES20.glVertexAttribPointer(positionAttribute, 3, GLES20.GL_FLOAT, false,
                STRIDE_BYTES, mesh.vertices)
            mesh.vertices.position(3)
            GLES20.glVertexAttribPointer(normalAttribute, 3, GLES20.GL_FLOAT, false,
                STRIDE_BYTES, mesh.vertices)
            mesh.indices.position(0)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.indexCount,
                GLES20.GL_UNSIGNED_SHORT, mesh.indices)
        }

        GLES20.glDisableVertexAttribArray(positionAttribute)
        GLES20.glDisableVertexAttribArray(normalAttribute)
    }

    private fun meshFor(engine: TriomeshEngine, kind: TriomeshEngine.PrimitiveKind): GpuMesh? {
        meshes[kind]?.let { return it }
        val buffers = engine.primitiveBuffers(kind) ?: return null
        if (buffers.vertexCount == 0 || buffers.indexCount == 0) return null
        if (buffers.vertexCount > 0xFFFF || buffers.indices.any { it < 0 || it > 0xFFFF }) {
            Log.e(TAG, "Mesh ${kind.name} exceeds GL_UNSIGNED_SHORT index range")
            return null
        }

        val vertices = ByteBuffer
            .allocateDirect(buffers.interleavedVertices.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(buffers.interleavedVertices)
                position(0)
            }
        val indices = ByteBuffer
            .allocateDirect(buffers.indices.size * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asShortBuffer()
            .apply {
                for (index in buffers.indices) put(index.toShort())
                position(0)
            }

        val mesh = GpuMesh(vertices, indices, buffers.indexCount)
        meshes[kind] = mesh
        return mesh
    }

    private fun buildProgram(): Int {
        val vertexSource = """
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            uniform mat4 uMVP;
            uniform mat3 uNormalMatrix;
            varying vec3 vNormal;
            void main() {
                vNormal = uNormalMatrix * aNormal;
                gl_Position = uMVP * vec4(aPosition, 1.0);
            }
        """.trimIndent()

        val fragmentSource = """
            precision mediump float;
            uniform vec3 uColor;
            uniform vec3 uLightDirection;
            uniform float uSelected;
            varying vec3 vNormal;
            void main() {
                vec3 normal = normalize(vNormal);
                float lambert = max(dot(normal, normalize(uLightDirection)), 0.0);
                vec3 lit = uColor * (0.34 + 0.66 * lambert);
                vec3 highlight = vec3(0.96, 0.87, 0.70);
                gl_FragColor = vec4(mix(lit, highlight, clamp(uSelected, 0.0, 1.0) * 0.32), 1.0);
            }
        """.trimIndent()

        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        if (vertexShader == 0) return 0
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (fragmentShader == 0) {
            GLES20.glDeleteShader(vertexShader)
            return 0
        }
        val handle = GLES20.glCreateProgram()
        if (handle == 0) {
            GLES20.glDeleteShader(vertexShader)
            GLES20.glDeleteShader(fragmentShader)
            return 0
        }
        GLES20.glAttachShader(handle, vertexShader)
        GLES20.glAttachShader(handle, fragmentShader)
        GLES20.glLinkProgram(handle)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        val status = IntArray(1)
        GLES20.glGetProgramiv(handle, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Program link failed: ${GLES20.glGetProgramInfoLog(handle)}")
            GLES20.glDeleteProgram(handle)
            return 0
        }
        return handle
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun unproject(inverseViewProjection: FloatArray, x: Float, y: Float, z: Float):
        FloatArray? {
        val input = floatArrayOf(x, y, z, 1f)
        val output = FloatArray(4)
        Matrix.multiplyMV(output, 0, inverseViewProjection, 0, input, 0)
        if (output[3] == 0f) return null
        return floatArrayOf(output[0] / output[3], output[1] / output[3], output[2] / output[3])
    }

    private fun intersectSphere(
        origin: FloatArray,
        direction: FloatArray,
        center: Vec3,
        radius: Float
    ): Float? {
        val ocX = origin[0] - center.x
        val ocY = origin[1] - center.y
        val ocZ = origin[2] - center.z
        val b = ocX * direction[0] + ocY * direction[1] + ocZ * direction[2]
        val c = ocX * ocX + ocY * ocY + ocZ * ocZ - radius * radius
        val discriminant = b * b - c
        if (discriminant < 0f) return null
        val root = sqrt(discriminant)
        var t = -b - root
        if (t < 0f) t = -b + root
        return if (t < 0f) null else t
    }

    private fun copyUpperLeft3x3(source: FloatArray, target: FloatArray) {
        target[0] = source[0]; target[1] = source[1]; target[2] = source[2]
        target[3] = source[4]; target[4] = source[5]; target[5] = source[6]
        target[6] = source[8]; target[7] = source[9]; target[8] = source[10]
    }

    private class GpuMesh(val vertices: FloatBuffer, val indices: ShortBuffer, val indexCount: Int)

    private companion object {
        const val TAG = "TriomeshRenderer"
        const val STRIDE_BYTES = TriomeshEngine.FLOATS_PER_VERTEX * Float.SIZE_BYTES
        const val DEFAULT_BOUNDS_RADIUS = 1f
        const val LIGHT_X = 0.45f
        const val LIGHT_Y = 0.8f
        const val LIGHT_Z = 0.55f
    }
}
