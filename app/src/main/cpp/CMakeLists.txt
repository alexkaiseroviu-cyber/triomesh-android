cmake_minimum_required(VERSION 3.22.1)
project(triomesh_android_jni LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Path from app/src/main/cpp to repo-root/engine
set(ENGINE_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../../../../engine)

# Build the shared static engine library
add_library(triomesh_engine STATIC
    ${ENGINE_DIR}/src/engine.cpp
)

target_include_directories(triomesh_engine PUBLIC
    ${ENGINE_DIR}/include
)

target_compile_features(triomesh_engine PUBLIC cxx_std_17)
set_target_properties(triomesh_engine PROPERTIES
    CXX_EXTENSIONS OFF
    POSITION_INDEPENDENT_CODE ON
)

if(NOT MSVC)
    target_compile_options(triomesh_engine PRIVATE -Wall -Wextra -Wpedantic)
endif()

# JNI shared library that links the engine
add_library(triomesh_jni SHARED
    engine_jni.cpp
)

target_link_libraries(triomesh_jni
    triomesh_engine
    android
    log
)

target_include_directories(triomesh_jni PRIVATE
    ${ENGINE_DIR}/include
)
