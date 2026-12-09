import { common, Want } from '@kit.AbilityKit';
import { picker, fileUri } from '@kit.CoreFileKit';
import { photoAccessHelper } from '@kit.MediaLibraryKit';
import { copyUriGeneric, ensureDir } from './MusicImport';

/**
 * 通用请求桥的 ArkTS 执行侧（对标 iOS `PlatformServicesBridge.swift`）。
 *
 * Kotlin 侧 `OhosPlatformServicesBridge` 入队 → `Index.ets` 定时器 `hmpTakeRequest()` 取走
 * → 本文件按类型执行平台副作用 → `hmpPostRequest()` 回填。
 *
 * ⚠ **任何分支都必须回填**（含异常与用户取消）：Kotlin 侧同一时刻只有一笔在途，
 * 不回填会让队列永久卡住。
 */

/** 字段分隔符：必须与 Kotlin 侧 `OhosPlatformServicesBridge.FIELD_SEP` 一致（SOH）。 */
export const FIELD_SEP: string = '\u0001';

export function joinFields(fields: string[]): string {
  return fields.join(FIELD_SEP);
}

/** 拷进沙箱；已存在同大小（返回空串）时回退拼路径，保证回填的路径一定存在。 */
function copyOrReuse(uri: string, dir: string): string {
  const saved: string = copyUriGeneric(uri, dir);
  if (saved.length > 0) {
    return saved;
  }
  const name: string = uri.substring(uri.lastIndexOf('/') + 1);
  return `${dir}/${name}`;
}

/** 选图片（PhotoViewPicker）→ 拷进沙箱。取消返回空串。 */
export async function pickImageToSandbox(dir: string): Promise<string> {
  ensureDir(dir);
  const opt = new photoAccessHelper.PhotoSelectOptions();
  opt.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE;
  opt.maxSelectNumber = 1;
  const result = await new photoAccessHelper.PhotoViewPicker().select(opt);
  if (result.photoUris.length === 0) {
    return '';
  }
  return copyOrReuse(result.photoUris[0], dir);
}

/** 选备份文件（DocumentViewPicker，仅 .json）→ 拷进沙箱。取消返回空串。 */
export async function pickBackupFileToSandbox(ctx: common.UIAbilityContext, dir: string): Promise<string> {
  ensureDir(dir);
  const opt = new picker.DocumentSelectOptions();
  opt.maxSelectNumber = 1;
  opt.fileSuffixFilters = ['.json'];
  const uris: Array<string> = await new picker.DocumentViewPicker(ctx).select(opt);
  if (uris.length === 0) {
    return '';
  }
  return copyOrReuse(uris[0], dir);
}

/**
 * 分享文件：隐式 Want（`ohos.want.action.sendData`）拉起系统分享面板。
 * 分享面板是否拉起取决于系统是否有可承接的应用 —— 失败由调用方 catch 后记日志。
 */
export async function shareFile(ctx: common.UIAbilityContext, filePath: string, mimeType: string, title: string): Promise<void> {
  const want: Want = {
    action: 'ohos.want.action.sendData',
    type: mimeType.length > 0 ? mimeType : 'application/octet-stream',
    parameters: {
      'ability.params.stream': [fileUri.getUriFromPath(filePath)],
      'ability.params.title': title
    }
  };
  await ctx.startAbility(want);
}

/** 分享纯文本。 */
export async function shareText(ctx: common.UIAbilityContext, subject: string, text: string): Promise<void> {
  const want: Want = {
    action: 'ohos.want.action.sendData',
    type: 'text/plain',
    parameters: {
      'ability.params.text': text,
      'ability.params.title': subject
    }
  };
  await ctx.startAbility(want);
}
