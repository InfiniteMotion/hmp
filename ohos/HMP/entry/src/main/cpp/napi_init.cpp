#include "napi/native_api.h"
#include "libhmpmain_api.h"
#include <string>
#include <vector>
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
// K/N 的 CPointer<napi_value__> 在 C ABI 就是 napi_value（napi_value = napi_value__*）
typedef napi_value (*HmpComposeDemoFn)(napi_env);
typedef const char* (*HmpPlaybackSelfTestFn)(const char*);
typedef const char* (*HmpCtrlSelfTestFn)();
typedef const char* (*HmpAvSessionSelfTestFn)();
typedef const char* (*HmpPlatformBridgeSelfTestFn)();
typedef const char* (*HmpTakeRequestFn)();
typedef const char* (*HmpPostRequestFn)(const char*, const char*);
typedef const char* (*HmpPostImportProgressFn)(const char*, int, int);
typedef const char* (*HmpPostImportResultFn)(const char*, int, int, int, int, const char*, const char*);
// Compose C API 初始化：把 ArkUIViewControllerWrapper 等 napi 类注册到 exports。
// 官方 ovCompose-sample 在 Init 里第一句就调它；缺了它 controller.getId() 会拿到野指针。
typedef void (*ComposeArkUIInitFn)(napi_env, napi_value);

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
static HmpComposeDemoFn g_hmpComposeDemo = nullptr;
static ComposeArkUIInitFn g_composeArkUIInit = nullptr;
static HmpPlaybackSelfTestFn g_hmpPlaybackSelfTest = nullptr;
static HmpCtrlSelfTestFn g_hmpCtrlSelfTest = nullptr;
static HmpAvSessionSelfTestFn g_hmpAvSessionSelfTest = nullptr;
static HmpPlatformBridgeSelfTestFn g_hmpPlatformBridgeSelfTest = nullptr;
static HmpTakeRequestFn g_hmpTakeRequest = nullptr;
static HmpPostRequestFn g_hmpPostRequest = nullptr;
static HmpPostImportProgressFn g_hmpPostImportProgress = nullptr;
static HmpPostImportResultFn g_hmpPostImportResult = nullptr;

/**
 * 加载 Kotlin/Native 共享库。
 *
 * 关键：Kotlin .so **不进 CMake 链接**，运行时 dlopen —— 这样 Kotlin/Native 的
 * 链接参数与 hap 的原生构建完全解耦，CMake 不需要知道 Kotlin 的存在。
 *
 * 必须 RTLD_LAZY：社区案例踩过这个坑（RTLD_NOW 会在符号尚未就绪时失败）。
 */
