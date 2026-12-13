cmake_minimum_required(VERSION 3.22.1)
project(tuxunui)

add_library(tuxunui SHARED tuxunui.cpp)
target_compile_features(tuxunui PRIVATE cxx_std_17)
target_link_libraries(tuxunui GLESv3 log)
