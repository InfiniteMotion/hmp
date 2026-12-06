# the minimum version of CMake.
cmake_minimum_required(VERSION 3.5.0)
project(HMP)

set(NATIVERENDER_ROOT_PATH ${CMAKE_CURRENT_SOURCE_DIR})

if(DEFINED PACKAGE_FIND_FILE)
    include(${PACKAGE_FIND_FILE})
endif()

include_directories(${NATIVERENDER_ROOT_PATH}
                    ${NATIVERENDER_ROOT_PATH}/include)

# 官方 ovCompose-sample 的做法：直接链接 Kotlin 产物与 skikobridge，
# 链接期绑定全部符号。不走「运行时 dlopen + PLT 惰性解析」—— 那条路在
# skikobridge_* 上会跳到错误地址（实测崩在 openssl 区）。
add_library(entry SHARED napi_init.cpp)
target_link_libraries(entry PUBLIC libace_napi.z.so libhilog_ndk.z.so)

set(LIBS_ROOT ${NATIVERENDER_ROOT_PATH}/../../../libs/${OHOS_ARCH})
set(COMPOSE_LIBS ${NATIVERENDER_ROOT_PATH}/../../../../oh_modules/.ohpm/@cpf-kmp-cmp+compose@1.12.0-0.1.0/oh_modules/@cpf-kmp-cmp/compose/libs/${OHOS_ARCH})

target_link_libraries(entry PUBLIC ${LIBS_ROOT}/libhmpmain.so)
target_link_libraries(entry PUBLIC ${COMPOSE_LIBS}/libskikobridge.so)
target_link_libraries(entry PUBLIC ${COMPOSE_LIBS}/libc++_shared.so)
