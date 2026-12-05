package com.hearablemusic.player.ui.agent.config

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hmp.domain.agent.config.ResolvedAgentConfig
import com.hmp.domain.agent.policy.AgentPolicyConfig
import com.hmp.domain.agent.runtime.MasterAgent
import com.hmp.domain.setting.SettingsRepository
import com.hmp.domain.setting.model.AiEndpointConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Agent 配置页整屏状态（7.5 P1）。
 *
 * `config` 是 `AgentPolicyConfig.snapshot()` 得到的**不可变副本** —— 不再持有
 * `MasterAgent.getAgentPolicyConfig()` 返回的内部可变实例（§1.3 边界）。
 * 19 处原本散在 composable 里的表单状态全部收在这里。
 */
@Stable
data class AgentConfigUiState(
    val role: String = "",
    val config: AgentPolicyConfig = AgentPolicyConfig(),
    val endpointLoaded: Boolean = false,
    val useCustomEndpoint: Boolean = false,
    val customEndpoint: String = "",
    val customApiKey: String = "",
    val customModel: String = "",
    val globalEndpoint: AiEndpointConfig = AiEndpointConfig(),
    val temperature: Float = 0f,
    val dailyRecommendCount: Int = 1,
    val recommendListSize: Int = 8,
    val targetCoverage: Float = 0f,
    /** Enrich 提示词流程三态：FOLLOW_ACCESS / COMPACT / FULL。 */
    val enrichPromptMode: String = "FOLLOW_ACCESS",
    val targetCount: Int = 0,
    val autoRenew: Boolean = false,
    val preferredLang: String = "global",
    val agentEnabled: Boolean = true,
    val trustLevel: Int = 0,
    val systemPrompt: String = "",
    val promptDirty: Boolean = false,
    val multiPromptTexts: Map<String, String> = emptyMap(),
    val multiPromptDirty: Set<String> = emptySet(),
    /** 全局回复语言：生效语言提示用。 */
    val globalReplyLang: String = "",
    /** 出厂默认 prompt（当前语言）——VM 派生，UI 只读。 */
    val factoryPrompt: String = "",
    /** hello 多卡型各条目的出厂默认 prompt。 */
    val multiPromptFactories: Map<String, String> = emptyMap(),
    /** 单 prompt 是否已被用户覆盖。 */
    val hasOverride: Boolean = false,
    /** 单 prompt 的占位符校验；systemPrompt 为空或无占位符时为 null。 */
    val placeholderCheck: PlaceholderCheck? = null,
) {
    val resolved: ResolvedAgentConfig get() = config.resolvedFor(role)
}

/** 单 prompt 的占位符校验结果；UI 只负责渲染，不再自己解析模板。 */
data class PlaceholderCheck(
    val required: List<String>,
    val present: List<String>,
    val missing: List<String>,
)

