#!/usr/bin/env python3
"""校验鸿蒙 Room 源码快照版本与主构建 roomVersion 是否一致。

只做只读检查，不自动解包 Gradle 缓存或覆盖 vendored 源码：
每个构建机缓存路径不同，vendored 源码也不应被脚本静默改写。
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VERSIONS = ROOT / "gradle" / "libs.versions.toml"
SNAPSHOT = ROOT / "ohos" / "room-runtime-ohos" / "build.gradle.kts"
CONSUMER = ROOT / "ohos" / "shared-ohos" / "build.gradle.kts"

VERSION_RE = r"(\d+\.\d+\.\d+)"


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def extract(pattern: str, text: str, label: str) -> str:
    match = re.search(pattern, text, re.MULTILINE)
    if not match:
        raise ValueError(f"无法在 {label} 中提取版本号（匹配模式：{pattern}）")
    return match.group(1)


def check() -> int:
    try:
        expected = extract(r'^roomVersion\s*=\s*"' + VERSION_RE + r'"', read(VERSIONS), str(VERSIONS))
        snapshot = extract(
            r"源码来源[^\n]*（" + VERSION_RE + r"，",
            read(SNAPSHOT),
            str(SNAPSHOT),
        )
        consumer = extract(
            r'androidx\.room:room-runtime:' + VERSION_RE,
            read(CONSUMER),
            str(CONSUMER),
        )
    except (OSError, ValueError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    actual = {
        "主构建 roomVersion": expected,
        ":room-runtime-ohos 源码快照": snapshot,
        ":shared-ohos room-runtime 字面量": consumer,
    }
    drifted = {name: value for name, value in actual.items() if value != expected}
    if drifted:
        print("Room 版本漂移：", file=sys.stderr)
        for name, value in actual.items():
            flag = "OK" if value == expected else "DRIFT"
            print(f"  [{flag}] {name}: {value}（期望 {expected}）", file=sys.stderr)
        print(
            "请按 docs/harmonyos/practice.md 的 Room 手动刷新步骤重新搬源码并订正版本字面量。",
            file=sys.stderr,
        )
        return 1

    print(f"OK: Room 版本一致（{expected}）— {len(actual)} 处检查点")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--check",
        action="store_true",
        help="执行漂移检查（默认行为；保留显式开关便于脚本调用）",
    )
    parser.parse_args()
    return check()


if __name__ == "__main__":
    raise SystemExit(main())
