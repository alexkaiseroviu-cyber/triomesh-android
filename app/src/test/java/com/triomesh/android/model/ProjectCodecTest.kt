package com.triomesh.android.model

import com.triomesh.android.engine.TriomeshEngine
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectCodecTest {

    @Test
    fun `writes and reads the shared v1 envelope`() {
        val original = SceneDocument(
            name = "Model Study",
            selectedObjectId = "cube-id",
            modifiedAt = "2027-01-01T12:00:00Z",
            objects = listOf(
                SceneObject(
                    id = "cube-id",
                    name = "Cube 1",
                    kind = TriomeshEngine.PrimitiveKind.BOX,
                    position = Vec3(1f, 2f, -3f),
                    rotation = Vec3(12f, 24f, 36f),
                    scale = Vec3(1.25f, 1.25f, 1.25f),
                    visible = false,
                    color = "#C4A57B"
                )
            )
        )

        val decoded = ProjectCodec.decode(ProjectCodec.encode(original))

        assertEquals(original, decoded)
    }

    @Test
    fun `accepts the desktop kind name for cubes`() {
        val decoded = ProjectCodec.decode(document(entry(kind = "box")))
        assertEquals(TriomeshEngine.PrimitiveKind.BOX, decoded.objects.single().kind)
    }

    @Test
    fun `rejects unsupported versions`() {
        val error = assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(document(version = 2))
        }
        assertTrue(error.message.orEmpty().contains("version 2"))
    }

    @Test
    fun `rejects a foreign project format`() {
        val root = JSONObject()
            .put("format", "some-other-app")
            .put("version", 1)
            .put("scene", JSONObject().put("objects", JSONArray()))

        assertThrows(ProjectFormatException::class.java) { ProjectCodec.decode(root.toString()) }
    }

    @Test
    fun `rejects malformed json`() {
        assertThrows(ProjectFormatException::class.java) { ProjectCodec.decode("{ not json") }
    }

    @Test
    fun `rejects a document without a scene`() {
        val root = JSONObject().put("format", "triomesh-project").put("version", 1)
        assertThrows(ProjectFormatException::class.java) { ProjectCodec.decode(root.toString()) }
    }

    @Test
    fun `rejects unknown primitive kinds`() {
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(document(entry(kind = "torus")))
        }
    }

    @Test
    fun `rejects duplicate object ids`() {
        val json = document(entry(id = "same"), entry(id = "same"))
        assertThrows(ProjectFormatException::class.java) { ProjectCodec.decode(json) }
    }

    @Test
    fun `rejects objects without an id`() {
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(document(entry(id = "")))
        }
    }

    @Test
    fun `rejects excessive object counts`() {
        val entries = (0..SceneDocument.MAX_OBJECTS)
            .map { entry(id = "object-$it") }
            .toTypedArray()

        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(document(*entries))
        }
    }

    @Test
    fun `rejects non-finite transforms`() {
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(document(entry(positionJson = "\"x\": 1.0, \"y\": 1.0")))
        }
    }

    @Test
    fun `rejects non-positive scale`() {
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(document(entry(scale = JSONObject().put("x", 0.0).put("y", 1.0).put("z", 1.0))))
        }
    }

    @Test
    fun `rejects scale beyond the maximum`() {
        assertThrows(ProjectFormatException::class.java) {
            ProjectCodec.decode(
                document(entry(scale = JSONObject().put("x", 1000.0).put("y", 1.0).put("z", 1.0)))
            )
        }
    }

    @Test
    fun `discards selection that no longer references an object`() {
        val root = JSONObject(document(entry(id = "present")))
        root.getJSONObject("metadata").put("selectedObjectID", "gone")

        assertNull(ProjectCodec.decode(root.toString()).selectedObjectId)
    }

    @Test
    fun `keeps selection that references an object`() {
        val root = JSONObject(document(entry(id = "present")))
        root.getJSONObject("metadata").put("selectedObjectID", "present")

        assertEquals("present", ProjectCodec.decode(root.toString()).selectedObjectId)
    }

    @Test
    fun `preserves desktop extension fields on round trip`() {
        val original = SceneObject(
            id = "sphere-id",
            name = "Sphere",
            kind = TriomeshEngine.PrimitiveKind.SPHERE,
            visible = false,
            color = "#445566"
        )

        val decoded = ProjectCodec.decode(
            ProjectCodec.encode(SceneDocument(objects = listOf(original)))
        ).objects.single()

        assertFalse(decoded.visible)
        assertEquals("#445566", decoded.color)
    }

    private fun document(vararg objects: JSONObject, version: Int = 1): String {
        val array = JSONArray()
        objects.forEach { array.put(it) }
        return JSONObject()
            .put("format", SceneDocument.FORMAT)
            .put("version", version)
            .put(
                "metadata",
                JSONObject().put("name", "Test Project").put("modifiedAt", "2027-01-01T00:00:00Z")
            )
            .put("scene", JSONObject().put("objects", array))
            .toString()
    }

    private fun entry(
        id: String = "object-id",
        kind: String = "box",
        scale: JSONObject = JSONObject().put("x", 1.0).put("y", 1.0).put("z", 1.0),
        positionJson: String = "\"x\": 0.0, \"y\": 0.9, \"z\": 0.0"
    ): JSONObject = JSONObject()
        .put("id", id)
        .put("name", "Cube")
        .put("kind", kind)
        .put("position", JSONObject("{$positionJson}"))
        .put("rotation", JSONObject().put("x", 0.0).put("y", 0.0).put("z", 0.0))
        .put("scale", scale)
}
