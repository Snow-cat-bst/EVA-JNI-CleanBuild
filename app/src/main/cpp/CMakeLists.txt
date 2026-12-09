cmake_minimum_required(VERSION 3.22.1)

project(eva_native LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)

set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(EVA_LLAMA_ROOT
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../../third_party/llama.cpp"
)

set(EVA_JNI_LIB_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}"
)

if(NOT EXISTS "${EVA_LLAMA_ROOT}/include/llama.h")
    message(FATAL_ERROR "llama.cpp headers not found")
endif()

if(NOT EXISTS "${EVA_JNI_LIB_DIR}/libllama.so")
    message(FATAL_ERROR "libllama.so not found")
endif()

add_library(eva_ggml_base SHARED IMPORTED)
set_target_properties(eva_ggml_base PROPERTIES
    IMPORTED_LOCATION "${EVA_JNI_LIB_DIR}/libggml-base.so"
)

add_library(eva_ggml_cpu SHARED IMPORTED)
set_target_properties(eva_ggml_cpu PROPERTIES
    IMPORTED_LOCATION "${EVA_JNI_LIB_DIR}/libggml-cpu.so"
)

add_library(eva_ggml SHARED IMPORTED)
set_target_properties(eva_ggml PROPERTIES
    IMPORTED_LOCATION "${EVA_JNI_LIB_DIR}/libggml.so"
)

add_library(eva_llama SHARED IMPORTED)
set_target_properties(eva_llama PROPERTIES
    IMPORTED_LOCATION "${EVA_JNI_LIB_DIR}/libllama.so"
)

add_library(
    eva_native
    SHARED
    eva_native.cpp
)

target_include_directories(eva_native PRIVATE
    "${EVA_LLAMA_ROOT}/include"
    "${EVA_LLAMA_ROOT}/ggml/include"
)

find_library(android-lib android)
find_library(log-lib log)

target_link_libraries(eva_native PRIVATE
    eva_llama
    eva_ggml
    eva_ggml_cpu
    eva_ggml_base
    ${android-lib}
    ${log-lib}
)
