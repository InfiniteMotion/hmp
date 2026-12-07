import { hilog } from '@kit.PerformanceAnalysisKit';
import { common } from '@kit.AbilityKit';
import { i18n } from '@kit.LocalizationKit';
import { picker, fileIo as fs, fileUri } from '@kit.CoreFileKit';
import { BusinessError } from '@kit.BasicServicesKit';
import testNapi from 'libentry.so';
import { Compose, ArkUIViewController } from '@cpf-kmp-cmp/compose';
import { importMusicFiles, copyUriToSandbox, ensureDir, ImportStats } from '../util/MusicImport';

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
  private pickPollTimer: number = -1;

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

      // 播放链路自测不放在启动时（会触发自动播放）；导出函数保留供手动装机验证。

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

    // P5 修复：设置页「添加音乐文件」入口的跨语言桥。
    // Kotlin 侧 pickMusicFiles 把回调存进 Bridge，这里定时拾取并弹系统 picker。
    this.pickPollTimer = setInterval(() => { this.pollPickMusicRequest(); }, 150);

  }

  aboutToDisappear(): void {
    if (this.pickPollTimer >= 0) {
      clearInterval(this.pickPollTimer);
      this.pickPollTimer = -1;
    }
  }

  /** 拾取 Compose 设置页发起的导入请求（token 非空=有请求）。 */
  private pollPickMusicRequest(): void {
    let token: string = '';
    try {
      token = testNapi.hmpTakePickMusicRequest();
    } catch (e) {
      return;
    }
    if (token.length === 0) {
      return;
    }
    hilog.info(DOMAIN, 'HmpNative', 'pickMusicRequest picked token=%{public}s', token);
    this.runComposeImport(token);
  }

  /** 系统 picker → 拷进沙箱 → 回填路径给 Kotlin（触发增量扫描）。 */
  private async runComposeImport(token: string): Promise<void> {
    try {
      const ctx = getContext(this) as common.UIAbilityContext;
      // 用 AudioViewPicker（非 DocumentViewPicker）：后者在移动端 maxSelectNumber 无效，
      // 只能单选；AudioSelectOptions.maxSelectNumber 才是音频多选的正解（API 12+）。
      const opt = new picker.AudioSelectOptions();
      opt.maxSelectNumber = 50;
      const uris: Array<string> = await new picker.AudioViewPicker(ctx).select(opt);
      hilog.info(DOMAIN, 'HmpNative', 'composeImport selected=%{public}d maxSelect=%{public}d', uris.length, opt.maxSelectNumber);
      if (uris.length === 0) {
        testNapi.hmpPickMusicFilesResult(token, '');
        return;
      }
      // 对齐 iOS：ArkTS 只负责「多选 → 拷进沙箱 → 回传路径」。
      // 扫描由 Kotlin 侧 LibrarySettingsViewModel.onMusicFilesPicked 触发增量扫描，
      // 这里不重复调 hmpScanLibrary（否则同一次导入扫两遍）。
      const stats: ImportStats = importMusicFiles(ctx.filesDir, uris);
      hilog.info(DOMAIN, 'HmpNative', 'composeImport: copied=%{public}d skipped=%{public}d failed=%{public}d',
        stats.copied, stats.skipped, stats.failed);
      const pickDiag: string = testNapi.hmpPickMusicFilesResult(token, stats.paths.join('\n'));
      hilog.info(DOMAIN, 'HmpNative', 'pickResultBack: %{public}s', pickDiag);
    } catch (e) {
      hilog.error(DOMAIN, 'HmpNative', 'composeImport failed: %{public}s', JSON.stringify(e));
      testNapi.hmpPickMusicFilesResult(token, '');
    }
  }

  private async pickAndScan(): Promise<void> {
    try {
      const ctx = getContext(this) as common.UIAbilityContext;
      // 用 AudioViewPicker（非 DocumentViewPicker）：后者在移动端 maxSelectNumber 无效，
      // 只能单选；AudioSelectOptions.maxSelectNumber 才是音频多选的正解（API 12+）。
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
