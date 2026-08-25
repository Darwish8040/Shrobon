cmake_minimum_required(VERSION 3.22.1)

project(shrobon_audio LANGUAGES C CXX)

add_library(shrobon_audio SHARED NativeAudioEngine.cpp)

set(
    DEEPFILTER_LIBRARY
    ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libshrobon_deepfilter.so
)
add_library(shrobon_deepfilter SHARED IMPORTED)
set_target_properties(
    shrobon_deepfilter
    PROPERTIES
        IMPORTED_LOCATION ${DEEPFILTER_LIBRARY}
        IMPORTED_NO_SONAME TRUE
)

find_package(oboe REQUIRED CONFIG)

target_compile_features(shrobon_audio PRIVATE cxx_std_17)
target_include_directories(
    shrobon_audio
    PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/../../../../native/deepfilter-bridge
)
target_link_libraries(shrobon_audio PRIVATE shrobon_deepfilter oboe::oboe android log)
