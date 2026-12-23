#!/usr/bin/env python3
"""把 Macrobenchmark 产出的 *-benchmarkData.json 汇总成 Markdown 基线表。

用法：
    python3 tools/perf/summarize_baseline.py \
        [--input <benchmarkData.json 或所在目录>] \
        [--out docs/perf/BASELINE-<日期>.md] \
        [--date YYYY-MM-DD]

不传 --input 时自动找 baselineprofile/build/outputs/connected_android_test_additional_output
下最新的一份 *-benchmarkData.json。
"""
from __future__ import annotations

import argparse
import datetime as _dt
import glob
import json
import os
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))

# 场景编号 / 方法名 / 一句话说明（与 docs/PERF_BASELINE_PLAN.md §2 一致）
SCENARIOS = [
    ("S01", "startup_today", "冷启动到今日页 + 静止 2.5s（预热窗口）"),
    ("S02", "startup_shortcut_grades", "快捷方式冷启动直达成绩页"),
    ("S03", "startup_then_first_week_tab", "冷启动出现今日页后立刻点课表"),
    ("S04", "dock_drag_switch", "竖屏 dock 慢拖 今日→课表→我的"),
    ("S05", "dock_tap_switch", "竖屏 dock 点按 今日→课表→我的→今日"),
    ("S06", "week_pager_swipe", "课表左滑 3 周 + 右滑 3 周"),
    ("S07", "week_picker_open_select", "打开选周浮层并选第 6 周"),
    ("S08", "week_plus_menu", "课表页「+」玻璃菜单开 / 关"),
    ("S09", "course_detail_sheet", "点课程块打开详情面板 / 关闭"),
    ("S10", "today_to_grades", "今日→成绩→成绩分布→返回"),
    ("S11", "today_to_empty_rooms", "今日→空教室→切星期/节次→滑动→返回"),
    ("S12", "mine_scroll_and_weeks_sheet", "我的页滑动→教学周数面板→滚轮→关闭"),
    ("S13", "exams_page", "今日→考试→切学年→列表滚动→返回"),
    ("S14", "add_course_form", "课表「+」→手动添课→滚动表单→节数滚轮→返回"),
    ("S15", "semester_manage", "我的→课表管理→滚动→返回"),
    ("S16", "rotate_today", "今日页 竖→横→竖"),
    ("S17", "rotate_week", "课表页 竖→横→竖"),
    ("S18", "landscape_dock_drag", "横屏左侧竖排 dock 拖拽切 tab"),
    ("S19", "landscape_weeks_sheet", "横屏矮窗打开教学周数面板 + 滚轮滚动"),
    ("S20", "theme_toggle", "今日页 浅→深→浅"),
    ("S21", "font_scale_20", "2.0 字号：冷启动今日→切课表→我的上滑"),
]
ORDER = {name: (sid, desc, i) for i, (sid, name, desc) in enumerate(SCENARIOS)}


def find_input(path: str | None) -> str:
    if path:
        if os.path.isdir(path):
            hits = sorted(glob.glob(os.path.join(path, "*benchmarkData.json")),
                          key=os.path.getmtime)
            if not hits:
                sys.exit(f"目录里没有 *benchmarkData.json：{path}")
            return hits[-1]
        return path
    base = os.path.join(
        ROOT, "baselineprofile", "build", "outputs",
        "connected_android_test_additional_output", "benchmark", "connected",
    )
    hits = sorted(glob.glob(os.path.join(base, "*", "*benchmarkData.json")),
                  key=os.path.getmtime)
    if not hits:
        sys.exit(f"找不到 *benchmarkData.json（在 {base} 下），先跑 tools/perf/run_baseline.sh")
    return hits[-1]


def fmt(v, digits=1) -> str:
    if v is None:
        return "—"
    try:
        return f"{float(v):.{digits}f}"
    except (TypeError, ValueError):
        return "—"


def metric_median(b: dict, name: str):
    m = (b.get("metrics") or {}).get(name)
    if isinstance(m, dict):
        return m.get("median", m.get("minimum"))
    return None


