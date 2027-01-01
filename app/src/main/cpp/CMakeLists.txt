cmake_minimum_required(VERSION 3.22)
project(triomesh_android_bridge LANGUAGES C CXX)

# The vendored native engine is shared with the iOS and desktop repositories.
# It lives at the repository root, four levels above this directory.
set(TRIOMESH_ENGINE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../../engine")

if(NOT EXISTS "${TRIOMESH_ENGINE_DIR}/src/engine.cpp")
    message(FATAL_ERROR "Vendored TRIOMESH engine not found at ${TRIOMESH_ENGINE_DIR}")
endif()

add_library(triomesh_engine STATIC "${TRIOMESH_ENGINE_DIR}/src/engine.cpp")
target_include_directories(triomesh_engine PUBLIC "${TRIOMESH_ENGINE_DIR}/include")
target_compile_features(triomesh_engine PUBLIC cxx_std_17)
set_target_properties(triomesh_engine PROPERTIES
    CXX_EXTENSIONS OFF
    POSITION_INDEPENDENT_CODE ON
)
# The engine's own CMake project promotes warnings to errors; this bridge keeps
# that strictness local to the engine translation unit only.
if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
    target_compile_options(triomesh_engine PRIVATE -Wall -Wextra -Wpedantic)
endif()

add_library(triomesh_bridge SHARED triomesh_jni.cpp)
target_link_libraries(triomesh_bridge PRIVATE triomesh_engine android log)
target_compile_features(triomesh_bridge PRIVATE cxx_std_17)
set_target_properties(triomesh_bridge PROPERTIES
    CXX_EXTENSIONS OFF
    POSITION_INDEPENDENT_CODE ON
)

if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
    target_compile_options(triomesh_bridge PRIVATE -Wall -Wextra -Wpedantic -Werror)
endif()
