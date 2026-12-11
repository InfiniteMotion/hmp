package com.hearablemusic.player.ui.platform

import com.hmp.domain.enum.PlaybackMode
import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicLabel
import com.hmp.domain.setting.model.AudioEffectSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Phase 4：`PlaybackController` 的 ohos 实现。
 *
 * 与 iOS 同款「状态汇聚 + 命令转发」双桥模式——播放引擎是 Phase 5 的 ArkTS
 * AVPlayer + AVSession，本阶段只把 commonMain 的冻结接口面**完整实现为空桩**，
 * 让 DI 图能启动、UI 能组合；Phase 5 由 Swift 式桥闭包填入真实行为。
 *
 * 空桩不是"忘了做"：音效族 `audioEffectsSupported=false`（与 Desktop/iOS 一致），
 * 设置页据此撤下入口；命令侧全部空实现，不伪造"看起来能播"的假象。
 */
object OhosPlaybackController : PlaybackController {

    /** 供装机自测查询 AVSession 是否已激活（internal 对象不跨模块暴露）。 */
    val avSessionActive: Boolean get() = OhosAvSession.isActive

    /** 装机自测：AVSession 命令回调是否注册成功 / 已收到多少条命令。 */
    val avSessionCallbacksRegistered: Boolean get() = OhosAvSession.hasCallbacks
    val avSessionReceivedCommands: Int get() = OhosAvSession.receivedCommands

    /**
     * 装机自测转发：直接触发 AVSession 的 **真实 C 函数指针**（等价于系统发通知栏命令），
     * 用来证明 staticCFunction 产物可调用且分发到本控制器。
     */
    fun simulateAvSessionCommand(command: Int): Int = OhosAvSession.simulateCommand(command)

    fun simulateAvSessionSeek(targetMs: Long): Int = OhosAvSession.simulateSeek(targetMs)

    init {
        // EOS 由 AVPlayer 回调线程触发，这里只接事件（切线程在 onPlaybackEnded 里做）。
        OhosAvPlayerEngine.onEndOfStream = { onPlaybackEnded() }
    }

    /** 播放控制协程：AVPlayer 与队列状态都只在此上下文改动，避免竞态。 */
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private var progressJob: Job? = null
    private var timerJob: Job? = null

    /** 队列的可变镜像（StateFlow 是对外只读出口）。 */
    private val queue = mutableListOf<MusicInfo>()

    internal val _currentPlayingMusic = MutableStateFlow<MusicInfo?>(null)
    internal val _isPlaying = MutableStateFlow(false)
    internal val _currentPosition = MutableStateFlow(0L)
    internal val _duration = MutableStateFlow(0L)
    internal val _playbackMode = MutableStateFlow(PlaybackMode.SEQUENTIAL)
    internal val _currentPlaylist = MutableStateFlow<List<MusicInfo>>(emptyList())
    internal val _currentIndex = MutableStateFlow(-1)
    internal val _likeStatus = MutableStateFlow(false)
    internal val _currentMusicLabels = MutableStateFlow<List<MusicLabel?>>(emptyList())
    internal val _currentMusicLyrics = MutableStateFlow<String?>(null)
    internal val _timerRemaining = MutableStateFlow<Long?>(null)
    internal val _isMiniPlayerVisible = MutableStateFlow(false)
    internal val _audioEffectSettings = MutableStateFlow(AudioEffectSettings())
    internal val _equalizerPresets = MutableStateFlow<List<String>>(emptyList())
    internal val _equalizerBandCount = MutableStateFlow(0)
    internal val _equalizerBandLevelRange = MutableStateFlow(0 to 0)
    internal val _currentEqualizerBandLevels = MutableStateFlow(FloatArray(0))

    override val currentPlayingMusic: StateFlow<MusicInfo?> get() = _currentPlayingMusic
    override val isPlaying: StateFlow<Boolean> get() = _isPlaying
    override val currentPosition: StateFlow<Long> get() = _currentPosition
    override val duration: StateFlow<Long> get() = _duration
    override val playbackMode: StateFlow<PlaybackMode> get() = _playbackMode
    override val currentPlaylist: StateFlow<List<MusicInfo>> get() = _currentPlaylist
    override val currentIndex: StateFlow<Int> get() = _currentIndex
    override val likeStatus: StateFlow<Boolean> get() = _likeStatus
    override val currentMusicLabels: StateFlow<List<MusicLabel?>> get() = _currentMusicLabels
    override val currentMusicLyrics: StateFlow<String?> get() = _currentMusicLyrics
    override val timerRemaining: StateFlow<Long?> get() = _timerRemaining
    override val isMiniPlayerVisible: StateFlow<Boolean> get() = _isMiniPlayerVisible

