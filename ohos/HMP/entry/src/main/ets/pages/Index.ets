import { hilog } from '@kit.PerformanceAnalysisKit';
import { common } from '@kit.AbilityKit';
import { i18n } from '@kit.LocalizationKit';
import { picker, fileIo as fs, fileUri } from '@kit.CoreFileKit';
import { BusinessError } from '@kit.BasicServicesKit';
import testNapi from 'libentry.so';
import { Compose, ArkUIViewController } from '@cpf-kmp-cmp/compose';
import { importMusicFiles, copyUriToSandbox, ensureDir, MUSIC_SUFFIX_FILTERS, ImportStats } from '../util/MusicImport';

const DOMAIN = 0x0000;

/**
 * Phase 2 数据层验证页：证明方案 ⑤'（Room runtime 源码移植 + 复用 Room 生成代码）
 * 在 ohos 上**运行期**真的可用 —— 编译通过不等于行为正确。
 *
 * P3-5 加「导入音乐」按钮：picker 多选 → 拷进沙箱 `filesDir/music/` →
 * `hmpScanLibrary` 走真实扫描链路 → 结果串回显（含带标签入库摘要）。
 *
 * `context.filesDir` 是应用沙箱内的可写目录。ohos 没有「默认目录」可猜，
 * 必须由应用层传进来（Kotlin 侧的 `OhosDatabasePath` 就是接这个）。
 */
@Entry
@Component
struct Index {
  @State message: string = 'running db self-test...';
  private composeController: ArkUIViewController = testNapi.hmpComposeDemo() as ArkUIViewController;
  @State importMessage: string = '导入：选择音乐文件后走 picker → 沙箱 → 扫描';

  aboutToAppear(): void {
    try {
      hilog.info(DOMAIN, 'HmpNative', 'DIAG ctrl type=%{public}s getId=%{public}s backend=%{public}s',
        typeof this.composeController,
        String(typeof (this.composeController as object)['getId']),
        String(typeof (this.composeController as object)['getRenderBackendId']));
      const ctx = getContext(this) as common.UIAbilityContext;
      const tzId = i18n.getTimeZone().getID();
      const lang = i18n.getSystemLanguage();
      const startResult = testNapi.hmpStart(ctx.filesDir, tzId, lang);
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

      // P5-1：AVPlayer 最小自测，用刚导入的 tagged.mp3 验证 K/N → NDK libavplayer.so 直连。
      let playbackResult: string = 'playbackSelfTest: SKIP';
      try {
        const savedPath: string = `${ctx.filesDir}/music/Beyond - 喜欢你.mp3`;
        playbackResult = testNapi.hmpPlaybackSelfTest(savedPath);
      } catch (e) {
        playbackResult = `playbackSelfTest: FAIL ${JSON.stringify(e)}`;
      }
      hilog.info(DOMAIN, 'HmpNative', 'playbackSelfTest: %{public}s', playbackResult);

      // P5-2：PlaybackController 引擎自测（从 Room 取真实曲目 → playWith → 进度递增）
      let ctrlResult: string = 'ctrlSelfTest: SKIP';
      try {
        ctrlResult = testNapi.hmpPlaybackControllerSelfTest();
      } catch (e) {
        ctrlResult = `ctrlSelfTest: FAIL ${JSON.stringify(e)}`;
      }
      hilog.info(DOMAIN, 'HmpNative', 'ctrlSelfTest: %{public}s', ctrlResult);

      this.message = startResult + '\n' + dbResult + '\n' + daoResult + '\n' + tzResult + '\n' + huksResult +
        '\n' + platformResult + '\n' + scanResult + '\n' + importResult + '\n' + playbackResult;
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
  }

  private async pickAndScan(): Promise<void> {
    try {
      const ctx = getContext(this) as common.UIAbilityContext;
      const opt = new picker.DocumentSelectOptions();
      opt.maxSelectNumber = 50;
      opt.fileSuffixFilters = MUSIC_SUFFIX_FILTERS;
      const uris: Array<string> = await new picker.DocumentViewPicker(ctx).select(opt);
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
      // Phase 5 demo：真实 Compose UI（Skia 渲染由 @cpf-kmp-cmp/compose 提供）
      Stack() {
        Compose({
          controller: this.composeController,
          libraryName: 'hmpmain',
          onBackPressed: () => false
        })
          .width('100%')
          .height('100%')
      }
      .width('100%')
      .layoutWeight(1)

      // 自测逻辑仍在 aboutToAppear 里跑（hilog 输出），界面交给 Compose。
    }
    .width('100%')
    .height('100%')
  }
}
