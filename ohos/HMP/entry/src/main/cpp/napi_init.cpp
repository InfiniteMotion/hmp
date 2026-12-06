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
typedef const char* (*HmpStartFn)(const char*, const char*, const char*);
typedef const char* (*HmpDbSelfTestFn)(const char*);
typedef const char* (*HmpDaoSelfTestFn)(const char*);
typedef const char* (*HmpProbeTimezoneFn)();
typedef const char* (*HmpProbeHuksFn)();
typedef const char* (*HmpPlatformSelfTestFn)();
typedef const char* (*HmpScanSelfTestFn)();
typedef const char* (*HmpScanLibraryFn)();

static void* g_kotlinLib = nullptr;
static HmpHelloFn g_hmpHello = nullptr;
static HmpStartFn g_hmpStart = nullptr;
static HmpDbSelfTestFn g_hmpDbSelfTest = nullptr;
static HmpDaoSelfTestFn g_hmpDaoSelfTest = nullptr;
static HmpProbeTimezoneFn g_hmpProbeTimezone = nullptr;
static HmpProbeHuksFn g_hmpProbeHuks = nullptr;
static HmpPlatformSelfTestFn g_hmpPlatformSelfTest = nullptr;
static HmpScanSelfTestFn g_hmpScanSelfTest = nullptr;
static HmpScanLibraryFn g_hmpScanLibrary = nullptr;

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
        return g_hmpHello != nullptr && g_hmpStart != nullptr && g_hmpDbSelfTest != nullptr &&
               g_hmpDaoSelfTest != nullptr && g_hmpProbeTimezone != nullptr && g_hmpProbeHuks != nullptr &&
               g_hmpPlatformSelfTest != nullptr && g_hmpScanSelfTest != nullptr && g_hmpScanLibrary != nullptr;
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

    g_hmpStart = reinterpret_cast<HmpStartFn>(dlsym(g_kotlinLib, "hmpStart"));
    if (g_hmpStart == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpStart failed: %{public}s", dlerror());
        return false;
    }

    g_hmpDbSelfTest = reinterpret_cast<HmpDbSelfTestFn>(dlsym(g_kotlinLib, "hmpDbSelfTest"));
    if (g_hmpDbSelfTest == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpDbSelfTest failed: %{public}s", dlerror());
        return false;
    }

    g_hmpDaoSelfTest = reinterpret_cast<HmpDaoSelfTestFn>(dlsym(g_kotlinLib, "hmpDaoSelfTest"));
    if (g_hmpDaoSelfTest == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpDaoSelfTest failed: %{public}s", dlerror());
        return false;
    }

    g_hmpProbeTimezone = reinterpret_cast<HmpProbeTimezoneFn>(dlsym(g_kotlinLib, "hmpProbeTimezone"));
    if (g_hmpProbeTimezone == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpProbeTimezone failed: %{public}s", dlerror());
        return false;
    }

    g_hmpProbeHuks = reinterpret_cast<HmpProbeHuksFn>(dlsym(g_kotlinLib, "hmpProbeHuks"));
    if (g_hmpProbeHuks == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpProbeHuks failed: %{public}s", dlerror());
        return false;
    }

    g_hmpPlatformSelfTest = reinterpret_cast<HmpPlatformSelfTestFn>(dlsym(g_kotlinLib, "hmpPlatformSelfTest"));
    if (g_hmpPlatformSelfTest == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpPlatformSelfTest failed: %{public}s", dlerror());
        return false;
    }

    g_hmpScanSelfTest = reinterpret_cast<HmpScanSelfTestFn>(dlsym(g_kotlinLib, "hmpScanSelfTest"));
    if (g_hmpScanSelfTest == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpScanSelfTest failed: %{public}s", dlerror());
        return false;
    }

    g_hmpScanLibrary = reinterpret_cast<HmpScanLibraryFn>(dlsym(g_kotlinLib, "hmpScanLibrary"));
    if (g_hmpScanLibrary == nullptr) {
        OH_LOG_ERROR(LOG_APP, "dlsym hmpScanLibrary failed: %{public}s", dlerror());
        return false;
    }

    OH_LOG_INFO(LOG_APP, "libhmpmain.so loaded, hmpHello + hmpStart + hmpDbSelfTest + hmpDaoSelfTest + hmpProbeTimezone + hmpProbeHuks + hmpPlatformSelfTest + hmpScanSelfTest + hmpScanLibrary resolved");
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
 * 取 1 个 string 参数（沙箱目录），失败抛 JS 异常并返回 nullptr。
 */
