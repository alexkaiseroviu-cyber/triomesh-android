package com.triomesh.android.persistence

import com.triomesh.android.engine.TriomeshEngine
import com.triomesh.android.model.SceneDocument
import com.triomesh.android.model.SceneObject
import com.triomesh.android.model.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.Rule

class ProjectStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `returns null when no project has been saved`() {
        val store = ProjectStore(temporaryFolder.newFolder())
        assertNull(store.load())
    }

    @Test
    fun `saves and restores a project`() {
        val directory = temporaryFolder.newFolder()
        val store = ProjectStore(directory)
        val document = SceneDocument(
            name = "Saved Study",
            selectedObjectId = "box-id",
            modifiedAt = "2027-01-01T12:00:00Z",
            objects = listOf(
                SceneObject(
                    "box-id",
                    "Cube",
                    TriomeshEngine.PrimitiveKind.BOX,
                    position = Vec3(-1f, 2f, 0.5f)
                )
            )
        )

        store.save(document)

        assertEquals(document, store.load())
    }

    @Test
    fun `replaces an existing save`() {
        val store = ProjectStore(temporaryFolder.newFolder())
        val first = SceneDocument(name = "First")
        val second = SceneDocument(name = "Second")

        store.save(first)
        store.save(second)

        assertEquals(second, store.load())
    }
}