@OptIn(kotlinx.coroutines.FlowPreview::class)
class AgentConfigViewModel(
    private val masterAgent: MasterAgent,
    private val settingsRepo: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AgentConfigUiState())
    val uiState: StateFlow<AgentConfigUiState> = _uiState.asStateFlow()

    /**
     * 修改即保存的信号：每次表单变更发一次，200ms 防抖后落库。
     * 防抖是为了滑块拖动 / 文本逐字输入时不在每一帧写 DataStore。
     * 退出页面时 [onExit] 会绕过防抖立即 flush，兜住最后 200ms 的改动。
     */
    private val saveRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    init {
        viewModelScope.launch {
            saveRequests.debounce(200L).collect { persistCurrent() }
        }
    }

    /** 导航参数由 Screen 在 `LaunchedEffect(agentRole)` 里上送（同 RecommendListViewModel 口径）。 */
    fun onRoleChanged(role: String) {
        val config = masterAgent.getAgentPolicyConfig(role).snapshot()
        val resolved = config.resolvedFor(role)
        val globalReplyLang = masterAgent.getGlobalAgentConfig().replyLanguage
        val entries = helloPromptGroups().flatMap { it.second }
        _uiState.value = derive(
            AgentConfigUiState(
                role = role,
                config = config,
                temperature = resolved.temperature,
                dailyRecommendCount = resolved.runtimeParams.dailyRecommendCount,
                recommendListSize = resolved.runtimeParams.recommendListSize,
                targetCoverage = resolved.runtimeParams.targetCoverage,
                enrichPromptMode = resolved.runtimeParams.enrichPromptMode,
                targetCount = resolved.runtimeParams.targetCount,
                autoRenew = resolved.runtimeParams.autoRenew,
                preferredLang = resolved.preferredLang,
                agentEnabled = config.enabled,
                trustLevel = resolved.trustLevel,
                systemPrompt = resolveEffectivePrompt(
                    role = role,
                    preferredLang = resolved.preferredLang,
                    globalReplyLang = globalReplyLang,
                    promptOverrides = resolved.promptOverrides,
                ),
                multiPromptTexts = if (isMultiPromptAgent(role)) {
                    entries.associate {
                        it.key to effectivePromptFor(it.key, resolved.preferredLang, globalReplyLang, resolved.promptOverrides)
                    }
                } else {
                    emptyMap()
                },
                globalReplyLang = globalReplyLang,
            ),
        )
        viewModelScope.launch {
            val perAgent = settingsRepo.getAgentEndpointConfig(role)
            _uiState.update {
                it.copy(
                    useCustomEndpoint = perAgent != null,
                    customEndpoint = perAgent?.endpoint ?: "",
                    customApiKey = perAgent?.apiKey ?: "",
                    customModel = perAgent?.selectedModel ?: "",
                    endpointLoaded = true,
                    globalEndpoint = settingsRepo.getActiveAiConfig(),
                )
            }
        }
    }

    // ── 表单动作 ──
    fun onAgentEnabledChange(value: Boolean) = update { it.copy(agentEnabled = value) }

    fun onPreferredLangChange(newLang: String) {
        val state = _uiState.value
        val role = state.role
        val globalReplyLang = masterAgent.getGlobalAgentConfig().replyLanguage
        if (isMultiPromptAgent(role)) {
            val entries = helloPromptGroups().flatMap { it.second }
            update { s ->
                s.copy(
                    preferredLang = newLang,
                    multiPromptTexts = entries.associate { entry ->
                        val keepEdited = s.multiPromptDirty.contains(entry.key)
                        entry.key to if (keepEdited) {
                            s.multiPromptTexts[entry.key].orEmpty()
                        } else {
                            effectivePromptFor(entry.key, newLang, globalReplyLang, emptyMap())
                        }
                    },
                )
            }
        } else {
            val hasOverride = !state.resolved.promptOverrides[defaultPromptKeyFor(role)].isNullOrBlank()
            update { s ->
                s.copy(
                    preferredLang = newLang,
                    systemPrompt = if (!s.promptDirty && !hasOverride) {
                        resolveEffectivePrompt(role, newLang, globalReplyLang, emptyMap())
                    } else {
                        s.systemPrompt
                    },
                )
            }
        }
    }

    fun onTemperatureChange(value: Float) = update { it.copy(temperature = (value * 100).toInt() / 100f) }

    fun onUseCustomEndpointChange(value: Boolean) = update { it.copy(useCustomEndpoint = value) }

    fun onCustomEndpointChange(value: String) = update { it.copy(customEndpoint = value) }

    fun onCustomApiKeyChange(value: String) = update { it.copy(customApiKey = value) }

    fun onCustomModelChange(value: String) = update { it.copy(customModel = value) }

    fun onTrustLevelChange(value: Int) = update { it.copy(trustLevel = value) }

    fun onDailyRecommendCountChange(value: Int) = update { it.copy(dailyRecommendCount = value) }

    fun onRecommendListSizeChange(value: Int) = update { it.copy(recommendListSize = value) }

    fun onTargetCoverageChange(value: Float) = update { it.copy(targetCoverage = (value * 100).toInt() / 100f) }

    fun onEnrichPromptModeChange(value: String) = update { it.copy(enrichPromptMode = value) }

    fun onTargetCountChange(value: Int) = update { it.copy(targetCount = value) }

    fun onAutoRenewChange(value: Boolean) = update { it.copy(autoRenew = value) }

    fun onSystemPromptChange(value: String) = update { it.copy(systemPrompt = value, promptDirty = true) }

    /** 恢复出厂默认（仍标记为脏，保存时按「与出厂一致」移除覆盖）。 */
    fun onRestoreFactoryPrompt() = update { it.copy(systemPrompt = it.factoryPrompt, promptDirty = true) }

    /** 放弃改动：文本回到出厂默认，清脏标记。 */
    fun onDiscardPromptChanges() = update { it.copy(systemPrompt = it.factoryPrompt, promptDirty = false) }

    fun onMultiPromptEntryChange(key: String, text: String) = update {
        it.copy(
            multiPromptTexts = it.multiPromptTexts + (key to text),
            multiPromptDirty = it.multiPromptDirty + key,
        )
    }

    fun onMultiPromptRestoreFactory(key: String) = update {
        it.copy(
            multiPromptTexts = it.multiPromptTexts + (key to it.multiPromptFactories[key].orEmpty()),
            multiPromptDirty = it.multiPromptDirty + key,
        )
    }

    /** 放弃改动：回到用户已保存的覆盖值；没有覆盖时回出厂默认。 */
    fun onMultiPromptRevert(key: String) = update {
        val original = it.resolved.promptOverrides[key] ?: it.multiPromptFactories[key].orEmpty()
        it.copy(
            multiPromptTexts = it.multiPromptTexts + (key to original),
            multiPromptDirty = it.multiPromptDirty - key,
        )
    }

    /**
     * 每次状态变更后重算派生值（出厂 prompt、覆盖位、占位符校验），并排入防抖保存。
     * 落库路径 [persistCurrent] 直接写 `_uiState`，不走这里，避免保存动作自己再触发保存。
     */
    private fun update(transform: (AgentConfigUiState) -> AgentConfigUiState) {
        _uiState.update { derive(transform(it)) }
        saveRequests.tryEmit(Unit)
    }

    private fun derive(s: AgentConfigUiState): AgentConfigUiState {
        val factoryPrompt = resolveEffectivePrompt(
            role = s.role,
            preferredLang = s.preferredLang,
            globalReplyLang = s.globalReplyLang,
            promptOverrides = emptyMap(),
        )
        val multiFactories = if (isMultiPromptAgent(s.role)) {
            helloPromptGroups().flatMap { it.second }.associate { entry ->
                entry.key to effectivePromptFor(entry.key, s.preferredLang, s.globalReplyLang, emptyMap())
            }
        } else {
            emptyMap()
        }
        val required = factoryPrompt.extractPlaceholders().toList()
        val check = if (s.systemPrompt.isNotBlank() && required.isNotEmpty()) {
            val present = required.filter { s.systemPrompt.contains("{{$it}}") }
            PlaceholderCheck(
                required = required,
                present = present,
                missing = required.filter { it !in present },
            )
        } else {
            null
        }
        return s.copy(
            factoryPrompt = factoryPrompt,
            multiPromptFactories = multiFactories,
            hasOverride = !s.resolved.promptOverrides[defaultPromptKeyFor(s.role)].isNullOrBlank(),
            placeholderCheck = check,
        )
    }

    // ── 保存 / 重置 ──

    /**
     * 把当前草稿落库并让 MasterAgent 立即生效。
     *
     * 与 [onSave] 的差别：不重载表单 —— 退出页面时调用，重载会打断正在编辑的输入，
     * 而且退出后根本没有 UI 需要刷新。落盘结果只回写 config 快照，供派生值（覆盖位 /
     * 占位符检查）保持正确，不改用户的草稿字段。
     */
    private suspend fun persistCurrent() {
        val s = _uiState.value
        val role = s.role
        if (role.isBlank()) return
        val cfg = s.config.snapshot()
        cfg.temperature = s.temperature
        cfg.preferredLang = s.preferredLang
        cfg.enabled = s.agentEnabled
        cfg.trustLevel = s.trustLevel
        // 旧版残留的 stepBudget 键不再使用，保存时顺手清掉。
        cfg.runtimeParams.remove("stepBudget")
        when (role) {
            "hello" -> {
                cfg.runtimeParams["dailyRecommendCount"] = s.dailyRecommendCount.toString()
                cfg.runtimeParams["recommendListSize"] = s.recommendListSize.toString()
            }

            "enrich" -> {
                cfg.runtimeParams["targetCoverage"] = s.targetCoverage.toString()
                cfg.runtimeParams["promptMode"] = s.enrichPromptMode
            }

            "radio" -> {
                cfg.runtimeParams["targetCount"] = s.targetCount.toString()
                cfg.runtimeParams["autoRenew"] = s.autoRenew.toString()
            }
        }
        if (isMultiPromptAgent(role)) {
            helloPromptGroups().flatMap { it.second }.forEach { entry ->
                val edited = s.multiPromptTexts[entry.key].orEmpty()
                // 与 UI 展示的出厂默认同源，避免「显示 zh 模板、判定却拿 global 模板」
                val factory = s.multiPromptFactories[entry.key].orEmpty()
                val sameAsFactory = factory.isNotBlank() && edited.trim() == factory.trim()
                if (edited.isBlank() || sameAsFactory) {
                    cfg.promptOverrides.remove(entry.key)
                } else {
                    cfg.promptOverrides[entry.key] = edited
                }
            }
        } else {
            val promptKey = defaultPromptKeyFor(role)
            val factory = s.factoryPrompt
            val missing = s.placeholderCheck?.missing.orEmpty()
            val sameAsFactory = factory.isNotBlank() && s.systemPrompt.trim() == factory.trim()
            when {
                s.systemPrompt.isBlank() || missing.isNotEmpty() || sameAsFactory ->
                    cfg.promptOverrides.remove(promptKey)

                else -> cfg.promptOverrides[promptKey] = s.systemPrompt
            }
        }
        masterAgent.saveAgentPolicyConfig(role, cfg)
        if (s.useCustomEndpoint && s.customEndpoint.isNotBlank()) {
            settingsRepo.saveAgentEndpointConfig(
                role,
                AiEndpointConfig(
                    endpoint = s.customEndpoint.trim(),
                    apiKey = s.customApiKey,
                    selectedModel = s.customModel.trim(),
                    isConfigured = s.customEndpoint.isNotBlank() && s.customApiKey.isNotBlank(),
                ),
            )
        } else {
            settingsRepo.saveAgentEndpointConfig(role, null)
        }
        masterAgent.updateAiConfig()
        // 只回写快照与脏标记：派生值（覆盖位 / 出厂模板 / 占位符检查）会由 derive 重算，
        // 但 systemPrompt / multiPromptTexts 等草稿原样保留。
        _uiState.update { derive(it.copy(config = cfg, promptDirty = false, multiPromptDirty = emptySet())) }
    }

    /**
     * 退出配置页时由 UI 调用：落库并生效。重复调用幂等（写同一份草稿）。
     *
     * 用独立 scope 而非 [viewModelScope]：Navigation3 移除页面 entry 时会清理 ViewModel
     * 并取消其 scope，退出瞬间发起的保存会被一起取消，最后一批改动就丢了。
     */
    private val exitScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun onExit() {
        exitScope.launch { persistCurrent() }
    }

    /** 显式保存（底部按钮已移除；保留给可能的外部调用 / 兼容）。 */
    fun onSave() {
        viewModelScope.launch {
            persistCurrent()
            onRoleChanged(_uiState.value.role)
        }
    }

    fun onReset() {
        val role = _uiState.value.role
        val original = masterAgent.getAgentPolicyConfig(role)
        val cfg = AgentPolicyConfig()
        cfg.temperature = null // 回落默认
        cfg.runtimeParams.clear()
        cfg.promptOverrides.clear()
        cfg.preferredLang = "global"
        // 保持 trustLevel / alwaysAllow 不变（那是权限组，不属于"行为参数"）
        cfg.trustLevel = original.trustLevel
        cfg.alwaysAllow.addAll(original.alwaysAllow)
        viewModelScope.launch {
            masterAgent.saveAgentPolicyConfig(role, cfg)
            settingsRepo.saveAgentEndpointConfig(role, null)
            masterAgent.updateAiConfig()
            onRoleChanged(role)
        }
    }
}
