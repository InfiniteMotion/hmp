package com.hearablemusic.player.ui.common.dialogs.base

import androidx.compose.ui.window.DialogProperties

/** Phase 4 actual：ohos 无 Android 的 decorFitsSystemWindows 概念，与 iOS/desktop 同款。 */
internal actual fun scrimDialogProperties(): DialogProperties = DialogProperties(
    usePlatformDefaultWidth = false,
)
