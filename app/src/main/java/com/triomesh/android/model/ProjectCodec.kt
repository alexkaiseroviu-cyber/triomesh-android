package com.triomesh.android.model

import com.triomesh.android.engine.TriomeshEngine
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class ProjectFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Reader and writer for the shared `triomesh-project` v1 document that iOS and
 * desktop also use. Android-specific fields (`visible`, `color`) are stored as
 * extra object properties, which the schema allows and the other platforms
 * ignore.
 */
object ProjectCodec {

    fun encode(document: SceneDocument): String {
        val root = JSONObject()
        root.put("format", SceneDocument.FORMAT)
        root.put("version", SceneDocument.VERSION)

        val metadata = JSONObject()
        metadata.put("name", document.name)
        document.selectedObjectId?.let { metadata.put("selectedObjectID", it) }
        metadata.put("modifiedAt", document.modifiedAt)
        root.put("metadata", metadata)

        val objects = JSONArray()
        for (sceneObject in document.objects) {
            val entry = JSONObject()
            entry.put("id", sceneObject.id)
            entry.put("name", sceneObject.name)
            entry.put("kind", sceneObject.kind.projectName)
            entry.put("position", vec(sceneObject.position))
            entry.put("rotation", vec(sceneObject.rotation))
            entry.put("scale", vec(sceneObject.scale))
            entry.put("visible", sceneObject.visible)
            entry.put("color", sceneObject.color)
            objects.put(entry)
        }
        root.put("scene", JSONObject().put("objects", objects))
        return root.toString(2)
    }

    fun decode(raw: String): SceneDocument {
        val root = try {
            JSONObject(raw)
        } catch (error: JSONException) {
            throw ProjectFormatException("Project file is not valid JSON", error)
        }

        val format = root.optString("format", "")
        if (format != SceneDocument.FORMAT) {
            throw ProjectFormatException(
                "Unsupported project format \"$format\"; expected \"${SceneDocument.FORMAT}\""
            )
        }
        val rawVersion = root.opt("version")
        if (rawVersion !is Int && rawVersion !is Long) {
            throw ProjectFormatException("Unsupported project version $rawVersion")
        }
        val version = (rawVersion as Number).toInt()
        if (version != SceneDocument.VERSION) {
            throw ProjectFormatException("Unsupported project version $version")
        }

        val metadata = root.optJSONObject("metadata")
        val scene = root.optJSONObject("scene")
            ?: throw ProjectFormatException("Project has no scene")
        val rawObjects = scene.optJSONArray("objects")
            ?: throw ProjectFormatException("Project scene has no objects array")
        if (rawObjects.length() > SceneDocument.MAX_OBJECTS) {
            throw ProjectFormatException(
                "Project has ${rawObjects.length()} objects; the limit is ${SceneDocument.MAX_OBJECTS}"
            )
        }

        val seen = HashSet<String>(rawObjects.length())
        val objects = ArrayList<SceneObject>(rawObjects.length())
        for (index in 0 until rawObjects.length()) {
            val entry = rawObjects.optJSONObject(index)
                ?: throw ProjectFormatException("Object $index is not an object")

            val id = entry.optString("id", "")
            if (id.isBlank()) throw ProjectFormatException("Object $index has no id")
            if (!seen.add(id)) throw ProjectFormatException("Duplicate object id \"$id\"")

            val kind = TriomeshEngine.PrimitiveKind.fromProjectName(entry.optString("kind", ""))
                ?: throw ProjectFormatException(
                    "Object \"$id\" has unsupported kind \"${entry.optString("kind", "")}\""
                )

            val position = readVec(entry, "position", id)
            val rotation = readVec(entry, "rotation", id)
            val scale = readVec(entry, "scale", id)
            if (scale.x < SceneObject.MIN_SCALE || scale.y < SceneObject.MIN_SCALE ||
                scale.z < SceneObject.MIN_SCALE
            ) {
                throw ProjectFormatException("Object \"$id\" has a non-positive scale")
            }
            if (scale.x > SceneObject.MAX_SCALE || scale.y > SceneObject.MAX_SCALE ||
                scale.z > SceneObject.MAX_SCALE
            ) {
                throw ProjectFormatException("Object \"$id\" exceeds the maximum scale")
            }

            val name = entry.optString("name", "").ifBlank { kind.label }
            objects.add(
                SceneObject(
                    id = id,
                    name = name,
                    kind = kind,
                    position = position,
                    rotation = rotation,
                    scale = scale,
                    visible = entry.optBoolean("visible", true),
                    color = entry.optString("color", SceneObject.DEFAULT_COLOR)
                )
            )
        }

        val selected = metadata?.optString("selectedObjectID", "").orEmpty().takeIf { it.isNotBlank() }
        return SceneDocument(
            name = metadata?.optString("name", "").orEmpty().ifBlank { "Untitled Project" },
            selectedObjectId = selected?.takeIf { seen.contains(it) },
            modifiedAt = metadata?.optString("modifiedAt", "").orEmpty(),
            objects = objects
        )
    }

    private fun readVec(entry: JSONObject, key: String, objectId: String): Vec3 {
        val value = entry.optJSONObject(key)
            ?: throw ProjectFormatException("Object \"$objectId\" has no \"$key\"")
        val vector = Vec3(
            x = value.optDouble("x", Double.NaN).toFloatOrNull(objectId, key, "x"),
            y = value.optDouble("y", Double.NaN).toFloatOrNull(objectId, key, "y"),
            z = value.optDouble("z", Double.NaN).toFloatOrNull(objectId, key, "z")
        )
        if (!vector.isFinite) {
            throw ProjectFormatException("Object \"$objectId\" has a non-finite \"$key\"")
        }
        return vector
    }

    private fun Double.toFloatOrNull(objectId: String, key: String, axis: String): Float {
        if (!isFinite()) {
            throw ProjectFormatException("Object \"$objectId\" has a non-numeric $key.$axis")
        }
        return toFloat()
    }

    private fun vec(value: Vec3) = JSONObject()
        .put("x", value.x.toDouble())
        .put("y", value.y.toDouble())
        .put("z", value.z.toDouble())
}
