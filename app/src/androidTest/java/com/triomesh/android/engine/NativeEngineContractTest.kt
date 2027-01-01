package com.triomesh.android.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeEngineContractTest {

    @Test
    fun `bundled bridge reports the expected ABI and project format`() {
        assertTrue(TriomeshEngine.isAvailable)
        assertEquals(2, TriomeshEngine.abiVersion())
        assertEquals(1, TriomeshEngine.projectFormatVersion())
    }

    @Test
    fun `engine creates and renders all shared primitive meshes`() {
        val engine = TriomeshEngine.create()
        assertNotNull(engine)
        engine!!

        try {
            assertEquals(0L, engine.objectCount())
            for (kind in TriomeshEngine.PrimitiveKind.values()) {
                val buffers = engine.primitiveBuffers(kind)
                assertNotNull("Missing buffers for ${kind.name}", buffers)
                buffers!!
                assertTrue("${kind.name} has no vertices", buffers.vertexCount > 0)
                assertTrue("${kind.name} has no triangles", buffers.indexCount >= 3)
                assertEquals(0, buffers.indexCount % 3)
                assertTrue(buffers.indices.all { it >= 0 && it < buffers.vertexCount })
            }
        } finally {
            engine.close()
        }
    }

    @Test
    fun `native scene object can be added queried and removed`() {
        val engine = TriomeshEngine.create()
        assertNotNull(engine)
        engine!!

        try {
            val objectId = engine.addPrimitive(TriomeshEngine.PrimitiveKind.SPHERE, "Sphere 1")
            assertTrue(objectId > 0)
            assertEquals(1L, engine.objectCount())

            val info = engine.meshInfo(objectId)
            assertNotNull(info)
            assertEquals(objectId, info?.objectId)
            assertEquals(2, info?.primitiveCode)
            assertTrue(info?.vertexCount ?: 0 > 0)

            val buffers = engine.meshBuffers(objectId)
            assertNotNull(buffers)
            assertTrue(buffers!!.vertexCount > 0)
            assertEquals(info?.vertexCount, buffers.vertexCount)

            assertTrue(engine.removeObject(objectId))
            assertEquals(0L, engine.objectCount())
            assertEquals(false, engine.removeObject(objectId))
        } finally {
            engine.close()
        }
    }
}
