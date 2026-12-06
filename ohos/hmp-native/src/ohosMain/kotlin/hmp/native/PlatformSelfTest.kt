package hmp.native

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.hmp.data.database.OhosAppPaths
import com.hmp.data.database.currentTimeMillis
import com.hmp.data.util.currentHour
import com.hmp.data.util.formatMmddFromMillis
import com.hmp.data.util.localDateString
import com.hmp.data.util.localDayOfWeekIso
import com.hmp.data.util.localDayRange
import com.hmp.data.util.localDayStartMs
import com.hmp.data.util.localHourOfDay
import com.hmp.data.util.millisUntilNextLocalMidnight
import com.hmp.data.util.parseDateToMillis
import com.hmp.data.util.SecureStorageHelper
import com.hmp.data.util.todayDateString
import com.hmp.domain.agent.port.currentLocalMoment
import com.hmp.domain.agent.runtime.i18n.detectSystemLang
import com.hmp.platform.OhosPlatformContext
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.toKString
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fwrite
import platform.posix.getenv
import platform.posix.memcpy
import platform.posix.setenv
import platform.posix.tzset
import platform.posix.unsetenv

/**
 * 一组对照：(TZ, epoch 秒, 期望本地日期, 期望小时, 期望 ISO 星期, 期望当日 00:00 的 epoch 秒)。
 * 期望值与 P3-0 时区探针的锚点矩阵一致（DST 冬夏对 + UTC+8 常规位）。
 */
private class TzAnchor(
    val tz: String,
    val epochSec: Long,
    val date: String,
    val hour: Int,
    val isoWday: Int,
    val startSec: Long,
)