static char* RequireDirArg(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value args[1] = { nullptr };
    if (napi_get_cb_info(env, info, &argc, args, nullptr, nullptr) != napi_ok || argc < 1) {
        napi_throw_error(env, nullptr, "selfTest(dir: string) 需要 1 个参数");
        return nullptr;
    }

    size_t len = 0;
    if (napi_get_value_string_utf8(env, args[0], nullptr, 0, &len) != napi_ok) {
        napi_throw_error(env, nullptr, "参数不是 string");
        return nullptr;
    }
    char* dir = new char[len + 1];
    size_t written = 0;
    if (napi_get_value_string_utf8(env, args[0], dir, len + 1, &written) != napi_ok) {
        delete[] dir;
        napi_throw_error(env, nullptr, "读取参数失败");
        return nullptr;
    }
    return dir;
}

/** 把 C 字符串结果回给 ArkTS。⚠ 返回的 const char* 归 Kotlin/Native 运行时所有，不 free。 */
static napi_value StringResult(napi_env env, const char* result) {
    napi_value out;
    napi_create_string_utf8(env, result, NAPI_AUTO_LENGTH, &out);
    return out;
}

/**
 * 从 napi_value 读 UTF-8 字符串（new[] 分配，调用方负责 delete[]）。
 * 供一次读多个参数的入口用（hmpStart 的三参数）。
 */
static char* StringArg(napi_env env, napi_value value) {
    size_t len = 0;
    if (napi_get_value_string_utf8(env, value, nullptr, 0, &len) != napi_ok) {
        return nullptr;
    }
    char* s = new char[len + 1];
    size_t written = 0;
    if (napi_get_value_string_utf8(env, value, s, len + 1, &written) != napi_ok) {
        delete[] s;
        return nullptr;
    }
    return s;
}

/**
 * Phase 2 DI 启动入口：设置沙箱目录 + 注入平台上下文（tzId/lang）+ Koin 装配 + 冒烟验证。
 * 必须先于 dbSelfTest / daoSelfTest 调用。
 */
static napi_value HmpStart(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    size_t argc = 3;
    napi_value args[3] = { nullptr };
    if (napi_get_cb_info(env, info, &argc, args, nullptr, nullptr) != napi_ok || argc < 3) {
        napi_throw_error(env, nullptr, "hmpStart(filesDir, tzId, lang) 需要 3 个参数");
        return nullptr;
    }
    char* filesDir = StringArg(env, args[0]);
    char* tzId = StringArg(env, args[1]);
    char* lang = StringArg(env, args[2]);
    if (filesDir == nullptr || tzId == nullptr || lang == nullptr) {
        delete[] filesDir;
        delete[] tzId;
        delete[] lang;
        napi_throw_error(env, nullptr, "hmpStart 参数读取失败");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "hmpStart start, dir=%{public}s tz=%{public}s lang=%{public}s", filesDir, tzId, lang);
    const char* result = g_hmpStart(filesDir, tzId, lang);
    OH_LOG_INFO(LOG_APP, "hmpStart result: %{public}s", result);

    delete[] filesDir;
    delete[] tzId;
    delete[] lang;
    return StringResult(env, result);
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

    char* dir = RequireDirArg(env, info);
    if (dir == nullptr) {
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "dbSelfTest start, dir=%{public}s", dir);
    const char* result = g_hmpDbSelfTest(dir);
    OH_LOG_INFO(LOG_APP, "dbSelfTest result: %{public}s", result);

    return StringResult(env, result);
}

