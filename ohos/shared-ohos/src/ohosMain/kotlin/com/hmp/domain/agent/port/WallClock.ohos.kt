package com.hmp.domain.agent.port

import com.hmp.data.util.ohosIsoWeekday
import com.hmp.data.util.ohosLocalFields
import com.hmp.data.util.ohosNowEpochSec
import com.hmp.platform.OhosPlatformContext

/**
 * WallClock 的 ohos actual（P3-2）—— 复用 DateFormats 的 POSIX 口径。
 *
 * - `hourOfDay` 是**本地时区**小时（`localtime_r`，与 SQL `localtime` 同源，
 *   D5-01 / HourBucketParity 判据）。
 * - `dayOfWeek` 是 ISO（1=周一…7=周日）；`tm_wday` 是 0=周日，已换算。
 * - TZ 由 [OhosPlatformContext.inject]（hmpStart）注入，未注入即 fail fast。
 */
actual fun currentLocalMoment(): LocalMoment {
    OhosPlatformContext.requireTzId()
    val f = ohosLocalFields(ohosNowEpochSec())
    return LocalMoment(
        hourOfDay = f.hour,
        dayOfWeek = ohosIsoWeekday(f.wday),
    )
}
