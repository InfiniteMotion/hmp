#include "napi/native_api.h"
#include <dlfcn.h>
#include <hilog/log.h>

#undef LOG_DOMAIN
#undef LOG_TAG
#define LOG_DOMAIN 0x3200
#define LOG_TAG "HmpNative"

// ── Kotlin/Native 导出的 C 符号 ──────────────────────────────
// 由 ohos/hmp-native/src/ohosMain/kotlin/hmp/native/ 的 `@CName(...)` 导出；
// version-script（shared-library.map）保证只有这两个符号对外可见。
//
// K/N 的 String 在 C 互操作里映射为 `const char*`（UTF-8）—— `hmpHello` 已验证过这条。
typedef const char* (*HmpHelloFn)();
typedef const char* (*HmpDbSelfTestFn)(const char*);

static void* g_kotlinLib = nullptr;
static HmpHelloFn g_hmpHello = nullptr;
static HmpDbSelfTestFn g_hmpDbSelfTest = nullptr;

/**
 * 加载 Kotlin/Native 共享库。
 *
 * 关键：Kotlin .so **不进 CMake 链接**，运行时 dlopen —— 这样 Kotlin/Native 的
 * 链接参数与 hap 的原生构建完全解耦，CMake 不需要知道 Kotlin 的存在。
 *
 * 必须 RTLD_LAZY：社区案例踩过这个坑（RTLD_NOW 会在符号尚未就绪时失败）。
 */
static bool LoadKotlinLib() {
    if (g_kotlinLib != nullptr) {
        return g_hmpHello != nullptr && g_hmpDbSelfTest != nullptr;
    }

    g_kotlinLib = dlopen("libhmpmain.so", RTLD_LAZY | RTLD_LOCAL);
    if (g_kotlinLib == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlopen libhmpmain.so failed: %{public}s", dlerror());
        return false;
    }

    g_hmpHello = reinterpret_cast<HmpHelloFn>(dlsym(g_kotlinLib, "hmpHello"));
    if (g_hmpHello == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpHello failed: %{public}s", dlerror());
        return false;
    }

    g_hmpDbSelfTest = reinterpret_cast<HmpDbSelfTestFn>(dlsym(g_kotlinLib, "hmpDbSelfTest"));
    if (g_hmpDbSelfTest == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpDbSelfTest failed: %{public}s", dlerror());
        return false;
    }

    OH_LOG_INFO(LOG_APP, "libhmpmain.so loaded, hmpHello + hmpDbSelfTest resolved");
    return true;
}

static napi_value Hello(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    const char* msg = g_hmpHello();
    napi_value result;
    napi_create_string_utf8(env, msg, NAPI_AUTO_LENGTH, &result);
    return result;
}

/**
 * Phase 2 数据层自测入口。
 *
 * `dbDir` 必须是应用沙箱内的可写目录（ArkTS 侧传 `context.filesDir`）——
 * ohos 沙箱没有「默认目录」可猜，Kotlin 侧不能假设 POSIX 约定成立。
 */
static napi_value DbSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    size_t argc = 1;
    napi_value args[1] = { nullptr };
    if (napi_get_cb_info(env, info, &argc, args, nullptr, nullptr) != napi_ok || argc < 1) {
        napi_throw_error(env, nullptr, "dbSelfTest(dir: string) 需要 1 个参数");
        return nullptr;
    }

    size_t len = 0;
    if (napi_get_value_string_utf8(env, args[0], nullptr, 0, &len) != napi_ok) {
        napi_throw_error(env, nullptr, "参数不是 string");
        return nullptr;
    }
    char dir[1024] = { 0 };
    size_t written = 0;
    if (napi_get_value_string_utf8(env, args[0], dir, sizeof(dir), &written) != napi_ok) {
        napi_throw_error(env, nullptr, "读取参数失败");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "dbSelfTest start, dir=%{public}s", dir);
    const char* result = g_hmpDbSelfTest(dir);
    OH_LOG_INFO(LOG_APP, "dbSelfTest result: %{public}s", result);

    napi_value out;
    napi_create_string_utf8(env, result, NAPI_AUTO_LENGTH, &out);
    return out;
}

EXTERN_C_START
static napi_value Init(napi_env env, napi_value exports) {
    napi_property_descriptor desc[] = {
        { "hello", nullptr, Hello, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "dbSelfTest", nullptr, DbSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr }
    };
    napi_define_properties(env, exports, sizeof(desc) / sizeof(desc[0]), desc);
    return exports;
}
EXTERN_C_END

// nm_modname 必须与 CMake 的库名一致（ArkTS 侧 `import from 'libentry.so'`）
static napi_module hmpModule = {
    .nm_version = 1,
    .nm_flags = 0,
    .nm_filename = nullptr,
    .nm_register_func = Init,
    .nm_modname = "entry",
    .nm_priv = ((void*)0),
    .reserved = { 0 },
};

extern "C" __attribute__((constructor)) void RegisterEntryModule(void) {
    napi_module_register(&hmpModule);
}
