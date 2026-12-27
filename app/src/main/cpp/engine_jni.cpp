#include <jni.h>
#include <android/log.h>
#include "triomesh/engine.h"

#define LOG_TAG "TriomeshJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    LOGI("Triomesh JNI loaded");
    return JNI_VERSION_1_6;
}

JNIEXPORT jstring JNICALL
Java_com_triomesh_android_EngineBridge_getEngineInfo(JNIEnv *env, jobject thiz) {
    triomesh_engine_info info{};
    triomesh_status status = triomesh_engine_get_info(&info);
    if (status != TRIOMESH_STATUS_OK) {
        return env->NewStringUTF("error");
    }
    char buf[64];
    snprintf(buf, sizeof(buf), "abi=%u format=%u", info.abi_version, info.project_format_version);
    return env->NewStringUTF(buf);
}

} // extern "C"
