cmake_minimum_required(VERSION 3.22.1)
project("hydrogen")

add_library(
    hydrogen
    SHARED
    hydrogen_engine.cpp
)

add_executable(
    hydrogen_daemon
    hydrogen_daemon.cpp
)

find_library(log-lib log)
find_library(gles-lib GLESv2)

target_link_libraries(
    hydrogen
    ${log-lib}
    ${gles-lib}
)
