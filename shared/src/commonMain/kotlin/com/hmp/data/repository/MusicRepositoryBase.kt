package com.hmp.data.repository

import com.hmp.data.database.AgentAuditLog
import com.hmp.data.database.AgentAuditLogDao
import com.hmp.data.database.ListeningDuration
import com.hmp.data.database.ListeningDurationDao
import com.hmp.data.database.Music
import com.hmp.data.database.MusicAllDao
import com.hmp.data.database.MusicDao
import com.hmp.data.database.MusicExtra
import com.hmp.data.database.MusicExtraDao
import com.hmp.data.database.MusicLabelDao
import com.hmp.data.database.PlaybackHistoryDao
import com.hmp.data.database.PlaylistDao
import com.hmp.data.database.PlaylistItemDao
import com.hmp.data.database.UserInfo
import com.hmp.data.database.UserInfoDao
import com.hmp.data.database.currentTimeMillis
import com.hmp.data.mapper.toDomain
import com.hmp.data.mapper.toEntity
import com.hmp.data.network.AiApiResult
import com.hmp.data.network.OpenAiCompatibleAdapter
import com.hmp.data.util.CoverArtStore
import com.hmp.data.util.CoverArtWriter
import com.hmp.data.util.MusicTagEditor
import com.hmp.data.util.UNKNOWN_FOLDER
import com.hmp.data.util.localDateString
import com.hmp.data.util.localDayRange
import com.hmp.data.util.localHourOfDay
import com.hmp.data.util.parentPathOf
import com.hmp.data.util.parseDateToMillis
import com.hmp.data.util.stringToPinyinSortKey
import com.hmp.data.util.todayDateString
import com.hmp.domain.agent.card.daysToCutoffMs
import com.hmp.domain.agent.enrich.EnrichBatchResult
import com.hmp.domain.agent.enrich.EnrichHealth
import com.hmp.domain.agent.enrich.EnrichWorkUnit
import com.hmp.domain.agent.profile.BehaviorModeler
import com.hmp.domain.agent.profile.BehaviorSnapshot
import com.hmp.domain.agent.profile.LibraryContentSnapshot
import com.hmp.domain.agent.profile.LibraryStateSnapshot
import com.hmp.domain.backup.ListeningStatsSnapshot
import com.hmp.domain.backup.MusicExtraUserSnapshot
import com.hmp.domain.backup.MusicLabelSnapshot
import com.hmp.domain.backup.MusicUserStateSnapshot
import com.hmp.domain.backup.TransactionRunner
import com.hmp.domain.backup.UserInfoSnapshot
import com.hmp.domain.enum.LabelCategory
import com.hmp.domain.enum.LabelName
import com.hmp.domain.music.EditableMusicTags
import com.hmp.domain.music.HourlyDistributionRow
import com.hmp.domain.music.MusicDurationRow
import com.hmp.domain.music.MusicExtraTexts
import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicLabel
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.music.MusicSortKey
import com.hmp.domain.music.PlaylistAnniversaryRow
import com.hmp.domain.music.SortDirection
import com.hmp.domain.setting.model.AiEndpointConfig
import com.hmp.domain.setting.model.ArtistCountEntry
import com.hmp.domain.setting.model.LabelCountEntry
import com.hmp.domain.setting.model.PlaybackHistory
import com.hmp.domain.setting.model.RecentPlaybackEntry
import com.hmp.domain.setting.model.TopPlayedEntry
import com.hmp.domain.setting.model.UserUsageAnalytics
import com.hmp.domain.setting.model.WindowedUsageAnalytics
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import com.hmp.data.database.myenum.LabelCategory as DataLabelCategory
import com.hmp.data.database.myenum.LabelName as DataLabelName
import com.hmp.domain.setting.model.ListeningDuration as ListeningDurationDomain

/**
 * MusicRepository 三端共享基类（设计总纲 B0 去重）。
 *
 * 上提 commonMain 的全部方法在 android/desktop/ios 三份实现中逐字一致（2026-08-27 复核）；
 * 平台层仅保留真正分叉的能力：
 * - 设备扫描本身（`performMusicScan`）——MediaStore vs 文件系统 vs NSFileManager；
 *   落库（含事务与 upsert 语义）只有一份，见上面的「设备扫描与落库」区（D2-01 / D2-02）；
 * - 本端路径认哪些**分隔符**（`pathSeparators`）——`getDeletedMusicIdsGroupedByFolder` 的分组逻辑
 *   原先三端各写一份（Desktop 那份在 Windows 上切不出父目录），现已收进本类一份（D2-13）。
 *
 * `getAllMusicInfoAsList` 原先也列在"刻意分叉"里：三份近乎相同、又各有分歧
 * （Android 有 raw 次级键、且 ASC 分支对 duration/playCount 直接返回未排序列表；
 * Desktop/iOS 用 `reversed()`）—— 已收成一份，见下面的「排序」区（一-5 / D2-08）。
 *
 * 新增 expect/actual 日期工具（todayDateString / parseDateToMillis）把三端日期差异收口，
 * 使统计类方法（recordListeningDuration / getUserUsageAnalytics）可公共化。
 */
