package com.hmp.data.util

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences

/**
 * Phase 1 桩。
 *
 * Phase 3 实现要点：
 * - **沙箱没有"默认目录"可猜**：路径必须由应用层（ArkTS 侧 `context.filesDir`）
 *   经 N-API 桥传入，不能照 iOS 的 `NSDocumentDirectory` 写法。
 * - iOS 侧用 `PreferenceDataStoreFactory.createWithPath` + okio `Path`；
 *   ohos 侧需确认 okio 的 ohos 变体（`okio 3.17.0-0.1.0-07`）可用，否则改用平台文件 API。
 */
actual object DataStoreFactory {
    actual fun create(): DataStore<Preferences> =
        error("Phase 3: 需应用层传入沙箱路径（ohos 无默认目录可猜）")
}
