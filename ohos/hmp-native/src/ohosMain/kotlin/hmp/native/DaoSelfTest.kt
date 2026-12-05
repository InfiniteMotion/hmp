package hmp.native

import com.hmp.data.database.AgentAuditLog
import com.hmp.data.database.AgentMessage
import com.hmp.data.database.AgentTask
import com.hmp.data.database.ForgottenDeliveryEntity
import com.hmp.data.database.HelloCardCache
import com.hmp.data.database.HelloReportNarrativeEntity
import com.hmp.data.database.ListeningDuration
import com.hmp.data.database.Music
import com.hmp.data.database.MusicExtra
import com.hmp.data.database.MusicLabel
import com.hmp.data.database.OhosAppPaths
import com.hmp.data.database.PlaybackHistory
import com.hmp.data.database.Playlist
import com.hmp.data.database.TokenLedgerEntry
import com.hmp.data.database.UserInfo
import com.hmp.data.database.UserProfileEvidenceEntity
import com.hmp.data.database.UserProfileNarrativeEntity
import com.hmp.data.database.UserProfilePortraitEntity
import com.hmp.data.database.getDatabaseBuilder
import com.hmp.data.database.getRoomDatabase
import com.hmp.data.database.myenum.LabelCategory
import com.hmp.data.database.myenum.LabelName
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.CName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import platform.posix.remove

/**
 * Phase 2 其余 18 个 DAO 的**业务级**验证（PlaylistDao 已由 [hmpDbSelfTest] 端到端覆盖）。
 *
 * 与 DbSelfTest 的分工：机制级语义（建库 / autoGenerate 回填 / trigger-based Flow
 * invalidation）已验证过；这里按业务语义逐 DAO 走一遍关键路径，每个 DAO 一个 section，
 * 失败时日志定位到具体 section。
 *
 * 独立库 `dao_selftest.db`，不污染应用库 `music_database.db`。
 * 每次运行前删旧库，保证可重复执行（Phase 2 坑 8 的教训：hdc install 覆盖安装不清沙箱）。
 *
 * 覆盖的 Room 机制清单（生成代码与移植 runtime 的交叉面）：
 *   - @Relation 嵌套读取（MusicInfo：extra + userInfo）—— 走移植的 androidx.collection
 *     LongSparseArray 路径
 *   - @Transaction 默认方法（incrementPlayCount / replaceAll / addSongAndRefresh /
 *     reorderAndRefresh 两阶段重排）
 *   - @Upsert（MusicExtraDao.upsertAll）
 *   - INSERT OR IGNORE（UserProfileEvidenceDao，重复返回 -1 且不改 id）
 *   - TypeConverter（LabelCategory/LabelName 枚举、HelloCard 的 List<String>）
 *   - INSERT INTO ... SELECT（PlaylistItemDao.insertWithNextOrder）
 *   - FK CASCADE（playlist → playlist_item；生成代码 onOpen 里 `PRAGMA foreign_keys = ON`）
 *   - strftime / GROUP BY / LEFT JOIN / 子查询（PlaybackHistory / TokenLedger / 总览）
 */
