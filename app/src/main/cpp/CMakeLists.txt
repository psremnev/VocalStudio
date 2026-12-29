cmake_minimum_required(VERSION 3.22.1)
project("vocalstudio")

find_package(oboe REQUIRED CONFIG)

add_library(vocalstudio SHARED
    AudioEngine.cpp
    jni_bridge.cpp
)

target_link_libraries(vocalstudio
    oboe::oboe
    log
    android
)
