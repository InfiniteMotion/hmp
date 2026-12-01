package com.hmp.domain.agent.tool
import com.hmp.domain.agent.port.FakeNowPlayingContextProvider
import com.hmp.domain.agent.port.FakePlaybackCommandPort
import com.hmp.domain.agent.tool.ToolDependencies
import com.hmp.domain.agent.tool.createBaseToolRegistry
import com.hmp.domain.agent.tool.spec.ToolNames
import com.hmp.domain.agent.tool.spec.ToolNotFoundException
import com.hmp.domain.agent.tool.spec.ToolParamError
import com.hmp.domain.enum.LabelCategory
import com.hmp.domain.enum.LabelName
import com.hmp.domain.music.Music
import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicLabel
import com.hmp.domain.setting.model.PlaybackHistory
import com.hmp.test.fakes.FakeAgentMusicRepository
import com.hmp.test.fakes.FakeAgentPlaylistRepository
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AgentToolsTest {
    private fun song(id: Long, title: String, artist: String, path: String = "/$id.mp3") = MusicInfo(Music(id, title, artist, "Album", 180_000, path, ""), null, null)

    private fun jsonArgs(vararg pairs: Pair<String, Any>): JsonObject = buildJsonObject {
        pairs.forEach { (k, v) ->
            when (v) {
                is Long -> put(k, JsonPrimitive(v))

                is Int -> put(k, JsonPrimitive(v))

                is String -> put(k, JsonPrimitive(v))

                is List<*> -> put(
                    k,
                    kotlinx.serialization.json.buildJsonArray {
                        v.forEach { add(JsonPrimitive((it as Long).toString())) }
                    },
                )
            }
        }
    }

    private class Fixture {
        val musicRepo = FakeAgentMusicRepository()
        val playlistRepo = FakeAgentPlaylistRepository()
        val settingsRepo = com.hmp.test.fakes.FakeSettingsRepository()
        val deps = ToolDependencies(
            musicRepository = musicRepo,
            playlistRepository = playlistRepo,
            settingsRepository = settingsRepo,
            nowPlayingContextProvider = FakeNowPlayingContextProvider,
            playbackCommandPort = FakePlaybackCommandPort,
        )
        val registry = createBaseToolRegistry(deps).also { it.bindCapabilityTools { emptyMap() } }
    }

    // ---------- searchLibrary ----------
    @Test
    fun searchLibrary_hitsAndMisses() = runTest {
        val fx = Fixture()
        fx.musicRepo.songs[1L] = song(1, "The Rock Anthem", "BB")
        fx.musicRepo.songs[2L] = song(2, "Slow Ballad", "CC")

        val hit = fx.registry.executeTool(ToolNames.LIBRARY_SEARCH, jsonArgs("query" to "rock"))
        assertTrue(hit.success)
        assertTrue(hit.summary.contains("Rock"), "应命中标题含 rock 曲目，实际: ${hit.summary}")
        assertTrue(hit.summary.contains("(id=1)"), "检索结果应带 music_id 供 play_by_id 使用，实际: ${hit.summary}")

        val miss = fx.registry.executeTool(ToolNames.LIBRARY_SEARCH, jsonArgs("query" to "不存在"))
        assertTrue(miss.success)
        assertTrue(miss.summary.contains("未在曲库中匹配到"), "空结果应返回未命中摘要而非报错，实际: ${miss.summary}")
    }

    @Test
    fun searchLibrary_matchesByLabelWithId() = runTest {
        val fx = Fixture()
        fx.musicRepo.songs[7L] = song(7, "Take Five", "Dave Brubeck")
        fx.musicRepo.musicIdsByLabel[LabelName.JAZZ] = listOf(7L)
        val r = fx.registry.executeTool(ToolNames.LIBRARY_SEARCH, jsonArgs("query" to "爵士"))
        assertTrue(r.success)
        assertTrue(r.summary.contains("Take Five"), "查询词命中标签应返回该类曲目，实际: ${r.summary}")
        assertTrue(r.summary.contains("(id=7)"), "带 id 供 play_by_id，实际: ${r.summary}")
    }

    // ---------- getListenStats ----------
    @Test
    fun getListenStats_summarizes() = runTest {
        val fx = Fixture()
        val r = fx.registry.executeTool(ToolNames.LIBRARY_STATS, jsonArgs())
        assertTrue(r.success)
        assertTrue(r.summary.contains("120"), "应含总播放数，实际: ${r.summary}")
        assertTrue(r.detail.orEmpty().contains("topGenres"), "detail 应含分类分布")
    }

    // ---------- getRecentHistory ----------
    @Test
    fun getRecentHistory_emptyAndPopulated() = runTest {
        val fx = Fixture()
        val empty = fx.registry.executeTool(ToolNames.LIBRARY_RECENT_HISTORY, jsonArgs())
        assertTrue(empty.success)
        assertTrue(empty.summary.contains("暂无播放记录"))

        fx.musicRepo.songs[1L] = song(1, "SongA", "ArtistA")
        fx.musicRepo.recentHistoryResult += PlaybackHistory(id = 1, musicId = 1, playedAt = 1000, playDuration = 60_000)
        val filled = fx.registry.executeTool(ToolNames.LIBRARY_RECENT_HISTORY, jsonArgs("limit" to 10))
        assertTrue(filled.success)
        assertTrue(filled.summary.contains("SongA"), "历史应带曲名，实际: ${filled.summary}")
    }

    // ---------- getNowPlayingContext ----------
    @Test
    fun getNowPlayingContext_noCurrent() = runTest {
        val fx = Fixture()
        val r = fx.registry.executeTool(ToolNames.PLAYBACK_STATE, jsonArgs())
        assertTrue(r.success)
        assertTrue(r.summary.contains("无播放曲目"))
    }

    // ---------- getSimilarSongs ----------
    @Test
    fun getSimilarSongs_missingAnchor_requiresMusicId() = runTest {
        val fx = Fixture()
        val r = fx.registry.executeTool(ToolNames.LIBRARY_SIMILAR, jsonArgs())
        assertTrue(!r.success, "无当前播放且未提供 musicId 应失败")
        assertNotNull(r.failureReason)
    }

    // ---------- song_tags_get ----------
    @Test
    fun songTagsGet_readsLabelsTable_notMusicExtra() = runTest {
        // 回归：本工具原读 getMusicExtraById 判定富化状态。而生产实现
        // MusicRepositoryBase.getMusicExtraById 恒返回 errorInfo = "None"（**非空**），
        // 于是 `if (!errorInfo.isNullOrBlank())` 恒真 → **该工具 100% 失败**；
        // 且其 genre/mood/scenario/language/era 恒为默认值（真实标签在 labels 表）。
        // 当时测试却是绿的，只因 Fake 返回 errorInfo = "" 与生产相反。
        // 判据：Fake 的默认值必须与真实实现同语义，否则测试只证明了 Fake 自己。
        val fx = Fixture()
        fx.musicRepo.songs[1L] = song(1, "Title", "Artist")

        // 未富化：labels 表为空 → 失败
        val notReady = fx.registry.executeTool(ToolNames.SONG_TAGS_GET, jsonArgs("music_id" to 1L))
        assertFalse(notReady.success)
        assertNotNull(notReady.failureReason)

        // 富化后：标签取自 labels 表，且必须是注入的那一组（中文显示名）
        fx.musicRepo.addMusicLabel(MusicLabel(1L, LabelCategory.GENRE, LabelName.JAZZ))
        fx.musicRepo.addMusicLabel(MusicLabel(1L, LabelCategory.MOOD, LabelName.CALM))
        val ok = fx.registry.executeTool(ToolNames.SONG_TAGS_GET, jsonArgs("music_id" to 1L))
        assertTrue(ok.success, "有标签时应成功，实际失败：${ok.failureReason}")
        assertTrue(ok.summary.contains("风格"))
        assertTrue(ok.summary.contains("爵士"), "标签应取中文显示名，实际=${ok.summary}")
        assertTrue(ok.summary.contains("平静"))
    }

    @Test
    fun songTagsGet_scopesLabelsByMusicId() = runTest {
        // 标签归属必须按 music_id 隔离：别的歌有标签不代表这首歌已富化
        val fx = Fixture()
        fx.musicRepo.songs[1L] = song(1, "Title", "Artist")
        fx.musicRepo.songs[2L] = song(2, "Other", "Artist")
        fx.musicRepo.addMusicLabel(MusicLabel(2L, LabelCategory.GENRE, LabelName.ROCK))

        val r = fx.registry.executeTool(ToolNames.SONG_TAGS_GET, jsonArgs("music_id" to 1L))
        assertFalse(r.success, "music_id=1 无标签，不应受 music_id=2 影响")
    }

    // ---------- createPlaylist ----------
    @Test
    fun createPlaylist_success() = runTest {
        val fx = Fixture()
        val r = fx.registry.executeTool(ToolNames.PLAYLIST_CREATE, jsonArgs("name" to "跑步歌单"))
        assertTrue(r.success)
        assertTrue(r.summary.contains("跑步歌单"))
        assertEquals(1, fx.playlistRepo.playlists.size)
    }

    // ---------- playlist 名称校验：Agent 与 UI 共用口径（D3-05④ / D3-12）----------

    @Test
    fun createPlaylist_rejectsDuplicateName() = runTest {
        val fx = Fixture()
        assertTrue(fx.registry.executeTool(ToolNames.PLAYLIST_CREATE, jsonArgs("name" to "跑步歌单")).success)

        val dup = fx.registry.executeTool(ToolNames.PLAYLIST_CREATE, jsonArgs("name" to "跑步歌单"))
        assertFalse(dup.success, "重名应失败，实际: ${dup.summary}")
        assertTrue(dup.summary.contains("已存在同名歌单"))
        assertEquals(1, fx.playlistRepo.playlists.size, "重名不应落库")
    }

    @Test
    fun createPlaylist_rejectsBlankAndOverlongName() = runTest {
        val fx = Fixture()
        val blank = fx.registry.executeTool(ToolNames.PLAYLIST_CREATE, jsonArgs("name" to "   "))
        assertFalse(blank.success)
        assertTrue(blank.summary.contains("不能为空"))

        val overlong = fx.registry.executeTool(ToolNames.PLAYLIST_CREATE, jsonArgs("name" to "名".repeat(31)))
        assertFalse(overlong.success)
        assertTrue(overlong.summary.contains("30"))

        assertEquals(0, fx.playlistRepo.playlists.size, "空名/超长名都不应落库")
    }

    @Test
    fun renamePlaylist_rejectsDuplicate_butAllowsOwnName() = runTest {
        val fx = Fixture()
        val a = fx.playlistRepo.createPlaylist("歌单A")
        val b = fx.playlistRepo.createPlaylist("歌单B")

        val dup = fx.registry.executeTool(
            ToolNames.PLAYLIST_RENAME,
            jsonArgs("playlist_id" to b, "new_name" to "歌单A"),
        )
        assertFalse(dup.success, "改成别人的名字应失败，实际: ${dup.summary}")
        assertEquals("歌单B", fx.playlistRepo.playlists[b]?.name, "失败时不应改名")

        // excludeId 生效：改成自己原名不算重名
        val same = fx.registry.executeTool(
            ToolNames.PLAYLIST_RENAME,
            jsonArgs("playlist_id" to b, "new_name" to "歌单B"),
        )
        assertTrue(same.success, "改成自己原名不该被判重名: ${same.summary}")

        val renamed = fx.registry.executeTool(
            ToolNames.PLAYLIST_RENAME,
            jsonArgs("playlist_id" to b, "new_name" to "歌单C"),
        )
        assertTrue(renamed.success)
        assertEquals("歌单C", fx.playlistRepo.playlists[b]?.name)
        assertEquals("歌单A", fx.playlistRepo.playlists[a]?.name)
    }

    // ---------- addToPlaylist ----------
    @Test
    fun addToPlaylist_success_playlistMissing_musicMissing() = runTest {
        val fx = Fixture()
        fx.musicRepo.songs[1L] = song(1, "Title", "Artist", "/1.mp3")
        val pid = fx.playlistRepo.createPlaylist("MyList")

        val ok = fx.registry.executeTool(ToolNames.PLAYLIST_ADD_SONG, jsonArgs("playlist_id" to pid, "music_id" to 1L))
        assertTrue(ok.success)
        assertEquals(listOf(1L), fx.playlistRepo.playlistItems[pid]!!.toList())

        // 歌单不存在
        val noList = fx.registry.executeTool(ToolNames.PLAYLIST_ADD_SONG, jsonArgs("playlist_id" to 999L, "music_id" to 1L))
        assertFalse(noList.success)
        // 歌曲不存在
        val noSong = fx.registry.executeTool(ToolNames.PLAYLIST_ADD_SONG, jsonArgs("playlist_id" to pid, "music_id" to 888L))
        assertFalse(noSong.success)
    }

    /**
     * D3-12：`playlist_remove_song` 以前不查成员就报"已移除" —— Agent 向用户宣称了一件没发生的事，
     * 而对话状态与真实数据就此不一致。现在非成员必须是 failure，且什么都不删。
     */
    @Test
    fun removeSong_notAMember_failsAndDeletesNothing() = runTest {
        val fx = Fixture()
        val pid = fx.playlistRepo.createPlaylist("List")
        fx.playlistRepo.addToPlaylist(pid, 1L)

        val missing = fx.registry.executeTool(
            ToolNames.PLAYLIST_REMOVE_SONG,
            jsonArgs("playlist_id" to pid, "music_id" to 999L),
        )
        assertFalse(missing.success, "不在歌单里的曲目应当被拒")
        assertEquals(listOf(1L), fx.playlistRepo.playlistItems[pid]!!.toList(), "被拒时不该删掉任何东西")

        val ok = fx.registry.executeTool(
            ToolNames.PLAYLIST_REMOVE_SONG,
            jsonArgs("playlist_id" to pid, "music_id" to 1L),
        )
        assertTrue(ok.success)
        assertEquals(emptyList<Long>(), fx.playlistRepo.playlistItems[pid]!!.toList())
    }

    /**
     * 2026-11-30：Agent 往心动列表加/删歌，必须同步歌曲的 liked 状态，
     * 与播放页心形按钮保持同一真相。工具直接调 UseCase（而非仓库）以保证联动。
     */
    @Test
    fun playlistTools_heartPlaylist_syncsLikedStatus() = runTest {
        val fx = Fixture()
        fx.musicRepo.songs[1L] = song(1, "Title", "Artist", "/1.mp3")
        val likedId = fx.playlistRepo.createPlaylist("心动")
        fx.settingsRepo.saveLikedPlaylistId(likedId)

        val added = fx.registry.executeTool(
            ToolNames.PLAYLIST_ADD_SONG,
            jsonArgs("playlist_id" to likedId, "music_id" to 1L),
        )
        assertTrue(added.success)
        assertTrue(fx.musicRepo.getLikedStatus(1L), "加入心动列表应置 liked=true")

        val removed = fx.registry.executeTool(
            ToolNames.PLAYLIST_REMOVE_SONG,
            jsonArgs("playlist_id" to likedId, "music_id" to 1L),
        )
        assertTrue(removed.success)
        assertFalse(fx.musicRepo.getLikedStatus(1L), "从心动列表移除应置 liked=false")
    }

    // ---------- reorderPlaylist / controlPlayback ----------

    /**
     * D3-04：`playlist_reorder` 的入参必须是完整排列。
     *
     * 这条以前是"直接 `reorderPlaylistItems(pid, listOf(3,1,2))` 把替身的列表整个换掉" ——
     * 那是替身在替仓库做事，工具本身的校验一点没测到。现在改成先真加三首，再走工具。
     */
    @Test
    fun reorderPlaylist_success() = runTest {
        val fx = Fixture()
        val pid = fx.playlistRepo.createPlaylist("List")
        listOf(1L, 2L, 3L).forEach { fx.playlistRepo.addToPlaylist(pid, it) }

        val r = fx.registry.executeTool(
            ToolNames.PLAYLIST_REORDER,
            jsonArgs("playlist_id" to pid, "ordered_music_ids" to listOf(2L, 1L, 3L)),
        )
        assertTrue(r.success)
        assertEquals(listOf(2L, 1L, 3L), fx.playlistRepo.playlistItems[pid]!!.toList())
    }

    /** D3-04 的另一半，也是修前真正会发生的事：传个子集过来，以前报成功、只改了三首里的两首。 */
    @Test
    fun reorderPlaylist_partialOrInvalid_isRejectedAndChangesNothing() = runTest {
        val fx = Fixture()
        val pid = fx.playlistRepo.createPlaylist("List")
        listOf(1L, 2L, 3L).forEach { fx.playlistRepo.addToPlaylist(pid, it) }

        // 少一首
        val tooFew = fx.registry.executeTool(
            ToolNames.PLAYLIST_REORDER,
            jsonArgs("playlist_id" to pid, "ordered_music_ids" to listOf(3L, 1L)),
        )
        assertFalse(tooFew.success)
        assertEquals(listOf(1L, 2L, 3L), fx.playlistRepo.playlistItems[pid]!!.toList())

        // 重复 id
        val duplicated = fx.registry.executeTool(
            ToolNames.PLAYLIST_REORDER,
            jsonArgs("playlist_id" to pid, "ordered_music_ids" to listOf(2L, 2L, 3L)),
        )
        assertFalse(duplicated.success)
        assertEquals(listOf(1L, 2L, 3L), fx.playlistRepo.playlistItems[pid]!!.toList())

        // 歌单不存在：以前不校验存在性（D3-12 里同一形状），现在"可见集合为空 + 入参非空"必然对不上
        val noList = fx.registry.executeTool(
            ToolNames.PLAYLIST_REORDER,
            jsonArgs("playlist_id" to 999L, "ordered_music_ids" to listOf(1L)),
        )
        assertFalse(noList.success)
    }

    @Test
    fun controlPlayback_success_andBadEnum() = runTest {
        val fx = Fixture()
        val ok = fx.registry.executeTool(ToolNames.PLAYBACK_CONTROL, jsonArgs("command" to "next"))
        assertTrue(ok.success, "Fake port 恒成功，实际: ${ok.summary}")

        // 枚举越界 → registry 转失败结果
        val bad = fx.registry.executeTool(ToolNames.PLAYBACK_CONTROL, jsonArgs("command" to "fastforward"))
        assertFalse(bad.success)
        assertNotNull(bad.failureReason)
    }

    // 直接调用（不经 registry）：越界抛 ToolParamError
    @Test
    fun directToolParamError_thrown() = runTest {
        val fx = Fixture()
        assertFailsWith<ToolParamError> {
            fx.registry.find(ToolNames.PLAYBACK_CONTROL)!!.execute(jsonArgs("command" to "no_op"))
            Unit
        }
    }

    // ---------- registry 边界 ----------
    @Test
    fun registry_unknownTool_throws() = runTest {
        val fx = Fixture()
        assertFailsWith<ToolNotFoundException> {
            fx.registry.executeTool("no_such_tool", jsonArgs())
            Unit
        }
    }

    @Test
    fun registry_allNames_matchToolNamesConstant() = runTest {
        val fx = Fixture()
        assertEquals(ToolNames.ALL.toSet(), fx.registry.all().map { it.name }.toSet())
    }

    // ---------- 回填语义：每个工具成功 summary 必须非空（防幻觉型假成功） ----------
    @Test
    fun everyTool_successSummary_nonBlank() = runTest {
        val fx = Fixture()
        fx.musicRepo.songs[1L] = song(1, "Title", "Artist")
        fx.musicRepo.songs[2L] = song(2, "Title2", "Artist")
        // 对每个工具注入最简合法参数执行（成功或失败均可），但成功时必须非空摘要
        val cases: Map<String, JsonObject> = mapOf(
            ToolNames.LIBRARY_SEARCH to jsonArgs("query" to "Title"),
            ToolNames.LIBRARY_STATS to jsonArgs(),
            ToolNames.LIBRARY_RECENT_HISTORY to jsonArgs(),
            ToolNames.PLAYBACK_STATE to jsonArgs(),
            ToolNames.LIBRARY_SIMILAR to jsonArgs("music_id" to 1L),
            ToolNames.SONG_TAGS_GET to jsonArgs("music_id" to 1L),
            ToolNames.PLAYLIST_CREATE to jsonArgs("name" to "T"),
            ToolNames.PLAYLIST_ADD_SONG to jsonArgs("playlist_id" to fx.playlistRepo.createPlaylist("L"), "music_id" to 1L),
            ToolNames.PLAYLIST_REORDER to jsonArgs("playlist_id" to 1L, "ordered_music_ids" to listOf(1L, 2L)),
            ToolNames.PLAYBACK_CONTROL to jsonArgs("command" to "play"),
        )
        for ((name, args) in cases) {
            val r = fx.registry.executeTool(name, args)
            if (r.success) {
                assertTrue(r.summary.isNotBlank(), "工具 $name 成功摘要不得为空（M3-T3 强制回填）")
            } else {
                assertNotNull(r.failureReason, "工具 $name 失败应带 failureReason（供审计）")
            }
        }
    }
}
