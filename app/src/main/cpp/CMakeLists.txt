cmake_minimum_required(VERSION 3.22.1)

project(shrobon_audio LANGUAGES C CXX)

add_library(shrobon_audio SHARED NativeAudioEngine.cpp)

find_package(oboe REQUIRED CONFIG)

target_compile_features(shrobon_audio PRIVATE cxx_std_17)
target_compile_options(shrobon_audio PRIVATE -ffp-contract=off)
target_include_directories(
    shrobon_audio
    PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/../../../../native/deepfilter-bridge
)
target_link_libraries(shrobon_audio PRIVATE oboe::oboe android log dl)
