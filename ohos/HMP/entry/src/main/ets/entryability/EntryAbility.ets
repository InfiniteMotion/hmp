import { AbilityConstant, ConfigurationConstant, UIAbility, Want, wantAgent } from '@kit.AbilityKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { window } from '@kit.ArkUI';
import { backgroundTaskManager } from '@kit.BackgroundTasksKit';

const DOMAIN = 0x0000;

/**
 * 壳 Ability（对标 iOS 的 AppDelegate / SceneDelegate 职责）。
 *
 * 补齐两块（Phase 5 补齐）：
 * 1. **沉浸式**：`shared-ui` 的 `rememberStatusBarsController()` 在 ohos 返回 null（"由 ArkTS 壳管理"），
 *    这里才是真正管的地方 —— 全屏布局 + 透明系统栏。
 * 2. **后台播放**：AVSession 通知栏 / 锁屏控制的前提是退后台后进程不被挂起，
 *    需要 `module.json5` 的 `backgroundModes: ["audioPlayback"]` + `KEEP_BACKGROUND_RUNNING` 权限
 *    以及这里的长时任务申请（`startBackgroundRunning`）。
 *    ⚠ 未播放时申请会被系统取消（`SYSTEM_CANCEL_AUDIO_PLAYBACK_NOT_RUNNING`），所以失败只记日志。
 */
export default class EntryAbility extends UIAbility {
  onCreate(want: Want, launchParam: AbilityConstant.LaunchParam): void {
    hilog.info(DOMAIN, 'testTag', '%{public}s', 'Ability onCreate');
  }

  onDestroy(): void {
    hilog.info(DOMAIN, 'testTag', '%{public}s', 'Ability onDestroy');
    this.stopBackgroundTask();
  }

  onWindowStageCreate(windowStage: window.WindowStage): void {
    hilog.info(DOMAIN, 'testTag', '%{public}s', 'Ability onWindowStageCreate');

    windowStage.loadContent('pages/Index', (err) => {
      if (err.code) {
        hilog.error(DOMAIN, 'testTag', 'Failed to load the content. Cause: %{public}s', JSON.stringify(err));
        return;
      }
      hilog.info(DOMAIN, 'testTag', 'Succeeded in loading the content.');
    });

    try {
      this.context.getApplicationContext().setColorMode(ConfigurationConstant.ColorMode.COLOR_MODE_NOT_SET);
    } catch (err) {
      hilog.error(DOMAIN, 'testTag', 'Failed to set colorMode. Cause: %{public}s', JSON.stringify(err));
    }

    this.applyImmersive();
  }

  onWindowStageDestroy(): void {
    hilog.info(DOMAIN, 'testTag', '%{public}s', 'Ability onWindowStageDestroy');
  }

  onForeground(): void {
    hilog.info(DOMAIN, 'testTag', '%{public}s', 'Ability onForeground');
    this.stopBackgroundTask();
  }

  onBackground(): void {
    hilog.info(DOMAIN, 'testTag', '%{public}s', 'Ability onBackground');
    this.startBackgroundTask();
  }

  /** 全屏布局 + 透明系统栏（Compose 侧不自行扣 inset，见 `PlatformBottomBar.ohos.kt`）。 */
  private applyImmersive(): void {
    window.getLastWindow(this.context).then((win: window.Window) => {
      win.setWindowLayoutFullScreen(true).then(() => {
        win.setWindowSystemBarProperties({
          statusBarColor: '#00000000',
          navigationBarColor: '#00000000',
          statusBarContentColor: '#FFFFFF'
        }).catch((e: Error) => {
          hilog.warn(DOMAIN, 'testTag', 'setWindowSystemBarProperties failed: %{public}s', e.message);
        });
      }).catch((e: Error) => {
        hilog.warn(DOMAIN, 'testTag', 'setWindowLayoutFullScreen failed: %{public}s', e.message);
      });
    }).catch((e: Error) => {
      hilog.warn(DOMAIN, 'testTag', 'getLastWindow failed: %{public}s', e.message);
    });
  }

  /** 申请音频播放长时任务（AVSession 已连接，通知由 AVSession 负责）。 */
  private async startBackgroundTask(): Promise<void> {
    try {
      const info: wantAgent.WantAgentInfo = {
        wants: [{
          bundleName: 'com.hearablemusic.hmp',
          abilityName: 'EntryAbility'
        }],
        operationType: wantAgent.OperationType.START_ABILITY,
        requestCode: 0,
        wantAgentFlags: [wantAgent.WantAgentFlags.UPDATE_PRESENT_FLAG]
      };
      const agent = await wantAgent.getWantAgent(info);
      await backgroundTaskManager.startBackgroundRunning(
        this.context,
        backgroundTaskManager.BackgroundMode.AUDIO_PLAYBACK,
        agent
      );
      hilog.info(DOMAIN, 'testTag', 'background audio task started');
    } catch (e) {
      // 未播放时系统会拒绝（NOT_RUNNING）—— 正常情况，只记日志。
      hilog.warn(DOMAIN, 'testTag', 'startBackgroundRunning failed: %{public}s', JSON.stringify(e));
    }
  }

  private stopBackgroundTask(): void {
    backgroundTaskManager.stopBackgroundRunning(this.context).catch((e: Error) => {
      hilog.warn(DOMAIN, 'testTag', 'stopBackgroundRunning failed: %{public}s', e.message);
    });
  }
}
