cmake_minimum_required(VERSION 3.22.1)
project(tuxunui)

add_library(tuxunui SHARED tuxunui.cpp chunk_mesher_jni.cpp)
target_compile_features(tuxunui PRIVATE cxx_std_17)
# The mesher must match the Kotlin builder float-for-float; fused
# multiply-add contraction would drift shading values by an ulp.
set_source_files_properties(chunk_mesher_jni.cpp PROPERTIES
    COMPILE_OPTIONS "-ffp-contract=off")
target_link_libraries(tuxunui GLESv3 log)