static bool LoadKotlinLib() {
    // 官方 ovCompose-sample 路线：libhmpmain.so / libskikobridge.so 由 CMake 直接链接
    // （见 CMakeLists.txt），链接期就把所有符号绑定好了。不再 dlopen + dlsym ——
    // 那条路在 skikobridge_* 上 PLT 惰性解析会跳到错误地址（实测 pc 落进 openssl 区）。
    if (g_hmpHello != nullptr) {
        return true;
    }

    g_hmpHello = hmpHello;
    g_hmpStart = hmpStart;
    g_hmpDbSelfTest = hmpDbSelfTest;
    g_hmpDaoSelfTest = hmpDaoSelfTest;
    g_hmpProbeTimezone = hmpProbeTimezone;
    g_hmpProbeHuks = hmpProbeHuks;
    g_hmpPlatformSelfTest = hmpPlatformSelfTest;
    g_hmpScanSelfTest = hmpScanSelfTest;
    g_hmpScanLibrary = hmpScanLibrary;
    g_hmpComposeDemo = reinterpret_cast<HmpComposeDemoFn>(hmpComposeDemo);
    g_composeArkUIInit = reinterpret_cast<ComposeArkUIInitFn>(androidx_compose_ui_arkui_init);
    g_hmpPlaybackSelfTest = hmpPlaybackSelfTest;
    g_hmpCtrlSelfTest = hmpPlaybackControllerSelfTest;
    g_hmpAvSessionSelfTest = hmpAvSessionSelfTest;
    g_hmpPlatformBridgeSelfTest = hmpPlatformBridgeSelfTest;
    g_hmpTakeRequest = hmpTakeRequest;
    g_hmpPostRequest = hmpPostRequest;
    g_hmpPostImportProgress = hmpPostImportProgress;
    g_hmpPostImportResult = hmpPostImportResult;

    OH_LOG_INFO(LOG_APP, "Kotlin .so linked at build time; hmpHello..hmpComposeDemo resolved");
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

/** P5-1：调用 Kotlin/Native 的 AVPlayer 最小自测（入参为曲目路径）。 */
static napi_value PlaybackSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }
    size_t argc = 1;
    napi_value args[1] = {nullptr};
    napi_get_cb_info(env, info, &argc, args, nullptr, nullptr);
    if (argc < 1) {
        napi_throw_error(env, nullptr, "hmpPlaybackSelfTest requires a file path");
        return nullptr;
    }
    size_t len = 0;
    napi_get_value_string_utf8(env, args[0], nullptr, 0, &len);
    std::vector<char> buf(len + 1, '\0');
    napi_get_value_string_utf8(env, args[0], buf.data(), len + 1, &len);
    const char* result = g_hmpPlaybackSelfTest(buf.data());
    napi_value out;
    napi_create_string_utf8(env, result ? result : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** P5-2：PlaybackController 引擎自测（无参，内部从 Room 取真实曲目）。 */
static napi_value PlaybackControllerSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }
    const char* result = g_hmpCtrlSelfTest();
    napi_value out;
    napi_create_string_utf8(env, result ? result : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** P5 收口：AVSession 通知栏命令回调自测（无参）。 */
static napi_value AvSessionSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }
    const char* result = g_hmpAvSessionSelfTest();
    OH_LOG_INFO(LOG_APP, "avSessionSelfTest result: %{public}s", result ? result : "(null)");
    napi_value out;
    napi_create_string_utf8(env, result ? result : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** Phase 5 补齐：平台层接口接线验收（deps 注入 / 请求桥闭环 / 收藏落库 / 定时器）。 */
static napi_value PlatformBridgeSelfTest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }
    const char* result = g_hmpPlatformBridgeSelfTest();
    OH_LOG_INFO(LOG_APP, "platformBridgeSelfTest result: %{public}s", result ? result : "(null)");
    napi_value out;
    napi_create_string_utf8(env, result ? result : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** 通用请求桥：拾取一笔待处理请求（`TYPE|TOKEN|fields`；空串=无请求或上一笔未回填）。 */
static napi_value TakeRequest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) { napi_throw_error(env, nullptr, "libhmpmain.so load failed"); return nullptr; }
    const char* raw = g_hmpTakeRequest();
    napi_value out;
    napi_create_string_utf8(env, raw ? raw : "", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** 从 napi 参数读取 UTF-8 字符串到 std::vector（C++17 data() 非 const）。 */
static std::string ReadUtf8Arg(napi_env env, napi_value value) {
    size_t len = 0;
    napi_get_value_string_utf8(env, value, nullptr, 0, &len);
    std::vector<char> buf(len + 1, '\0');
    napi_get_value_string_utf8(env, value, buf.data(), len + 1, &len);
    return std::string(buf.data(), len);
}

/** 通用请求桥：回填结果（payload 用 SOH \u0001 分隔；token 不匹配则丢弃）。 */
static napi_value PostRequest(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) { napi_throw_error(env, nullptr, "libhmpmain.so load failed"); return nullptr; }
    size_t argc = 2;
    napi_value args[2] = {nullptr, nullptr};
    napi_get_cb_info(env, info, &argc, args, nullptr, nullptr);
    if (argc < 2) { napi_throw_error(env, nullptr, "expected (token, payload)"); return nullptr; }
    std::string token = ReadUtf8Arg(env, args[0]);
    std::string payload = ReadUtf8Arg(env, args[1]);
    const char* diag = g_hmpPostRequest(token.c_str(), payload.c_str());
    napi_value out;
    napi_create_string_utf8(env, diag ? diag : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** 导入进度上报（不结束在途请求，可多次调用）。 */
static napi_value PostImportProgress(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) { napi_throw_error(env, nullptr, "libhmpmain.so load failed"); return nullptr; }
    size_t argc = 3;
    napi_value args[3] = {nullptr, nullptr, nullptr};
    napi_get_cb_info(env, info, &argc, args, nullptr, nullptr);
    if (argc < 3) { napi_throw_error(env, nullptr, "expected (token, done, total)"); return nullptr; }
    std::string token = ReadUtf8Arg(env, args[0]);
    int32_t done = 0;
    int32_t total = 0;
    napi_get_value_int32(env, args[1], &done);
    napi_get_value_int32(env, args[2], &total);
    const char* diag = g_hmpPostImportProgress(token.c_str(), done, total);
    napi_value out;
    napi_create_string_utf8(env, diag ? diag : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** 导入终态回填（统计 + 路径 + 失败原因），并结束在途请求。 */
static napi_value PostImportResult(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) { napi_throw_error(env, nullptr, "libhmpmain.so load failed"); return nullptr; }
    size_t argc = 7;
    napi_value args[7] = {nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr};
    napi_get_cb_info(env, info, &argc, args, nullptr, nullptr);
    if (argc < 7) { napi_throw_error(env, nullptr, "expected (token, selected, copied, skipped, failed, paths, errors)"); return nullptr; }
    std::string token = ReadUtf8Arg(env, args[0]);
    int32_t nums[4] = {0, 0, 0, 0};
    for (int i = 0; i < 4; i++) {
        napi_get_value_int32(env, args[i + 1], &nums[i]);
    }
    std::string paths = ReadUtf8Arg(env, args[5]);
    std::string errors = ReadUtf8Arg(env, args[6]);
    const char* diag = g_hmpPostImportResult(token.c_str(), nums[0], nums[1], nums[2], nums[3],
        paths.c_str(), errors.c_str());
    napi_value out;
    napi_create_string_utf8(env, diag ? diag : "(null)", NAPI_AUTO_LENGTH, &out);
    return out;
}

/** Phase 5 demo：创建 Compose 控制器，ArkTS 侧把它交给 @cpf-kmp-cmp/compose 的 Compose 组件挂载。 */
static napi_value ComposeDemo(napi_env env, napi_callback_info info) {
    if (!LoadKotlinLib()) {
        napi_throw_error(env, nullptr, "libhmpmain.so load failed");
        return nullptr;
    }
    return g_hmpComposeDemo(env);
}

EXTERN_C_START
static napi_value Init(napi_env env, napi_value exports) {
    // 第一步就得注册 Compose 的 napi 类（官方 ovCompose-sample 的 Init 同款）
    if (LoadKotlinLib()) {
        g_composeArkUIInit(env, exports);
    } else {
        OH_LOG_ERROR(LOG_APP, "compose arkui init skipped: libhmpmain.so not loaded");
    }

    napi_property_descriptor desc[] = {
        { "hello", nullptr, Hello, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpStart", nullptr, HmpStart, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "dbSelfTest", nullptr, DbSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "daoSelfTest", nullptr, DaoSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "probeTimezone", nullptr, ProbeTimezone, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "probeHuks", nullptr, ProbeHuks, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "platformSelfTest", nullptr, PlatformSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "scanSelfTest", nullptr, ScanSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpScanLibrary", nullptr, ScanLibrary, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpComposeDemo", nullptr, ComposeDemo, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpPlaybackSelfTest", nullptr, PlaybackSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpPlaybackControllerSelfTest", nullptr, PlaybackControllerSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpAvSessionSelfTest", nullptr, AvSessionSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpPlatformBridgeSelfTest", nullptr, PlatformBridgeSelfTest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpTakeRequest", nullptr, TakeRequest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpPostRequest", nullptr, PostRequest, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpPostImportProgress", nullptr, PostImportProgress, nullptr, nullptr, nullptr, napi_default, nullptr },
        { "hmpPostImportResult", nullptr, PostImportResult, nullptr, nullptr, nullptr, napi_default, nullptr }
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
