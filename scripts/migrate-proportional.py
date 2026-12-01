#!/usr/bin/env python3
"""7.7 比例布局迁移助手（一次性脚本，不进构建）。

把页面里对 `metrics.<档位>` 的直接引用换成台阶变量：

    val metrics = LocalHmpMetrics.current
    val proportional = LocalProportionalScope.current
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    ...
    padding(pCozy)          // 原来是 padding(metrics.cozy)

只在「val metrics = LocalHmpMetrics.current」所在函数的块内替换，变量作用域与替换点一致；
scope 为 null 时逐项回退旧 token，未接入比例布局的页面行为不变。

用法: python3 scripts/migrate-proportional.py <file> [<file> ...]
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

STEPS = {
    "hair": "HAIR",
    "micro": "MICRO",
    "compact": "COMPACT",
    "base": "BASE",
    "cozy": "COZY",
    "section": "SECTION",
    "block": "BLOCK",
    "bar": "BAR",
    "row": "ROW",
    "panel": "PANEL",
    "card": "CARD",
    "hero": "HERO",
}

METRICS_LINE = "val metrics = LocalHmpMetrics.current"
USAGE = re.compile(r"metrics\.(" + "|".join(STEPS) + r")\b")


def var_name(step: str) -> str:
    return "p" + step[0].upper() + step[1:]


def indent_of(line: str) -> int:
    return len(line) - len(line.lstrip(" "))


def migrate(path: Path) -> tuple[int, int]:
    lines = path.read_text(encoding="utf-8").split("\n")
    insert_after: dict[int, list[str]] = {}
    replaced = 0

    i = 0
    while i < len(lines):
        if METRICS_LINE not in lines[i]:
            i += 1
            continue
        base_indent = indent_of(lines[i])
        # 块结束：按大括号配对找所属作用域的收尾（缩进判断会被函数内的 `if {}` 提前截断）
        end = len(lines)
        depth = 0
        for j in range(i + 1, len(lines)):
            depth += lines[j].count("{") - lines[j].count("}")
            if depth < 0:
                end = j
                break
        block = lines[i + 1 : end]
        used = sorted({m.group(1) for line in block for m in USAGE.finditer(line)})
        if used:
            indent = " " * base_indent
            decls = [f"{indent}// 7.7 比例布局：scope 为空时逐项回退旧 token"]
            decls.append(f"{indent}val proportional = LocalProportionalScope.current")
            for step in used:
                decls.append(
                    f"{indent}val {var_name(step)} = "
                    f"proportional?.em(ProportionalSteps.{STEPS[step]}) ?: metrics.{step}"
                )
            insert_after[i] = decls
            for k in range(i + 1, end):
                new = USAGE.sub(lambda m: var_name(m.group(1)), lines[k])
                if new != lines[k]:
                    replaced += 1
                    lines[k] = new
        i = end if end > i else i + 1

    # 自底向上插入，避免行号漂移
    for idx in sorted(insert_after, reverse=True):
        lines[idx + 1 : idx + 1] = insert_after[idx]

    # import：普通 import 排序，别名 import 保持在后
    plain, aliases = [], []
    body_start = None
    for idx, line in enumerate(lines):
        if line.startswith("import "):
            if body_start is None:
                body_start = idx
            (aliases if " as " in line else plain).append(line)
        elif body_start is not None and line.strip() and not line.startswith("import "):
            break
    if body_start is not None:
        for extra in (
            "import com.hearablemusic.player.ui.common.layout.LocalProportionalScope",
            "import com.hearablemusic.player.ui.common.layout.ProportionalSteps",
        ):
            if extra not in plain:
                plain.append(extra)
        block_end = body_start
        while block_end < len(lines) and lines[block_end].startswith("import "):
            block_end += 1
        def _key(line: str) -> tuple:
            name = line[len("import "):]
            for order, prefix in enumerate(("java.", "javax.", "kotlin.")):
                if name.startswith(prefix):
                    return (1, order, name)
            return (0, 0, name)

        lines[body_start:block_end] = sorted(set(plain), key=_key) + sorted(aliases)

    path.write_text("\n".join(lines), encoding="utf-8")
    return replaced, len(insert_after)


def main(argv: list[str]) -> int:
    if not argv:
        print(__doc__)
        return 2
    for arg in argv:
        p = Path(arg)
        if not p.exists():
            print(f"跳过（不存在）：{arg}")
            continue
        replaced, blocks = migrate(p)
        print(f"{arg}: 替换 {replaced} 行 / {blocks} 个块")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
