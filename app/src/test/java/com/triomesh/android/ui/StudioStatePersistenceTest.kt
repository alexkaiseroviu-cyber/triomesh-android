package com.triomesh.android.ui

import com.triomesh.android.engine.TriomeshEngine
import com.triomesh.android.model.SceneDocument
import com.triomesh.android.persistence.ProjectStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StudioStatePersistenceTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `restores a valid empty project without seeding a cube`() {
        val store = ProjectStore(temporaryFolder.newFolder())
        store.save(SceneDocument(name = "Empty Workspace"))
        val studio = createStudioState(store)

        try {
            assertEquals("Empty Workspace", studio.document.name)
            assertTrue(studio.document.objects.isEmpty())
            assertNull(studio.selectedId)
        } finally {
            studio.close()
        }
    }

    @Test
    fun `closing after an unsupported save preserves the original file`() {
        val store = ProjectStore(temporaryFolder.newFolder())
        val original = """
            {"format":"triomesh-project","version":99,"metadata":{"name":"Future"},"scene":{"objects":[]}}
        """.trimIndent()
        val file = File(store.path).apply { writeText(original) }
        val studio = createStudioState(store)

        studio.close()

        assertEquals(original, file.readText())
    }

    @Test
    fun `closing after a blank save preserves the original file`() {
        val store = ProjectStore(temporaryFolder.newFolder())
        val original = "\n  \t"
        val file = File(store.path).apply { writeText(original) }
        val studio = createStudioState(store)

        studio.close()

        assertEquals(original, file.readText())
    }

    @Test
    fun `explicit save can replace an unsupported save after an edit`() {
        val store = ProjectStore(temporaryFolder.newFolder())
        val original = """
            {"format":"triomesh-project","version":99,"metadata":{"name":"Future"},"scene":{"objects":[]}}
        """.trimIndent()
        File(store.path).writeText(original)
        val studio = createStudioState(store)

        studio.addPrimitive(TriomeshEngine.PrimitiveKind.BOX)
        studio.saveNow()

        assertEquals(1, store.load()?.objects?.size)
        studio.close()
    }

    private fun createStudioState(store: ProjectStore): StudioState {
        val constructor = StudioState::class.java.getDeclaredConstructor(ProjectStore::class.java)
        constructor.isAccessible = true
        return constructor.newInstance(store)
    }
}
