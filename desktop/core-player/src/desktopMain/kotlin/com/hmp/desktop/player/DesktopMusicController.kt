package com.hmp.desktop.player

import com.hmp.data.database.currentTimeMillis
import com.hmp.domain.enum.PlaybackMode
import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicLabel
import com.hmp.domain.music.PlaybackSources
import com.hmp.domain.playlist.usecase.ManagePlaylistUseCase
import com.hmp.domain.setting.SettingsRepository
import com.hmp.domain.setting.model.AudioEffectSettings
import com.hmp.domain.setting.usecase.CurrentPlaybackUseCase
import com.hmp.domain.setting.usecase.PlaybackHistoryUseCase
import com.hmp.domain.setting.usecase.TimerUseCase
import com.hmp.log.HmpLog
import com.hmp.log.LogTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class DesktopMusicController(
    private val audioEngine: AudioEngine,
    private val currentPlaybackUseCase: CurrentPlaybackUseCase,
    private val playbackHistoryUseCase: PlaybackHistoryUseCase,
    private val timerUseCase: TimerUseCase,
    private val managePlaylistUseCase: ManagePlaylistUseCase,
    private val settingsRepository: SettingsRepository,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private companion object {
        /** 播放进度采集间隔：保证逐字（卡拉 OK）渐变足够平滑 */
        const val PROGRESS_TRACKING_INTERVAL_MS = 100L

        /** 播放位置持久化节流间隔 */
        const val PROGRESS_PERSIST_INTERVAL_MS = 5_000L
    }

    // Events
    sealed class UiEvent {
        data class ShowToast(val message: String) : UiEvent()
    }

    private val _toastEvent = MutableSharedFlow<UiEvent.ShowToast>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val toastEvent = _toastEvent.asSharedFlow()

    private fun showToast(message: String) {
        scope.launch {
            _toastEvent.emit(UiEvent.ShowToast(message))
        }
    }

    // Playback State
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isMiniPlayerVisible = MutableStateFlow(true)
    val isMiniPlayerVisible: StateFlow<Boolean> = _isMiniPlayerVisible.asStateFlow()

    fun setMiniPlayerVisible(visible: Boolean) {
        _isMiniPlayerVisible.value = visible
    }

    // Playlist
    private val _currentPlaylist = MutableStateFlow<List<MusicInfo>>(emptyList())
    val currentPlaylist: StateFlow<List<MusicInfo>> = _currentPlaylist.asStateFlow()

    // IDs
    private val currentPlayListId = settingsRepository.currentPlaylistId
    private val likedPlayListId = settingsRepository.likedPlaylistId
    private val recentPlayListId = settingsRepository.recentPlaylistId

    // Index
    private val _currentIndex = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    // Override for playWith() when the song isn't in the current playlist
    private val _currentPlayingMusicOverride = MutableStateFlow<MusicInfo?>(null)

    // Current Music
    val currentPlayingMusic: StateFlow<MusicInfo?> = combine(
        _currentPlayingMusicOverride,
        currentPlaylist,
        currentIndex,
    ) { override, playlist, index ->
        override ?: playlist.getOrNull(index)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    // Like Status
    var likeStatus = MutableStateFlow(false)

    // Labels & Lyrics
    private val _currentMusicLabels = MutableStateFlow<List<MusicLabel?>>(emptyList())
    val currentMusicLabels: StateFlow<List<MusicLabel?>> = _currentMusicLabels

    private val _currentMusicLyrics = MutableStateFlow<String?>(null)
    val currentMusicLyrics: StateFlow<String?> = _currentMusicLyrics

    // Playback Mode
    private val _playbackMode = MutableStateFlow(PlaybackMode.SEQUENTIAL)
    val playbackMode: StateFlow<PlaybackMode> = _playbackMode.asStateFlow()

    /** 启动恢复失败次数（D1-08）：过去是空 catch，失败了没有任何痕迹。 */
    private val _restoreFailures = MutableStateFlow(0)
    val restoreFailures: StateFlow<Int> = _restoreFailures.asStateFlow()

    // Position & Duration
    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private var progressJob: Job? = null

    /** 退出结算只做一次：标题栏关闭与 onDispose 会各调一次。 */
    private val releaseMutex = Mutex()

    @Volatile private var released = false

    private var playStartTime: Long = 0L
    private var lastDurationRecordTime: Long = 0L

    /**
     * 本次会话累计实听毫秒（D5-04 的单一口径）。
     *
     * 锚点 [sessionAnchorAt] 与日累计的节流计时（`lastDurationRecordTime`）**刻意分开**：
     * 前者每 30 秒才结一次，后者必须"随时可结算"。结算点（暂停 / seek / 切歌 / 退出）都先调
     * [bankListeningSegment]，所以 `totalPlayedDurationInSession` 始终是"到此刻为止的真实值"。
     */
    private var sessionAnchorAt: Long = 0L
    private val durationRecordThreshold = 30000L

    // Playback tracking
    private var currentPlaybackHistoryId: Long? = null
    private var totalPlayedDurationInSession: Long = 0L
    private val skipThresholdMs = 20000L
    private val skipThresholdPercent = 0.15f

    // Timer
    private var timerJob: Job? = null
    val timerRemaining: StateFlow<Long?> = timerUseCase.timerRemaining

    init {
        audioEngine.onPlaybackComplete = {
            onMusicComplete()
        }
        audioEngine.onError = { e ->
            showToast("Playback error: ${e.message}")
        }

        scope.launch {
            loadPlaylistFromSettings()
            restoreLastPosition()
        }

        // 注意：这里**不再**常驻收集 DB 队列回流。内存队列是播放的事实源，DB 只是
        // 持久化副本：运行中用 DB 快照覆写内存会把刚入队的曲目抹掉——而写库失败
        // （系统歌单行缺失导致 FK 必败）时回流永远带空快照，每次都清空队列，正是
        // 播放胶囊「闪一下消失」的根因。DB 快照只在启动恢复
        // （[loadPlaylistFromSettings]）时采纳一次。

        scope.launch {
            currentPlayingMusic
                .filterNotNull()
                .collectLatest { musicInfo ->
                    preloadCurrentMusicInfo(musicInfo)
                }
        }
    }

    private fun updateCurrentIndex() {
        val current = currentPlayingMusic.value
        if (current != null) {
            _currentIndex.value = _currentPlaylist.value.indexOfFirst { it.music.id == current.music.id }
                .takeIf { it >= 0 } ?: 0
        }
    }

    private suspend fun restoreLastPosition() {
        try {
            val lastPos = settingsRepository.currentPosition.first()
            _currentPosition.value = lastPos
        } catch (e: Exception) {
            _restoreFailures.value += 1
            HmpLog.w(LogTag.PlayerCore, e) { "启动恢复失败 stage=lastPosition" }
        }
    }

    private suspend fun loadPlaylistFromSettings() {
        try {
            // 「没有当前歌单」是首次启动的正常态，不是失败：先取值再判空，避免 filterNotNull().first()
            // 抛 NoSuchElementException 把正常态计进 restoreFailures（D1-08 信号可信度）。
            val playlistId = currentPlayListId.first() ?: return
            val currentMusicId = currentPlaybackUseCase.getCurrentMusicId().first()
            val list = managePlaylistUseCase.getMusicInfoInPlaylist(playlistId).first()
            _currentPlaylist.value = list
            _playbackMode.value = PlaybackMode.SEQUENTIAL
            _currentIndex.value = list.indexOfFirst { it.music.id == currentMusicId }.takeIf { it >= 0 } ?: 0
        } catch (e: Exception) {
            _restoreFailures.value += 1
            HmpLog.w(LogTag.PlayerCore, e) { "启动恢复失败 stage=playlist" }
        }
    }

    fun preloadCurrentMusicInfo(musicInfo: MusicInfo) {
        _duration.value = musicInfo.music.duration
        getLikedStatus(musicInfo.music.id)
        getMusicLabels(musicInfo.music.id)
        getMusicLyrics(musicInfo.music.id)
    }

    // region Playback Controls

    fun play() {
        val music = currentPlayingMusic.value ?: return
        if (audioEngine.isLoaded() && !audioEngine.isPlaying() && audioEngine.isPaused()) {
            audioEngine.resume()
            playStartTime = currentTimeMillis()
            lastDurationRecordTime = playStartTime
            // 恢复后要重新起算，否则暂停期间的墙钟时间会被算成实听（D5-04 的"不含空档"）
            sessionAnchorAt = playStartTime
            startProgressTracking()
            _isPlaying.value = true
            return
        }
        playMusic(music)
    }

    fun pause() {
        if (playStartTime > 0) {
            val elapsed = currentTimeMillis() - playStartTime
            if (elapsed > 0) {
                scope.launch {
                    try {
                        playbackHistoryUseCase.recordListeningDuration(elapsed)
                    } catch (_: Exception) {}
                }
            }
        }
        closeListeningSegment()
        audioEngine.pause()
        _isPlaying.value = false
        stopProgressTracking()
        persistCurrentPosition(_currentPosition.value)
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun playMusic(musicInfo: MusicInfo) {
        scope.launch {
            endCurrentPlaybackSession(isCompleted = false)

            val playlist = _currentPlaylist.value
            val existingIndex = playlist.indexOfFirst { it.music.id == musicInfo.music.id }
            if (existingIndex >= 0) {
                _currentPlayingMusicOverride.value = null
                _currentIndex.value = existingIndex
            } else {
                _currentPlayingMusicOverride.value = musicInfo
            }

            audioEngine.stop()
            audioEngine.play(musicInfo.music.path)

            _isPlaying.value = true
            _duration.value = musicInfo.music.duration
            _currentPosition.value = 0L

            currentPlaybackUseCase.saveCurrentMusicId(musicInfo.music.id)

            playStartTime = currentTimeMillis()
            lastDurationRecordTime = playStartTime
            totalPlayedDurationInSession = 0L
            sessionAnchorAt = playStartTime

            startProgressTracking()
            // D5-06：取值走三端共用的闭集（原先这里是个游离的 "direct" 字面量，与 Android 的拼法不成体系）
            startNewPlaybackSession(musicInfo.music.id, PlaybackSources.MANUAL)
            addToRecent(musicInfo)
        }
    }

    fun playNext() {
        val playlist = _currentPlaylist.value
        if (playlist.isEmpty()) return

        val nextIndex = when (_playbackMode.value) {
            PlaybackMode.REPEAT_ONE -> _currentIndex.value

            PlaybackMode.SHUFFLE -> generateRandomIndex(_currentIndex.value, playlist.size)

            PlaybackMode.SEQUENTIAL -> {
                val next = _currentIndex.value + 1
                if (next >= playlist.size) 0 else next
            }
        }

        _currentIndex.value = nextIndex
        val music = playlist.getOrNull(nextIndex) ?: return
        playMusic(music)
    }

    fun playPrevious() {
        val playlist = _currentPlaylist.value
        if (playlist.isEmpty()) return

        val prevIndex = when (_playbackMode.value) {
            PlaybackMode.REPEAT_ONE -> _currentIndex.value

            PlaybackMode.SHUFFLE -> generateRandomIndex(_currentIndex.value, playlist.size)

            PlaybackMode.SEQUENTIAL -> {
                val prev = _currentIndex.value - 1
                if (prev < 0) playlist.size - 1 else prev
            }
        }

        _currentIndex.value = prevIndex
        val music = playlist.getOrNull(prevIndex) ?: return
        playMusic(music)
    }

    fun seekTo(positionMs: Long) {
        // seek 跳过的部分是"没听"，不能计入实听：先结到跳转之前，再从这里重新起算
        bankListeningSegment()
        audioEngine.seekTo(positionMs)
        _currentPosition.value = positionMs
    }

    fun setVolume(volume: Float) {
        audioEngine.setVolume(volume)
    }

    fun togglePlaybackMode() {
        _playbackMode.value = when (_playbackMode.value) {
            PlaybackMode.SEQUENTIAL -> PlaybackMode.REPEAT_ONE
            PlaybackMode.REPEAT_ONE -> PlaybackMode.SHUFFLE
            PlaybackMode.SHUFFLE -> PlaybackMode.SEQUENTIAL
        }
    }

    private fun generateRandomIndex(currentIdx: Int, size: Int): Int {
        if (size <= 1) return 0
        var randomIndex: Int
        do {
            randomIndex = kotlin.random.Random.nextInt(size)
        } while (randomIndex == currentIdx)
        return randomIndex
    }

    // endregion

    // region Progress Tracking

    fun startProgressTracking() {
        if (progressJob?.isActive == true) return

        progressJob = scope.launch {
            var lastPersistMs = 0L
            while (isActive) {
                val pos = audioEngine.getCurrentPosition()
                _currentPosition.value = pos
                // 持久化当前播放进度（节流，避免高频写盘）
                val now = System.currentTimeMillis()
                if (now - lastPersistMs >= PROGRESS_PERSIST_INTERVAL_MS) {
                    lastPersistMs = now
                    persistCurrentPosition(pos)
                }
                bankListeningSegment()
                recordListeningDurationPeriodically()
                delay(PROGRESS_TRACKING_INTERVAL_MS)
            }
        }
    }

    fun stopProgressTracking() {
        progressJob?.cancel()
        progressJob = null
    }

    /** 返回写入句柄：退出路径要等它（D5-07）。其他调用点不关心，忽略返回值即可。 */
    private fun persistCurrentPosition(position: Long): Job = scope.launch {
        try {
            settingsRepository.saveCurrentPosition(position)
        } catch (_: Exception) {}
    }

    private fun recordListeningDurationPeriodically() {
        val now = currentTimeMillis()
        if (playStartTime == 0L) {
            playStartTime = now
            lastDurationRecordTime = now
            return
        }
        if (now - lastDurationRecordTime >= durationRecordThreshold) {
            val elapsed = now - lastDurationRecordTime
            scope.launch {
                try {
                    playbackHistoryUseCase.recordListeningDuration(elapsed)
                } catch (_: Exception) {}
            }
            lastDurationRecordTime = now
        }
    }

    // endregion

    // region Playback History

    private fun startNewPlaybackSession(musicId: Long, source: String?) {
        scope.launch {
            try {
                val historyId = playbackHistoryUseCase.startPlaybackSession(musicId, source)
                currentPlaybackHistoryId = historyId
            } catch (_: Exception) {}
        }
    }

    /**
     * 把"上一个锚点到此刻"折进会话累计。
     *
     * 只在真正在播时累计 —— 暂停期间、seek 之后的空档都不算实听（D5-04 定的口径，
     * 与 `listeningDuration` 的日累计同语义）。
     */
    private fun bankListeningSegment() {
        val anchor = sessionAnchorAt
        if (anchor > 0 && _isPlaying.value) {
            val elapsed = currentTimeMillis() - anchor
            if (elapsed > 0) totalPlayedDurationInSession += elapsed
            sessionAnchorAt = currentTimeMillis()
        } else if (anchor == 0L && _isPlaying.value) {
            sessionAnchorAt = currentTimeMillis()
        }
    }

    /** 暂停 / 停止时结束计时段：把残值入账并撤掉锚点。 */
    private fun closeListeningSegment() {
        val anchor = sessionAnchorAt
        if (anchor > 0) {
            val elapsed = currentTimeMillis() - anchor
            if (elapsed > 0) totalPlayedDurationInSession += elapsed
        }
        sessionAnchorAt = 0L
    }

    /**
     * 结算当前会话，**返回挂起句柄**给退出路径等待（D5-07）。
     *
     * 旧实现是 `scope.launch { … }` 发完就走，`release()` 之后紧跟 `exitApplication()` ——
     * 最后一条播放会话的结算与日累计大概率来不及落库，库里留下 `playDuration = 0` 的僵尸行。
     */
    private fun endCurrentPlaybackSession(isCompleted: Boolean): Job? {
        val historyId = currentPlaybackHistoryId ?: return null
        val music = currentPlayingMusic.value ?: return null
        currentPlaybackHistoryId = null

        // 先入账再读，否则"结算时刻"之前的那段就凭空消失了（iOS 当初正是这个形状：只写 30 秒残值）
        closeListeningSegment()
        val playedMs = totalPlayedDurationInSession
        totalPlayedDurationInSession = 0L
        val trackDuration = music.music.duration

        val isSkip = !isCompleted && (
            playedMs < skipThresholdMs ||
                (trackDuration > 0 && playedMs < trackDuration * skipThresholdPercent)
            )

        return scope.launch {
            try {
                // D5-04：三端同一口径 —— 本次会话累计实听毫秒，不是引擎位置、也不是元数据时长
                if (isCompleted) {
                    playbackHistoryUseCase.completePlaybackSession(historyId, music.music.id, playedMs)
                } else {
                    playbackHistoryUseCase.skipPlaybackSession(historyId, music.music.id, playedMs, isSkip)
                }
            } catch (e: Exception) {
                HmpLog.w(LogTag.PlayerCore, e) { "播放会话结算失败（不影响播放）" }
            }
        }
    }

    // endregion

    // region Music Complete

    private fun onMusicComplete() {
        scope.launch {
            val music = currentPlayingMusic.value
            if (music != null) {
                endCurrentPlaybackSession(isCompleted = true)
            }

            when (_playbackMode.value) {
                PlaybackMode.REPEAT_ONE -> {
                    music?.let { playMusic(it) }
                }

                PlaybackMode.SHUFFLE, PlaybackMode.SEQUENTIAL -> {
                    playNext()
                }
            }
        }
    }

    // endregion

    // region Timer

    fun startTimer(durationMs: Long) {
        timerJob?.cancel()
        timerUseCase.setTimerRemaining(durationMs)
        timerJob = scope.launch {
            var remaining = durationMs
            while (remaining > 0) {
                delay(1000)
                remaining -= 1000
                timerUseCase.decrementTimer(1000)
            }
            pause()
            showToast("Timer ended")
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        timerUseCase.cancelTimer()
    }

    // endregion

    // region Playlist Management

    fun setPlaylist(list: List<MusicInfo>, startIndex: Int = 0) {
        _currentPlaylist.value = list
        _currentIndex.value = startIndex.coerceIn(0, (list.size - 1).coerceAtLeast(0))
        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
        val music = list.getOrNull(_currentIndex.value) ?: return
        playMusic(music)
    }

    /**
     * 把 [snapshot] 整条写回当前播放列表。
     *
     * 必须由调用方在**改完内存队列的那一刻**传入快照，不能在协程里惰性读
     * `_currentPlaylist.value`：协程真正运行时队列可能已被后续操作改过，
     * 那样写回的就不是「这次操作对应的队列状态」。
     *
     * 写失败不上抛（播放不因 DB 故障中断），但必须可见——外键失败多半意味着
     * 系统歌单行缺失，DefaultPlaylistGuard 的自愈事件应与此日志对照排查。
     */
    private fun persistCurrentPlaylistToDatabase(snapshot: List<MusicInfo>): Job = scope.launch {
        try {
            val playlistId = currentPlayListId.filterNotNull().first()
            managePlaylistUseCase.resetPlaylistItems(playlistId, snapshot)
        } catch (e: Exception) {
            HmpLog.w(LogTag.PlayerCore, e) {
                "播放队列持久化失败 size=${snapshot.size}（目标歌单行缺失或 DB 异常）"
            }
        }
    }

    private fun addToRecent(musicInfo: MusicInfo) {
        scope.launch {
            try {
                val recentId = withTimeoutOrNull(1000) {
                    recentPlayListId.firstOrNull()
                }
                if (recentId != null) {
                    managePlaylistUseCase.addToPlaylist(recentId, musicInfo.music.id)
                }
            } catch (_: Exception) {}
        }
    }

    fun addToPlaylist(musicInfo: MusicInfo) {
        if (_currentPlaylist.value.none { it.music.id == musicInfo.music.id }) {
            _currentPlaylist.value = _currentPlaylist.value + musicInfo
            persistCurrentPlaylistToDatabase(_currentPlaylist.value)
        }
    }

    fun removeFromPlaylist(musicInfo: MusicInfo) {
        _currentPlaylist.value = _currentPlaylist.value.filter { it.music.id != musicInfo.music.id }
        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
        updateCurrentIndex()
    }

    fun addToNextPlay(musicInfo: MusicInfo) {
        val currentIdx = _currentIndex.value
        val newList = _currentPlaylist.value.toMutableList()

        val existingIndex = newList.indexOfFirst { it.music.id == musicInfo.music.id }
        if (existingIndex != -1) {
            newList.removeAt(existingIndex)
            if (existingIndex <= currentIdx) {
                _currentIndex.value = (currentIdx - 1).coerceAtLeast(0)
            }
        }

        val adjustedCurrentIndex = _currentIndex.value
        val insertIndex = if (newList.isEmpty()) {
            0
        } else {
            (adjustedCurrentIndex + 1).coerceAtMost(newList.size)
        }

        newList.add(insertIndex, musicInfo)
        _currentPlaylist.value = newList
        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
    }

    fun clearPlaylist() {
        _currentPlaylist.value = emptyList()
        _currentIndex.value = 0
        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
    }

    fun moveToTop(musicInfo: MusicInfo) {
        val playlist = _currentPlaylist.value.toMutableList()
        val index = playlist.indexOfFirst { it.music.id == musicInfo.music.id }
        if (index > 0) {
            val item = playlist.removeAt(index)
            playlist.add(0, item)
            _currentPlaylist.value = playlist
            persistCurrentPlaylistToDatabase(_currentPlaylist.value)
            updateCurrentIndex()
            showToast("已置顶：${musicInfo.music.title}")
        }
    }

    fun addAllToPlaylistByShuffle(musicInfoList: List<MusicInfo>) {
        _currentPlaylist.value = musicInfoList.shuffled()
        _playbackMode.value = PlaybackMode.SHUFFLE
        _currentIndex.value = 0
        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
        val music = _currentPlaylist.value.firstOrNull() ?: return
        playMusic(music)
    }

    fun addAllToPlaylistInOrder(musicInfoList: List<MusicInfo>) {
        _currentPlaylist.value = musicInfoList
        _playbackMode.value = PlaybackMode.SEQUENTIAL
        _currentIndex.value = 0
        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
        val music = musicInfoList.firstOrNull() ?: return
        playMusic(music)
    }

    fun playHeartMode() {
        scope.launch {
            val currentMusic = currentPlayingMusic.value
            if (currentMusic != null) {
                try {
                    val similarSongs = currentPlaybackUseCase.getSimilarSongsByWeightedLabels(
                        currentMusic.music.id,
                        limit = 10,
                    )
                    if (similarSongs.isNotEmpty()) {
                        val newList = listOf(currentMusic) + similarSongs
                        _currentPlaylist.value = newList
                        _playbackMode.value = PlaybackMode.SEQUENTIAL
                        _currentIndex.value = 0
                        persistCurrentPlaylistToDatabase(_currentPlaylist.value)
                        playMusic(currentMusic)
                        showToast("为你推荐${similarSongs.size}首心动歌曲")
                    } else {
                        showToast("未找到相似歌曲")
                    }
                } catch (_: Exception) {
                    showToast("心动模式暂不可用")
                }
            } else {
                val playlist = _currentPlaylist.value
                if (playlist.isNotEmpty()) {
                    _currentIndex.value = generateRandomIndex(_currentIndex.value, playlist.size)
                    playlist.getOrNull(_currentIndex.value)?.let { playMusic(it) }
                }
            }
        }
    }

    // endregion

    // region Now Playing Info

    fun getLikedStatus(musicId: Long) {
        scope.launch {
            try {
                likeStatus.value = currentPlaybackUseCase.getLikedStatus(musicId)
            } catch (_: Exception) {}
        }
    }

    fun getCurrentLikedStatus(musicId: Long? = null): Boolean = likeStatus.value

    fun updateMusicLikedStatus(musicInfo: MusicInfo, isLiked: Boolean) {
        scope.launch {
            // liked 状态由 ManagePlaylistUseCase 在心动歌单增删时联动写入（2026-11-30），
            // 不再在这里重复调用 updateLikedStatus。
            try {
                val likedId = likedPlayListId.filterNotNull().first()
                if (isLiked) {
                    managePlaylistUseCase.addToPlaylist(likedId, musicInfo.music.id)
                } else {
                    managePlaylistUseCase.removeItemFromPlaylist(musicInfo.music.id, likedId)
                }
            } catch (_: Exception) {}
        }
        likeStatus.value = isLiked
    }

    fun updateMusicLikedStatus(musicId: Long, isLiked: Boolean) {
        scope.launch {
            // liked 状态由 ManagePlaylistUseCase 联动写入（见上一重载），此处不再重复调用。
            try {
                val musicInfo = currentPlayingMusic.value
                if (musicInfo != null) {
                    val likedId = likedPlayListId.filterNotNull().first()
                    if (isLiked) {
                        managePlaylistUseCase.addToPlaylist(likedId, musicId)
                    } else {
                        managePlaylistUseCase.removeItemFromPlaylist(musicId, likedId)
                    }
                }
            } catch (_: Exception) {}
        }
        likeStatus.value = isLiked
    }

    fun getMusicLabels(musicId: Long) {
        scope.launch {
            try {
                _currentMusicLabels.value = currentPlaybackUseCase.getMusicLabels(musicId)
            } catch (_: Exception) {}
        }
    }

    fun getMusicLyrics(musicId: Long) {
        scope.launch {
            try {
                _currentMusicLyrics.value = currentPlaybackUseCase.getMusicLyrics(musicId)
            } catch (_: Exception) {}
        }
    }

    // endregion

    /**
     * 退出前释放，**挂起等到落库完成**（D5-07）。
     *
     * 旧版 `release()` 里三个写都是 `scope.launch` 发完就走，调用方紧接着 `exitApplication()` ——
     * 进程说没就没，最后一次会话结算与进度持久化大概率丢失，库里留下 `playDuration = 0` 的僵尸行。
     *
     * 可重入：`DisposableEffect.onDispose` 与窗口关闭回调会各调一次，第二次因为
     * `currentPlaybackHistoryId` 已清空而不重复结算（这条由判据钉住）。
     */
    suspend fun releaseAndSettle(timeoutMs: Long = 3_000L) {
        releaseMutex.withLock {
            if (released) return@withLock
            released = true

            stopProgressTracking()
            closeListeningSegment()
            // 退出前把不足一个上报周期的残值也结掉（旧版直接丢掉最后 0~30 秒）
            val flushJob = flushListeningDuration()
            val sessionJob = endCurrentPlaybackSession(isCompleted = false)
            val positionJob = persistCurrentPosition(_currentPosition.value)
            val playlistJob = persistCurrentPlaylistToDatabase(_currentPlaylist.value)
            // 有界等待：退出不能因为一次卡住的写盘就挂死；超时后照常释放引擎
            withTimeoutOrNull(timeoutMs) {
                listOfNotNull(flushJob, sessionJob, positionJob, playlistJob).joinAll()
            } ?: HmpLog.w(LogTag.PlayerCore) { "退出时落库未在 ${timeoutMs}ms 内完成，最后一段播放记录可能未写入" }
            audioEngine.release()
        }
    }

    /**
     * 退出前补上"不足一个上报周期"的那段日累计（旧版直接丢掉最后 0~30 秒）。
     *
     * 口径必须是 `now - lastDurationRecordTime` 而不是整段会话累计 ——
     * 周期上报已经把之前的部分记进过 `listeningDuration`，拿会话总量再记一次就是双倍计数。
     */
    private fun flushListeningDuration(): Job? {
        if (playStartTime == 0L) return null
        val now = currentTimeMillis()
        val pending = now - lastDurationRecordTime
        val job = if (pending > 0) {
            scope.launch {
                runCatching { playbackHistoryUseCase.recordListeningDuration(pending) }
            }
        } else {
            null
        }
        lastDurationRecordTime = now
        return job
    }

    // region Desktop-specific aliases

    fun playOrResume() = play()
    fun pauseMusic() = pause()
    fun togglePlaybackModeByOrder() = togglePlaybackMode()

    fun playAt(musicInfo: MusicInfo) {
        val playlist = _currentPlaylist.value
        val index = playlist.indexOfFirst { it.music.id == musicInfo.music.id }
        if (index >= 0) {
            _currentIndex.value = index
            playMusic(playlist[index])
        }
    }

    fun playWith(musicInfo: MusicInfo) {
        addToPlaylist(musicInfo)
        playMusic(musicInfo)
    }

    fun startTimer(minutes: Int) {
        startTimer(durationMs = minutes.toLong() * 60 * 1000)
    }

    // Audio effects stubs —— 桌面端音效未实现：FFmpeg 无系统均衡器 / 混响 / 环绕，
    // 这些方法保持空实现只为满足 PlaybackController 的三端同形契约。
    // 落地计划见待办清单 C4（Desktop 音效系统）。
    fun initializeAudioEffects() {}
    val audioEffectSettings: StateFlow<AudioEffectSettings> = MutableStateFlow(AudioEffectSettings())
    private val _equalizerBandCount = MutableStateFlow(0)
    val equalizerBandCount: StateFlow<Int> = _equalizerBandCount.asStateFlow()
    private val _equalizerBandLevelRange = MutableStateFlow(Pair(0, 0))
    val equalizerBandLevelRange: StateFlow<Pair<Int, Int>> = _equalizerBandLevelRange.asStateFlow()
    private val _equalizerPresets = MutableStateFlow<List<String>>(emptyList())
    val equalizerPresets: StateFlow<List<String>> = _equalizerPresets.asStateFlow()
    private val _currentEqualizerBandLevels = MutableStateFlow(FloatArray(0))
    val currentEqualizerBandLevels: StateFlow<FloatArray> = _currentEqualizerBandLevels.asStateFlow()
    fun getCurrentEqualizerPreset(): Int = 0
    fun setEqualizerPreset(preset: Int) {}
    fun setCustomEqualizer(bandLevels: FloatArray) {}
    fun getBassBoostLevel(): Int = 0
    fun setBassBoost(level: Int) {}
    fun getReverbPreset(): Int = 0
    fun setReverb(preset: Int) {}
    fun isSurroundSoundEnabled(): Boolean = false
    fun setSurroundSound(enabled: Boolean) {}

    // endregion
}
