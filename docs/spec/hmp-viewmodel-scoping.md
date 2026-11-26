# HMP ViewModel 作用域规范

> **状态**：新建（2026-11-25）｜**归属**：UI 层通用规范｜**生效范围**：`shared-ui/src/commonMain` 下所有 ViewModel 及其取用点
> **关系**：本文是「VM 该绑哪个 owner、数据该放哪一层」的判据真源。`check-udf.py` 的 `vm-scope` 规则是它的机械守卫；UDF 单向数据流形态仍由 `check-udf.py` 其余规则约束。
> **路径约定**：下文代码路径均相对仓库根目录。

---

## 0. 一句话判据

> **VM 的作用域由状态的生命周期归属决定；数据靠"可自恢复的数据源"存活，不靠提升作用域回避回收。**

两条独立的事，不要混为一谈：
- **作用域**（绑 app owner 还是 entry owner）回答"这份状态离开页面后该不该活着"；
- **数据源**（活流 / 一次性查询）回答"VM 被重建后数据能不能自己回来"。

过去的事故（Gallery / 歌单详情暂停后空页）根因是第二条的缺失，却误用第一条去治——把 VM 提到应用级虽然能压住症状，但让页面级状态跨屏常驻，违背 UDF 拆分初衷。本规范把两者分开定义。

## 1. 两层作用域

| 层 | 取用方式 | owner | 状态归属判据 |
|---|---|---|---|
| **应用级** | `activityViewModel()` | `LocalAppViewModelStoreOwner`（三端平台壳提供） | 满足任一：① 被 2+ 页面/宿主消费；② 承载用户持久数据或全局运行态（曲库 / 歌单 / 主题 / 播放 / 设置 / Agent）；③ 常驻页（pager 四页 + 播放页，见下） |
| **页面级** | `koinViewModel()` | NavDisplay entry owner | 全部满足：① 状态只在本次进入期间有意义（表单 / 确认 / 选中 / 编辑 / 筛选）；② 若含数据，数据可自恢复（见 §2） |

**常驻页的 VM 属于应用级**（本项目明确口径）：包括 pager 中的四个 Tab 页（Home / Gallery / List / User）与播放页。它们出栈不销毁、状态需跨切页保留，数据 VM 一律 `activityViewModel()`。

常驻页里的**非页面数据 VM** 不受此约束：例如 ListScreen 的 `PlaylistEditorViewModel`（新建/编辑歌单弹窗的表单草稿）仍是 `koinViewModel()` —— 弹窗关闭即弃是正确语义；PlayerScreen 内嵌的 `SongDetailViewModel(key="player-info")` 用 koin + key 与独立详情页实例隔离，因为它是"跟随当前曲目的临时视图"，语义不同。

## 2. 数据自恢复铁律

页面级 VM 若承载数据，数据源必须满足其一：

| 形态 | 例子 | 重建后行为 |
|---|---|---|
| Room / Repository 活流 + `stateIn(WhileSubscribed(5000))` | Gallery 的 `observeAllMusic` | 重订阅立刻拿到当前值 |
| app 级单例 StateFlow 投影 | RecommendList 的 `masterAgent.dailyRecommendList` | 同上；`source` 作为参数传入动作，不留 VM |
| `init` 无条件自加载 | Backup 的 `loadLocalBackups()` | 构造即加载，不依赖 Screen 触发 |
| 参数驱动一次性查询 + **effect key 带 VM 实例** | AlbumScreen / SongDetailScreen / PlaylistScreen | VM 换实例时 effect 重跑，重新加载（见 §2.1） |

**禁止的形态**：参数驱动的一次性加载，但 `LaunchedEffect` 的 key **只有参数、没有 VM 实例**。原因：`koinViewModel()` 每次从当前 entry store 取实例，owner 变化会换出新 VM；此时参数没变 → effect 不重跑 → 新 VM 停在空初值 → 页面空掉。这是本项目反复踩过的坑。

`SharedFlow` 事件（Effect）不走 `stateIn`；可空 StateFlow + `clearXxx` 是伪事件，按 `check-udf.py` 的 R5 提示整改。

### 2.1 参数驱动加载的正确写法

当数据无法改成活流（DAO 只有 suspend 查询）时，用这个模板让页面级 VM 自恢复：

```kotlin
@Composable
fun XxxScreen(vm: XxxViewModel = koinViewModel()) {
    // key 必须含 vm 本身：owner 变化 → VM 换新实例 → effect 重跑 → 重新加载
    LaunchedEffect(routeParam, vm) {
        vm.load(routeParam)
    }
}
```

