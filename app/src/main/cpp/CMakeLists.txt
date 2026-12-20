# JNI-обёртка llama.cpp для локального резюме.
#
# Сами библиотеки llama.cpp собираются отдельно (build_llama_android.sh) и
# кладутся в app/src/main/jniLibs/arm64-v8a — здесь только линковка с ними.
cmake_minimum_required(VERSION 3.22)
project(llamajni CXX)

set(LLAMA_DIR ${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp)
if(NOT DEFINED ANDROID_ABI)
    set(ANDROID_ABI arm64-v8a)
endif()
set(JNI_LIBS_DIR ${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI})

add_library(llamajni SHARED llama_jni.cpp)

target_include_directories(llamajni PRIVATE
    ${LLAMA_DIR}/include
    ${LLAMA_DIR}/ggml/include)

target_compile_options(llamajni PRIVATE -O2 -std=c++17 -fexceptions)
# llama_batch_get_one/llama_decode помечены deprecated в пользу более нового API,
# но остаются экспортированными в собранной libllama.so — используем их осознанно.
target_compile_options(llamajni PRIVATE -Wno-deprecated-declarations)

# Линкуемся с уже собранными .so из jniLibs, а не собираем llama.cpp заново.
set(LLAMA_SHARED_LIBS llama ggml ggml-base ggml-cpu)
foreach(lib IN LISTS LLAMA_SHARED_LIBS)
    add_library(${lib} SHARED IMPORTED)
    set_target_properties(${lib} PROPERTIES
        IMPORTED_LOCATION ${JNI_LIBS_DIR}/lib${lib}.so)
    target_link_libraries(llamajni ${lib})
endforeach()

# libc++_shared.so тоже лежит в jniLibs (его требуют библиотеки llama.cpp).
add_library(cxx_shared SHARED IMPORTED)
set_target_properties(cxx_shared PROPERTIES
    IMPORTED_LOCATION ${JNI_LIBS_DIR}/libc++_shared.so)
target_link_libraries(llamajni cxx_shared)

target_link_libraries(llamajni log android)
