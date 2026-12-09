import { hilog } from '@kit.PerformanceAnalysisKit';
import { common } from '@kit.AbilityKit';
import { i18n } from '@kit.LocalizationKit';
import { picker, fileUri } from '@kit.CoreFileKit';
import { BusinessError } from '@kit.BasicServicesKit';
import testNapi from 'libentry.so';
import { Compose, ArkUIViewController } from '@cpf-kmp-cmp/compose';
import {
  importMusicFiles,
  importMusicFilesAsync,
  copyUriToSandbox,
  ensureDir,
  ImportStats
} from '../util/MusicImport';
import {
  FIELD_SEP,
  joinFields,
  pickImageToSandbox,
  pickBackupFileToSandbox,
  shareFile,
  shareText
} from '../util/RequestUtil';

const DOMAIN = 0x0000;

/**
 * 宿主页：把 shared-ui 的真实 `AppRoot` 挂上屏 + 轮询 Kotlin 侧的平台请求。
 *
 * **启动顺序是硬约束**（Phase 5 补齐）：
 *   ① `hmpStart(filesDir, tzId, lang)` —— 注入沙箱目录与时区 / 语言（`OhosAppPaths` /
 *      `OhosPlatformContext`，两者都是 fail-fast）；
 *   ② `hmpComposeDemo()` —— 装 Koin（`ohosUiModule` + `OhosPlaybackDeps`）并建 Compose 控制器。
 * 早先 `hmpComposeDemo()` 写在字段初始化器里（早于 `aboutToAppear`），能跑通只是因为
 * Compose 实际组合发生在 `build` 阶段 —— 一旦顺序变化就会在 `OhosAppPaths.require()` 处崩。
 */
@Entry
@Component
struct Index {
  @State message: string = 'running db self-test...';
  private composeController: ArkUIViewController | null = null;
  @State importMessage: string = '导入：选择音乐文件后走 picker → 沙箱 → 扫描';
  private requestPollTimer: number = -1;

  aboutToAppear(): void {
    try {
      const ctx = getContext(this) as common.UIAbilityContext;
      const tzId = i18n.getTimeZone().getID();
      const lang = i18n.getSystemLanguage();

      // ① 先注入平台上下文
      const startResult = testNapi.hmpStart(ctx.filesDir, tzId, lang);
      // ② 再装 Koin + 建 Compose 控制器（依赖已注入）
      this.composeController = testNapi.hmpComposeDemo() as ArkUIViewController;

      const dbResult = testNapi.dbSelfTest(ctx.filesDir);
      const daoResult = testNapi.daoSelfTest(ctx.filesDir);
      const tzResult = testNapi.probeTimezone();
      const huksResult = testNapi.probeHuks();
      const platformResult = testNapi.platformSelfTest();
      const scanResult = testNapi.scanSelfTest();

      // P3-5 装机自测：把 P3-4 合成样本经真实导入 util 拷进 music/ 再扫描，
      // 让日志能证明「拷贝 → 扫描 → 带标签入库」全链路（picker 交互仍需手动点按钮）。
      let importResult: string = 'importSelfTest: SKIP';
      try {
        const musicDir: string = `${ctx.filesDir}/music`;
        ensureDir(musicDir);
        const srcUri: string = fileUri.getUriFromPath(`${ctx.filesDir}/p3-samples/tagged.mp3`);
        const saved: string = copyUriToSandbox(srcUri, musicDir);
        const libScan: string = testNapi.hmpScanLibrary();
        importResult = `importSelfTest: saved=${saved.length > 0} ${libScan}`;
      } catch (e) {
        importResult = `importSelfTest: FAIL ${JSON.stringify(e)}`;
      }

      // 播放链路自测不放在启动时（会触发自动播放）；导出函数保留供手动装机验证。
      // 装机验收时临时取消下面几行注释（不能启动就跑：会真的开始播放 / 改收藏状态）：
      //   hilog.info(DOMAIN, 'HmpNative', 'ctrlSelfTest: %{public}s', testNapi.hmpPlaybackControllerSelfTest());
      //   hilog.info(DOMAIN, 'HmpNative', 'avSessionSelfTest: %{public}s', testNapi.hmpAvSessionSelfTest());
      //   hilog.info(DOMAIN, 'HmpNative', 'bridgeSelfTest: %{public}s', testNapi.hmpPlatformBridgeSelfTest());

      this.message = startResult + '\n' + dbResult + '\n' + daoResult + '\n' + tzResult + '\n' + huksResult +
        '\n' + platformResult + '\n' + scanResult + '\n' + importResult;
      hilog.info(DOMAIN, 'HmpNative', 'hmpStart: %{public}s', startResult);
      hilog.info(DOMAIN, 'HmpNative', 'dbSelfTest: %{public}s', dbResult);
      hilog.info(DOMAIN, 'HmpNative', 'daoSelfTest: %{public}s', daoResult);
      hilog.info(DOMAIN, 'HmpNative', 'probeTimezone: %{public}s', tzResult);
      hilog.info(DOMAIN, 'HmpNative', 'probeHuks: %{public}s', huksResult);
      hilog.info(DOMAIN, 'HmpNative', 'platformSelfTest: %{public}s', platformResult);
      hilog.info(DOMAIN, 'HmpNative', 'scanSelfTest: %{public}s', scanResult);
      hilog.info(DOMAIN, 'HmpNative', 'importResult: %{public}s', importResult);
    } catch (e) {
      this.message = 'failed: ' + JSON.stringify(e);
      hilog.error(DOMAIN, 'HmpNative', 'failed: %{public}s', this.message);
    }

    // 通用请求桥：Kotlin 侧入队（分享 / 选图 / 备份 / 导入），这里轮询执行。
    this.requestPollTimer = setInterval(() => {
      this.pollRequest();
    }, 150);
  }