@OptIn(ExperimentalNativeApi::class, ExperimentalForeignApi::class)
@CName("hmpPlatformSelfTest")
fun hmpPlatformSelfTest(): String {
    val originalTz = getenv("TZ")?.toKString()
    val log = StringBuilder()
    val failures = mutableListOf<String>()

    /** 分段兜底：定位 NPE 这类无消息异常落在哪一段（P3-2 首跑踩过，保留）。 */
    fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            failures.add("$name ${e::class.simpleName}: ${e.message}")
            log.append("ERR@$name; ")
        }
    }

    try {
        // 0. 启动注入就位（hmpStart 已跑）
        log.append("injected tz=${OhosPlatformContext.requireTzId()} lang=${OhosPlatformContext.requireLang()}; ")

        // 1. DateFormats 锚点：绝对期望值 + 与 SQL strftime('localtime') 逐值比对（D5-01 硬判据）
        val anchors = listOf(
            // 1760000000 = 2025-10-09T08:53:20Z → +08 本地 16:53:20，周四；本地零点 = Oct 8 16:00Z
            TzAnchor("Asia/Shanghai", 1760000000L, "2025-10-09", 16, 4, 1759939200L),
            // 1736942400 = 2025-01-15T12:00:00Z → EST(-5) 本地 07:00，周三
            TzAnchor("America/New_York", 1736942400L, "2025-01-15", 7, 3, 1736917200L),
            // 1752580800 = 2025-07-15T12:00:00Z → EDT(-4) 本地 08:00，周二
            TzAnchor("America/New_York", 1752580800L, "2025-07-15", 8, 2, 1752552000L),
        )

        step("open") {
            // conn 供锚点循环用：把 open 移进 step 内会出作用域，这里只测、重建在下面
        }
        val conn = BundledSQLiteDriver().open(":memory:")
        try {
            for (a in anchors) {
                setenv("TZ", a.tz, 1)
                tzset()
                val ms = a.epochSec * 1000L

                // Kotlin 侧（DateFormats 十函数中的锚点覆盖面）
                var kDate = "?"
                var kHour = -1
                var kWday = -1
                var kStart = -1L
                var kRange: Pair<Long, Long>? = null
                var kParse: Long? = null
                var kMmdd = "?"
                step("k-${a.tz}") {
                    kDate = localDateString(ms)
                    kHour = localHourOfDay(ms)
                    kWday = localDayOfWeekIso(ms)
                    kStart = localDayStartMs(ms)
                    kRange = localDayRange(kDate)
                    kParse = parseDateToMillis(a.date)
                    kMmdd = formatMmddFromMillis(ms)
                }

                // SQL 侧（bundled SQLite，同一 musl、同一 TZ；unixepoch 吃秒不吃毫秒）
                val sql = "SELECT strftime('%H', ${a.epochSec}, 'unixepoch', 'localtime')," +
                    " strftime('%Y-%m-%d', ${a.epochSec}, 'unixepoch', 'localtime')," +
                    " strftime('%w', ${a.epochSec}, 'unixepoch', 'localtime')," +
                    " strftime('%s', '${a.date}', 'utc')"
                step("sql-${a.tz}") {
                    conn.prepare(sql).use { stmt ->
                        if (!stmt.step()) {
                            failures.add("sql-no-row tz=${a.tz}")
                            return@use
                        }
                        val sHour = stmt.getText(0).toInt()
                        val sDate = stmt.getText(1)
                        val sWday = stmt.getText(2).toInt()
                        val sStartSec = stmt.getText(3).toLong()

                        // 期望值断言（绝对锚点）
                        if (kDate != a.date) failures.add("kDate tz=${a.tz}: $kDate want=${a.date}")
                        if (kHour != a.hour) failures.add("kHour tz=${a.tz}: $kHour want=${a.hour}")
                        if (kWday != a.isoWday) failures.add("kWday tz=${a.tz}: $kWday want=${a.isoWday}")
                        if (kStart != a.startSec * 1000L) failures.add("kStart tz=${a.tz}: $kStart want=${a.startSec * 1000L}")
                        // SQL parity（D5-01：Kotlin 与 SQL 必须逐值同源）
                        if (kHour != sHour) failures.add("hour-parity tz=${a.tz}: k=$kHour sql=$sHour")
                        if (kDate != sDate) failures.add("date-parity tz=${a.tz}: k=$kDate sql=$sDate")
                        if (kWday != if (sWday == 0) 7 else sWday) failures.add("wday-parity tz=${a.tz}: k=$kWday sql=$sWday")
                        if (kStart != sStartSec * 1000L) failures.add("start-parity tz=${a.tz}: k=$kStart sql=${sStartSec * 1000L}")
                        // 内部一致性：range 首值 == dayStart；parse == dayStart；mm-dd == 日期子串
                        val range = kRange
                        if (range?.first != kStart) failures.add("range-start tz=${a.tz}: ${range?.first} want=$kStart")
                        if (range == null || range.second - range.first != 86_400_000L) {
                            failures.add("range-span tz=${a.tz}: $range")
                        }
                        if (kParse != kStart) failures.add("parse tz=${a.tz}: $kParse want=$kStart")
                        if (kMmdd != a.date.substring(5)) failures.add("mmdd tz=${a.tz}: $kMmdd want=${a.date.substring(5)}")

                        log.append("tz=${a.tz} k=$kDate/${kHour}h/w$kWday sql=$sDate/${sHour}h; ")
                    }
                }
            }
        } finally {
            conn.close()
        }

        // 2. 恢复注入的 TZ，检查 now 系函数（值随设备时钟，只做范围/一致性）
        if (originalTz == null) unsetenv("TZ") else setenv("TZ", originalTz, 1)
        tzset()
        var today = "?"
        var untilMidnight = -1L
        var hourNow = -1
        step("now") {
            val nowMs = currentTimeMillis()
            today = todayDateString()
            untilMidnight = millisUntilNextLocalMidnight()
            if (today != localDateString(nowMs)) {
                // 两次调用跨本地零点才会出现，软性记录不判死
                log.append("note: midnight-crossed today=$today; ")
            }
            if (untilMidnight !in 0..90_000_000L) failures.add("untilMidnight=$untilMidnight")
            hourNow = currentHour()
            if (hourNow !in 0..23) failures.add("currentHour=$hourNow")
            log.append("now today=$today hour=$hourNow untilMidnight=${untilMidnight}ms; ")
        }

        // 3. WallClock（复用同一 POSIX 口径）
        var momentHour = -1
        var momentWday = -1
        step("moment") {
            val moment = currentLocalMoment()
            momentHour = moment.hourOfDay
            momentWday = moment.dayOfWeek
            if (momentHour !in 0..23 || momentWday !in 1..7) failures.add("moment=$moment")
            log.append("moment=${momentHour}h/w${momentWday}; ")
        }

        // 4. detectSystemLang（zh* → ZH，其余 → EN；此处记录设备实际值）
        step("lang") {
            val lang = detectSystemLang()
            if (lang.name != "ZH" && lang.name != "EN") failures.add("lang=$lang")
            log.append("lang=$lang; ")
        }

        // 5. HUKS SecureStorageHelper roundtrip（P3-3：密钥在 HUKS、getentropy 随机 IV、Base64(iv‖cipher‖tag)）
        step("secure") {
            val secret = "HMP-selftest-secret-1760000000"
            val enc = SecureStorageHelper.encrypt(secret)
            check(enc != secret) { "加密输出等于明文" }
            check(enc.length > 40) { "密文过短: ${enc.length}" }
            val dec = SecureStorageHelper.decrypt(enc)
            check(dec == secret) { "roundtrip 不一致" }
            val enc2 = SecureStorageHelper.encrypt(secret)
            check(enc != enc2) { "两次加密相同（IV 未随机）" }
            val dec2 = SecureStorageHelper.decrypt(enc2)
            check(dec2 == secret) { "第二次 roundtrip 不一致" }
            log.append("secure roundtrip=ok len=${enc.length}; ")
        }

        // 6. 跨进程解密（P3-3 验收硬信号）：上一进程加密落盘的密文，本进程用
        //    HUKS 持久密钥解开 —— 证明密钥在 HUKS 里跨重启存活、格式自洽。
        step("secure-cross") {
            val secret = "HMP-CROSS-RESTART-SECRET-V1"
            val path = "${OhosAppPaths.filesDir}/.selftest-secret"
            val previous = readFileOrNull(path)
            if (previous != null) {
                val decOld = SecureStorageHelper.decrypt(previous)
                check(decOld == secret) { "跨进程解密不一致" }
                log.append("cross-restart decrypt=ok; ")
            } else {
                log.append("cross-restart first-run; ")
            }
            writeFile(path, SecureStorageHelper.encrypt(secret))
        }

        if (failures.isEmpty()) {
            log.append("PLATFORM-SELFTEST-OK")
        } else {
            log.append("PLATFORM-SELFTEST-FAIL: ${failures.joinToString(" | ")}")
        }
        return log.toString()
    } catch (e: Throwable) {
        return "$log FAIL[${e::class.simpleName}]: ${e.message}"
    } finally {
        if (originalTz == null) unsetenv("TZ") else setenv("TZ", originalTz, 1)
        tzset()
    }
}

/** 读小文件（≤512B，自测密文专用）；不存在或空返回 null。 */
@OptIn(ExperimentalForeignApi::class)
private fun readFileOrNull(path: String): String? = memScoped {
    val f = fopen(path, "rb") ?: return@memScoped null
    try {
        val cap = 512
        val buf = allocArray<ByteVar>(cap)
        val n = fread(buf, 1u, cap.toULong(), f).toInt()
        if (n <= 0) return@memScoped null
        val out = ByteArray(n)
        out.usePinned { pinned -> memcpy(pinned.addressOf(0), buf, n.toULong()) }
        out.decodeToString()
    } finally {
        fclose(f)
    }
}

/** 写小文件（覆盖写，自测密文专用）。 */
@OptIn(ExperimentalForeignApi::class)
private fun writeFile(path: String, content: String) {
    memScoped {
        val f = fopen(path, "wb") ?: error("fopen($path) 失败")
        try {
            val bytes = content.encodeToByteArray()
            bytes.usePinned { pinned ->
                val n = fwrite(pinned.addressOf(0), 1u, bytes.size.toULong(), f).toInt()
                check(n == bytes.size) { "fwrite 只写了 $n/${bytes.size}" }
            }
        } finally {
            fclose(f)
        }
    }
}
