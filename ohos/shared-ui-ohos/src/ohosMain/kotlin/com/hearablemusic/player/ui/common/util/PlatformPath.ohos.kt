package com.hearablemusic.player.ui.common.util

import com.hmp.data.util.parentPathOf

/** Phase 4 actual：与 desktop 同构，走共享的 [parentPathOf]（D2-13，正斜杠为 ohos 路径分隔符）。 */
actual fun fileParentOf(path: String): String? = parentPathOf(path, "/")