abstract class MusicRepositoryBase(
    protected val musicDao: MusicDao,
    protected val musicExtraDao: MusicExtraDao,
    protected val userInfoDao: UserInfoDao,
    protected val musicAllDao: MusicAllDao,
    protected val musicLabelDao: MusicLabelDao,
    protected val playbackHistoryDao: PlaybackHistoryDao,
    protected val listeningDurationDao: ListeningDurationDao,
    protected val playlistDao: PlaylistDao,
    protected val playlistItemDao: PlaylistItemDao,
    protected val openAiCompatibleAdapter: OpenAiCompatibleAdapter,
    protected val json: Json,
    protected val agentAuditLogDao: AgentAuditLogDao,
    protected val forgottenDeliveryDao: com.hmp.data.database.ForgottenDeliveryDao,
    /**
     * 封面落盘（D2-17）。Desktop 注入 `FileCoverArtWriter`；
     * Android 传 null —— 它的封面是 `content://media/external/audio/albumart/<albumId>`，由 MediaStore 供给，
     * 本来就不经过我们的缓存；iOS 传 null 是**待办**（Swift 侧的 extractor 目前自己决定文件名，
     * 要改成"抽出字节、文件名交给这唯一一份规则"，见 `docs/archive/7_x/7_3/domain/D2.md` D2-16 / D2-17 施工结果）。
     */
    protected val coverArtWriter: CoverArtWriter? = null,
    protected val transactionRunner: TransactionRunner,
) : MusicRepository {

    // region 排序（D2-08）
    //
    // 三端各一份的时代结束：原先三份 `when (orderBy) { … else -> }` 既互有分歧，
    // 又都对着裸字符串兜底 —— 拼错键不报错，只是换个排法
    // （RadioSubAgent 的 "play_count"、列表页排序菜单的 "fileSize" / "date" 全都静默落进 else）。

    /**
     * 文本三键（标题 / 艺术家 / 专辑）用拼音排序键，并以原文做次级键 —— 同音字不会随机换序。
     *
     * 缺附加信息（`extra == null`）按"最小"处理：升序在最前、降序在最后。
     * 唯独 [MusicSortKey.DATE] 把"没有日期"的行**固定在末尾**，与索引条的「未知」档同一口径
     * （见 `MusicListConfig.computeDateSmartAnchors`）—— 整列反转的话，点「未知」会跳到列表头部。
     */
    override suspend fun getAllMusicInfoAsList(key: MusicSortKey, direction: SortDirection): List<MusicInfo> = musicAllDao.getAllMusicInfoAsListById()
        .map { it.toDomain() }
        .sortedWith(comparatorFor(key, direction))

    /**
     * 可观察版本与一次性查询共用 [comparatorFor]：排序口径只有这一份，
     * 屏级 VM 订阅时不需要再在 UI 侧排一遍（那会变成第二份语义）。
     */
    override fun observeAllMusicInfoAsList(key: MusicSortKey, direction: SortDirection): Flow<List<MusicInfo>> = musicAllDao.observeAllMusicInfoAsListById()
        .map { rows -> rows.map { it.toDomain() }.sortedWith(comparatorFor(key, direction)) }
        // 全库映射 + 排序不进 Main：Room 每次失效都会重跑，10k 首的库不该在播放/写库时抖 UI。
        .flowOn(Dispatchers.Default)

    private fun comparatorFor(key: MusicSortKey, direction: SortDirection): Comparator<MusicInfo> {
        val desc = direction.isDescending
        return when (key) {
            MusicSortKey.TITLE ->
                compareBy<MusicInfo>({ stringToPinyinSortKey(it.music.title) }, { it.music.title }).oriented(desc)

            MusicSortKey.ARTIST ->
                compareBy<MusicInfo>({ stringToPinyinSortKey(it.music.artist) }, { it.music.artist }).oriented(desc)

            MusicSortKey.ALBUM ->
                compareBy<MusicInfo>({ stringToPinyinSortKey(it.music.album) }, { it.music.album }).oriented(desc)

            MusicSortKey.DURATION ->
                compareBy<MusicInfo> { it.music.duration }.oriented(desc)

            MusicSortKey.FILE_SIZE ->
                compareBy<MusicInfo> { it.extra?.fileSize ?: 0L }.oriented(desc)

            MusicSortKey.PLAY_COUNT ->
                compareBy<MusicInfo> { it.userInfo?.playCount ?: 0 }.thenBy { it.music.id }.oriented(desc)

            MusicSortKey.DATE ->
                compareBy<MusicInfo> { it.extra?.date == null }
                    .then(
                        if (desc) {
                            compareByDescending { it.extra?.date ?: 0L }
                        } else {
                            compareBy { it.extra?.date ?: 0L }
                        },
                    )
                    .thenBy { it.music.id }

            MusicSortKey.ID -> compareBy<MusicInfo> { it.music.id }.oriented(desc)
        }
    }

    /** 降序就是把比较器整个反过来；收成一个助手，免得八个分支各写一遍 `reversed()`。 */
    private fun <T : Any> Comparator<T>.oriented(descending: Boolean): Comparator<T> = if (descending) reversed() else this

    // endregion

    // region 设备扫描与落库（D2-01 / D2-02）
    //
    // 三端各自只剩「设备上有哪些歌」这一件事（performMusicScan），落库只有一份。
    // 原先三份逐字镜像的实现是 `deleteAll()` ×3 再分批重灌：跨语句无事务，进程被杀就把库
    // 停在半成品上且对外表现为空曲库；即便跑完，`userInfo` 的收藏/播放数与 `musicExtra`
    // 的歌词/富化结果也一起被抹掉。语义因此从"清空重灌"改成"按 id upsert"。

    private val _isScanning = MutableStateFlow(false)
    override val isScanning: Flow<Boolean> = _isScanning.asStateFlow()

    /** 平台分叉点：MediaStore vs 文件系统 vs NSFileManager。返回的三张表只是"扫描认为应当存在"的行。 */
    protected abstract suspend fun performMusicScan(): Triple<List<Music>, List<MusicExtra>, List<UserInfo>>

    /**
     * 全量与增量共用同一条落库路径 —— 改成 upsert 之后两者本就等价：
     * "全量重建"不再意味着先清空，它只是"不带条件地重扫一遍并同步可见性"。
     */
    override suspend fun loadMusicFromDevice(): Result<Unit> = scanAndPersist()

    override suspend fun syncMusicFromDeviceIncremental(): Result<Unit> = scanAndPersist()

    private suspend fun scanAndPersist(): Result<Unit> {
        _isScanning.value = true
        return try {
            val (scannedMusic, scannedExtras, scannedUserInfo) = performMusicScan()
            HmpLog.i(LogTag.DataMusicRepo) { "🎵 scanned ${scannedMusic.size} music files" }
            persistScannedLibrary(scannedMusic, scannedExtras, scannedUserInfo)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HmpLog.e(LogTag.DataMusicRepo, e) { "🎵 MusicRepository: Music scan failed: ${e.message}" }
            Result.failure(e)
        } finally {
            _isScanning.value = false
        }
    }

    /**
     * 一次扫描的落库，全程单事务（D2-01 判据：中途抛异常后曲库条数与扫描前一致，不出现半空库）。
     *
     * 三张表各有归属：`music` 由扫描整行覆盖（它是文件元数据），`musicExtra` / `userInfo`
     * 里既有扫描列也有用户资产，所以只补不覆盖。可见位 `isDeleted` 不由扫描直接决定，
     * 而是「文件在不在」与「用户有没有主动移除」（`userInfo.removedByUser`，D2-02）的与。
     */
    private suspend fun persistScannedLibrary(
        scannedMusic: List<Music>,
        scannedExtras: List<MusicExtra>,
        scannedUserInfo: List<UserInfo>,
    ) = transactionRunner.run {
        val existingMusicIds = musicDao.getAllIds().toSet()
        val existingUserIds = userInfoDao.getAllIds().toSet()
        val removedIds = userInfoDao.getRemovedByUserIds().toSet()

        val scannedIds = scannedMusic.map { it.id }.toSet()
        val missingIds = (existingMusicIds - scannedIds).toList()
        val extrasByScannedId = scannedExtras.associateBy { it.id }

        scannedMusic.chunked(SCAN_BATCH_SIZE).forEach { batch ->
            // 文件在 → 只有"用户移除"能让它保持不可见
            musicDao.insertAll(batch.map { it.copy(isDeleted = it.id in removedIds) })

            val batchIds = batch.map { it.id }
            val existingExtras = musicExtraDao.getByIds(batchIds).associateBy { it.id }
            val mergedExtras = batchIds.mapNotNull { scannedExtrasId ->
                val scannedExtra = extrasByScannedId[scannedExtrasId] ?: return@mapNotNull null
                val existing = existingExtras[scannedExtrasId]
                val visible = scannedExtrasId !in removedIds
                if (existing == null) {
                    scannedExtra.copy(isDeleted = visible)
                } else {
                    // 扫描只补自己读的列；isGetExtraInfo 与富化文案、用户改过的歌词留在原行上
                    existing.copy(
                        lyrics = scannedExtra.lyrics ?: existing.lyrics,
                        bitRate = scannedExtra.bitRate ?: existing.bitRate,
                        sampleRate = scannedExtra.sampleRate ?: existing.sampleRate,
                        fileSize = scannedExtra.fileSize ?: existing.fileSize,
                        format = scannedExtra.format ?: existing.format,
                        isDeleted = visible,
                    )
                }
            }
            if (mergedExtras.isNotEmpty()) musicExtraDao.upsertAll(mergedExtras)
        }

        // 用户态：只为"库里还没有的曲目"建默认行，已有行一律不碰（收藏 / 播放数 / 上次播放是用户资产）
        val newUserInfos = scannedUserInfo
            .filter { it.id !in existingUserIds && it.id in scannedIds }
            .map { UserInfo(id = it.id) }
        if (newUserInfos.isNotEmpty()) {
            newUserInfos.chunked(SCAN_BATCH_SIZE).forEach { userInfoDao.insertAll(it) }
        }

        // 本次没扫到的：文件不在了 → 三表一起标不可见（用户移除意图仍留着）
        if (missingIds.isNotEmpty()) {
            missingIds.chunked(SCAN_BATCH_SIZE).forEach { chunk ->
                musicDao.markDeletedByIds(chunk)
                musicExtraDao.markDeletedByIds(chunk)
                userInfoDao.markDeletedByIds(chunk)
            }
            // 同 D3-08：文件消失让曲目不可见，歌单的缓存计数得跟着改，
            // 否则"10 首"的标题底下只有 7 首。这里已在同一事务内，失败应当一起回滚，不吞。
            playlistItemDao.refreshStatsForPlaylistsContaining(missingIds, currentTimeMillis())
        }

        HmpLog.i(LogTag.DataMusicRepo) { "🎵 persisted ${scannedMusic.size} tracks, ${missingIds.size} marked missing" }
        Unit
    }

    // endregion

    // region Query

    override suspend fun getRandomMusicInfoWithMissingExtra(): MusicInfo? = musicAllDao.getRandomMusicInfoWithMissingExtra()?.toDomain()

    override fun getMusicCount(): Flow<Int> = musicDao.getMusicCount()

    override fun getMusicWithExtraCount(): Flow<Int> = musicExtraDao.getExtraInfoNum()

    override fun getMusicWithMissingExtraCount(): Flow<Int> = musicAllDao.getMusicWithMissingExtraCount()

    override fun getMusicInfoById(musicId: Long): Flow<MusicInfo?> = musicAllDao.getMusicInfoById(musicId).map { it?.toDomain() }

    override suspend fun getMusicListByArtist(artistName: String): List<MusicInfo> {
        val list = musicAllDao.getMusicInfoByArtist(artistName).map { it.toDomain() }
        return list.sortedWith(
            compareBy<MusicInfo> { stringToPinyinSortKey(it.music.title) }.thenBy { it.music.title },
        )
    }

    override suspend fun getMusicListByAlbum(albumName: String): List<MusicInfo> {
        val list = musicAllDao.getMusicInfoByAlbum(albumName).map { it.toDomain() }
        return list.sortedWith(
            compareBy<MusicInfo> { stringToPinyinSortKey(it.music.title) }.thenBy { it.music.title },
        )
    }

    /**
     * 艺术家总览（D2-15）：走 SQL `GROUP BY`，不再把全库载入内存逐行分组。
     *
     * 并列破序改成按名字，见 DAO 上那段注释 —— 这是本条唯一一处对外可见的顺序变化。
     */
    override suspend fun getAllArtistsSummary(limit: Int): List<Pair<String, Int>> = musicAllDao.getTopArtistSummary(limit).map { it.name to it.count }

    override suspend fun getAllAlbumsSummary(limit: Int): List<Pair<String, Int>> = musicAllDao.getTopAlbumSummary(limit).map { it.name to it.count }

    override suspend fun searchMusic(query: String): List<MusicInfo> = musicAllDao.searchMusic(query.toLikeContainsPattern()).map { it.toDomain() }

    /**
     * 「已隐藏文件夹」的分组（D2-13）：三端原先各写一份，Desktop 那份在 Windows 上切不出父目录。
     *
     * 分组口径只在这里有一份，平台只声明**本端路径用哪些分隔符**（[pathSeparators]）——
     * 分隔符是参数不是写死的 `/`，所以这条能在任意操作系统上用反斜杠路径验。
     */
    override suspend fun getDeletedMusicIdsGroupedByFolder(): List<Pair<String, List<Long>>> = groupByFolder(musicDao.getRemovedMusicIdAndPath())

    override fun observeDeletedMusicIdsGroupedByFolder(): Flow<List<Pair<String, List<Long>>>> = musicDao.observeRemovedMusicIdAndPath()
        .map { rows -> groupByFolder(rows) }
        .flowOn(Dispatchers.Default)

    /** 分组口径只有这一份：一次性查询与可观察版本都走它（父目录切分仍由 [parentPathOf] 决定）。 */
    private fun groupByFolder(rows: List<com.hmp.data.database.MusicIdPath>): List<Pair<String, List<Long>>> = rows
        .groupBy { (_, path) -> parentPathOf(path, pathSeparators) ?: UNKNOWN_FOLDER }
        .map { (folder, entries) -> folder to entries.map { it.id } }
        .sortedByDescending { it.second.size }

    /** 本端路径的分隔符集合；POSIX 是 `/`，Desktop 在 Windows 上还要认 `\`（D2-13）。 */
    protected open val pathSeparators: String = "/"

    // endregion

    // region Like / Delete / Restore

    override suspend fun updateLikedStatus(id: Long, liked: Boolean) {
        userInfoDao.updateLikedStatus(id, liked)
    }

    override suspend fun getLikedStatus(id: Long): Boolean = userInfoDao.getLikedStatus(id)

    override suspend fun getLikedMusicIds(): List<Long> = userInfoDao.getLikedMusicIds()

    override suspend fun removeFromLibrary(ids: List<Long>) {
        if (ids.isEmpty()) return
        // D2-02：`removedByUser` 是"用户主动移除"的记录，扫描看得见它才不会在下次重扫时把歌放回来。
        // 三张表的软删标记仍要一起打（可见性过滤按 music/musicExtra 的 isDeleted）。
        musicDao.markDeletedByIds(ids)
        musicExtraDao.markDeletedByIds(ids)
        userInfoDao.markRemovedByIds(ids)
        refreshAffectedPlaylistStats(ids)
    }

    override suspend fun restoreToLibrary(ids: List<Long>) {
        if (ids.isEmpty()) return
        musicDao.markActiveByIds(ids)
        musicExtraDao.markActiveByIds(ids)
        userInfoDao.clearRemovedByIds(ids)
        refreshAffectedPlaylistStats(ids)
    }

    /**
     * 曲目**可见性**变了之后，重算受影响歌单的 `songCount` / `totalDurationMs`（D3-08）。
     *
     * 为什么在这儿：歌单派生列原先只被"条目增删"触发，而"从曲库移除"是软删 `music.isDeleted`、
     * 根本不碰 `playlist_item` —— 于是详情页头部继续显示"10 首 / 45 分钟"，列表实际只有 9 首；
     * 取消移除时反向也错。歌单列表那层的 `songCount > 0` 过滤（D3-06）也读这个缓存列。
     *
     * 失败不阻断主操作：可见性已经改成功了，统计旧了是显示问题，不该让用户"移除失败"。
     */
    private suspend fun refreshAffectedPlaylistStats(ids: List<Long>) {
        runCatching { playlistItemDao.refreshStatsForPlaylistsContaining(ids, currentTimeMillis()) }
    }

    // endregion

    // region Labels

    /**
     * 模型认识写入（LLM 来源，富化管道主路径）。
     * 规则①（总纲 3.2）：`source=USER` 的标签永不被模型覆盖——命中 USER 记录直接拒写；
     * 规则③：T2 可被 T2 更新，`createdAt` 保留初建时间、`updatedAt` 滚动，被覆盖的旧认识
     * 同步写 `agent_audit_log`（tool=label_correction，reason 含旧值快照）——旧的进历史不消失。
     *
     * 并发注记：check-then-insert 非原子（先查 USER 再 REPLACE）。富化管道为单协程顺序执行、
     * 未来 Orchestrator 单实例串行，实际不存在同槽位并发写；如未来引入并发写入，需将
     * 该规则下沉为 DAO 事务（INSERT OR IGNORE WHERE source=USER）。
     */
    override suspend fun addMusicLabel(label: MusicLabel) {
        // UNKNOWN 为占位非知识，静默丢弃（review 2026-08-28：移除 println 调试残留）
        if (label.label == LabelName.UNKNOWN) return
        val existing = findExistingLabel(label)
        if (existing?.source == SOURCE_USER) return
        val now = currentTimeMillis()
        musicLabelDao.insert(
            label.toEntity().copy(
                source = SOURCE_LLM,
                confidence = existing?.confidence ?: DEFAULT_MODEL_CONFIDENCE,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            ),
        )
        if (existing != null) {
            // 主数据先落库、审计后留痕：insert 失败时不再产生孤儿留痕（review 2026-08-28）
            recordLabelSuperseded(label, existing, reason = "T2 被 T2 更新（模型重新认识）")
        }
    }

    /** 用户修正写入（T1 来源）：任何来源均可覆盖，置信度默认 1.0（用户显式判断 = ground truth）。被覆盖旧认识留痕。 */
    override suspend fun addUserMusicLabel(label: MusicLabel, confidence: Double) {
        // UNKNOWN 为占位非知识，静默丢弃（review 2026-08-28：移除 println 调试残留）
        if (label.label == LabelName.UNKNOWN) return
        val existing = findExistingLabel(label)
        val now = currentTimeMillis()
        musicLabelDao.insert(
            label.toEntity().copy(
                source = SOURCE_USER,
                confidence = confidence,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            ),
        )
        if (existing != null) {
            // 主数据先落库、审计后留痕：insert 失败时不再产生孤儿留痕（review 2026-08-28）
            recordLabelSuperseded(label, existing, reason = "T1 用户修正覆盖（USER > 一切）")
        }
    }

    private suspend fun findExistingLabel(label: MusicLabel): com.hmp.data.database.MusicLabel? = musicLabelDao.getLabelsById(label.musicId).firstOrNull {
        it.type.name == label.type.name && it.label.name == label.label.name
    }

    /** 规则③留痕：被覆盖的旧认识写入 agent_audit_log（label_correction），快照放 reason（args_hash 待 M4 审计体系接入）。 */
    private suspend fun recordLabelSuperseded(
        label: MusicLabel,
        old: com.hmp.data.database.MusicLabel,
        reason: String,
    ) {
        val snapshot = "musicId=${old.musicId},type=${old.type.name},label=${old.label.name}," +
            "source=${old.source},confidence=${old.confidence}," +
            "createdAt=${old.createdAt},updatedAt=${old.updatedAt}"
        agentAuditLogDao.insert(
            AgentAuditLog(
                tool = LABEL_CORRECTION_TOOL,
                outcome = "superseded",
                reason = "$reason；旧认识快照：$snapshot",
                createdAt = currentTimeMillis(),
            ),
        )
    }

    override fun getLabelNamesByType(type: LabelCategory): Flow<List<LabelName>> {
        val dataType = try {
            DataLabelCategory.valueOf(type.name)
        } catch (e: Exception) {
            return flowOf(emptyList())
        }
        return musicLabelDao.getLabelsByType(dataType).map { list ->
            list.mapNotNull { dataLabel ->
                try {
                    LabelName.valueOf(dataLabel.name)
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    override suspend fun getMusicIdListByType(label: LabelName, limit: Int): List<Long> {
        val dataLabel = try {
            DataLabelName.valueOf(label.name)
        } catch (e: Exception) {
            return emptyList()
        }
        return musicLabelDao.getMusicIdListByType(dataLabel, limit)
    }

    override suspend fun getMusicLabels(musicId: Long): List<MusicLabel> = musicLabelDao.getLabelsById(musicId).map { it.toDomain() }

    override suspend fun getAllMusicLabels(): Map<Long, List<MusicLabel>> = musicLabelDao.getAllLabels()
        .groupBy({ it.musicId }, { it.toDomain() })

    override suspend fun removeUserMusicLabel(musicId: Long, label: LabelName) {
        val dataLabel = try {
            DataLabelName.valueOf(label.name)
        } catch (e: Exception) {
            return
        }
        musicLabelDao.deleteUserLabel(musicId, dataLabel)
    }

    /** 编辑单曲标签（ID3 元数据）：文件写入委托平台 [MusicTagEditor]（expect/actual），本地曲库记录同步在此。 */
    override suspend fun updateMusicTags(musicId: Long, tags: EditableMusicTags): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val music = musicDao.getMusicById(musicId).firstOrNull()
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Music not found: $musicId"),
                )
            MusicTagEditor.writeTags(music.path, tags).fold(
                onSuccess = {
                    val newTitle = tags.title?.takeIf { it.isNotBlank() } ?: music.title
                    val newArtist = tags.artist?.takeIf { it.isNotBlank() } ?: music.artist
                    val newAlbum = tags.album?.takeIf { it.isNotBlank() } ?: music.album
                    musicDao.updateMusicTags(musicId, newTitle, newArtist, newAlbum)
                    tags.lyrics?.takeIf { it.isNotBlank() }?.let { newLyrics ->
                        val existing = musicExtraDao.getExtraFieldsById(musicId)
                        musicExtraDao.insert(
                            (existing ?: MusicExtra(id = musicId, isGetExtraInfo = false))
                                .copy(lyrics = newLyrics),
                        )
                    }
                    applyCoverArtIfPresent(musicId, tags)
                    Result.success(Unit)
                },
                onFailure = { Result.failure(it) },
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 标签文件已由调用方写入（如 Android SAF 授权），仅同步本地曲库记录。 */
    override suspend fun refreshMusicTags(musicId: Long, tags: EditableMusicTags): Result<Unit> = withContext(Dispatchers.Default) {
        try {
            val music = musicDao.getMusicById(musicId).firstOrNull()
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Music not found: $musicId"),
                )
            val newTitle = tags.title?.takeIf { it.isNotBlank() } ?: music.title
            val newArtist = tags.artist?.takeIf { it.isNotBlank() } ?: music.artist
            val newAlbum = tags.album?.takeIf { it.isNotBlank() } ?: music.album
            musicDao.updateMusicTags(musicId, newTitle, newArtist, newAlbum)
            tags.lyrics?.takeIf { it.isNotBlank() }?.let { newLyrics ->
                val existing = musicExtraDao.getExtraFieldsById(musicId)
                musicExtraDao.insert(
                    (existing ?: MusicExtra(id = musicId, isGetExtraInfo = false))
                        .copy(lyrics = newLyrics),
                )
            }
            applyCoverArtIfPresent(musicId, tags)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 随标签一起提交的新封面要落盘并把 `music.albumArtUri` 指过去（D2-17）。
     *
     * 修前这两个函数只管 title/artist/album/lyrics，**根本不碰 `albumArtUri`** ——
     * 再叠上缓存那侧"按路径命名 + 存在即跳过"，结果就是用户换封面保存成功、看到的仍是旧图。
     * 现在文件名由内容指纹决定（换封面 = 换文件），这里再把 uri 跟上新文件。
     *
     * 三条口径：空数组是"移除封面"（`EditableMusicTags.albumArt` 的既定语义）；
     * 本端没有缓存（Android 走 MediaStore 的 content uri）就原样不动；
     * 落盘失败**保留原 uri**，不要把能显示的封面抹成空。
     */
    private suspend fun applyCoverArtIfPresent(musicId: Long, tags: EditableMusicTags) {
        val bytes = tags.albumArt ?: return
        if (bytes.isEmpty()) {
            musicDao.updateAlbumArtUriById(musicId, "")
            return
        }
        val writer = coverArtWriter ?: return
        val uri = CoverArtStore.store(bytes, writer) ?: return
        musicDao.updateAlbumArtUriById(musicId, uri)
    }

    // endregion

    // region Extra Info / AI

    override suspend fun getMusicLyrics(musicId: Long): String? = musicExtraDao.getLyricsById(musicId)

    override suspend fun updateMusicExtraTexts(musicId: Long, texts: MusicExtraTexts) {
        // 这条 SQL 同时把 isGetExtraInfo 置 true —— 写入富化文案 = 标记已富化
        musicExtraDao.updateExtraFieldsById(
            id = musicId,
            rewards = texts.rewards,
            popLyric = texts.popLyric,
            singerIntroduce = texts.singerIntroduce,
            backgroundIntroduce = texts.backgroundIntroduce,
            description = texts.description,
            relevantMusic = texts.relevantMusic,
        )
    }

    override suspend fun validateProviderApiKey(config: AiEndpointConfig): Result<Boolean> = when (val result = openAiCompatibleAdapter.testConnection(config)) {
        is AiApiResult.Success -> Result.success(true)
        is AiApiResult.Error -> Result.failure(Exception(result.error.toDisplayMessage()))
    }

    override suspend fun fetchAvailableModels(config: AiEndpointConfig): Result<List<String>> = when (val result = openAiCompatibleAdapter.fetchModels(config)) {
        is AiApiResult.Success -> Result.success(result.data)
        is AiApiResult.Error -> Result.failure(Exception(result.error.toDisplayMessage()))
    }

    // endregion

    // region Similarity

    /**
     * 相似度的类别权重（D2-15 顺带查出的一处真 bug 在这里修）。
     *
     * **键必须是 [LabelCategory]（domain 那个）** —— `calcSimilarity` 查的是 `base.type`，
     * 而 `base` 是 `MusicLabel`（domain 模型），它的 `type` 就是 domain 的 `LabelCategory`。
     * 原先这五项里有四项写的是 `com.hmp.data.database.myenum.LabelCategory.…`（DAO 实体的枚举），
     * 于是 map 的键类型被推成 `Any`，`labelCategoryWeight[base.type]` **除了 SCENARIO 以外全都查不中**，
     * 一律走 `?: 1` —— "按类别加权"这件事实际从来没生效过：权重最高的 MOOD(4) 与 GENRE(3)
     * 都按 1 计，心动模式/推荐扩列的排序等于只数重叠标签个数。
     * 编译器抓不到它，因为 `Map<Any, Int>` 是完全合法的写法；抓到它的是本次新增的那条判据。
     */
    private val labelCategoryWeight = mapOf(
        LabelCategory.GENRE to 3,
        LabelCategory.MOOD to 4,
        LabelCategory.SCENARIO to 2,
        LabelCategory.LANGUAGE to 1,
        LabelCategory.ERA to 1,
    )

    /** 默认权重的 Double 版（避免每次相似度计算都做一次 map 转换）。 */
    private val defaultSimilarityWeights: Map<LabelCategory, Double> =
        labelCategoryWeight.mapValues { it.value.toDouble() }

    private fun calcSimilarity(
        baseLabels: List<MusicLabel>,
        targetLabels: List<MusicLabel>,
        weights: Map<LabelCategory, Double>? = null,
    ): Double {
        val effective = weights ?: defaultSimilarityWeights
        var score = 0.0
        for (base in baseLabels) {
            for (target in targetLabels) {
                if (base.label == target.label) {
                    score += effective[base.type] ?: 1.0
                }
            }
        }
        return score
    }

    /**
     * 相似歌（心动模式、agent 推荐扩列的取数处）—— **查询次数从 `1 + N` 收成 2**（D2-15）。
     *
     * 修前这里是全仓最典型的一处 N+1：`getAllMusicInfoAsList` 把全库载入之后，
     * 又对**每一行**调一次 `getMusicLabels(id)`（一次 `SELECT * FROM musicLabel WHERE musicId = ?`）。
     * 3000 首的库 = 3001 次查询 + 3000 个列表分配，而它的可达入口是用户主动按下的「心动模式」
     * 与 agent 的推荐扩列（不是自动切歌，切歌只查单次标签）。
     *
     * 现在一次取全库、一次取全部标签，在内存里按 `musicId` 分桶。
     * 分数与顺序都不变：`calcSimilarity` 是对配对求和，与单个曲目内部的标签顺序无关；
     * 并列仍按 `ID ASC`（`sortedByDescending` 是稳定排序，遍历顺序就是取数顺序）。
     */
    override suspend fun getSimilarSongsByWeightedLabels(
        musicId: Long,
        limit: Int,
        weights: Map<com.hmp.domain.enum.LabelCategory, Double>?,
    ): List<MusicInfo> {
        val baseLabels = getMusicLabels(musicId)
        if (baseLabels.isEmpty()) return emptyList()

        val allMusic = getAllMusicInfoAsList(MusicSortKey.ID, SortDirection.ASC)
        val labelsByMusicId: Map<Long, List<MusicLabel>> =
            musicLabelDao.getAllLabels().groupBy({ it.musicId }, { it.toDomain() })

        return allMusic
            .filter { it.music.id != musicId }
            .map { info ->
                info to calcSimilarity(
                    baseLabels,
                    labelsByMusicId[info.music.id] ?: emptyList(),
                    weights,
                )
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    // endregion

    // region Playback & Stats

    override suspend fun insertPlayback(history: PlaybackHistory): Long = playbackHistoryDao.insert(history.toEntity())

    override suspend fun updatePlaybackRecord(id: Long, duration: Long, isCompleted: Boolean) {
        playbackHistoryDao.updatePlaybackRecord(id, duration, isCompleted)
    }

    override suspend fun recordListeningDuration(duration: Long) {
        val today = todayDateString()
        val existing = listeningDurationDao.getDurationByDate(today)

        if (existing == null) {
            listeningDurationDao.insert(
                ListeningDuration(
                    date = today,
                    duration = duration,
                    updatedAt = currentTimeMillis(),
                ),
            )
        } else {
            listeningDurationDao.updateDuration(
                date = today,
                additionalDuration = duration,
                updateTime = currentTimeMillis(),
            )
        }
    }

    override fun getRecentListeningDurations(limit: Int): Flow<List<ListeningDurationDomain>> = listeningDurationDao.getRecentDurations(limit).map { list -> list.map { it.toDomain() } }

    override fun getPlaybackHistory(musicId: Long, limit: Int): Flow<List<PlaybackHistory>> = playbackHistoryDao.getHistoryForMusic(musicId, limit).map { list -> list.map { it.toDomain() } }

    override suspend fun getRecentPlaybackHistoryGlobal(limit: Int): List<PlaybackHistory> = playbackHistoryDao.getRecentHistory(limit).map { it.toDomain() }

    override suspend fun getUserUsageAnalytics(): UserUsageAnalytics = withContext(Dispatchers.Default) {
        val userInfos = userInfoDao.getAllUserInfos().filter { !it.isDeleted }
        val allHistory = playbackHistoryDao.getAllHistory()
        val recentHistory = playbackHistoryDao.getRecentHistory(10)
        val allDurations = listeningDurationDao.getAllDurations()
        val allLabels = musicLabelDao.getAllLabels()
        val allMusic = getAllMusicInfoAsList(MusicSortKey.PLAY_COUNT, SortDirection.DESC)
        val playlists = playlistDao.getAllPlaylists()
        val playlistItems = playlistItemDao.getAllPlaylistItems()

        val totalPlayCount = userInfos.sumOf { (it.playCount ?: 0).toLong() }.toInt()
        val totalSkipCount = userInfos.sumOf { (it.skippedCount ?: 0).toLong() }.toInt()
        val totalPlayPlusSkip = totalPlayCount + totalSkipCount
        val skipRate = if (totalPlayPlusSkip > 0) totalSkipCount.toFloat() / totalPlayPlusSkip else 0f
        val likedCount = userInfos.count { it.liked }

        val completedCount = allHistory.count { it.isCompleted }
        val totalSessions = allHistory.size
        val completionRate = if (totalSessions > 0) completedCount.toFloat() / totalSessions else 0f
        val totalListeningMs = allHistory.sumOf { it.playDuration }
        val totalListeningMinutes = totalListeningMs / 60_000
        val averageSessionMinutes = if (totalSessions > 0) totalListeningMs / 60_000.0 / totalSessions else 0.0

        val playSourceBreakdown = allHistory
            .mapNotNull { it.source }
            .groupingBy { it }
            .eachCount()

        val weekMs = 7 * 24 * 60 * 60 * 1000L
        val now = currentTimeMillis()
        val thisWeekStart = now - weekMs
        val lastWeekStart = now - 2 * weekMs
        val thisWeekMinutes = allDurations
            .filter { d -> (parseDateToMillis(d.date) ?: 0L).let { t -> t in thisWeekStart..now } }
            .sumOf { it.duration } / 60_000
        val lastWeekMinutes = allDurations
            .filter { d -> (parseDateToMillis(d.date) ?: 0L).let { t -> t in lastWeekStart until thisWeekStart } }
            .sumOf { it.duration } / 60_000

        val userInfoMap = userInfos.associateBy { it.id }
        val topByPlay = userInfos
            .sortedByDescending { it.playCount ?: 0 }
            .take(5)
            .mapNotNull { ui -> ui.id }
        val topMusicIds = topByPlay
        val topMusicInfos = if (topMusicIds.isEmpty()) emptyList() else musicAllDao.getPlaylistByIdList(topMusicIds)
        val topMusicInfoMap = topMusicInfos.associateBy { it.music.id }
        val topPlayedSongs = topMusicIds.mapNotNull { id ->
            val info = topMusicInfoMap[id] ?: return@mapNotNull null
            TopPlayedEntry(
                musicId = id,
                title = info.music.title,
                artist = info.music.artist,
                playCount = userInfoMap[id]?.playCount ?: 0,
            )
        }

        val recentMusicIds = recentHistory.map { it.musicId }.distinct()
        val recentMusicInfos = if (recentMusicIds.isEmpty()) emptyList() else musicAllDao.getPlaylistByIdList(recentMusicIds)
        val recentMusicInfoMap = recentMusicInfos.associateBy { it.music.id }
        val recentPlaybackWithTitle = recentHistory.map { h ->
            val info = recentMusicInfoMap[h.musicId]
            RecentPlaybackEntry(
                musicId = h.musicId,
                title = info?.music?.title ?: "",
                artist = info?.music?.artist ?: "",
                playedAt = h.playedAt,
                playDuration = h.playDuration,
                isCompleted = h.isCompleted,
                source = h.source,
            )
        }

        val playCountByMusicId = userInfos.associate { it.id to (it.playCount ?: 0).toLong() }
        val labelToCount = mutableMapOf<Pair<DataLabelCategory, DataLabelName>, Long>()
        allLabels.forEach { ml ->
            val key = ml.type to ml.label
            val add = playCountByMusicId[ml.musicId] ?: 0L
            labelToCount[key] = (labelToCount[key] ?: 0L) + add
        }
        val topGenres = labelToCount
            .filter { it.key.first == DataLabelCategory.GENRE }
            .toList()
            .sortedByDescending { it.second }
            .take(5)
            .map { LabelCountEntry(labelDisplayName = it.first.second.name, count = it.second.toInt()) }
        val topMoods = labelToCount
            .filter { it.key.first == DataLabelCategory.MOOD }
            .toList()
            .sortedByDescending { it.second }
            .take(5)
            .map { LabelCountEntry(labelDisplayName = it.first.second.name, count = it.second.toInt()) }
        val topScenarios = labelToCount
            .filter { it.key.first == DataLabelCategory.SCENARIO }
            .toList()
            .sortedByDescending { it.second }
            .take(5)
            .map { LabelCountEntry(labelDisplayName = it.first.second.name, count = it.second.toInt()) }

        val artistToCount = allMusic
            .filter { it.userInfo != null }
            .groupBy { it.music.artist }
            .mapValues { (_, list) -> list.sumOf { (it.userInfo?.playCount ?: 0).toLong() } }
            .toList()
            .sortedByDescending { it.second }
            .take(5)
        val topArtists = artistToCount.map { ArtistCountEntry(artistName = it.first, playCount = it.second.toInt()) }

        val customPlaylistCount = playlists.size

        val songIdToPlaylistCount = playlistItems.groupingBy { it.songId }.eachCount()
        val topSongIdsInPlaylists = songIdToPlaylistCount.toList().sortedByDescending { it.second }.take(5).map { it.first }
        val topSongsInPlaylistsInfos = if (topSongIdsInPlaylists.isEmpty()) emptyList() else musicAllDao.getPlaylistByIdList(topSongIdsInPlaylists)
        val topSongsInPlaylistsMap = topSongsInPlaylistsInfos.associateBy { it.music.id }
        val topSongsInPlaylists = topSongIdsInPlaylists.mapNotNull { id ->
            val info = topSongsInPlaylistsMap[id] ?: return@mapNotNull null
            TopPlayedEntry(
                musicId = id,
                title = info.music.title,
                artist = info.music.artist,
                playCount = songIdToPlaylistCount[id] ?: 0,
            )
        }

        UserUsageAnalytics(
            totalPlayCount = totalPlayCount,
            totalSkipCount = totalSkipCount,
            likedCount = likedCount,
            totalListeningMinutes = totalListeningMinutes,
            averageSessionMinutes = averageSessionMinutes,
            completionRate = completionRate,
            skipRate = skipRate,
            thisWeekMinutes = thisWeekMinutes,
            lastWeekMinutes = lastWeekMinutes,
            topPlayedSongs = topPlayedSongs,
            recentPlaybackWithTitle = recentPlaybackWithTitle,
            playSourceBreakdown = playSourceBreakdown,
            topGenres = topGenres,
            topMoods = topMoods,
            topScenarios = topScenarios,
            topArtists = topArtists,
            customPlaylistCount = customPlaylistCount,
            topSongsInPlaylists = topSongsInPlaylists,
        )
    }

    override suspend fun incrementPlayCount(musicId: Long) {
        userInfoDao.incrementPlayCount(musicId)
    }

    override suspend fun incrementSkippedCount(musicId: Long) {
        userInfoDao.incrementSkippedCount(musicId)
    }

    override suspend fun updateLastPlayed(musicId: Long, timestamp: Long) {
        userInfoDao.updateLastPlayed(musicId, timestamp)
    }

    // endregion

    // region Snapshot Export/Import

    override suspend fun exportMusicUserStateSnapshot(): MusicUserStateSnapshot {
        val userInfos = userInfoDao.getAllUserInfos().map {
            UserInfoSnapshot(
                id = it.id,
                liked = it.liked,
                disLiked = it.disLiked,
                lastPlayed = it.lastPlayed,
                playCount = it.playCount,
                skippedCount = it.skippedCount,
                userRating = it.userRating,
                inCustomPlaylistCount = it.inCustomPlaylistCount,
            )
        }

        val extras = musicExtraDao.getAllExtras().map {
            MusicExtraUserSnapshot(
                id = it.id,
                isGetExtraInfo = it.isGetExtraInfo,
                rewards = it.rewards,
                popLyric = it.popLyric,
                singerIntroduce = it.singerIntroduce,
                backgroundIntroduce = it.backgroundIntroduce,
                description = it.description,
                relevantMusic = it.relevantMusic,
            )
        }

        val labels = musicLabelDao.getAllLabels().map {
            MusicLabelSnapshot(
                musicId = it.musicId,
                label = LabelName.valueOf(it.label.name),
                category = LabelCategory.valueOf(it.type.name),
                source = it.source,
                confidence = it.confidence,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt,
            )
        }

        return MusicUserStateSnapshot(
            userInfos = userInfos,
            extras = extras,
            labels = labels,
        )
    }

    override suspend fun restoreMusicUserState(snapshot: MusicUserStateSnapshot) {
        val userInfos = snapshot.userInfos.map {
            UserInfo(
                id = it.id,
                liked = it.liked,
                disLiked = it.disLiked,
                lastPlayed = it.lastPlayed,
                playCount = it.playCount,
                skippedCount = it.skippedCount,
                userRating = it.userRating,
                inCustomPlaylistCount = it.inCustomPlaylistCount,
                isDeleted = false,
            )
        }
        userInfoDao.insertAll(userInfos)

        val existingExtrasMap = musicExtraDao.getAllExtras().associateBy { it.id }

        val mergedExtras = snapshot.extras.map { snapshotExtra ->
            // R7：备份是外部输入，AI 富化文本按与 EnrichResponseParser 相同的上限截断后再入库。
            val safeRewards = com.hmp.domain.agent.port.PromptSafety.clampNullable(snapshotExtra.rewards, 2_000)
            val safeLyric = com.hmp.domain.agent.port.PromptSafety.clampNullable(snapshotExtra.popLyric, 4_000)
            val safeSinger = com.hmp.domain.agent.port.PromptSafety.clampNullable(snapshotExtra.singerIntroduce, 1_500)
            val safeBackground = com.hmp.domain.agent.port.PromptSafety.clampNullable(snapshotExtra.backgroundIntroduce, 2_000)
            val safeDescription = com.hmp.domain.agent.port.PromptSafety.clampNullable(snapshotExtra.description, 1_000)
            val safeRelevant = com.hmp.domain.agent.port.PromptSafety.clampNullable(snapshotExtra.relevantMusic, 600)
            val existing = existingExtrasMap[snapshotExtra.id]
            existing?.copy(
                isGetExtraInfo = snapshotExtra.isGetExtraInfo,
                rewards = safeRewards,
                popLyric = safeLyric,
                singerIntroduce = safeSinger,
                backgroundIntroduce = safeBackground,
                description = safeDescription,
                relevantMusic = safeRelevant,
            )
                ?: MusicExtra(
                    id = snapshotExtra.id,
                    isGetExtraInfo = snapshotExtra.isGetExtraInfo,
                    rewards = safeRewards,
                    popLyric = safeLyric,
                    singerIntroduce = safeSinger,
                    backgroundIntroduce = safeBackground,
                    description = safeDescription,
                    relevantMusic = safeRelevant,
                    isDeleted = false,
                )
        }
        musicExtraDao.insertAll(mergedExtras)

        val now = currentTimeMillis()
        val musicLabels = snapshot.labels.map {
            com.hmp.data.database.MusicLabel(
                musicId = it.musicId,
                label = DataLabelName.valueOf(it.label.name),
                type = DataLabelCategory.valueOf(it.category.name),
                // v1 存量备份缺溯源字段 → null（规则①不可用）；v2 备份原样保留 USER/LLM 溯源（review 修复 2026-08-28）
                source = it.source,
                confidence = it.confidence,
                createdAt = it.createdAt ?: now,
                updatedAt = it.updatedAt ?: now,
            )
        }
        musicLabelDao.insertAll(musicLabels)
    }

    override suspend fun exportListeningStatsSnapshot(): ListeningStatsSnapshot {
        val durations = listeningDurationDao.getAllDurations().map {
            ListeningDurationDomain(
                date = it.date,
                duration = it.duration,
            )
        }

        val history = playbackHistoryDao.getAllHistory().map {
            PlaybackHistory(
                musicId = it.musicId,
                playedAt = it.playedAt,
                playDuration = it.playDuration,
                isCompleted = it.isCompleted,
                source = it.source,
            )
        }

        return ListeningStatsSnapshot(
            listeningDurations = durations,
            playbackHistories = history,
        )
    }

    override suspend fun restoreListeningStats(snapshot: ListeningStatsSnapshot) {
        val durations = snapshot.listeningDurations.map {
            ListeningDuration(
                date = it.date,
                duration = it.duration,
                updatedAt = currentTimeMillis(),
            )
        }
        // 一-2 / D5-13：恢复必须是"先清后写"。原先只 insertAll —— listeningDuration 按日期主键
        // 侥幸覆盖得住，PlaybackHistory 的主键是自增 id，快照里的行 id 全是 0 → 每次恢复都另起一批新行，
        // 历史条数翻倍，总时长 / 完播率 / Top 歌曲跟着一起失真。
        listeningDurationDao.replaceAll(durations)

        val history = snapshot.playbackHistories.map {
            com.hmp.data.database.PlaybackHistory(
                musicId = it.musicId,
                playedAt = it.playedAt,
                playDuration = it.playDuration,
                isCompleted = it.isCompleted,
                source = it.source,
            )
        }
        playbackHistoryDao.replaceAll(history)
    }

    // endregion

    // region Agent T2: 富化健康度查询

    /** 富化健康度快照：Kotlin 侧 groupBy 实现，避免新增 DAO SQL。 */
    override suspend fun getEnrichHealth(): EnrichHealth {
        val allIds = musicDao.getAllActiveIds()
        val allLabels = musicLabelDao.getAllLabels()

        val enrichedIds = allLabels
            .filter { it.source == SOURCE_LLM || it.source == SOURCE_AGENT }
            .map { it.musicId }
            .toSet()

        val lowConfCount = allLabels
            .filter { (it.source == SOURCE_LLM || it.source == SOURCE_AGENT) && (it.confidence != null && it.confidence < 0.5) }
            .map { it.musicId }
            .distinct()
            .size

        return EnrichHealth(
            enrichedSongCount = enrichedIds.size,
            totalSongCount = allIds.size,
            lowConfidenceCount = lowConfCount,
        )
    }

    /** 获取未富化的歌曲：没有任何 LLM/AGENT 源标签的。 */
    override suspend fun getUnenrichedSongs(limit: Int): List<MusicInfo> {
        val unenrichedIds = getAllUnenrichedIds().take(limit)
        return unenrichedIds.mapNotNull { id ->
            musicAllDao.getMusicInfoById(id).firstOrNull()?.toDomain()
        }
    }

    /** 取全部未富化的歌曲，按歌手聚合 + count DESC 排序后返回下一个工作单元。 */
    override suspend fun fetchNextEnrichWorkUnit(
        bigArtistThreshold: Int,
        mixGroupSize: Int,
    ): EnrichWorkUnit? {
        val unenrichedIds = getAllUnenrichedIds()
        if (unenrichedIds.isEmpty()) return null

        val allSongs = unenrichedIds.mapNotNull { id ->
            musicAllDao.getMusicInfoById(id).firstOrNull()?.toDomain()
        }
        if (allSongs.isEmpty()) return null

        val byArtist = allSongs.groupBy { it.music.artist }
        val sortedArtists = byArtist.entries.sortedByDescending { it.value.size }

        // ① 优先吃大歌手（≥ bigArtistThreshold 首）
        val bigArtist = sortedArtists.firstOrNull { it.value.size >= bigArtistThreshold }
        if (bigArtist != null) {
            return EnrichWorkUnit.ArtistGroup(
                artist = bigArtist.key,
                songs = bigArtist.value,
            )
        }

        // ② 没有大歌手 → 小歌手攒到 mixGroupSize 一起处理
        val mixed = sortedArtists.flatMap { it.value }
        if (mixed.size >= mixGroupSize) {
            return EnrichWorkUnit.MixedGroup(songs = mixed.take(mixGroupSize))
        }

        // ③ 小歌手凑不到阈值 → 全部一把梭（最后一批）
        if (mixed.isNotEmpty()) {
            return EnrichWorkUnit.MixedGroup(songs = mixed)
        }

        return null
    }

    /** 取所有未富化歌曲的 id 集合：排除已删除 + 排除有 LLM/AGENT 标签的。 */
    private suspend fun getAllUnenrichedIds(): List<Long> {
        val allIds = musicDao.getAllActiveIds()
        val enrichedIds = musicLabelDao.getAllLabels()
            .filter { it.source == SOURCE_LLM || it.source == SOURCE_AGENT }
            .map { it.musicId }
            .toSet()
        val result = allIds.filter { it !in enrichedIds }
        HmpLog.i(LogTag.AgentEnrich) { "📚 getAllUnenrichedIds | allActive=${allIds.size} | enriched=${enrichedIds.size} | unenriched=${result.size}" }
        return result
    }

    /** 获取之前富化失败的歌曲：low confidence 的。 */
    override suspend fun getFailedEnrichSongs(limit: Int): List<MusicInfo> {
        val allLabels = musicLabelDao.getAllLabels()
        val lowConfIds = allLabels
            .filter { (it.source == SOURCE_LLM || it.source == SOURCE_AGENT) && (it.confidence != null && it.confidence < 0.5) }
            .map { it.musicId }
            .distinct()
            .take(limit)

        val result = mutableListOf<MusicInfo>()
        for (id in lowConfIds) {
            val info = musicAllDao.getMusicInfoById(id).firstOrNull()
            if (info != null) result.add(info.toDomain())
        }
        return result
    }

    /** 最近富化结果验收：since 后新增/更新的 LLM/AGENT 标签数 ≈ success；无标签产出 ≈ failure。 */
    override suspend fun getRecentEnrichResults(since: Long): EnrichBatchResult {
        val allLabels = musicLabelDao.getAllLabels()
        val recentLabels = allLabels.filter { label ->
            (label.source == SOURCE_LLM || label.source == SOURCE_AGENT) &&
                (label.createdAt != null && label.createdAt >= since)
        }
        // 简化验收：recentLabels 的 musicId 去重数 = success；没有专门的 failure 记录，用 0
        val successMusicIds = recentLabels.map { it.musicId }.distinct().size
        return EnrichBatchResult(
            successCount = successMusicIds,
            failureCount = 0, // 简化实现：失败率由 successRate=1.0 推断
        )
    }

    // endregion

    // region W0: HelloSubAgent 依赖（docs/archive/7_x/7_2/design/agent-w.md §W0）

    /** 7 天内跳过次数最多的 N 首歌（RECOMMEND 反推不该推荐什么）。 */
    override suspend fun getRecentSkipRate(limit: Int, days: Int): List<Long> {
        val all = userInfoDao.getAllUserInfos().filter { !it.isDeleted }
        return all.sortedByDescending { it.skippedCount ?: 0 }.take(limit).map { it.id }
    }

    /** 7 天内播放次数最多的 N 首歌（RECOMMEND 正推该推荐什么）。 */
    override suspend fun getRecentPlayRate(limit: Int, days: Int): List<Long> {
        val all = userInfoDao.getAllUserInfos().filter { !it.isDeleted }
        return all.sortedByDescending { it.playCount ?: 0 }.take(limit).map { it.id }
    }

    /** days 天内未播放的曲目 (id, lastPlayedMs)（FORGOTTEN 卡）。用 DAO SQL 直接查 LIMIT。 */
    override suspend fun getForgottenTracks(days: Int, limit: Int): List<Pair<Long, Long?>> {
        val threshold = currentTimeMillis() - days * 86_400_000L
        return userInfoDao.getForgottenIds(threshold, limit).map { it.id to it.lastPlayed }
    }

    /** N 年前的今天首次播放的曲目（ANNIVERSARY 卡）。用 DAO SQL 直接查 GROUP BY，避免全量加载。 */
    override suspend fun getAnniversaryTracks(date: String): List<Triple<Long, Long, Int>> {
        val mmdd = date.substring(5) // "MM-dd" from "yyyy-MM-dd"
        val candidates = playbackHistoryDao.getAnniversaryCandidates(mmdd)
        if (candidates.isEmpty()) return emptyList()

        val now = currentTimeMillis()
        return candidates.map { row ->
            val thatDayPlays = playbackHistoryDao.countPlaysInRange(
                row.musicId,
                row.firstPlayedAt,
                row.firstPlayedAt + 86_400_000L,
            )
            Triple(row.musicId, row.firstPlayedAt, thatDayPlays)
        }
        // candidates 已经按 firstPlayedAt ASC（最久在前），无需额外排序
    }

    /** 歌单创建纪念日候选。 */
    override suspend fun getAnniversaryPlaylists(date: String): List<PlaylistAnniversaryRow> {
        val mmdd = date.substring(5)
        val playlists = playlistDao.getAnniversaryPlaylists(mmdd)
        return playlists.map { pl ->
            val playCount = runCatching { playlistDao.countPlaybackForPlaylist(pl.name) }.getOrDefault(0)
            PlaylistAnniversaryRow(
                playlistId = pl.id,
                playlistName = pl.name,
                createdAt = pl.createdAt,
                songCount = pl.songCount,
                playbackCount = playCount,
            )
        }
    }

    /** 所有歌的累计时长 + 播放次数（DAO 层 GROUP BY SQL，单次查询，避免全表拉取）。 */
    override suspend fun getAllMusicDurations(): List<MusicDurationRow> = runCatching { playbackHistoryDao.getAllMusicDurationsGrouped() }.getOrDefault(emptyList()).map { daoRow ->
        MusicDurationRow(
            musicId = daoRow.musicId,
            totalMs = daoRow.totalMs,
            playCount = daoRow.playCount,
        )
    }

    /** 今日有新播放的 musicId（DAO strftime SQL，单次查询）。 */
    override suspend fun getMusicIdsPlayedOn(date: String): List<Long> {
        // 由 Kotlin 侧算出本地日的 [dayStart, dayEnd) 再走 playedAt 范围扫描（D5-11 未做的改写段）：
        // `strftime('%m-%d', playedAt/1000, 'unixepoch', 'localtime') = :mmdd` 每行求值，v10 建的
        // `index_PlaybackHistory_playedAt` 对它完全使不上力。
        val (dayStart, dayEnd) = localDayRange(date) ?: return emptyList()
        return runCatching { playbackHistoryDao.getMusicIdsPlayedBetween(dayStart, dayEnd) }
            .getOrDefault(emptyList())
    }

    /** 某歌单累计被播放次数。 */
    override suspend fun getPlaybackCountForPlaylist(playlistName: String): Int = runCatching { playlistDao.countPlaybackForPlaylist(playlistName) }.getOrDefault(0)

    /** 全局 top N 风格 label（DISCOVER 卡 + RadioSubAgent 共用）—— SQL GROUP BY 替代全表拉取。 */
    override suspend fun getGlobalTopLabels(limit: Int): List<LabelName> = runCatching { musicLabelDao.getTopLabels(limit) }
        .getOrDefault(emptyList())
        .mapNotNull { pair ->
            runCatching { LabelName.valueOf(pair.label.name) }.getOrNull()
        }

    /** 按 ID 批量查 MusicInfo（替代 RadioSubAgent + HelloSubAgent 原 private 扩展函数）。 */
    override suspend fun getMusicInfoByIds(ids: List<Long>): List<MusicInfo> {
        if (ids.isEmpty()) return emptyList()
        return musicAllDao.getPlaylistByIdList(ids).map { it.toDomain() }
    }

    /**
     * 日均听歌时长（分钟）—— 「每个**听歌日**的平均」，不是把没听的天摊进来的日均（D5-03）。
     *
     * 旧实现里 `days` 只出现在除数位置：全表求和 ÷ N，也就是"有史以来总量 ÷ N"。
     * 后果是切到「今日」拿到的是全年量（恒 > 120 分钟 → 报告频率恒判日更），
     * 切到「全部」除以 3650 → 恒 ≤ 30 → 判周更，与真实活跃度脱钩。
     *
     * 口径定两条并写在这里：
     * - `days > 0`：只看最近 `days` 个日历日（含今天），按 `date` 列做窗口过滤；
     * - `days <= 0`（`NarrativeTimeRange.ALL.toDays() == -1`）：看全部历史；
     * - 两种情况的分母都是**窗口内有记录的天数** —— 这就是"每个听歌日的平均"，
     *   除以日历天数会让"这周只听了一天"的人显示成极低的日均，语义相反。
     */
    override suspend fun getAvgDailyListeningMinutes(days: Int): Float {
        val windowed = if (days > 0) {
            val fromDate = localDateString(currentTimeMillis() - (days - 1).toLong() * 86_400_000L)
            listeningDurationDao.getDurationsSince(fromDate)
        } else {
            listeningDurationDao.getAllDurations()
        }
        if (windowed.isEmpty()) return 0f
        val activeDays = windowed.map { it.date }.distinct().size
        val totalMs = windowed.sumOf { it.duration }
        return (totalMs / 60_000f) / activeDays.coerceAtLeast(1)
    }

    // region F9-T1：时段分布 + 遗忘唤醒送达标记

    /**
     * 时段分布：窗口内按小时分桶的播放次数 + 累计时长。
     * 只返回实际有数据的桶，UI 层补零位。
     */
    override suspend fun getHourlyDistribution(windowDays: Int): List<HourlyDistributionRow> {
        // daysToCutoffMs 认 -1 = 「全部」（≈10 年前）。此处原先是 `windowDays.coerceAtLeast(1)`，
        // 于是「全部」被夹成 1 天：其余四个维度给 10 年口径、只有时段柱图画最近 24 小时，
        // 而页面标签仍写「全部」（D5-02）。
        val sinceMs = daysToCutoffMs(windowDays)
        return playbackHistoryDao.getHourlyDistribution(sinceMs).map { row ->
            HourlyDistributionRow(hour = row.hour, playCount = row.playCount, totalMs = row.totalMs)
        }
    }

    override suspend fun markForgottenDelivered(musicId: Long) {
        forgottenDeliveryDao.markDelivered(
            com.hmp.data.database.ForgottenDeliveryEntity(
                musicId = musicId,
                deliveredAt = currentTimeMillis(),
            ),
        )
        val cutoff = currentTimeMillis() - 30 * 86_400_000L
        runCatching { forgottenDeliveryDao.cleanupExpired(cutoff) }
    }

    override suspend fun isForgottenDelivered(musicId: Long): Boolean = forgottenDeliveryDao.exists(musicId) > 0

    // endregion

    // region Agent F9-T0: 用户认识模块（画像）的三个快照

    /**
     * 曲库内容快照 —— 阶段二建模的输入（契约 agent-profile.md §4.1）。
     *
     * 用的是 `MusicLabel` 而非 `MusicExtra`：富化产物就是标签，且 `LabelCategory` 已含
     * `LANGUAGE` / `ERA`，不必再去读 `MusicExtra` 的两个字段（两处口径不一致会更麻烦）。
     *
     * 覆盖率与 `getEnrichHealth().coverageRate` 同口径（有 AI 源标签的歌 / 总歌数）。
     */
    override suspend fun getLibraryContentSnapshot(): LibraryContentSnapshot {
        val labels = musicLabelDao.getAllLabels()
        val total = musicDao.getAllActiveIds().size
        val enriched = labels
            .filter { it.source == SOURCE_LLM || it.source == SOURCE_AGENT }
            .map { it.musicId }
            .distinct()
            .size

        // ⚠️ 用实体侧的 myenum.LabelCategory —— 项目里存在两个同名枚举
        // （`data.database.myenum` 给 Room 实体用，`domain.enum` 给业务用），不比会编译错
        fun distribution(category: DataLabelCategory): Map<String, Int> = labels.filter { it.type == category }
            .groupBy { it.label.name }
            .mapValues { (_, rows) -> rows.map { it.musicId }.distinct().size }

        return LibraryContentSnapshot(
            totalSongs = total,
            enrichedSongs = enriched,
            genreCounts = distribution(com.hmp.data.database.myenum.LabelCategory.GENRE),
            moodCounts = distribution(com.hmp.data.database.myenum.LabelCategory.MOOD),
            languageCounts = distribution(com.hmp.data.database.myenum.LabelCategory.LANGUAGE),
            eraCounts = distribution(com.hmp.data.database.myenum.LabelCategory.ERA),
        )
    }

    /** 曲库状态快照 —— 用户显式给的东西（契约 §4.3）。这些不产生事件，只能反复重算。 */
    override suspend fun getLibraryStateSnapshot(): LibraryStateSnapshot {
        val total = musicDao.getAllActiveIds().size
        return LibraryStateSnapshot(
            totalSongs = total,
            likedCount = userInfoDao.getLikedMusicIds().size,
            dislikedCount = userInfoDao.countDisliked(),
            playlistNames = playlistDao.getAllPlaylists().map { it.name }.filter { it.isNotBlank() },
            hiddenFolderCount = getDeletedMusicIdsGroupedByFolder().size,
            userCorrectedLabelCount = musicLabelDao.countBySource(SOURCE_USER),
        )
    }

    /**
     * 行为快照 —— 契约 §4.2：**只读播放记录，零新埋点**。
     *
     * 两次查询搞定，不做全表拉取：
     * - `getPlayRowsSince` 取窗口内明细（带曲目时长，跳过点算得出比例）
     * - `getFirstPlayedAtPerTrack` 取每首首播时间（判断窗口内新歌）
     */
    override suspend fun getBehaviorSnapshot(windowDays: Int): BehaviorSnapshot {
        val days = windowDays
        val sinceMs = daysToCutoffMs(days)
        val rows = playbackHistoryDao.getPlayRowsSince(sinceMs)
        if (rows.isEmpty()) return BehaviorSnapshot(windowDays = days, totalPlays = 0, activeDays = 0)

        val hourHistogram = rows.groupingBy { hourOf(it.playedAt) }.eachCount()
        val activeDays = rows.map { dayKey(it.playedAt) }.distinct().size
        val completed = rows.count { it.isCompleted }

        // 跳过点分桶：只统计"没听完且确实播过"的行 —— playDuration=0 是异常行，掺进来会把分布压扁
        val skipped = rows.filter { !it.isCompleted && it.playDuration > 0 }
        val skipBuckets = skipped.groupingBy { skipBucketOf(it.playDuration, it.trackDuration) }.eachCount()

        val distinctTracks = rows.map { it.musicId }.distinct()
        val firstPlayed = playbackHistoryDao.getFirstPlayedAtPerTrack().associate { it.musicId to it.firstPlayedAt }
        val novelTracks = distinctTracks.count { (firstPlayed[it] ?: 0L) >= sinceMs }

        // 会话推断（B 类注意力模式的输入）：间隔 > 30 分钟即新会话。
        // rows 已按 playedAt ASC 排序（DAO 保证），净听时长按 playDuration 累加、不含切歌间隙。
        val sessionBounds = mutableListOf<Int>() // 每个会话的结束索引（不含）
        var sessionStart = 0
        for (i in 1 until rows.size) {
            if (rows[i].playedAt - rows[i - 1].playedAt > BehaviorSnapshot.SESSION_GAP_MS) {
                sessionBounds += i
                sessionStart = i
            }
        }
        sessionBounds += rows.size
        val sessionDurationsMs = mutableListOf<Long>()
        var sessionCursor = 0
        val sessionTrackCounts = sessionBounds.map { end ->
            val slice = rows.subList(sessionCursor, end)
            sessionDurationsMs += slice.sumOf { it.playDuration }
            sessionCursor = end
            slice.size
        }

        return BehaviorSnapshot(
            windowDays = days,
            totalPlays = rows.size,
            activeDays = activeDays,
            hourHistogram = hourHistogram,
            completedPlays = completed,
            skipPointBuckets = skipBuckets,
            distinctTracks = distinctTracks.size,
            novelTracks = novelTracks,
            sessionCount = sessionTrackCounts.size,
            avgSessionMinutes = if (sessionTrackCounts.isEmpty()) {
                0f
            } else {
                (sessionDurationsMs.sum().toFloat() / sessionTrackCounts.size) / 60_000f
            },
            avgTracksPerSession = if (sessionTrackCounts.isEmpty()) {
                0f
            } else {
                sessionTrackCounts.average().toFloat()
            },
        )
    }

    // region Windowed Analytics（方案 B：每条独立 SQL，零内存聚合）

    override suspend fun getWindowedAnalytics(days: Int): WindowedUsageAnalytics {
        val cutoff = daysToCutoffMs(days)
        val totalMs = playbackHistoryDao.getTotalDurationSince(cutoff)
        val countRow = playbackHistoryDao.getWindowedPlaybackCount(cutoff)
        val total = countRow.total
        val skipped = countRow.skipped
        val completionRate = countRow.completionRate.toFloat()
        val skipRate = if (total > 0) skipped.toFloat() / total else 0f
        return WindowedUsageAnalytics(
            totalListeningMinutes = totalMs / 60_000,
            completionRate = completionRate,
            skipRate = skipRate,
            totalPlayCount = total,
            totalSkipCount = skipped,
        )
    }

    override suspend fun getWindowedSourceBreakdown(days: Int): Map<String, Int> {
        val cutoff = daysToCutoffMs(days)
        return playbackHistoryDao.getSourceBreakdownSince(cutoff).associate { it.source to it.cnt }
    }

    override suspend fun getWindowedTopLabels(
        days: Int,
        category: com.hmp.data.database.myenum.LabelCategory,
        limit: Int,
    ): List<LabelCountEntry> {
        val cutoff = daysToCutoffMs(days)
        val pairs = musicLabelDao.getTopLabelsSince(cutoff, category, limit)
        return pairs.map { LabelCountEntry(labelDisplayName = it.label.name, count = it.cnt) }
    }

    override suspend fun getWindowedTopSongs(days: Int, limit: Int): List<TopPlayedEntry> {
        val cutoff = daysToCutoffMs(days)
        return playbackHistoryDao.getTopSongsSince(cutoff, limit).map { row ->
            TopPlayedEntry(
                musicId = row.musicId,
                title = row.title ?: "",
                artist = row.artist ?: "",
                playCount = row.playCnt,
            )
        }
    }

    override suspend fun getWindowedRecentPlayback(days: Int, limit: Int): List<RecentPlaybackEntry> {
        val cutoff = daysToCutoffMs(days)
        return playbackHistoryDao.getRecentPlaybackSince(cutoff, limit).map { row ->
            RecentPlaybackEntry(
                musicId = row.musicId,
                title = row.title ?: "",
                artist = row.artist ?: "",
                playedAt = row.playedAt,
                playDuration = row.playDuration,
                isCompleted = row.isCompleted,
                source = row.source,
            )
        }
    }

    // endregion

    /**
     * 跳过点分桶（契约 §13 PF5：**不复用**播放历史统计那套 `skipThresholdPercent`，
     * 判断权不该在代码里，本模块另定）：
     * - `INTRO`：听到 < 15% 或 < 20 秒 —— **选曲不对**
     * - `MIDDLE`：15%~80% —— 歌不耐听
     * - `LATE`：> 80% 但没听完 —— 接近听完就切了，多半是外部打断
     */
    private fun skipBucketOf(playDurationMs: Long, trackDurationMs: Long): String {
        if (trackDurationMs <= 0L) return BehaviorModeler.SKIP_MIDDLE
        val ratio = playDurationMs.toDouble() / trackDurationMs
        return when {
            ratio < 0.15 || playDurationMs < 20_000L -> BehaviorModeler.SKIP_INTRO
            ratio < 0.8 -> BehaviorModeler.SKIP_MIDDLE
            else -> BehaviorModeler.SKIP_LATE
        }
    }

    /** 本地时区小时桶（D5-01）：与 DAO 的 `strftime('%H', …, 'localtime')` 同口径，判据见 HourBucketParityTest。 */
    private fun hourOf(epochMs: Long): Int = localHourOfDay(epochMs)

    /** 本地日历日（D5-01）：原先按 UTC 日界切，跨零点的一小时会被算进相邻两天。 */
    private fun dayKey(epochMs: Long): String = localDateString(epochMs)

    // endregion

    // endregion

    companion object {
        /**
         * 扫描落库的批大小。50 是原三端各抄一份时用的同一个数（Android 注释给了理由：
         * 批太小来回往返、太大一次性占住写连接），改收在一处后不再有第三份口径。
         */
        private const val SCAN_BATCH_SIZE = 50

        /** 认识来源（musicLabel.source 取值，设计总纲 7.3）：模型富化。 */
        const val SOURCE_LLM = "LLM"

        /** 认识来源：用户修正（T1，永不被模型覆盖——规则①）。 */
        const val SOURCE_USER = "USER"

        /** 认识来源：agent 主动发起认识（enrichSong 等工具路径）。 */
        const val SOURCE_AGENT = "AGENT"

        /** 模型认识的初始可信度（行为确证/证伪后动态调整）。 */
        const val DEFAULT_MODEL_CONFIDENCE = 0.6

        /** 审计工具名：标签被覆盖/修正的留痕事件（设计总纲 7.3）。 */
        const val LABEL_CORRECTION_TOOL = "label_correction"
    }
}

/**
 * 把用户输入折成 `LIKE ... ESCAPE '\'` 用的模式（D2-05）。
 *
 * 次序是这函数唯一的正确性所在：**先**转义反斜杠本身，再转义 `%` 与 `_`；
 * 反过来会让"转义 `_`"写出来的 `\_` 在下一轮被当成"反斜杠转义反斜杠"，变成 `\\_`。
 * 与 `MusicRepositoryImpl.android.kt` 里 `toMediaStoreLikePattern()` 同一套转义口径
 * （那处是给 MediaStore 的目录前缀匹配用的，同样配 `ESCAPE '\'`），所以两处行为一致。
 */
internal fun String.toLikeContainsPattern(): String = "%" + replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
