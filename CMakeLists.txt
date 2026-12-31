cmake_minimum_required(VERSION 3.22)
project(vox C)
add_library(vox SHARED jni.c)
target_link_libraries(vox ${CMAKE_SOURCE_DIR}/libtinyasr.a m dl log)