    override val audioEffectsSupported: Boolean get() = false
    override val audioEffectSettings: StateFlow<AudioEffectSettings> get() = _audioEffectSettings
    override val equalizerPresets: StateFlow<List<String>> get() = _equalizerPresets
    override val equalizerBandCount: StateFlow<Int> get() = _equalizerBandCount
    override val equalizerBandLevelRange: StateFlow<Pair<Int, Int>> get() = _equalizerBandLevelRange
    override val currentEqualizerBandLevels: StateFlow<FloatArray> get() = _currentEqualizerBandLevels

    // ── 播放控制：核心命令接 NDK AVPlayer ──

    override suspend fun playWith(music: MusicInfo) {
        queue.clear()
        queue.add(music)
        _currentPlaylist.value = queue.toList()
        playAt(music)
    }

    override fun playOrResume() {
        scope.launch {
            if (OhosAvPlayerEngine.isPrepared) {
                OhosAvPlayerEngine.play()
                _isPlaying.value = true
                // 通知栏状态回写：命令来源可能就是通知栏，不回写系统会以为还在暂停。
                OhosAvSession.setPlaying(true, _currentPosition.value, _duration.value)
                startProgressTracking()
            } else {
                playCurrent()
            }
        }
    }

    override fun pauseMusic() {
        scope.launch {
            OhosAvPlayerEngine.pause()
            _isPlaying.value = false
            OhosAvSession.setPlaying(false, _currentPosition.value, _duration.value)
        }
    }

    override fun playNext() {
        scope.launch { step(1) }
    }

    override fun playPrevious() {
        scope.launch { step(-1) }
    }

    override fun seekTo(positionMs: Long) {
        scope.launch {
            OhosAvPlayerEngine.seek(positionMs)
            _currentPosition.value = positionMs
            // 通知栏进度条：seek 来自系统时必须回写，否则会话位置停在旧值。
            OhosAvSession.setPlaying(_isPlaying.value, positionMs, _duration.value)
        }
    }

    override fun togglePlaybackModeByOrder() {
        _playbackMode.value = when (_playbackMode.value) {
            PlaybackMode.SEQUENTIAL -> PlaybackMode.SHUFFLE
            PlaybackMode.SHUFFLE -> PlaybackMode.REPEAT_ONE
            PlaybackMode.REPEAT_ONE -> PlaybackMode.SEQUENTIAL
        }
    }

    override fun setMiniPlayerVisible(visible: Boolean) {
        _isMiniPlayerVisible.value = visible
    }

    /**
     * 播放结束（AVPlayer EOS 回调线程 → 切到播放协程）：停轮询、置暂停态，
     * 再按模式重播当前曲或切下一首。
     */
    internal fun onPlaybackEnded() {
        scope.launch {
            stopProgressTracking()
            _isPlaying.value = false
            OhosAvSession.setPlaying(false, _duration.value, _duration.value)
            if (queue.isEmpty()) return@launch
            step(1)
        }
    }

    /** 单曲循环时重播当前，否则按方向跨曲目。 */
    private fun step(delta: Int) {
        if (queue.isEmpty()) return
        if (_playbackMode.value == PlaybackMode.REPEAT_ONE && delta > 0) {
            OhosAvPlayerEngine.seek(0L)
            _currentPosition.value = 0L
            // EOS 之后引擎已停在末尾，只 seek 不会自己响 —— 必须重新 play。
            if (OhosAvPlayerEngine.play().isSuccess) {
                _isPlaying.value = true
                OhosAvSession.setPlaying(true, 0L, _duration.value)
                startProgressTracking()
            }
            return
        }
        val cur = _currentIndex.value
        val next = if (_playbackMode.value == PlaybackMode.SHUFFLE && queue.size > 1) {
            (cur + 1 + (0 until queue.size - 1).random()) % queue.size
        } else {
            (cur + delta).let { if (it < 0) queue.size - 1 else it % queue.size }
        }
        _currentIndex.value = next
        playAtIndex(next)
    }