- **为什么 key 加 VM 有效**：ViewModel 未重写 `equals`，按引用比较，owner 不变时实例稳定、effect 不会反复重跑；owner 一变实例就换，effect 随之重启。
- **配合要求**：VM 的加载方法内部必须 `job?.cancel()` 取消上一次查询/订阅（如 `detailJob` / `currentPlaylistJob`），避免 effect 重启后并发写状态。
- **实测依据**：此写法在 Album / Artist / SongDetail / PlaylistScreen 四页经实机验证（播放/暂停 + 切页返回不空页）。
- `check-udf.py` 的 R6 会对这类 `LaunchedEffect(参数) { loadXxx }` 出提示，命中时按本节核对 key 是否带 VM。

## 3. SharingStarted 约定

kotlinx.coroutines 的 `WhileSubscribed(stopTimeoutMillis, replayExpirationMillis)` 中，`replayExpirationMillis` **默认 `Long.MAX_VALUE`（缓存永不过期）**——取消订阅后 StateFlow 保留最后的值。不要误以为 5000ms 会把值清空：只有显式设 `replayExpirationMillis = 0` 才会重置为 initialValue。

| 场景 | 策略 |
|---|---|
| app 级常驻流（配 application scope） | `SharingStarted.Eagerly` |
| UI 绑定的活流 | `SharingStarted.WhileSubscribed(5000)`，保留缓存值 |
| 导航参数驱动 | 参数不进 StateFlow 初值；由 Screen 传入动作，或作为 Flow 变换的输入 |

## 4. 判定树

```
一个 VM 该绑谁？
├─ 状态离开页面后还要活吗？（跨屏共享 / 用户持久数据 / 全局运行态）
│   └─ 是 → 应用级 activityViewModel()
└─ 否 → 数据能从活流自恢复吗？（Room 活流 / app 级 StateFlow / init 自加载）
    ├─ 是 → 页面级 koinViewModel()
    └─ 否 → 先改造成可自恢复数据源；改不了才提升为应用级并在注释写明理由
```

## 5. 当前 VM 归类（31 个）

### 5.1 应用级（9，`check-udf.py` 的 `APP_SCOPED_VMS`）

- 全局/跨屏：AppRoot、Theme、Dialog、Settings、Playlist、Player、UserUsageData
  （原 `RecommendationViewModel` 已拆分删除：折线数据并入 `UserUsageDataViewModel`，启动 AI 补全的入口删除——该能力已全托管给 `MasterAgent.initialize()`，见 §7）
  （原 `DialogManager` 单例及其空壳 `DialogManagerViewModel` 已删除，全局 toast/导航/分享事件总线并入 `DialogViewModel`）
- 常驻 Tab 页数据承载：Gallery、Home
- 原参数驱动过渡项（ArtistAlbum / SongDetail / PlaylistScreen）已按 §2.1 回归页面级（2026-11-26 实机验证通过）

### 5.2 页面级 · 安全（22）

- 纯交互态：PlaylistManage、PlaylistEditor、EditMusicTags、AgentConfig
- 自恢复流：RecommendList、LyricsSettings、LyricsSettingsPage、AudioEffect、LibrarySettings
- app 级投影（重建即重订阅）：RadioConsole、HelloCards、Chat、AgentMonitor、AiSettings、AuditLog
- 一次性查询 + `init` 自加载：Search、Backup、ProfileSettings、Intro
- 参数驱动一次性查询 + effect key 带 VM（§2.1）：ArtistAlbum、SongDetail、PlaylistScreen

## 6. 待迁移清单（按优先级）

| 优先级 | VM | 现状 | 目标 | 动作 |
|---|---|---|---|---|
| P0 | Gallery / Home | 已应用级 | 保持 | 无（已实机验证） |
| P0 | RecommendList | 已改 koin + 活流自恢复 | 保持 | 无 |
| P0 | ArtistAlbum / SongDetail / PlaylistScreen | 已回归页面级 + effect key 带 VM | 保持 | 无（2026-11-26 实机验证：播放/暂停 + 切页返回不空页） |
| P0 | autoBatchProcess 僵尸开关 | 已全量移除 | 完成 | 2026-11-26 从 domain 接口 / 三端实现 / 备份快照 / 测试中删除；AI 富化统一由 `MasterAgent.initialize()` 按 `health.canEnrich` 决定 |

## 7. 反例（写新 VM 前对照）

- ❌ 页面级 VM 用 `LaunchedEffect(id) { load(id) }` + `MutableStateFlow` 存结果，无活流——entry 回收后永久空页。
- ❌ 为了"不丢数据"把所有页面 VM 都提到应用级——交互态跨屏残留，违背 UDF。
- ❌ 以为 `WhileSubscribed(5000)` 会清空缓存值——默认不会，见 §3。
- ❌ 用可空 StateFlow + `clearXxx()` 当一次性事件——用 `SharedFlow` Effect。
- ❌ 在 UI 层（Screen / Activity / 引导页）手动调 `masterAgent.startEnrich()`——AI 富化已全托管给 `MasterAgent.initialize()`（启动即按 `health.canEnrich` 幂等启动），手动再调会重复触发。曾存在的 `RecommendationViewModel.startAutoProcess` / `autoBatchProcess` UI 入口均属此类，已删除。
