package com.hearablemusic.player.ui.platform

import androidx.compose.runtime.Composable

/** Phase 4 actual：ohos 沉浸逻辑由 ArkTS 壳管理，Compose 侧返回 null（调用方跳过即可）。 */
@Composable
actual fun rememberStatusBarsController(): StatusBarsController? = null
