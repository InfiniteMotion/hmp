import { hilog } from '@kit.PerformanceAnalysisKit';
import { common } from '@kit.AbilityKit';
import testNapi from 'libentry.so';

const DOMAIN = 0x0000;

/**
 * Phase 2 数据层验证页：证明方案 ⑤'（Room runtime 源码移植 + 复用 Room 生成代码）
 * 在 ohos 上**运行期**真的可用 —— 编译通过不等于行为正确。
 *
 * `context.filesDir` 是应用沙箱内的可写目录。ohos 没有「默认目录」可猜，
 * 必须由应用层传进来（Kotlin 侧的 `OhosDatabasePath` 就是接这个）。
 */
@Entry
@Component
struct Index {
  @State message: string = 'running db self-test...';

  aboutToAppear(): void {
    try {
      const ctx = getContext(this) as common.UIAbilityContext;
      const startResult = testNapi.hmpStart(ctx.filesDir);
      const dbResult = testNapi.dbSelfTest(ctx.filesDir);
      const daoResult = testNapi.daoSelfTest(ctx.filesDir);
      this.message = startResult + '\n' + dbResult + '\n' + daoResult;
      hilog.info(DOMAIN, 'HmpNative', 'hmpStart: %{public}s', startResult);
      hilog.info(DOMAIN, 'HmpNative', 'dbSelfTest: %{public}s', dbResult);
      hilog.info(DOMAIN, 'HmpNative', 'daoSelfTest: %{public}s', daoResult);
    } catch (e) {
      this.message = 'failed: ' + JSON.stringify(e);
      hilog.error(DOMAIN, 'HmpNative', 'failed: %{public}s', this.message);
    }
  }

  build() {
    Row() {
      Column() {
        Text(this.message)
          .fontSize($r('app.float.page_text_font_size'))
          .fontWeight(FontWeight.Bold)
      }
      .width('100%')
    }
    .height('100%')
  }
}