    private fun playCurrent() {
        val idx = _currentIndex.value
        if (idx in queue.indices) {
            playAtIndex(idx)
        } else if (queue.isNotEmpty()) {
            playAtIndex(0)
        }
    }

    /** 从队列指定下标装载并播放（单协程内同步执行）。 */
    private fun playAtIndex(index: Int) {
        val music = queue.getOrNull(index) ?: return
        _currentIndex.value = index
        _currentPlayingMusic.value = music
        _currentMusicLyrics.value = music.extra?.lyrics
        _isMiniPlayerVisible.value = true
        // 切歌后把收藏 / 标签 / 歌词按库刷新（依赖已注入时）。
        getLikedStatus(music.music.id)
        getMusicLabels(music.music.id)
        getMusicLyrics(music.music.id)
        val path = music.music.path
        val opened = OhosAvPlayerEngine.setSource(path)
        if (opened.isFailure) {
            _isPlaying.value = false
            return
        }
        if (OhosAvPlayerEngine.prepare().isFailure) {
            _isPlaying.value = false
            return
        }
        _duration.value = OhosAvPlayerEngine.durationMs()
        if (OhosAvPlayerEngine.play().isSuccess) {
            _isPlaying.value = true
            _currentPosition.value = 0L
            // 系统媒体会话：通知栏/锁屏显示曲目与播放状态。
            if (OhosAvSession.create()) {
                OhosAvSession.setMetadata(
                    assetId = music.music.id.toString(),
                    title = music.music.title,
                    artist = music.music.artist,
                    album = music.music.album,
                    durationMs = _duration.value,
                )
                OhosAvSession.setPlaying(true, 0L, _duration.value)
            }
            startProgressTracking()
        } else {
            _isPlaying.value = false
        }
    }

    // ── 队列管理 ──

    override fun playAt(music: MusicInfo) {
        scope.launch {
            val idx = queue.indexOfFirst { it.music.id == music.music.id }
            if (idx >= 0) _currentIndex.value = idx
            playAtIndex(idx.coerceAtLeast(0))
        }
    }

    override fun addToPlaylist(music: MusicInfo) {
        queue.add(music)
        _currentPlaylist.value = queue.toList()
    }

    override fun addToNextPlay(music: MusicInfo) {
        val at = (_currentIndex.value + 1).coerceAtMost(queue.size)
        queue.add(at, music)
        _currentPlaylist.value = queue.toList()
    }

    override fun removeFromPlaylist(music: MusicInfo) {
        val idx = queue.indexOfFirst { it.music.id == music.music.id }
        if (idx >= 0) {
            queue.removeAt(idx)
            _currentPlaylist.value = queue.toList()
            if (idx < _currentIndex.value) _currentIndex.value -= 1
        }
    }

    override fun moveToTop(music: MusicInfo) {
        val idx = queue.indexOfFirst { it.music.id == music.music.id }
        if (idx > 0) {
            queue.add(0, queue.removeAt(idx))
            _currentPlaylist.value = queue.toList()
            _currentIndex.value = 0
        }
    }

    override fun clearPlaylist() {
        scope.launch {
            OhosAvPlayerEngine.release()
            queue.clear()
            _currentPlaylist.value = emptyList()
            _currentIndex.value = -1
            _currentPlayingMusic.value = null
            _isPlaying.value = false
            OhosAvSession.setPlaying(false, 0L, 0L)
            stopProgressTracking()
        }
    }

    override fun addAllToPlaylistInOrder(playlist: List<MusicInfo>) {
        queue.addAll(playlist)
        _currentPlaylist.value = queue.toList()
    }

    override fun addAllToPlaylistByShuffle(playlist: List<MusicInfo>) {
        queue.addAll(playlist.shuffled())
        _currentPlaylist.value = queue.toList()
    }

    override fun playHeartMode() {
        // 心动模式依赖标签推荐，ohos 侧暂退化为随机播放队列。
        if (queue.isNotEmpty()) {
            queue.shuffle()
            _currentPlaylist.value = queue.toList()
            scope.launch { playAtIndex(0) }
        }
    }

