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

- `app/` — the Android application module (Compose UI and OpenGL ES viewport).
- `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` — Gradle configuration (AGP 8.11.1, Kotlin 2.2.20).
- `engine/` — vendored copy of the shared C++17 native engine (formerly `packages/engine-contract` in the monorepo), including the C ABI header, CMake build, tests, and `project-format.schema.json` (the `triomesh-project` v1 format shared with the iOS and desktop apps).

## Build

Requires JDK 17, Android SDK API 36, and Gradle 8.13 (no Gradle wrapper is committed yet):

```bash
gradle assembleDebug
```

Native engine checks:

```bash
cmake -S engine -B build/engine -DTRIOMESH_BUILD_TESTS=ON -DCMAKE_BUILD_TYPE=Release
cmake --build build/engine --parallel 2
ctest --test-dir build/engine --output-on-failure
```

CI builds the engine and runs its tests, and assembles the debug APK, on Ubuntu.

## Current state: prototype

The app is an early native rendering and input prototype, not a production modeling app:

- Jetpack Compose chrome around an OpenGL ES 2.0 viewport with a perspective camera.
- One-finger orbit and two-finger pinch zoom; **Reset View** restores the camera.
- **Add Cube** increases an object counter (up to 12) and the viewport draws that many copies of a hard-coded cube mesh in a row. There is no scene model, selection, transforms, or persistence yet.

## Engine integration (planned)

The app is **not yet bound** to the native engine in `engine/`. The planned path is the Android NDK: add `externalNativeBuild` with CMake in `app/build.gradle.kts` pointing at `engine/CMakeLists.txt`, and a small JNI layer that exposes the C ABI (`engine/include/triomesh/engine.h`) to Kotlin. The viewport would then render engine-generated vertex/index snapshots, as the iOS app already does with MetalKit.

## Remaining work

- JNI/NDK binding to `engine/` and engine-backed rendering.
- Scene graph, object selection, transforms, and modeling operations.
- Scene hierarchy, inspector, modeling toolbars, and touch/stylus controls.
- Project persistence, `.triomesh` v1 import/export, autosave, and crash recovery.
- Gradle wrapper, unit and instrumentation tests, physical-device testing, signing, and Play release.

A successful APK build is not physical-device verification or release certification.
