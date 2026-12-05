package com.hmp.data.database

import platform.posix.F_OK
import platform.posix.access

/**
 * 为什么必须是 expect（commonMain 的注释写得很清楚）：三端的"文件"语义不同
 * （`java.io.File` vs `NSFileManager`），而 `BundledSQLiteDriver.open()`
 * **会对不存在的路径直接建文件** —— 所以这件事必须问平台，不能猜。
 *
 * ohos 实现用 POSIX `access(path, F_OK)`：
 * - `F_OK` 只测存在性，不测读写权限（与 `AppDatabaseGuard` 的语义一致）
 * - 返回 0 表示存在，-1 表示不存在或不可达 —— 对守卫来说两者都按"没有库"处理
 *
 * ⚠ 不要改用「尝试打开」类 API：那会在库不存在时留下副作用。
 */
internal actual fun databaseFileExists(path: String): Boolean = access(path, F_OK) == 0