    // ── 收藏 / 元数据 / 定时器：经 [OhosPlaybackDeps] 落库（与 Android MusicController 同语义）──

    /**
     * 收藏 = 往「我喜欢的音乐」歌单增删（Android `MusicController.updateMusicLikedStatus` 同款），
     * `ManagePlaylistUseCase` 内部会联动 `userInfo.liked`。先给 UI 即时反馈，再以库为准回读。
     */
    override fun updateMusicLikedStatus(music: MusicInfo, liked: Boolean) {
        _likeStatus.value = liked
        scope.launch {
            val likedId = OhosPlaybackDeps.settingsRepository?.likedPlaylistId?.first()
            val manage = OhosPlaybackDeps.managePlaylistUseCase
            if (likedId == null || manage == null) return@launch
            runCatching {
                if (liked) {
                    manage.addToPlaylist(likedId, music.music.id)
                } else {
                    manage.removeItemFromPlaylist(music.music.id, likedId)
                }
            }
            getLikedStatus(music.music.id)
        }
    }

    override fun getLikedStatus(musicId: Long) {
        scope.launch {
            val useCase = OhosPlaybackDeps.currentPlaybackUseCase ?: return@launch
            _likeStatus.value = runCatching { useCase.getLikedStatus(musicId) }.getOrDefault(_likeStatus.value)
        }
    }

    override suspend fun getCurrentLikedStatus(musicId: Long): Boolean {
        val useCase = OhosPlaybackDeps.currentPlaybackUseCase ?: return _likeStatus.value
        return runCatching { useCase.getLikedStatus(musicId) }.getOrDefault(_likeStatus.value)
    }

    /** 智能歌单标签：从库读（比 iOS 的空列表更进一步）。 */
    override fun getMusicLabels(musicId: Long) {
        scope.launch {
            val useCase = OhosPlaybackDeps.currentPlaybackUseCase ?: return@launch
            _currentMusicLabels.value = runCatching { useCase.getMusicLabels(musicId) }.getOrDefault(emptyList())
        }
    }

    /** 歌词：优先从库读（可能含内嵌歌词），库读不到再回退到队列里的缓存。 */
    override fun getMusicLyrics(musicId: Long) {
        scope.launch {
            val useCase = OhosPlaybackDeps.currentPlaybackUseCase
            val fromDb = if (useCase != null) runCatching { useCase.getMusicLyrics(musicId) }.getOrNull() else null
            _currentMusicLyrics.value = fromDb ?: queue.firstOrNull { it.music.id == musicId }?.extra?.lyrics
        }
    }

    /** 定时关闭：每秒递减，到点暂停（Android `MusicController.startTimer` 同语义）。 */
    override fun startTimer(minutes: Int) {
        timerJob?.cancel()
        val totalMs = minutes.coerceAtLeast(1) * 60_000L
        _timerRemaining.value = totalMs
        timerJob = scope.launch {
            var remaining = totalMs
            while (remaining > 0L) {
                delay(1000L)
                remaining -= 1000L
                _timerRemaining.value = if (remaining > 0L) remaining else null
            }
            pauseMusic()
        }
    }

    override fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
        _timerRemaining.value = null
    }

    override fun initializeAudioEffects() {}
    override fun setEqualizerPreset(preset: Int) {}
    override fun setBassBoost(level: Int) {}
    override fun setSurroundSound(enabled: Boolean) {}
    override fun setReverb(preset: Int) {}
    override fun setCustomEqualizer(bandLevels: FloatArray) {}

    // ── 进度追踪 ──

    override fun startProgressTracking() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            var lastSyncedSecond = -1L
            while (OhosAvPlayerEngine.isPrepared && _isPlaying.value) {
                val pos = OhosAvPlayerEngine.currentTimeMs()
                if (pos > 0) _currentPosition.value = pos
                val dur = OhosAvPlayerEngine.durationMs()
                if (dur > 0 && dur != _duration.value) _duration.value = dur
                // AVSession 位置每秒同步一次即可，避免频繁跨进程调用。
                val sec = pos / 1000
                if (sec != lastSyncedSecond) {
                    OhosAvSession.setPlaying(true, pos, dur)
                    lastSyncedSecond = sec
                }
                delay(200L)
            }
        }
    }

    override fun stopProgressTracking() {
        progressJob?.cancel()
        progressJob = null
    }
}
