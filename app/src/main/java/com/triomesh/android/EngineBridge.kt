package com.triomesh.android

object EngineBridge {
    init {
        try {
            System.loadLibrary("triomesh_jni")
        } catch (e: UnsatisfiedLinkError) {
            // Engine not yet linked at runtime; safe for skeleton builds
        }
    }

    external fun getEngineInfo(): String

    fun infoOrNull(): String? = try {
        getEngineInfo()
    } catch (_: UnsatisfiedLinkError) {
        null
    }
}
