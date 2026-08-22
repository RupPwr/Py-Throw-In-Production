cmake_minimum_required(VERSION 3.22.1)

project("fix_16kb")

set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,-z,max-page-size=16384")