/**
 * Phase 2 其余 18 个 DAO 的业务级自测入口（独立 dao_selftest.db，不碰应用库）。
 */
static napi_value DaoSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    char* dir = RequireDirArg(env, info);
    if (dir == nullptr) {
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "daoSelfTest start, dir=%{public}s", dir);
    const char* result = g_hmpDaoSelfTest(dir);
    OH_LOG_INFO(LOG_APP, "daoSelfTest result: %{public}s", result);

    return StringResult(env, result);
}

/**
 * Phase 3 P3-0 时区探针：app 进程视角验证 tzdata 候选路径可读性、musl
 * `localtime_r` 与 bundled SQLite `localtime` 的一致性（D5-01 HourBucketParity）。
 */
static napi_value ProbeTimezone(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "probeTimezone start");
    const char* result = g_hmpProbeTimezone();
    OH_LOG_INFO(LOG_APP, "probeTimezone result: %{public}s", result);

    return StringResult(env, result);
}

/**
 * Phase 3 P3-0 cinterop 尖刺 —— HUKS + hilog 探针：预编译平台 klib 直连
 * （platform.UniversalKeystoreKit / platform.PerformanceAnalysisKit.HiLog），
 * 覆盖 hilog 直打、HUKS AES-256-GCM 生成/存在/加解密回环/删除全生命周期。
 */
static napi_value ProbeHuks(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "probeHuks start");
    const char* result = g_hmpProbeHuks();
    OH_LOG_INFO(LOG_APP, "probeHuks result: %{public}s", result);

    return StringResult(env, result);
}

/**
 * Phase 3 P3-2 平台层自测：DateFormats 十函数时区锚点（绝对期望 + 与 SQL
 * strftime('localtime') 逐值比对，D5-01）+ WallClock + detectSystemLang。
 * P3-3 会并入 HUKS roundtrip。
 */
static napi_value PlatformSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "platformSelfTest start");
    const char* result = g_hmpPlatformSelfTest();
    OH_LOG_INFO(LOG_APP, "platformSelfTest result: %{public}s", result);

    return StringResult(env, result);
}

/**
 * Phase 3 P3-4 扫描自测：native 合成样本落盘 p3-samples → 真实链路扫描入库
 * （tag-parser 解析 + 封面落盘 + 三表 upsert）→ 逐字段硬核对。
 * 依赖 hmpStart 已跑（Koin + filesDir）。
 */
static napi_value ScanSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "scanSelfTest start");
    const char* result = g_hmpScanSelfTest();
    OH_LOG_INFO(LOG_APP, "scanSelfTest result: %{public}s", result);

    return StringResult(env, result);
}

/**
 * Phase 3 P3-5 曲库扫描入口：ArkTS 侧 picker 把音乐文件拷进沙箱后调用，
 * Kotlin 侧走 MusicRepository.loadMusicFromDevice()（与三端同源的落库路径）。
 * 依赖 hmpStart 已跑（Koin + filesDir）。
 */
static napi_value ScanLibrary(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }

    OH_LOG_INFO(LOG_APP, "scanLibrary start");
    const char* result = g_hmpScanLibrary();
    OH_LOG_INFO(LOG_APP, "scanLibrary result: %{public}s", result);

    return StringResult(env, result);
}

EXTERN_C_START
static napi_value Init(napi_env env, napi_value exports) {
    napi_property_descriptor desc[] = {
        { "hello", nullptr, Hello, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpStart", nullptr, HmpStart, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "dbSelfTest", nullptr, DbSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "daoSelfTest", nullptr, DaoSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "probeTimezone", nullptr, ProbeTimezone, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "probeHuks", nullptr, ProbeHuks, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "platformSelfTest", nullptr, PlatformSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "scanSelfTest", nullptr, ScanSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpScanLibrary", nullptr, ScanLibrary, nullptr, nullptr, nullptr, napi_default, nullptr }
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
