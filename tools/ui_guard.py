#!/usr/bin/env python3
"""UI 风格守卫：机械地挡住「乱改风格」的写法。

为什么要有这个东西：
    规则写在文档里，人（和 AI）会在赶进度时绕过它。这里把「绕过」变成构建期报错，
    代价是几秒钟的检查，收益是界面不会在某个页面里偷偷长出第二种胶囊。

用法：
    python tools/ui_guard.py            # 只查硬错误（应永远为 0）
    python tools/ui_guard.py --strict   # 连「字号硬编码」这类历史遗留一起列出来
    ./gradlew uiGuard                   # 等同于第一条

三级输出：
    [错误]    —— 退出码 1。全仓本来为 0，出现就是新引入的偏离。
    [欠账]    —— 已知的、暂未迁移的地方，白名单登记，不算错误但每次都提醒。
    [待清理]  —— 仅 --strict 列出（字号 / 纯白纯黑 / 直读 M3 色槽），逐页迁移。

大字号（Dynamic Type）防回归：
    含文字的容器写死 `.height(N.dp)` / `.width(N.dp)`，2.0 字号下会把字裁掉。
    这类写法一律报 [错误]；确实不含文字（图标槽、装饰细线）时在行尾加
    `// fixed-size-ok: 原因` 显式豁免，Spacer 占位自动放行。
    正确做法：`heightIn(min = X)` / `widthIn(min = X)` 让内容撑开；
    自绘几何、有兄弟节点依赖同一尺寸时用 `ui/design/FontScale.kt` 的 `Dp.scaledByFontScale()`。
"""

from __future__ import annotations

import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SRC_ROOTS = [os.path.join(ROOT, "app", "src", "main", "java")]

# 这些目录本身就是 token 的出处，允许出现原始色值 / 字号。
TOKEN_DIRS = (
    os.sep + os.path.join("ui", "theme") + os.sep,
    os.sep + os.path.join("ui", "design") + os.sep,
)

# 本地移植的上游库（Kyant0 Backdrop），代码不是我们写的，不改它的颜色写法。
VENDOR_DIRS = (os.sep + os.path.join("com", "kyant") + os.sep,)

# ---------------------------------------------------------------- 硬错误规则
# (标题, 正则, 修正建议)
HARD_RULES = [
    (
        "禁用 Material 交互组件",
        r"import\s+androidx\.compose\.material3\.(Button|TextButton|OutlinedButton|ElevatedButton|"
        r"FilledTonalButton|FilledButton|AlertDialog|DropdownMenu|ModalBottomSheet|TopAppBar|"
        r"FloatingActionButton|NavigationBar|TabRow)\b",
        "改用 ui/components 里对应的自绘组件（AppDialog / AnimatedPopupMenu / GlassSheet / PageTopBar…）",
    ),
    (
        "禁用独立 Dialog 窗口",
        r"import\s+androidx\.compose\.ui\.window\.Dialog\b",
        "走 AppDialog：由 AppRoot 的 AppDialogOverlay 统一画在录制层外，才有真 backdrop",
    ),
    (
        "禁用已删除的旧组件",
        r"\b(PillButton|GlassHaptics|rememberGlassHaptics|BottomPillButton)\b",
        "旧胶囊与触感已删除：页面动作用 SoftPillButton，功能层用 LiquidActionButton",
    ),
    (
        "禁止手写原始色值",
        r"Color\(0x[0-9A-Fa-f]{8}\)",
        "颜色取 ui/theme 的语义色（TextPrimary / TextSecondary / Divider / AppSurface / Accent / GlassSheetFadeFill…）",
    ),
]

# ------------------------------------------------- 历史遗留（--strict 才列）
LEGACY_RULES = [
    ("字号硬编码（应改用 AppType）", r"fontSize\s*=\s*[0-9.]+\s*\.sp"),
    ("纯白 / 纯黑字面量（除遮罩、渐变、白勾之外应走语义色）", r"\bColor\.(White|Black)\b"),
    ("直读 Material 3 色槽（应走主题语义色）", r"MaterialTheme\.colorScheme\.[a-zA-Z]+"),
]

# 已知欠账：登记在案的例外。新增条目必须同时写进 docs/UI_STYLE.md 的「待迁移」一节。
KNOWN_DEBT = [
    (
        "components/CourseDetailSheet.kt",
        "禁用独立 Dialog 窗口",
        "课程详情仍是独立 Dialog 窗口（自绘卡片 + 独立绘制路径），迁移到 AppDialog 会动交互，待单独一轮处理",
    ),
]

