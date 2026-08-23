cmake_minimum_required(VERSION 3.22.1)

project("termux")

# Ensure 16 KB page-size alignment for 64-bit binaries
set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,-z,max-page-size=16384")

add_library(
    termux
    SHARED
    termux.c
)

find_library(
    log-lib
    log
)

target_link_libraries(
    termux
    ${log-lib}
)