def sampled(b: dict, name: str):
    m = (b.get("sampledMetrics") or {}).get(name)
    return m if isinstance(m, dict) else None


def startup_val(b: dict, name: str, key: str):
    """启动指标：老版本在 sampledMetrics（P50/P90…），Macrobenchmark 1.4 的 StartupTimingMetric 在 metrics（median…）。"""
    m = sampled(b, name)
    if m is not None:
        return m.get(key)
    m = (b.get("metrics") or {}).get(name)
    if isinstance(m, dict):
        return m.get("median", m.get("minimum"))
    return None


def summarize(json_path: str | list[str], date_str: str) -> str:
    """json_path 可以是一份，也可以是多份：按顺序合并 benchmarks（同名场景后者覆盖前者，用于补跑单场景后并入全套）。"""
    json_paths = [json_path] if isinstance(json_path, str) else list(json_path)
    data: dict = {}
    merged: dict[str, dict] = {}
    for p in json_paths:
        with open(p, encoding="utf-8") as f:
            d = json.load(f)
        if not data:
            data = d
        for b in d.get("benchmarks") or []:
            merged[b.get("name", "?")] = b
    ctx = data.get("context") or {}
    build = ctx.get("build") or {}
    version = build.get("version") or {}
    benchmarks = list(merged.values())

    rows = sorted(
        benchmarks,
        key=lambda b: ORDER.get(b.get("name", ""), ("S99", "", 999))[2],
    )

    out: list[str] = []
    out.append(f"# 性能基线 · {date_str}")
    out.append("")
    out.append("> 由 `tools/perf/summarize_baseline.py` 从 Macrobenchmark 原始 JSON 生成；"
               "同设备同脚本再跑一次即可对比。口径见 `docs/PERF_BASELINE.md`。")
    out.append("")
    out.append("## 环境")
    out.append("")
    out.append(f"- 设备：{build.get('brand', '?')} {build.get('model', '?')}"
               f"（{build.get('device', '?')}）· Android SDK {version.get('sdk', '?')}"
               f" · {ctx.get('cpuCoreCount', '?')} 核 · 内存 "
               f"{round((ctx.get('memTotalBytes') or 0) / 1024 ** 3, 1)} GB")
    out.append(f"- 系统指纹：`{build.get('fingerprint', '?')}`")
    out.append(f"- 编译模式：`{ctx.get('compilationMode', '?')}`（CompilationMode.DEFAULT）"
               f" · 帧预算 8.3ms（120Hz）")
    src = "`" + "` + `".join(
        os.path.relpath(p, ROOT).replace(os.sep, "/") for p in json_paths) + "`"
    out.append(f"- 原始数据：{src}" + ("（多份按顺序合并，同名场景后者覆盖前者）" if len(json_paths) > 1 else ""))
    out.append("")

    # 主表：帧耗时 / overrun / 帧数 / jank% / 启动
    out.append("## 汇总")
    out.append("")
    out.append("| 编号 | 场景 | 迭代 | 帧数中位 | 帧耗时 P50 | P90 | P95 | P99 | "
               "overrun P50 | P90 | P95 | P99 | gfx jank% | TTD | TTFD |")
    out.append("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
    for b in rows:
        name = b.get("name", "?")
        sid, desc, _ = ORDER.get(name, ("—", name, 999))
        dur = sampled(b, "frameDurationCpuMs") or {}
        over = sampled(b, "frameOverrunMs") or {}
        ttd = startup_val(b, "timeToInitialDisplayMs", "P50")
        ttfd = startup_val(b, "timeToFullDisplayMs", "P50")
        iters = b.get("repeatIterations")
        frames = metric_median(b, "frameCount")
        jank = metric_median(b, "gfxFrameJankPercent")
        out.append(
            f"| {sid} | `{name}` | {iters if iters is not None else '—'} "
            f"| {fmt(frames, 0)} "
            f"| {fmt(dur.get('P50'))} | {fmt(dur.get('P90'))} | {fmt(dur.get('P95'))} | {fmt(dur.get('P99'))} "
            f"| {fmt(over.get('P50'))} | {fmt(over.get('P90'))} | {fmt(over.get('P95'))} | {fmt(over.get('P99'))} "
            f"| {fmt(jank, 2)} "
            f"| {fmt(ttd)} | {fmt(ttfd)} |"
        )
    out.append("")
    out.append("单位：帧耗时 / overrun / 启动为 ms，`gfx jank%` 为百分比。"
               "overrun > 0 表示该帧超出 vsync 截止时间；启动场景的 TTD 取中位数（StartupTimingMetric 的 "
               "`timeToInitialDisplayMs` 以 metrics 输出）；App 未调用 `reportFullyDrawn()`，TTFD 不产出（显示为 —）。")
    out.append("")

    # 场景说明 + 备注
    out.append("## 场景与备注")
    out.append("")
    out.append("| 编号 | 方法 | 动作 | 帧耗时 P90 | overrun P95 | gfx jank% | 备注 |")
    out.append("|---|---|---|---:|---:|---:|---|")
    for b in rows:
        name = b.get("name", "?")
        sid, desc, _ = ORDER.get(name, ("—", name, "（未登记场景）"))
        dur = sampled(b, "frameDurationCpuMs") or {}
        over = sampled(b, "frameOverrunMs") or {}
        jank = metric_median(b, "gfxFrameJankPercent")
        notes = []
        if b.get("warmupIterations"):
            notes.append(f"warmup={b['warmupIterations']}")
        cv = ((b.get("metrics") or {}).get("frameCount") or {}).get("coefficientOfVariation")
        if isinstance(cv, (int, float)) and cv > 0.25:
            notes.append(f"帧数波动 CV={cv:.2f}（后台 / 刷新率 / 温度噪音）")
        out.append(
            f"| {sid} | `{name}` | {desc} | {fmt(dur.get('P90'))} | {fmt(over.get('P95'))} "
            f"| {fmt(jank, 2)} | {'；'.join(notes) or '—'} |"
        )
    out.append("")

    missing = [f"{sid} `{name}`" for sid, name, _ in SCENARIOS
               if name not in {b.get("name") for b in benchmarks}]
    if missing:
        out.append("> 本次未包含：" + "、".join(missing))
        out.append("")

    out.append("## 判读口径")
    out.append("")
    out.append("- 首跑只记基线、不设门槛。后续同设备同脚本对比：某场景 `frameDurationCpuMs` P90 恶化 >10%，"
               "或 `frameOverrunMs` P95 恶化 >2ms，视为回归，再从 `perfetto-trace` 看 UI Thread / RenderThread / "
               "backdrop 模糊各占多少。")
    out.append("- 已知噪音源：机身温度与降频、后台应用、ColorOS 自适应刷新率（静止 60Hz ↔ 交互 120Hz）、"
               "UiAutomator 轮询节奏；单轮异常先看 `帧数波动 CV`，CV 偏大时重跑该场景。")
    out.append("")
    return "\n".join(out)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--input", nargs="+", default=None,
                    help="benchmarkData.json 或其所在目录；可给多份，按顺序合并（同名场景后者覆盖前者）")
    ap.add_argument("--out", default=None, help="输出 Markdown 路径")
    ap.add_argument("--date", default=None, help="日期 YYYY-MM-DD（默认今天）")
    args = ap.parse_args()

    if args.input:
        json_paths = [find_input(p) for p in args.input]
    else:
        json_paths = [find_input(None)]
    date_str = args.date or _dt.date.today().isoformat()
    md = summarize(json_paths, date_str)

    out_path = args.out or os.path.join(ROOT, "docs", "perf", f"BASELINE-{date_str}.md")
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    with open(out_path, "w", encoding="utf-8", newline="\n") as f:
        f.write(md + "\n")
    print(f"wrote {out_path}  ({len(md.splitlines())} lines)  from {', '.join(json_paths)}")


if __name__ == "__main__":
    main()