# ------------------------------------------- 大字号防回归（固定 dp 宽高）
FIXED_SIZE_PATTERN = re.compile(r"\.(?:height|width)\(\s*[0-9]+(?:\.[0-9]+)?\.dp\s*\)")
FIXED_SIZE_TITLE = "固定 dp 宽高（大字号会裁字）"
FIXED_SIZE_ADVICE = (
    "改用 heightIn(min = X) / widthIn(min = X) 让内容撑开；"
    "自绘几何或需同步外部占位时用 Dp.scaledByFontScale()；"
    "确实不含文字（图标槽 / 装饰细线）在行尾加 // fixed-size-ok: 原因"
)
# Spacer 只是占位，不含文字；固定尺寸不影响裁切。
FIXED_SIZE_ALLOW = (re.compile(r"\bSpacer\s*\("),)

# 非 Compose 的原始色值用法（WebView.setBackgroundColor 等），不算界面风格。
LINE_EXCEPTIONS = [re.compile(r"setBackgroundColor\(")]

SKIP_DIR_NAMES = {"build", ".gradle", ".git", "release-backup"}


def iter_kotlin_files():
    for root in SRC_ROOTS:
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames[:] = [d for d in dirnames if d not in SKIP_DIR_NAMES]
            for name in filenames:
                if name.endswith(".kt"):
                    yield os.path.join(dirpath, name)


def rel(path: str) -> str:
    return os.path.relpath(path, ROOT).replace("\\", "/")


def matches_any(norm_path: str, dirs) -> bool:
    return any(d in norm_path for d in dirs)


def strip_block_comments(text: str) -> str:
    """去掉 /* */ 与 /** */ 注释，保留行号（块内换成空行）。"""
    out = []
    depth = 0
    for line in text.splitlines(keepends=True):
        kept = []
        i = 0
        while i < len(line):
            two = line[i:i + 2]
            if depth == 0 and two == "/*":
                depth = 1
                i += 2
                continue
            if depth == 1 and two == "*/":
                depth = 0
                i += 2
                continue
            if depth == 0:
                kept.append(line[i])
            i += 1
        out.append("".join(kept))
    return "".join(out)


def main() -> int:
    strict = "--strict" in sys.argv
    errors = []
    debt = []
    legacy = []

    for path in iter_kotlin_files():
        norm = os.sep + path.replace("/", os.sep)
        if matches_any(norm, VENDOR_DIRS):
            continue
        token_file = matches_any(norm, TOKEN_DIRS)

        with open(path, encoding="utf-8") as fh:
            raw = fh.read()
        lines = strip_block_comments(raw).splitlines()
        short = rel(path)
        for lineno, line in enumerate(lines, start=1):
            code = line.split("//")[0]
            if any(exc.search(code) for exc in LINE_EXCEPTIONS):
                continue

            for title, pattern, advice in HARD_RULES:
                if not re.search(pattern, code):
                    continue
                if token_file and title == "禁止手写原始色值":
                    continue
                key = next((k for k in KNOWN_DEBT if short.endswith(k[0]) and k[1] == title), None)
                entry = (short, title, lineno, line.strip(), advice)
                (debt if key else errors).append(entry)

            # 大字号防回归：含文字的容器写死 dp 宽高，2.0 字号下会裁字。
            if (
                FIXED_SIZE_PATTERN.search(code)
                and "fixed-size-ok" not in line
                and not any(p.search(code) for p in FIXED_SIZE_ALLOW)
            ):
                errors.append(
                    (short, FIXED_SIZE_TITLE, lineno, line.strip(), FIXED_SIZE_ADVICE)
                )

            if not token_file:
                for title, pattern in LEGACY_RULES:
                    if re.search(pattern, code):
                        legacy.append((short, title, lineno, line.strip()))

    if errors:
        print(f"\n[错误] {len(errors)} 处写法偏离设计系统：\n")
        for path, title, lineno, text, advice in errors:
            print(f"  {path}:{lineno}  {title}")
            print(f"      {text}")
            print(f"      → {advice}\n")
        print("组件清单与规矩：docs/UI_STYLE.md\n")
    else:
        print("[错误] 0 处。")

    if debt:
        print(f"[欠账] {len(debt)} 处已知例外（白名单，仍应迁移）：")
        for path, title, lineno, text, _ in debt:
            note = next(k[2] for k in KNOWN_DEBT if path.endswith(k[0]) and k[1] == title)
            print(f"  {path}:{lineno}  {title} —— {note}")
        print()

    if strict:
        print(f"[待清理] 历史遗留 {len(legacy)} 处（不阻断构建）：\n")
        for path, title, lineno, text in legacy:
            print(f"  {path}:{lineno}  {title}\n      {text}")
        print("\n迁移方向：12.sp → AppType.Footnote，13.sp → AppType.BodySmall，"
              "14.sp → AppType.Body，15.sp → AppType.RowTitle。\n")
    elif legacy:
        print(f"[待清理] 历史遗留 {len(legacy)} 处未列出（加 --strict 查看）。")

    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
