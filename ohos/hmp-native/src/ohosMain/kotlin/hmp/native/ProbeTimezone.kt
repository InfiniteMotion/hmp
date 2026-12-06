package hmp.native

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.posix.R_OK
import platform.posix.access
import platform.posix.getenv
import platform.posix.localtime_r
import platform.posix.setenv
import platform.posix.time
import platform.posix.time_tVar
import platform.posix.tm
import platform.posix.tzset
import platform.posix.unsetenv

/** 一组对照：(TZ 值, epoch, 期望的 localtime 字符串)。tz 为 null 表示不设 TZ。 */
private class TzCase(val tz: String?, val epoch: Long, val expect: String)

private fun pad2(n: Int): String = if (n < 10) "0$n" else n.toString()

/** 与 SQL `strftime('%Y-%m-%d %H:%M:%S')` 逐字符同构（不含时区后缀）。 */
@OptIn(ExperimentalForeignApi::class)
private fun formatTm(t: tm): String =
    "${t.tm_year + 1900}-${pad2(t.tm_mon + 1)}-${pad2(t.tm_mday)} " +
        "${pad2(t.tm_hour)}:${pad2(t.tm_min)}:${pad2(t.tm_sec)}"

/**
 * Phase 3 P3-0 时区尖刺 —— 计划见 `.deveco/plans/1796481285829-hidden-wolf.md`。
 *
 * 要回答的三个问题（全部在 **app 进程**视角 —— 模拟器 shell 被 SELinux 挡住探不了）：
 *  1. OHOS musl 的 tzdata 候选路径里，app 能读哪个？宿主机镜像取证已确认
 *     `/system/etc/zoneinfo/tzdata`（打包 IANA 库，tzdata2026f）存在且 0644，
 *     这里验证运行期 app 读权限。
 *  2. `setenv("TZ", ...) + localtime_r` 是否真给出 IANA 区位（含 DST）？
 *  3. bundled SQLite 的 `localtime` 修饰符与 musl `localtime_r` 是否同源一致？
 *     —— D5-01 HourBucketParity 判据：DAO 的 `strftime('%H', ..., 'localtime')` 与
 *     Kotlin 侧 DateFormats 必须同一时区语义，否则小时桶分桶错乱。
 *
 * 对照矩阵含 POSIX TZ 回退串（`CST-8`）—— 决策树降级分支的行为也一并取证。
 *
 * 不留痕：结束时把 TZ 恢复原值（原本未设则 unset），探针自身无独立库文件
 * （`:memory:`），不写沙箱。
 */
@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("hmpProbeTimezone")
fun hmpProbeTimezone(): String {
    val originalTz = getenv("TZ")?.toKString()
    val log = StringBuilder()
    val failures = mutableListOf<String>()
    try {
        // 0. 进程初始 TZ（K/N 运行时不设它；系统注入才有值）
        log.append("tz0=${originalTz ?: "<unset>"}; ")

        // 1. musl tzdata 候选路径的可读性（0 = 可读；-1 = 不可读/不存在）
        for (p in listOf(
            "/etc/localtime",
            "/etc/tzdata_distro/tzdata",
            "/etc/zoneinfo/tzdata",
            "/system/etc/zoneinfo/tzdata",
            "/usr/share/zoneinfo/tzdata",
            "/share/zoneinfo/tzdata",
        )) {
            log.append("r[$p]=${access(p, R_OK)}; ")
        }

        // 2. 对照矩阵：命名区（含 DST 切换）+ POSIX 回退串
        val cases = listOf(
            TzCase("Asia/Shanghai", 0L, "1970-01-01 08:00:00"),
            TzCase("Asia/Shanghai", 1760000000L, "2025-10-09 16:53:20"), // 1760000000 = 2025-10-09T08:53:20Z
            TzCase("America/New_York", 1736942400L, "2025-01-15 07:00:00"), // EST 冬令
            TzCase("America/New_York", 1752580800L, "2025-07-15 08:00:00"), // EDT 夏令
            TzCase("CST-8", 1760000000L, "2025-10-09 16:53:20"), // POSIX 回退分支
        )

        val conn = BundledSQLiteDriver().open(":memory:")
        try {
            for (c in cases) {
                if (c.tz == null) unsetenv("TZ") else setenv("TZ", c.tz, 1)
                tzset()
                memScoped {
                    val epochRef = alloc<time_tVar>()
                    epochRef.value = c.epoch
                    val t = alloc<tm>()
                    if (localtime_r(epochRef.ptr, t.ptr) == null) {
                        failures.add("localtime_r=null tz=${c.tz}")
                        return@memScoped
                    }
                    val kStr = formatTm(t)
                    val sql = "SELECT strftime('%Y-%m-%d %H:%M:%S', ${c.epoch}, 'unixepoch', 'localtime')"
                    conn.prepare(sql).use { stmt ->
                        if (!stmt.step()) {
                            failures.add("sql-no-row tz=${c.tz}")
                        } else {
                            val sStr = stmt.getText(0)
                            if (kStr != sStr) failures.add("k-vs-sql tz=${c.tz}: k=$kStr sql=$sStr")
                            if (kStr != c.expect) failures.add("k-vs-expect tz=${c.tz}: k=$kStr want=${c.expect}")
                            val tag = if (kStr == sStr && kStr == c.expect) "OK" else "BAD"
                            log.append("tz=${c.tz} gmt=${t.tm_gmtoff} dst=${t.tm_isdst} k=$kStr sql=$sStr $tag; ")
                        }
                    }
                }
            }
        } finally {
            conn.close()
        }

        // 3. 默认行为（恢复原 TZ）：记录不判对错 —— 设备区由系统定，探针只取证
        if (originalTz == null) unsetenv("TZ") else setenv("TZ", originalTz, 1)
        tzset()
        memScoped {
            val nowRef = alloc<time_tVar>()
            time(nowRef.ptr)
            val t = alloc<tm>()
            if (localtime_r(nowRef.ptr, t.ptr) != null) {
                log.append("default gmt=${t.tm_gmtoff} local=${formatTm(t)}; ")
            }
        }

        if (failures.isEmpty()) {
            log.append("TZ-PROBE-OK")
        } else {
            log.append("TZ-PROBE-FAIL: ${failures.joinToString(" | ")}")
        }
        return log.toString()
    } catch (e: Throwable) {
        return "$log FAIL[${e::class.simpleName}]: ${e.message}"
    } finally {
        if (originalTz == null) unsetenv("TZ") else setenv("TZ", originalTz, 1)
        tzset()
    }
}
