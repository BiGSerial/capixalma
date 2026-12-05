# Sonda nativa (fora do APK): decodificação por ramos com a API do llama.cpp, medindo latência e
# memória por etapa no aparelho. Uso em ml/device/build_probe.sh.
cmake_minimum_required(VERSION 3.22)
project(capixalma_llm_probe CXX C)
set(CMAKE_CXX_STANDARD 17)
set(LLAMA_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../vendor/llama.cpp" CACHE PATH "llama.cpp")
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
add_subdirectory(${LLAMA_DIR} llama EXCLUDE_FROM_ALL)
add_executable(llm-probe probe.cpp)
target_link_libraries(llm-probe PRIVATE llama)
