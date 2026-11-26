package com.hearablemusic.player.ui.library.viewmodel

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hearablemusic.player.ui.platform.PlaybackController
import com.hmp.domain.agent.card.RecommendItem
import com.hmp.domain.agent.card.RecommendListPayload
import com.hmp.domain.agent.card.RecommendSource
import com.hmp.domain.agent.runtime.MasterAgent
import com.hmp.domain.music.MusicRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 单个推荐来源的渲染数据：payload 是原始投影，items 是按 trackId hydrate 后的渲染条目。 */
@Stable
data class RecommendListData(
    val payload: RecommendListPayload? = null,
    val items: List<RecommendItem> = emptyList(),
)

/**
 * 推荐列表页整屏状态（7.5 P1）。
 *
 * daily / private 两份数据都由 VM 直接订阅 MasterAgent 的 app 级 StateFlow 得到 ——
 * 不再依赖 Screen 上报导航参数来启动一次性 collect。这样 VM 随 entry 重建后，
 * stateIn 重订阅会立即从上游拿到当前 payload，页面不会停在空初值；Screen 只按 source 选一份渲染。
 */
@Stable
data class RecommendListUiState(
    val daily: RecommendListData = RecommendListData(),
    val private: RecommendListData = RecommendListData(),
)

/** 推荐页一次性效果：入队/定位完成后由组合点导航到播放页。 */
sealed interface RecommendListEffect {
    data object NavigateToPlayer : RecommendListEffect
}

class RecommendListViewModel(
    private val masterAgent: MasterAgent,
    private val musicRepository: MusicRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun dataFlow(payloadFlow: StateFlow<RecommendListPayload?>): Flow<RecommendListData> = payloadFlow.flatMapLatest { payload ->
        flow { emit(RecommendListData(payload, hydrate(payload))) }
    }

    /** 两个来源都常驻订阅；重建后 stateIn 重订阅即拿到当前值，无空窗。 */
    val uiState: StateFlow<RecommendListUiState> = combine(
        dataFlow(masterAgent.dailyRecommendList),
        dataFlow(masterAgent.privateRecommendList),
    ) { daily, private -> RecommendListUiState(daily, private) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RecommendListUiState())

    private val _effect = MutableSharedFlow<RecommendListEffect>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val effect: SharedFlow<RecommendListEffect> = _effect.asSharedFlow()

    /**
     * 点单曲 / 播放全部：追加到现有队列（不清空）→ 定位播放 → 发导航效果。
     * source 由组合点传入（用户点击时页面必然在组合中），不再在 VM 内保留当前导航参数。
     */
    fun onPlayFrom(source: RecommendSource, index: Int) {
        val items = if (source == RecommendSource.DAILY) uiState.value.daily.items else uiState.value.private.items
        if (items.isEmpty()) return
        viewModelScope.launch {
            items.forEach { playbackController.addToPlaylist(it.musicInfo) }
            playbackController.playAt(items[index.coerceIn(0, items.lastIndex)].musicInfo)
            _effect.emit(RecommendListEffect.NavigateToPlayer)
        }
    }

    /** 列表只持久化 id + 按语，这里按 id 批量取回曲目再拼回渲染条目。 */
    private suspend fun hydrate(payload: RecommendListPayload?): List<RecommendItem> {
        if (payload == null || payload.items.isEmpty()) return emptyList()
        val infos = runCatching { musicRepository.getMusicInfoByIds(payload.items.map { it.trackId }) }
            .getOrNull().orEmpty().associateBy { it.music.id }
        return payload.items.mapNotNull { rec ->
            infos[rec.trackId]?.let { RecommendItem(it, rec.reason, payload.source, payload.phase) }
        }
    }
}
