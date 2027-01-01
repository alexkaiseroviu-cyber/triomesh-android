#include <jni.h>

#include <cstdint>
#include <limits>
#include <vector>

#include "triomesh/engine.h"

namespace {

// Interleaved render vertex: position (3 floats) + normal (3 floats).
constexpr size_t kFloatsPerVertex = 6;

triomesh_engine_handle *as_engine(jlong handle) {
    if (handle == 0) {
        return nullptr;
    }
    return reinterpret_cast<triomesh_engine_handle *>(static_cast<intptr_t>(handle));
}

jlong as_handle(triomesh_engine_handle *engine) {
    return static_cast<jlong>(reinterpret_cast<intptr_t>(engine));
}

jfloatArray copy_vertices(JNIEnv *env, const triomesh_vertex *vertices, uint32_t vertex_count) {
    if (vertices == nullptr || vertex_count == 0) {
        return nullptr;
    }
    const size_t max_elements = static_cast<size_t>(std::numeric_limits<jsize>::max());
    if (static_cast<size_t>(vertex_count) > max_elements / kFloatsPerVertex) {
        return nullptr;
    }
    const size_t total_floats = static_cast<size_t>(vertex_count) * kFloatsPerVertex;
    const jsize size = static_cast<jsize>(total_floats);
    jfloatArray out = env->NewFloatArray(size);
    if (out == nullptr || env->ExceptionCheck()) {
        return nullptr;
    }
    std::vector<jfloat> flat(total_floats);
    for (uint32_t i = 0; i < vertex_count; ++i) {
        const size_t base = static_cast<size_t>(i) * kFloatsPerVertex;
        flat[base + 0] = vertices[i].x;
        flat[base + 1] = vertices[i].y;
        flat[base + 2] = vertices[i].z;
        flat[base + 3] = vertices[i].nx;
        flat[base + 4] = vertices[i].ny;
        flat[base + 5] = vertices[i].nz;
    }
    env->SetFloatArrayRegion(out, 0, size, flat.data());
    return out;
}

jintArray copy_indices(JNIEnv *env, const uint32_t *indices, uint32_t index_count) {
    if (indices == nullptr || index_count == 0) {
        return nullptr;
    }
    const size_t max_elements = static_cast<size_t>(std::numeric_limits<jsize>::max());
    if (static_cast<size_t>(index_count) > max_elements) {
        return nullptr;
    }
    const jsize size = static_cast<jsize>(index_count);
    jintArray out = env->NewIntArray(size);
    if (out == nullptr || env->ExceptionCheck()) {
        return nullptr;
    }
    std::vector<jint> flat(static_cast<size_t>(size));
    for (uint32_t i = 0; i < index_count; ++i) {
        flat[i] = static_cast<jint>(indices[i]);
    }
    env->SetIntArrayRegion(out, 0, size, flat.data());
    return out;
}

// Copies a validated snapshot into managed arrays and releases the engine-owned
// buffers exactly once, per the engine contract.
jobjectArray snapshot_to_arrays(JNIEnv *env, triomesh_mesh_buffers &buffers) {
    jfloatArray vertices = copy_vertices(env, buffers.vertices, buffers.vertex_count);
    jintArray indices = vertices != nullptr
                            ? copy_indices(env, buffers.indices, buffers.index_count)
                            : nullptr;
    triomesh_engine_release_mesh_buffers(&buffers);

    if (vertices == nullptr || indices == nullptr) {
        if (vertices != nullptr) env->DeleteLocalRef(vertices);
        if (indices != nullptr) env->DeleteLocalRef(indices);
        return nullptr;
    }

    jclass object_class = env->FindClass("java/lang/Object");
    if (object_class == nullptr) {
        return nullptr;
    }
    jobjectArray out = env->NewObjectArray(2, object_class, nullptr);
    env->DeleteLocalRef(object_class);
    if (out == nullptr) {
        return nullptr;
    }
    env->SetObjectArrayElement(out, 0, vertices);
    env->SetObjectArrayElement(out, 1, indices);
    env->DeleteLocalRef(vertices);
    env->DeleteLocalRef(indices);
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeAbiVersion(JNIEnv *, jclass) {
    triomesh_engine_info info{};
    if (triomesh_engine_get_info(&info) != TRIOMESH_STATUS_OK) {
        return -1;
    }
    return static_cast<jint>(info.abi_version);
}

JNIEXPORT jint JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeProjectFormatVersion(JNIEnv *, jclass) {
    triomesh_engine_info info{};
    if (triomesh_engine_get_info(&info) != TRIOMESH_STATUS_OK) {
        return -1;
    }
    return static_cast<jint>(info.project_format_version);
}

JNIEXPORT jlong JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeCreate(JNIEnv *, jclass) {
    triomesh_engine_handle *engine = nullptr;
    if (triomesh_engine_create(&engine) != TRIOMESH_STATUS_OK) {
        return 0;
    }
    return as_handle(engine);
}

JNIEXPORT void JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeDestroy(JNIEnv *, jclass, jlong handle) {
    if (handle == 0) {
        return;
    }
    triomesh_engine_destroy(as_engine(handle));
}

JNIEXPORT jlong JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeAddPrimitive(
    JNIEnv *env, jclass, jlong handle, jint primitive, jstring name) {
    triomesh_engine_handle *engine = as_engine(handle);
    if (engine == nullptr || name == nullptr) {
        return -1;
    }
    const char *utf8 = env->GetStringUTFChars(name, nullptr);
    if (utf8 == nullptr) {
        return -1;
    }
    uint64_t object_id = 0;
    const triomesh_status status = triomesh_engine_add_primitive(
        engine, static_cast<triomesh_primitive_type>(primitive), utf8, &object_id);
    env->ReleaseStringUTFChars(name, utf8);
    if (status != TRIOMESH_STATUS_OK) {
        return -1;
    }
    return static_cast<jlong>(object_id);
}

JNIEXPORT jboolean JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeRemoveObject(
    JNIEnv *, jclass, jlong handle, jlong object_id) {
    triomesh_engine_handle *engine = as_engine(handle);
    if (engine == nullptr) {
        return JNI_FALSE;
    }
    return triomesh_engine_remove_object(engine, static_cast<uint64_t>(object_id)) ==
                   TRIOMESH_STATUS_OK
               ? JNI_TRUE
               : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeObjectCount(JNIEnv *, jclass, jlong handle) {
    triomesh_engine_handle *engine = as_engine(handle);
    if (engine == nullptr) {
        return -1;
    }
    uint64_t count = 0;
    if (triomesh_engine_get_object_count(engine, &count) != TRIOMESH_STATUS_OK) {
        return -1;
    }
    return static_cast<jlong>(count);
}

// Returns { objectId, primitiveType, vertexCount, faceCount } or null.
JNIEXPORT jlongArray JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeMeshInfo(
    JNIEnv *env, jclass, jlong handle, jlong object_id) {
    triomesh_engine_handle *engine = as_engine(handle);
    if (engine == nullptr) {
        return nullptr;
    }
    triomesh_mesh_info info{};
    if (triomesh_engine_get_mesh_info(engine, static_cast<uint64_t>(object_id), &info) !=
        TRIOMESH_STATUS_OK) {
        return nullptr;
    }
    jlongArray out = env->NewLongArray(4);
    if (out == nullptr) {
        return nullptr;
    }
    const jlong values[4] = {static_cast<jlong>(info.object_id),
                             static_cast<jlong>(info.primitive_type),
                             static_cast<jlong>(info.vertex_count),
                             static_cast<jlong>(info.face_count)};
    env->SetLongArrayRegion(out, 0, 4, values);
    return out;
}

// Returns { FloatArray interleavedVertices, IntArray indices } or null.
JNIEXPORT jobjectArray JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativeMeshBuffers(
    JNIEnv *env, jclass, jlong handle, jlong object_id) {
    triomesh_engine_handle *engine = as_engine(handle);
    if (engine == nullptr) {
        return nullptr;
    }
    triomesh_mesh_buffers buffers{};
    if (triomesh_engine_get_mesh_buffers(engine, static_cast<uint64_t>(object_id), &buffers) !=
        TRIOMESH_STATUS_OK) {
        return nullptr;
    }
    return snapshot_to_arrays(env, buffers);
}

// Returns { FloatArray interleavedVertices, IntArray indices } for a primitive
// that has not been instantiated in the scene, or null.
JNIEXPORT jobjectArray JNICALL
Java_com_triomesh_android_engine_TriomeshEngine_nativePrimitiveBuffers(
    JNIEnv *env, jclass, jlong handle, jint primitive) {
    triomesh_engine_handle *engine = as_engine(handle);
    if (engine == nullptr) {
        return nullptr;
    }
    triomesh_mesh_buffers buffers{};
    if (triomesh_engine_get_primitive_buffers(
            engine, static_cast<triomesh_primitive_type>(primitive), &buffers) !=
        TRIOMESH_STATUS_OK) {
        return nullptr;
    }
    return snapshot_to_arrays(env, buffers);
}

}  // extern "C"
