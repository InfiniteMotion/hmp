import { fileIo as fs } from '@kit.CoreFileKit';
import { BusinessError } from '@kit.BasicServicesKit';

/**
 * P3-5 最简曲库导入：picker URI → 拷进沙箱 `filesDir/music/`。
 *
 * 与 iOS 同款「导入即拷贝」模式：picker 的 URI 授权随会话失效，拷进沙箱后
 * 扫描 / `stableIdFor(path)` / Phase 5 的 AVPlayer 全链路只认沙箱路径。
 * 本 util 由 Phase 5 的真实 UI 原样复用。
 *
 * 拷贝用手工 readSync 循环（显式 offset）+ size 校验，不用 `copyFileSync`：
 * provider fd 短读时 copyFileSync 返回 void 会静默成功，落个半截文件；
 * 这里 `total !== expect` 直接抛错，不让解析器去猜"为什么元数据读不出来"。
 */

export interface ImportStats {
  selected: number;
  copied: number;
  skipped: number;
  failed: number;
  errors: string[];
  /** 成功落盘的沙箱路径（copied + skipped 都已存在）。 */
  paths: string[];
}

/** 与 shared 的 `AudioFormats.supportedExtensions` 一致（9 项）。 */
export const MUSIC_SUFFIX_FILTERS: Array<string> = [
  '.mp3', '.flac', '.m4a', '.wav', '.aac', '.ogg', '.opus', '.wma', '.alac',
];

const CHUNK: number = 64 * 1024;

/** 目录不存在则递归创建；accessSync 抛错时兜一次 mkdir。 */
export function ensureDir(dir: string): void {
  try {
    fs.mkdirSync(dir, true);
  } catch (e) {
    // 目录已存在时 mkdir 可能报错，accessSync 确认即可
    if (!fs.accessSync(dir)) {
      throw new Error(errText(e));
    }
  }
}

/**
 * 单个 URI 拷进沙箱目录，返回落盘路径。
 * 目标已存在且 size 一致 → 返回空串（调用方计 skipped，不覆盖）。
 */
export function copyUriToSandbox(uri: string, dir: string): string {
  let srcFd: number = -1;
  let dstFd: number = -1;
  try {
    const srcFile = fs.openSync(uri, fs.OpenMode.READ_ONLY);
    srcFd = srcFile.fd;
    const expect: number = fs.statSync(srcFd).size;
    if (expect <= 0) {
      throw new Error('stat size=0，无法确定期望长度');
    }

    // File.name 带扩展名；picker 有些后端 name 为空，退回 URI 末段
    let name: string = srcFile.name;
    if (!name || name.length === 0 || !name.includes('.')) {
      name = uri.substring(uri.lastIndexOf('/') + 1);
    }
    name = sanitizeName(name);
    if (!hasSupportedSuffix(name)) {
      throw new Error(`非白名单扩展名: ${name}`);
    }

    const destPath: string = `${dir}/${name}`;
    if (fs.accessSync(destPath) && fs.statSync(destPath).size === expect) {
      return ''; // 重名 + 同大小 → 视作已导入
    }

    dstFd = fs.openSync(destPath,
      fs.OpenMode.CREATE | fs.OpenMode.WRITE_ONLY | fs.OpenMode.TRUNC).fd;

    const buf = new ArrayBuffer(CHUNK);
    const view = new Uint8Array(buf);
    const out = new Uint8Array(expect);
    let fileOffset: number = 0;
    let total: number = 0;
    while (total < expect) {
      const want: number = Math.min(CHUNK, expect - total);
      const n: number = fs.readSync(srcFd, buf, { offset: fileOffset, length: want });
      if (n <= 0) {
        break; // 0 = EOF / provider 读不动，不能原地重试
      }
      out.set(view.subarray(0, n), total);
      total += n;
      fileOffset += n;
    }
    if (total !== expect) {
      throw new Error(`读取不完整 ${total}/${expect}（provider 链路异常）`);
    }

    fs.writeSync(dstFd, out.buffer.slice(0, total));
    fs.fsyncSync(dstFd);
    if (fs.statSync(dstFd).size !== expect) {
      throw new Error('落盘 size 不一致');
    }
    return destPath;
  } finally {
    if (dstFd >= 0) {
      try { fs.closeSync(dstFd); } catch (e) { /* 已关闭 */ }
    }
    if (srcFd >= 0) {
      try { fs.closeSync(srcFd); } catch (e) { /* 已关闭 */ }
    }
  }
}

/** 批量导入，逐文件容错：单个失败不影响其余。 */
export function importMusicFiles(filesDir: string, uris: Array<string>): ImportStats {
  const stats: ImportStats = { selected: uris.length, copied: 0, skipped: 0, failed: 0, errors: [], paths: [] };
  const dir = `${filesDir}/music`;
  try {
    ensureDir(dir);
  } catch (e) {
    stats.failed = uris.length;
    stats.errors.push(`mkdir ${dir}: ${errText(e)}`);
    return stats;
  }

  for (const uri of uris) {
    try {
      const path = copyUriToSandbox(uri, dir);
      if (path.length === 0) {
        stats.skipped++;
        // 已存在：拼回沙箱路径（copyUriToSandbox 对 skipped 返回空串）
        const name: string = uri.substring(uri.lastIndexOf('/') + 1);
        stats.paths.push(`${dir}/${name}`);
      } else {
        stats.copied++;
        stats.paths.push(path);
      }
    } catch (e) {
      stats.failed++;
      stats.errors.push(`${uri.substring(uri.lastIndexOf('/') + 1)}: ${errText(e)}`);
    }
  }
  return stats;
}

function hasSupportedSuffix(name: string): boolean {
  const lower = name.toLowerCase();
  return MUSIC_SUFFIX_FILTERS.some((s) => lower.endsWith(s));
}

/** 去掉路径分隔符与控制字符，避免拼进沙箱路径后越界。 */
function sanitizeName(name: string): string {
  const base = name.substring(name.lastIndexOf('/') + 1);
  let out = '';
  for (let i = 0; i < base.length; i++) {
    const c = base.charCodeAt(i);
    if (c > 31 && c !== 47 && c !== 92 && c !== 58 && c !== 42 && c !== 63 && c !== 34 && c !== 60 && c !== 62 && c !== 124) {
      out += base.charAt(i);
    }
  }
  return out;
}

function errText(e: Object): string {
  const err = e as BusinessError;
  return err && err.message ? `code=${err.code} ${err.message}` : JSON.stringify(e);
}
