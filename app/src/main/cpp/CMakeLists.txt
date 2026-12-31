cmake_minimum_required(VERSION 3.22.1)
project(tinyasr_jni C)

set(TINYASR_STATIC_LIB "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libtinyasr.a")

add_library(tinyasr_jni SHARED
    tinyasr_jni.c
)

target_include_directories(tinyasr_jni PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

find_library(log-lib log)

if(EXISTS "${TINYASR_STATIC_LIB}")
    message(STATUS "TinyASR: Found prebuilt static library at ${TINYASR_STATIC_LIB}")
    add_library(tinyasr STATIC IMPORTED)
    set_target_properties(tinyasr PROPERTIES IMPORTED_LOCATION "${TINYASR_STATIC_LIB}")
    target_compile_definitions(tinyasr_jni PRIVATE TINYASR_LINKED=1)
    target_link_libraries(tinyasr_jni
        tinyasr
        ${log-lib}
        m
        dl
    )
else()
    message(WARNING "TinyASR: ${TINYASR_STATIC_LIB} not found! Building stub JNI library. Run scripts/build-tinyasr-android.ps1 (or .sh) to cross-compile libtinyasr.a.")
    target_compile_definitions(tinyasr_jni PRIVATE TINYASR_LINKED=0)
    target_link_libraries(tinyasr_jni
        ${log-lib}
    )
endif()
