package com.hearablemusic.player.ui.platform

import com.hmp.domain.enum.PlaybackMode
import com.hmp.domain.music.MusicInfo
import com.hmp.domain.music.MusicLabel
import com.hmp.domain.setting.model.AudioEffectSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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

    // ── 命令：Phase 5 接 ArkTS AVPlayer 桥前，全部空实现 ──
    override suspend fun playWith(music: MusicInfo) {}
    override fun playOrResume() {}
    override fun pauseMusic() {}
    override fun playNext() {}
    override fun playPrevious() {}
    override fun seekTo(positionMs: Long) {}
    override fun togglePlaybackModeByOrder() {}
    override fun setMiniPlayerVisible(visible: Boolean) {}
    override fun playAt(music: MusicInfo) {}
    override fun addToPlaylist(music: MusicInfo) {}
    override fun addToNextPlay(music: MusicInfo) {}
    override fun removeFromPlaylist(music: MusicInfo) {}
    override fun moveToTop(music: MusicInfo) {}
    override fun clearPlaylist() {}
    override fun addAllToPlaylistInOrder(playlist: List<MusicInfo>) {}
    override fun addAllToPlaylistByShuffle(playlist: List<MusicInfo>) {}
    override fun playHeartMode() {}
    override fun updateMusicLikedStatus(music: MusicInfo, liked: Boolean) {}
    override fun getLikedStatus(musicId: Long) {}
    override suspend fun getCurrentLikedStatus(musicId: Long): Boolean = false
    override fun getMusicLabels(musicId: Long) {}
    override fun getMusicLyrics(musicId: Long) {}
    override fun startTimer(minutes: Int) {}
    override fun cancelTimer() {}
    override fun initializeAudioEffects() {}
    override fun setEqualizerPreset(preset: Int) {}
    override fun setBassBoost(level: Int) {}
    override fun setSurroundSound(enabled: Boolean) {}
    override fun setReverb(preset: Int) {}
    override fun setCustomEqualizer(bandLevels: FloatArray) {}
    override fun startProgressTracking() {}
    override fun stopProgressTracking() {}
}
