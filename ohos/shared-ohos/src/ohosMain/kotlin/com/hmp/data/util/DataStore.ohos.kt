package com.hmp.data.util

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.hmp.data.database.OhosAppPaths
import okio.Path.Companion.toPath

/**
 * 与 iOS（`PreferenceDataStoreFactory.createWithPath` + okio `Path`）同构。
 *
 * 沙箱无「默认目录」可猜：路径来自 [OhosAppPaths]（应用层经 N-API 桥传入的
 * `context.filesDir`）。okio 走 B 线 ohos 变体（`3.17.0-0.1.0-07`，依赖树已核实）。
 */
actual object DataStoreFactory {
    actual fun create(): DataStore<Preferences> =
        PreferenceDataStoreFactory.createWithPath(
            produceFile = { OhosAppPaths.require().toPath() / "player_preferences.preferences_pb" },
        )
}