  aboutToDisappear(): void {
    if (this.requestPollTimer >= 0) {
      clearInterval(this.requestPollTimer);
      this.requestPollTimer = -1;
    }
  }

  /** 拾取一笔待处理请求。串格式 `TYPE|TOKEN|field1<SOH>field2...`（只切前两个 `|`）。 */
  private pollRequest(): void {
    let raw: string = '';
    try {
      raw = testNapi.hmpTakeRequest();
    } catch (e) {
      return;
    }
    if (raw.length === 0) {
      return;
    }
    const first: number = raw.indexOf('|');
    const second: number = raw.indexOf('|', first + 1);
    if (first < 0 || second < 0) {
      hilog.error(DOMAIN, 'HmpNative', 'bad request raw=%{public}s', raw);
      return;
    }
    const type: string = raw.substring(0, first);
    const token: string = raw.substring(first + 1, second);
    const fieldsStr: string = raw.substring(second + 1);
    const fields: string[] = fieldsStr.length > 0 ? fieldsStr.split(FIELD_SEP) : [];
    hilog.info(DOMAIN, 'HmpNative', 'request type=%{public}s token=%{public}s n=%{public}d', type, token, fields.length);
    this.handleRequest(type, token, fields);
  }

  /** 按类型执行平台副作用；**任何分支都必须回填**（否则 Kotlin 侧在途请求永不清，队列卡死）。 */
  private async handleRequest(type: string, token: string, fields: string[]): Promise<void> {
    const ctx = getContext(this) as common.UIAbilityContext;
    let result: string[] = [];
    try {
      switch (type) {
        case 'PICK_MUSIC_FILES': {
          // 音频多选：AudioViewPicker（DocumentViewPicker 的 maxSelectNumber 在移动端无效）。
          // 上限从 50 提到 200：导入本身已异步，不再因为卡顿而强迫用户分批。
          try {
            const opt = new picker.AudioSelectOptions();
            opt.maxSelectNumber = 200;
            const uris: Array<string> = await new picker.AudioViewPicker(ctx).select(opt);
            hilog.info(DOMAIN, 'HmpNative', 'pickMusic selected=%{public}d', uris.length);
            if (uris.length === 0) {
              // 用户取消也必须回填终态，否则 Kotlin 侧在途请求卡死、进度条一直转。
              this.postImportResult(token, 0, 0, 0, 0, [], []);
              return;
            }
            // 异步拷贝 + 逐文件进度上报（同步版会冻住 UI）；扫描由 Kotlin 侧 ViewModel 触发。
            const stats: ImportStats = await importMusicFilesAsync(ctx.filesDir, uris,
              (done: number, total: number) => {
                this.postImportProgress(token, done, total);
              });
            hilog.info(DOMAIN, 'HmpNative', 'pickMusic copied=%{public}d skipped=%{public}d failed=%{public}d',
              stats.copied, stats.skipped, stats.failed);
            // 失败原因截断到前 5 条，避免 UI 溢出；失败不能静默。
            this.postImportResult(token, stats.selected, stats.copied, stats.skipped, stats.failed,
              stats.paths, stats.errors.slice(0, 5));
          } catch (e) {
            hilog.error(DOMAIN, 'HmpNative', 'pickMusic failed: %{public}s', JSON.stringify(e));
            this.postImportResult(token, 0, 0, 0, 0, [], [JSON.stringify(e)]);
          }
          return;
        }
        case 'PICK_IMAGE':
        case 'PICK_COVER_IMAGE': {
          const path: string = await pickImageToSandbox(`${ctx.filesDir}/images`);
          result = path.length > 0 ? [path] : [];
          break;
        }
        case 'OPEN_BACKUP_FILE': {
          const path: string = await pickBackupFileToSandbox(ctx, `${ctx.filesDir}/backups`);
          result = path.length > 0 ? [path] : [];
          break;
        }
        case 'SHARE_MUSIC': {
          // fields = [filePath, title, artist, album]
          const filePath: string = fields.length > 0 ? fields[0] : '';
          const title: string = fields.length > 1 ? fields[1] : '';
          await shareFile(ctx, filePath, 'audio/mpeg', title);
          break;
        }
        case 'SHARE_TEXT': {
          // fields = [subject, text]
          await shareText(ctx, fields.length > 0 ? fields[0] : '', fields.length > 1 ? fields[1] : '');
          break;
        }
        case 'SHARE_FILE': {
          // fields = [filePath, mimeType, chooserTitle]
          await shareFile(ctx, fields.length > 0 ? fields[0] : '', fields.length > 1 ? fields[1] : '',
            fields.length > 2 ? fields[2] : '');
          break;
        }
        default: {
          hilog.warn(DOMAIN, 'HmpNative', 'unknown request type=%{public}s', type);
          break;
        }
      }
    } catch (e) {
      hilog.error(DOMAIN, 'HmpNative', 'request failed type=%{public}s err=%{public}s', type, JSON.stringify(e));
    }
    this.postResult(token, result);
  }

