package com.hmp.domain.playlist.usecase

import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicRepository
import com.hmp.domain.playlist.Playlist
import com.hmp.domain.playlist.PlaylistNameError
import com.hmp.domain.playlist.PlaylistNameException
import com.hmp.domain.playlist.PlaylistRepository
import com.hmp.domain.playlist.SystemPlaylists
import com.hmp.domain.playlist.validatePlaylistName
import com.hmp.domain.setting.SettingsRepository
import kotlinx.coroutines.flow.Flow

/**
 * 播放列表管理Use Case
 */
class ManagePlaylistUseCase(

    private val playlistRepository: PlaylistRepository,
    private val settingsRepository: SettingsRepository,
    private val musicRepository: MusicRepository,
) {
    /**
     * 创建播放列表。
     *
     * 名称规则在这里**强制**执行（D3-05④）：UI 有三个创建/改名入口，Agent 还有两个工具，
     * 把规则留给每个入口自己记得调，就是过去"只有弹窗校验"的由来。失败抛 [PlaylistNameException]。
     */
    suspend fun createPlaylist(name: String): Long {
        validateName(name)?.let { throw PlaylistNameException(it) }
        return playlistRepository.createPlaylist(name.trim())
    }

    /**
     * 校验歌单名（空 / 超长 / 重名）—— 转调 domain 唯一实现 [validatePlaylistName]（D3-05④ / D3-12）。
     *
     * 重名用**大小写不敏感**比较（`normalizePlaylistName`）：DB 的 `UNIQUE(playlist.name)` 区分大小写，
     * 但用户视角「Rock」与「rock」是同一个名字，这里比索引严一档（保持旧 UI 行为）。
     *
     * @param excludeId 重命名时传自己的 id；否则「改成原名」会被判成重名。
     */
    suspend fun validateName(raw: String, excludeId: Long? = null): PlaylistNameError? = validatePlaylistName(raw, playlistRepository, excludeId)

    /**
     * 按名查歌单（没有则 null）。
     *
     * 这里**没有** `removePlaylist(name)`：按名删除绕过下面的系统歌单保护，
     * 而 v10 之后名字有唯一索引，"按名"与"按 id"已是等价的寻址方式，只留安全的那一条（D3-05②）。
     */
    suspend fun findPlaylistByName(name: String): Playlist? = playlistRepository.getPlaylistByName(name)

    /**
     * 按 ID 删除播放列表；系统列表（默认 / 红心 / 最近）不可删。
     *
     * 被拒时返回 `false` 而**不再抛异常**（D3-17③）：原先的 `IllegalArgumentException`
     * 一路穿到 `viewModelScope.launch` 外面，而全仓没有协程异常兜底 ——
     * 用户在管理页点一下"删除心动"就是一次崩溃。保护本身是对的，表达方式错了。
     */
    suspend fun removePlaylistById(id: Long): Boolean {
        if (isSystemPlaylist(id)) return false
        playlistRepository.removePlaylistById(id)
        return true
    }

    /** 是不是系统歌单。UI 用它隐藏删除 / 重命名入口，Agent 用它回 failure。 */
    suspend fun isSystemPlaylist(id: Long): Boolean = SystemPlaylists.isSystem(
        playlistId = id,
        currentId = settingsRepository.getCurrentPlaylistId(),
        likedId = settingsRepository.getLikedPlaylistId(),
        recentId = settingsRepository.getRecentPlaylistId(),
    )

    /**
     * 获取所有播放列表
     */
    suspend fun getAllPlaylists(): List<Playlist> = playlistRepository.getAllPlaylists()

    /**
     * 获取所有播放列表（Flow版本，用于响应式更新）
     */
    fun getAllPlaylistsFlow(): Flow<List<Playlist>> = playlistRepository.getAllPlaylistsFlow()

    /**
     * 根据 ID 获取播放列表元数据（名称等）
     */
    suspend fun getPlaylistMeta(id: Long): Playlist? = playlistRepository.getPlaylistMeta(id)

    /**
     * 重命名播放列表。
     *
     * 与管理页的行内重命名共用同一套规则（D3-05④）：那条路径过去只判"非空"，
     * 能改出超长名与大小写重名（DB 的唯一索引区分大小写，`Rock` / `rock` 都能进）。
     */
    suspend fun renamePlaylist(id: Long, newName: String) {
        validateName(newName, excludeId = id)?.let { throw PlaylistNameException(it) }
        playlistRepository.renamePlaylist(id, newName.trim())
    }

    suspend fun updatePlaylistDescription(id: Long, description: String?) {
        playlistRepository.updatePlaylistDescription(id, description)
    }

    suspend fun setPlaylistPinned(id: Long, isPinned: Boolean) {
        playlistRepository.setPlaylistPinned(id, isPinned)
    }

    suspend fun incrementPlaylistPlayCount(id: Long) {
        playlistRepository.incrementPlaylistPlayCount(id)
    }

    suspend fun setPlaylistLastPlayedAt(id: Long, timestamp: Long) {
        playlistRepository.setPlaylistLastPlayedAt(id, timestamp)
    }

    /**
     * 根据ID获取播放列表中的歌曲列表
     */
    suspend fun getPlaylistById(playlistId: Long): List<MusicInfo> = playlistRepository.getPlaylistById(playlistId)

    /**
     * 获取播放列表中的音乐(Flow)
     */
    fun getMusicInfoInPlaylist(playlistId: Long): Flow<List<MusicInfo>> = playlistRepository.getMusicInfoInPlaylist(playlistId)

    /**
     * 添加音乐到播放列表。
     *
     * 心动列表是 `userInfo.liked` 的镜像：往心动列表加歌，必须同步把歌曲的心动状态置 true，
     * 否则播放页心形与心动列表内容不一致（2026-11-30 修复）。联动只在 domain 这一处做，
     * 让所有调用方（UI / Dialog / 播放控制 / Agent）自动一致。
     */
    suspend fun addToPlaylist(playlistId: Long, musicId: Long) {
        playlistRepository.addToPlaylist(playlistId, musicId)
        syncLikedStatusIfHeartPlaylist(playlistId, musicId, liked = true)
    }

    /**
     * 从播放列表中移除音乐。
     *
     * 从心动列表删歌同理，必须把歌曲心动状态置 false（见 [addToPlaylist] 的说明）。
     */
    suspend fun removeItemFromPlaylist(musicId: Long, playlistId: Long) {
        playlistRepository.removeItemFromPlaylist(musicId, playlistId)
        syncLikedStatusIfHeartPlaylist(playlistId, musicId, liked = false)
    }

    /** 目标为心动列表时同步歌曲的 liked 字段；其它歌单不动。 */
    private suspend fun syncLikedStatusIfHeartPlaylist(playlistId: Long, musicId: Long, liked: Boolean) {
        if (playlistId == settingsRepository.getLikedPlaylistId()) {
            musicRepository.updateLikedStatus(musicId, liked)
        }
    }

    /**
     * 重置播放列表内容
     */
    suspend fun resetPlaylistItems(playlistId: Long, playlist: List<MusicInfo>) {
        playlistRepository.resetPlaylistItems(playlistId, playlist)
    }

    /**
     * 调整播放列表内歌曲顺序
     */

    /** `false` = 入参不是当前可见曲目的完整排列，什么都没改（D3-04）。 */
    suspend fun reorderPlaylistItems(playlistId: Long, orderedMusicIds: List<Long>): Boolean = playlistRepository.reorderPlaylistItems(playlistId, orderedMusicIds)
}
