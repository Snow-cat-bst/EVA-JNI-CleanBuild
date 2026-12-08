cmake_minimum_required(VERSION 3.22.1)

project(eva_native LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)

set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    eva_native
    SHARED
    eva_native.cpp
)

find_library(
    android-lib
    android
)

find_library(
    log-lib
    log
)

target_link_libraries(
    eva_native
    ${android-lib}
    ${log-lib}
)
