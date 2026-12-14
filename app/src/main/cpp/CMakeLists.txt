cmake_minimum_required(VERSION 3.22.1)
project("cartoon")

add_library(cartoon SHARED native-engine.cpp)

find_library(log-lib log)
target_link_libraries(cartoon ${log-lib})
