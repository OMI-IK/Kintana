cmake_minimum_required(VERSION 3.22.1)
project(kintana_chromaprint LANGUAGES C CXX)

# Chromaprint is compiled from the vendored upstream source. Keep it as a shared
# library so applications can replace/modify it under the LGPL-2.1 terms.
set(BUILD_SHARED_LIBS ON CACHE BOOL "Build Chromaprint as a shared library" FORCE)
set(BUILD_TESTS OFF CACHE BOOL "Do not build Chromaprint tests for Android" FORCE)
set(BUILD_TOOLS OFF CACHE BOOL "Do not build Chromaprint command-line tools" FORCE)
# The Kotlin decoder can provide 44.1/48 kHz PCM; upstream resampling is needed
# because AudioProcessor rejects non-11025 Hz input when this option is disabled.
set(USE_INTERNAL_AVRESAMPLE ON CACHE BOOL "Use upstream PCM sample-rate conversion" FORCE)
set(FFT_LIB "kissfft" CACHE STRING "Chromaprint FFT backend" FORCE)
set(KISSFFT_SOURCE_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/chromaprint/src/3rdparty/kissfft"
    CACHE PATH "Vendored KissFFT source directory" FORCE)

add_subdirectory(third_party/chromaprint)
if(ANDROID)
    target_link_options(chromaprint PRIVATE "-Wl,-z,max-page-size=16384")
endif()

add_library(kintana_chromaprint SHARED chromaprint_jni.cpp)
target_compile_features(kintana_chromaprint PRIVATE cxx_std_14)
target_include_directories(kintana_chromaprint PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}/third_party/chromaprint/src")
if(ANDROID)
    target_link_options(kintana_chromaprint PRIVATE "-Wl,-z,max-page-size=16384")
endif()
target_link_libraries(kintana_chromaprint PRIVATE chromaprint)
