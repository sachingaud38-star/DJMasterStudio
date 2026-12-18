cmake_minimum_required(VERSION 3.22.1)
project(dj_audio_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

include(FetchContent)
FetchContent_Declare(
    oboe
    GIT_REPOSITORY https://github.com/google/oboe.git
    GIT_TAG 1.9.0
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(oboe)

add_library(
    dj_audio_engine
    SHARED
    AudioEngine.cpp
    jni_bridge.cpp
)

target_include_directories(
    dj_audio_engine
    PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)

find_library(log-lib log)

target_link_libraries(
    dj_audio_engine
    oboe
    ${log-lib}
)