  private postResult(token: string, fields: string[]): void {
    try {
      const diag: string = testNapi.hmpPostRequest(token, joinFields(fields));
      hilog.info(DOMAIN, 'HmpNative', 'requestBack token=%{public}s %{public}s', token, diag);
    } catch (e) {
      hilog.error(DOMAIN, 'HmpNative', 'requestBack failed token=%{public}s err=%{public}s', token, JSON.stringify(e));
    }
  }

  /** 导入进度上报（不结束在途请求，可多次）。 */
  private postImportProgress(token: string, done: number, total: number): void {
    try {
      testNapi.hmpPostImportProgress(token, done, total);
    } catch (e) {
      hilog.error(DOMAIN, 'HmpNative', 'importProgress failed token=%{public}s err=%{public}s', token, JSON.stringify(e));
    }
  }

  /** 导入终态回填（统计 + 路径 + 失败原因），并结束在途请求。 */
  private postImportResult(token: string, selected: number, copied: number, skipped: number, failed: number,
    paths: string[], errors: string[]): void {
    try {
      const diag: string = testNapi.hmpPostImportResult(token, selected, copied, skipped, failed,
        joinFields(paths), joinFields(errors));
      hilog.info(DOMAIN, 'HmpNative', 'importBack token=%{public}s %{public}s', token, diag);
    } catch (e) {
      hilog.error(DOMAIN, 'HmpNative', 'importBack failed token=%{public}s err=%{public}s', token, JSON.stringify(e));
    }
  }

  /** 手动导入入口（装机验证用；Compose 全屏后无 UI 按钮，保留供临时验证）。 */
  private async pickAndScan(): Promise<void> {
    try {
      const ctx = getContext(this) as common.UIAbilityContext;
      const opt = new picker.AudioSelectOptions();
      opt.maxSelectNumber = 50;
      const uris: Array<string> = await new picker.AudioViewPicker(ctx).select(opt);
      if (uris.length === 0) {
        this.importMessage = '用户取消选择';
        return;
      }

      const stats: ImportStats = importMusicFiles(ctx.filesDir, uris);
      const scanResult: string = testNapi.hmpScanLibrary();
      this.importMessage =
        `发现=${stats.selected} 拷贝=${stats.copied} 跳过=${stats.skipped} 失败=${stats.failed}\n` +
        `扫描: ${scanResult}` +
        (stats.errors.length > 0 ? `\n错误: ${stats.errors.join(' | ')}` : '');
      hilog.info(DOMAIN, 'HmpNative', 'importMusic: %{public}s', this.importMessage);
    } catch (e) {
      const err = e as BusinessError;
      this.importMessage = `导入失败: code=${err.code} ${err.message}`;
      hilog.error(DOMAIN, 'HmpNative', 'importMusic failed: %{public}s', this.importMessage);
    }
  }

  build() {
    Column({ space: 12 }) {
      // Phase 5：真实 Compose UI（Skia 渲染由 @cpf-kmp-cmp/compose 提供）。
      // 控制器在 aboutToAppear 里 hmpStart 之后才创建，这里按非空条件渲染。
      if (this.composeController !== null) {
        Stack() {
          Compose({
            controller: this.composeController as ArkUIViewController,
            libraryName: 'hmpmain',
            onBackPressed: () => false
          })
            .width('100%')
            .height('100%')
        }
        .width('100%')
        .layoutWeight(1)
      }

      // 自测逻辑仍在 aboutToAppear 里跑（hilog 输出），界面交给 Compose。
    }
    .width('100%')
    .height('100%')
  }
}