@OptIn(ExperimentalNativeApi::class)
@CName("hmpDaoSelfTest")
fun hmpDaoSelfTest(dbDir: String): String {
    val log = StringBuilder()
    return try {
        runBlocking {
            OhosAppPaths.filesDir = dbDir
            val dbPath = "$dbDir/dao_selftest.db"
            // 清掉上次的自测库（连同 WAL/SHM 伴生文件），保证每次从空库起跑
            remove(dbPath)
            remove("$dbPath-wal")
            remove("$dbPath-shm")

            val db = getRoomDatabase(getDatabaseBuilder(dbPath))
            var passed = 0

            // 失败时把 section 名拼进日志再抛出，N-API 侧能直接看到挂在哪个 DAO
            suspend fun section(name: String, body: suspend () -> Unit) {
                try {
                    body()
                    log.append("$name=ok; ")
                    passed++
                } catch (e: Throwable) {
                    log.append("$name=FAIL[${e::class.simpleName}: ${e.message}]")
                    throw e
                }
            }

            // ── MusicDao：批量 REPLACE 落库 / 软删恢复 / 标签 UPDATE / 计数 Flow ──
            section("music") {
                val dao = db.musicDao()
                dao.insertAll(
                    listOf(
                        Music(id = 1L, title = "Song A", artist = "Artist X", album = "Album I", duration = 180_000L, path = "/a.mp3", albumArtUri = "art://a"),
                        Music(id = 2L, title = "Song B", artist = "Artist X", album = "Album I", duration = 200_000L, path = "/b.mp3", albumArtUri = "art://b"),
                        Music(id = 3L, title = "Song C", artist = "Artist Y", album = "Album II", duration = 240_000L, path = "/c.mp3", albumArtUri = "art://c"),
                    ),
                )
                if (dao.getMusicCount().first() != 3) error("getMusicCount != 3")
                dao.markDeletedByIds(listOf(3L))
                if (dao.getAllActiveIds() != listOf(1L, 2L)) error("markDeletedByIds 后 active 集合错")
                dao.markActiveByIds(listOf(3L))
                if (dao.getAllActiveIds().size != 3) error("markActiveByIds 未恢复")
                dao.updateMusicTags(1L, "Song A2", "Artist X2", "Album I2")
                val m = dao.getMusicById(1L).first() ?: error("getMusicById(1) 为 null")
                if (m.title != "Song A2" || m.artist != "Artist X2" || m.album != "Album I2") {
                    error("updateMusicTags 未生效：${m.title}/${m.artist}/${m.album}")
                }
            }

            // ── MusicExtraDao：可空列 / 局部 UPDATE / @Upsert / 富化过滤 ──
            section("musicExtra") {
                val dao = db.musicExtraDao()
                dao.insert(MusicExtra(id = 1L, isGetExtraInfo = false))
                dao.insert(MusicExtra(id = 2L, isGetExtraInfo = true, lyrics = "l2", bitRate = 320))
                if (dao.getLyricsById(1L) != null) error("未设置的 lyrics 应为 null")
                if (dao.getLyricsById(2L) != "l2") error("lyrics 读取错")
                dao.updateExtraFieldsById(1L, rewards = "r1", popLyric = null, singerIntroduce = null, backgroundIntroduce = null, description = "d1", relevantMusic = null)
                val extra = dao.getExtraFieldsById(1L) ?: error("getExtraFieldsById(1) 为 null")
                // SQL 里 updateExtraFieldsById 会一并置 isGetExtraInfo = true（Music.kt）
                if (extra.rewards != "r1" || extra.description != "d1" || !extra.isGetExtraInfo) {
                    error(
                        "updateExtraFieldsById 未生效：rewards=${extra.rewards}, " +
                            "description=${extra.description}, isGetExtraInfo=${extra.isGetExtraInfo}",
                    )
                }
                dao.upsertAll(listOf(MusicExtra(id = 2L, isGetExtraInfo = true, lyrics = "l2-up")))
                if (dao.getLyricsById(2L) != "l2-up") error("@Upsert 更新既有行未生效")
                // id=1 已被 updateExtraFieldsById 置 isGetExtraInfo=true，此处两行都应命中
                if (dao.getIdsWithExtraInfo().toSet() != setOf(1L, 2L)) error("getIdsWithExtraInfo 过滤错：${dao.getIdsWithExtraInfo()}")
            }

            // ── UserInfoDao：@Transaction 建行 / COALESCE 累加 / D2-02 用户资产保全 ──
            section("userInfo") {
                val dao = db.userInfoDao()
                dao.incrementPlayCount(1L) // 行不存在 → @Transaction 建行 playCount=1
                dao.incrementPlayCount(1L) // 再调 → COALESCE 累加到 2
                val ui = dao.getUserInfoById(1L) ?: error("incrementPlayCount 未建行")
                if (ui.playCount != 2) error("playCount 应为 2，实际 ${ui.playCount}")
                dao.updateLikedStatus(1L, true)
                // D2-02：markRemovedByIds 必须保住既有用户资产（liked/playCount）
                dao.markRemovedByIds(listOf(1L))
                val removed = dao.getUserInfoById(1L) ?: error("markRemovedByIds 后行消失")
                if (!removed.removedByUser || !removed.isDeleted) error("removedByUser/isDeleted 未置位")
                if (!removed.liked || removed.playCount != 2) error("D2-02：用户资产（liked/playCount）被清零")
                if (dao.getRemovedByUserIds() != listOf(1L)) error("getRemovedByUserIds 错")
                dao.clearRemovedByIds(listOf(1L))
                val restored = dao.getUserInfoById(1L) ?: error("clearRemovedByIds 后行消失")
                if (restored.removedByUser || restored.isDeleted) error("clearRemovedByIds 未复位")
                if (!restored.liked || restored.playCount != 2) error("恢复时用户资产丢失")
                // 遗忘候选：lastPlayed=null（从未播）应排最前
                val forgotten = dao.getForgottenIds(thresholdMs = Long.MAX_VALUE / 2, limit = 10)
                if (forgotten.isEmpty() || forgotten.first().lastPlayed != null) error("getForgottenIds 顺序错")
                // 跨表（D2-02）：music 软删 + userInfo.removedByUser 的联合查询
                db.musicDao().markDeletedByIds(listOf(3L))
                dao.markRemovedByIds(listOf(3L))
                val removedJoin = db.musicDao().getRemovedMusicIdAndPath()
                if (removedJoin.map { it.id } != listOf(3L)) error("getRemovedMusicIdAndPath JOIN 错：$removedJoin")
            }

            // ── MusicAllDao：@Relation 嵌套 / LIKE ESCAPE 搜索 / GROUP BY 总览 ──
            section("musicAll") {
                val dao = db.musicAllDao()
                val info = dao.getMusicInfoById(1L).first() ?: error("getMusicInfoById(1) 为 null")
                if (info.music.title != "Song A2") error("music 嵌入错")
                if (info.extra?.rewards != "r1") error("@Relation extra 未带出：${info.extra}")
                if (info.userInfo?.playCount != 2) error("@Relation userInfo 未带出：${info.userInfo}")
                if (dao.searchMusic("%A2%").size != 1) error("searchMusic LIKE 未命中")
                // LIKE 对 ASCII 大小写不敏感："%B%" 除 "Song B" 外还命中 "Al(b)um"
                if (dao.searchMusic("%B%").size != 2) error("searchMusic 命中数错：${dao.searchMusic("%B%").size}")
                val artists = dao.getTopArtistSummary(10)
                // X 与 X2 是不同 artist（各 1 首，music 3 已软删被排除）；
                // count 并列时 ORDER BY name ASC → first 是 "Artist X"
                if (artists.map { it.name }.toSet() != setOf("Artist X", "Artist X2") ||
                    artists.first().name != "Artist X" || artists.first().count != 1
                ) {
                    error("getTopArtistSummary GROUP BY 错：$artists")
                }
                if (dao.getPlaylistByIdList(listOf(1L, 2L)).size != 2) error("getPlaylistByIdList 错")
            }

            // ── MusicLabelDao：枚举 TypeConverter / GROUP BY / 按 source 删 ──
            section("musicLabel") {
                val dao = db.musicLabelDao()
                dao.insertAll(
                    listOf(
                        MusicLabel(musicId = 1L, type = LabelCategory.GENRE, label = LabelName.ROCK, source = "USER", confidence = 0.9, createdAt = 100L, updatedAt = 100L),
                        MusicLabel(musicId = 2L, type = LabelCategory.GENRE, label = LabelName.ROCK, source = "LLM", confidence = 0.5),
                        MusicLabel(musicId = 2L, type = LabelCategory.MOOD, label = LabelName.CALM, source = "LLM", confidence = 0.6),
                    ),
                )
                if (dao.getLabelsById(2L).size != 2) error("枚举转换或读取错")
                if (dao.countBySource("USER") != 1) error("countBySource 错")
                if (dao.getTopLabels(5).first().label != LabelName.ROCK) error("getTopLabels GROUP BY 错")
                if (dao.getMusicIdListByType(LabelName.ROCK, 10) != listOf(1L, 2L)) error("getMusicIdListByType 顺序错")
                dao.deleteUserLabel(1L, LabelName.ROCK) // 只删 USER 行，LLM 行保留
                if (dao.getMusicIdListByType(LabelName.ROCK, 10) != listOf(2L)) error("deleteUserLabel 未按 source 过滤删除")
            }

            // ── PlaylistItemDao：派生列事务 / 两阶段重排 / 封面跟随 / FK CASCADE ──
            section("playlistItem") {
                val itemDao = db.playlistItemDao()
                val plDao = db.playlistDao()
                val pl = plDao.insert(Playlist(name = "dao-selftest-pl", createdAt = 1000L, updatedAt = 1000L))
                itemDao.addSongAndRefresh(pl, 1L, 2000L)
                itemDao.addSongAndRefresh(pl, 2L, 2000L)
                var plRow = plDao.getPlaylistById(pl) ?: error("歌单行消失")
                if (plRow.songCount != 2) error("refreshStats songCount=${plRow.songCount}")
                if (plRow.totalDurationMs != 380_000L) error("refreshStats totalDurationMs=${plRow.totalDurationMs}")
                if (plRow.coverUri != "art://a") error("fillCoverFromFirstItem coverUri=${plRow.coverUri}")
                // 两阶段重排：合法输入成功
                if (!itemDao.reorderAndRefresh(pl, listOf(2L, 1L), 3000L)) error("reorderAndRefresh 应成功")
                if (itemDao.getVisibleSongIdsInOrder(pl) != listOf(2L, 1L)) error("重排后顺序错")
                // 不完整的重排被拒（防 Agent 子集重排，D3-04）
                if (itemDao.reorderAndRefresh(pl, listOf(2L), 3000L)) error("不完整的重排应被拒绝")
                // 封面跟第一首走（D3-07）：重排后首曲是 song2，移除它，封面应换成 song1 的
                itemDao.removeSongAndRefresh(pl, 2L, 4000L)
                plRow = plDao.getPlaylistById(pl) ?: error("歌单行消失")
                if (plRow.coverUri != "art://a") error("移除首曲后封面未跟随：${plRow.coverUri}")
                if (plRow.songCount != 1) error("移除后 songCount=${plRow.songCount}")
                // FK CASCADE：删歌单连带删条目（生成代码 onOpen 开了 foreign_keys）
                plDao.deletePlaylistById(pl)
                if (itemDao.getAllPlaylistItems().any { it.playlistId == pl }) error("FK CASCADE 未生效")
            }

            // ── PlaybackHistoryDao：聚合 / strftime 分桶 / LEFT JOIN ──
            section("playbackHistory") {
                val dao = db.playbackHistoryDao()
                val t0 = 1_700_000_000_000L
                dao.insertAll(
                    listOf(
                        PlaybackHistory(musicId = 1L, playedAt = t0, playDuration = 100_000L, isCompleted = true, source = "user"),
                        PlaybackHistory(musicId = 1L, playedAt = t0 + 60_000L, playDuration = 50_000L, isCompleted = false, source = "radio"),
                        PlaybackHistory(musicId = 2L, playedAt = t0 + 120_000L, playDuration = 30_000L, isCompleted = true, source = "user"),
                    ),
                )
                if (dao.getPlayCountForMusic(1L) != 2) error("getPlayCountForMusic 错")
                if (dao.getTotalDurationForMusic(1L) != 150_000L) error("getTotalDurationForMusic 错")
                val grouped = dao.getAllMusicDurationsGrouped()
                if (grouped.size != 2 || grouped.first { it.musicId == 1L }.playCount != 2) error("GROUP BY 聚合错")
                val wc = dao.getWindowedPlaybackCount(t0 - 1)
                if (wc.total != 3 || wc.skipped != 1) error("窗口统计错：$wc")
                val top = dao.getTopSongsSince(t0 - 1, 2)
                if (top.first().musicId != 1L || top.first().playCnt != 2) error("Top 歌曲聚合错")
                val hourly = dao.getHourlyDistribution(t0 - 1)
                if (hourly.sumOf { it.playCount } != 3) error("strftime 小时分桶错：$hourly")
                if (dao.getRecentPlaybackSince(t0 - 1, 10).size != 3) error("最近播放 LEFT JOIN 错")
                if (dao.getSourceBreakdownSince(t0 - 1).size != 2) error("来源分布 GROUP BY 错")
            }

            // ── AgentTaskDao：autoGenerate + UPDATE 终态 ──
            section("agentTask") {
                val dao = db.agentTaskDao()
                val id = dao.insert(AgentTask(triggerType = "manual", status = "running", createdAt = 1L))
                if (id <= 0) error("autoGenerate 未回填")
                dao.updateResult(id, status = "completed", budgetUsed = 3, result = "done")
                val row = dao.getById(id) ?: error("getById 为 null")
                if (row.status != "completed" || row.budgetUsed != 3 || row.result != "done") error("updateResult 未生效")
            }

            // ── AgentMessageDao：会话分组 ORDER BY MAX(id) / 尾部截取 / 保留窗口 ──
            section("agentMessage") {
                val dao = db.agentMessageDao()
                dao.insert(AgentMessage(sessionId = "s1", role = "user", content = "hi", createdAt = 1L))
                dao.insert(AgentMessage(sessionId = "s1", role = "agent", content = "hello", renderHint = "text", createdAt = 2L))
                dao.insert(AgentMessage(sessionId = "s2", role = "user", content = "yo", createdAt = 3L))
                if (dao.getSessions() != listOf("s2", "s1")) error("getSessions 顺序错：${dao.getSessions()}")
                val latest = dao.getLatestBySession("s1", 1)
                if (latest.size != 1 || latest.first().content != "hello") error("getLatestBySession 错")
                if (dao.deleteOlderThan(3L) != 2) error("deleteOlderThan 应删 2 条")
            }

            // ── AgentAuditLogDao：按任务/按工具筛选 / 保留窗口返回删除数 ──
            section("agentAuditLog") {
                val dao = db.agentAuditLogDao()
                val taskId = 7L
                dao.insert(AgentAuditLog(taskId = taskId, tool = "music_search", outcome = "success", createdAt = 10L))
                dao.insert(AgentAuditLog(taskId = taskId, tool = "playlist_create", outcome = "success", createdAt = 20L))
                dao.insert(AgentAuditLog(taskId = null, tool = "music_search", outcome = "failed", createdAt = 30L))
                if (dao.getByTaskId(taskId).size != 2) error("getByTaskId 错")
                if (dao.queryByTool("music_search").size != 2) error("queryByTool 错")
                if (dao.count() != 3L) error("count 错")
                if (dao.deleteOlderThan(25L) != 2) error("deleteOlderThan 返回值错")
            }

            // ── ListeningDurationDao：文本主键 REPLACE / 累加 / 整表替换 ──
            section("listeningDuration") {
                val dao = db.listeningDurationDao()
                dao.insert(ListeningDuration(date = "2026-12-04", duration = 100L, updatedAt = 1L))
                dao.insert(ListeningDuration(date = "2026-12-05", duration = 200L, updatedAt = 2L))
                dao.updateDuration("2026-12-05", additionalDuration = 50L, updateTime = 3L)
                val row = dao.getDurationByDate("2026-12-05") ?: error("getDurationByDate 为 null")
                if (row.duration != 250L) error("updateDuration 累加错：${row.duration}")
                if (dao.getDurationsSince("2026-12-05").size != 1) error("字典序窗口过滤错")
                dao.replaceAll(listOf(ListeningDuration(date = "2026-12-06", duration = 10L, updatedAt = 4L)))
                if (dao.getAllDurations().size != 1) error("replaceAll 未清旧行")
            }

            // ── HelloCardCacheDao：List<String> TypeConverter / 同日类型集合 / token 求和 ──
            section("helloCard") {
                val dao = db.helloCardCacheDao()
                dao.insert(
                    HelloCardCache(
                        cardType = "RECOMMEND",
                        cardContentJson = "{}",
                        generatedAt = 1000L,
                        generatedForDate = "2026-12-05",
                        llmUsed = true,
                        llmPromptTokens = 10,
                        llmResponseTokens = 5,
                        recommendArtists = listOf("Artist A", "Artist B"),
                    ),
                )
                dao.insert(
                    HelloCardCache(
                        cardType = "GREETING",
                        cardContentJson = "{}",
                        generatedAt = 2000L,
                        generatedForDate = "2026-12-05",
                    ),
                )
                val rec = dao.getLatest("RECOMMEND", "2026-12-05") ?: error("getLatest 为 null")
                if (rec.recommendArtists != listOf("Artist A", "Artist B")) {
                    error("List<String> TypeConverter 往返错：${rec.recommendArtists}")
                }
                if (dao.getLatestCardTypesByDate("2026-12-05").toSet() != setOf("RECOMMEND", "GREETING")) {
                    error("同日类型集合错")
                }
                if (dao.countToday("RECOMMEND", startOfDay = 0L) != 1) error("countToday 错")
                if (dao.sumTokensSince(0L) != 15L) error("sumTokensSince 错：${dao.sumTokensSince(0L)}")
            }

            // ── HelloReportNarrativeDao：同 range 取最新 ──
            section("helloReport") {
                val dao = db.helloReportNarrativeDao()
                dao.insert(HelloReportNarrativeEntity(timeRange = "DAY", narrative = "n1", generatedAt = 1L, avgDailyMinutes = 30f))
                dao.insert(HelloReportNarrativeEntity(timeRange = "DAY", narrative = "n2", generatedAt = 2L, avgDailyMinutes = 45f))
                val latest = dao.getLatest("DAY") ?: error("getLatest 为 null")
                if (latest.narrative != "n2" || latest.avgDailyMinutes != 45f) error("ORDER BY generatedAt DESC 错")
            }

            // ── ForgottenDeliveryDao：送达标记 / 冷却期清理 ──
            section("forgotten") {
                val dao = db.forgottenDeliveryDao()
                dao.markDelivered(ForgottenDeliveryEntity(musicId = 1L, deliveredAt = 100L))
                if (dao.exists(1L) != 1) error("exists 错")
                dao.cleanupExpired(cutoffMs = 200L) // 100 < 200 → 应被清掉
                if (dao.exists(1L) != 0) error("cleanupExpired 未生效")
            }

            // ── TokenLedgerDao：按 Agent×凭据模式分账 / 分时桶 / 窗口求和 ──
            section("tokenLedger") {
                val dao = db.tokenLedgerDao()
                dao.insert(TokenLedgerEntry(createdAt = 1000L, agentId = "master", endpointHost = "api.example.com", model = "m", promptTokens = 10, completionTokens = 5, cachedTokens = 0, measured = true, accessMode = "FREE"))
                dao.insert(TokenLedgerEntry(createdAt = 2000L, agentId = "radio", endpointHost = "api.example.com", model = "m", promptTokens = 20, completionTokens = 10, cachedTokens = 0, measured = false, accessMode = "FREE"))
                dao.insert(TokenLedgerEntry(createdAt = 3000L, agentId = "master", endpointHost = "api.example.com", model = "m", promptTokens = 1, completionTokens = 1, cachedTokens = 0, measured = true, accessMode = "CUSTOM"))
                val byAgent = dao.sumByAgentForMode(sinceMs = 0L, mode = "FREE")
                if (byAgent.size != 2) error("按 Agent 分账错：$byAgent")
                val master = byAgent.first { it.label == "master" }
                if (master.totalTokens != 15L || master.calls != 1L) error("master 分账错：$master")
                if (dao.sumTotalSince(0L) != 47L) error("sumTotalSince 错：${dao.sumTotalSince(0L)}")
                val days = dao.sumByDay(0L)
                if (days.size != 1 || days.first().totalTokens != 47L) error("天桶聚合错：$days")
            }

            // ── UserProfileEvidenceDao：IGNORE 不换 id / confirmObservation 计数累加 ──
            section("profileEvidence") {
                val dao = db.userProfileEvidenceDao()
                val id1 = dao.insert(
                    UserProfileEvidenceEntity(subject = "USER", predicate = "genre.favorite", value = "JAZZ", source = "T1_USER", confidence = 0.8, createdAt = 1L, updatedAt = 1L),
                )
                if (id1 <= 0) error("自增 id 未回填")
                // 同三元组再插：IGNORE 返回 -1（REPLACE 会删旧插新换 id，把侧写反链打断）
                val dup = dao.insert(
                    UserProfileEvidenceEntity(subject = "USER", predicate = "genre.favorite", value = "JAZZ", source = "T1_USER", confidence = 0.8, createdAt = 2L, updatedAt = 2L),
                )
                if (dup != -1L) error("INSERT IGNORE 重复行应返回 -1，实际 $dup")
                dao.confirmObservation(id1, source = "T1_USER", confidence = 0.9, updatedAt = 3L, sessionDelta = 1, sessionId = "s1")
                val row = dao.find("USER", "genre.favorite", "JAZZ") ?: error("find 为 null")
                if (row.id != id1) error("IGNORE 后 id 不应改变：${row.id} != $id1")
                if (row.evidenceCount != 2 || row.distinctSessions != 2) {
                    error("confirmObservation 累加错：count=${row.evidenceCount}, sessions=${row.distinctSessions}")
                }
            }

            // ── UserProfilePortraitDao：type 主键 REPLACE / 按层取 ──
            section("profilePortrait") {
                val dao = db.userProfilePortraitDao()
                dao.upsert(UserProfilePortraitEntity(type = "genre", tier = "L3", slotsJson = "{}", evidenceRefs = "1", confidence = 0.8, createdAt = 1L, updatedAt = 1L))
                dao.upsert(UserProfilePortraitEntity(type = "genre", tier = "L3", slotsJson = """{"k":1}""", evidenceRefs = "1", confidence = 0.9, createdAt = 1L, updatedAt = 2L))
                val row = dao.getByType("genre") ?: error("getByType 为 null")
                if (row.confidence != 0.9 || row.updatedAt != 2L) error("主键 REPLACE 未生效")
                if (dao.getByTier("L3").size != 1) error("getByTier 错")
            }

            // ── UserProfileNarrativeDao：单行表 REPLACE ──
            section("profileNarrative") {
                val dao = db.userProfileNarrativeDao()
                dao.upsert(UserProfileNarrativeEntity(text = "t1", factsHash = 1, generatedAt = 1L))
                dao.upsert(UserProfileNarrativeEntity(text = "t2", factsHash = 2, generatedAt = 2L))
                val row = dao.get() ?: error("单行表读取为 null")
                if (row.text != "t2") error("单行 REPLACE 未生效")
            }

            db.close()
            log.append("$passed/18 ALL-OK")
            // 块末显式 toString()：append 返回 StringBuilder，不写会推成 CharSequence
            log.toString()
        }
    } catch (e: Throwable) {
        "$log FAIL[${e::class.simpleName}]: ${e.message}"
    }
}
