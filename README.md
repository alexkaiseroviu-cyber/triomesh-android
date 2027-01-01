# TRIOMESH for Android

Standalone repository for the native TRIOMESH Android app, split out of the [`alexkaiseroviu-cyber/triomesh`](https://github.com/alexkaiseroviu-cyber/triomesh) monorepo (`apps/android`).

Sibling apps: [triomesh-ios](https://github.com/alexkaiseroviu-cyber/triomesh-ios) and [triomesh-desktop](https://github.com/alexkaiseroviu-cyber/triomesh-desktop).

**Native application.** This project is not an Expo wrapper.

- Language/UI: Kotlin + Jetpack Compose / Material 3.
- Renderer: native OpenGL ES 2.0 through `GLSurfaceView`.
- Build: standalone Gradle application at the repository root.
- Application ID: `com.triomesh.android`.
- Minimum Android API: 26; compile/target API: 36.
- Native entry point: `app/src/main/java/com/triomesh/android/MainActivity.kt`.

## Repository layout

- `app/` — the Android application module (Compose UI, JNI bridge, and the OpenGL ES viewport).
- `app/src/main/cpp/` — the NDK bridge: `CMakeLists.txt` compiles the vendored engine, and `triomesh_jni.cpp` exposes its C ABI to Kotlin.
- `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` — Gradle configuration (AGP 8.11.1, Kotlin 2.2.20, NDK 27.2).
- `engine/` — vendored copy of the shared C++17 native engine (formerly `packages/engine-contract` in the monorepo), including the C ABI header, CMake build, tests, and `project-format.schema.json` (the `triomesh-project` v1 format shared with the iOS and desktop apps).

## Build

Requires JDK 17, Android SDK API 36, Android NDK 27.2.12479018, CMake 3.22.1, and Gradle 8.13 (no Gradle wrapper is committed yet):

```bash
gradle assembleDebug        # builds libtriomesh_bridge.so and the debug APK
gradle testDebugUnitTest    # JVM unit tests for the project format and save store
```

Native engine checks:

```bash
cmake -S engine -B build/engine -DTRIOMESH_BUILD_TESTS=ON -DCMAKE_BUILD_TYPE=Release
cmake --build build/engine --parallel 2
ctest --test-dir build/engine --output-on-failure
```

CI builds the engine and runs its tests, assembles the debug APK, runs the JVM unit tests, and uploads the APK, on Ubuntu.

## Implemented native workspace

- NDK/JNI binding to `engine/`. `TriomeshEngine` mirrors the C ABI, copies every mesh snapshot into managed arrays, and releases engine memory exactly once per snapshot.
- The OpenGL ES 2.0 viewport draws engine-generated interleaved position/normal buffers. Geometry is no longer hard-coded in the app: cubes, spheres, and cones all come from `triomesh_engine_get_primitive_buffers`.
- Lambert shading with an ambient fill and a fixed key light, depth testing, and a champagne selection highlight.
- Scene model with stable UUID object ids, position/rotation/scale, visibility, and colour. Every object is mirrored into the engine so scene geometry lifecycle stays in the native engine.
- Add Cube, Sphere, and Cone; delete; rename; per-axis position sliders; uniform scale; hide/show; one-finger orbit, two-finger pinch zoom, and tap-to-select through bounding-sphere ray picking.
- Bounded undo and redo (50 entries), including one undo entry per slider drag rather than one per frame.
- Autosave to `filesDir/triomesh/workspace.triomesh` using the shared `triomesh-project` v1 envelope, with an atomic replace and validation on load. Corrupt or unsupported saves are reported in the status line instead of crashing.
- JVM unit tests for the codec and the save store. A connected-device test suite (`app/src/androidTest/`) covers the native bridge contract but needs a device or emulator, which CI does not currently run.

## Remaining work

- Gradle wrapper, instrumented test execution in CI, and physical-device testing.
- Modeling operations (extrude, inset, bevel, subdivide) and vertex/edge picking — the engine copy vendored here exposes the primitive and mesh-snapshot surface only, not the face-operation surface the iOS engine copy has.
- Explicit `.triomesh` import/export through the system document picker, and a project browser.
- Signing, Play release configuration, and release verification.

A successful APK build is not physical-device verification or release certification.
