#!/usr/bin/env bash
# 性能基线（Jank Baseline）一键跑：装 benchmark 包 → 注入种子数据 → 跑 Macrobenchmark → 汇总 Markdown。
#
# 说明：
# - 不备份 / 还原手机上的数据：种子数据由 benchmark 变体里的 SeedDataActivity 整库覆盖
#   （见 tools/perf/gen_fixture.py 与 app/src/benchmark/）；
# - 测试收尾 UTP 会卸载被测 App，跑完手机上不再有 App；要恢复 debug 包加 --install-debug；
# - 会临时改系统方向 / 深浅色 / 字号（S16–S21），脚本 trap 兜底恢复：竖屏、浅色、1.0 字号。
#
# 用法：
#   tools/perf/run_baseline.sh                  # 全套 S01–S21（排除 BaselineProfileGenerator）
#   tools/perf/run_baseline.sh S04              # 只跑某场景（编号 / 方法名 / Class#method 都行）
#   tools/perf/run_baseline.sh dock_drag_switch
#   tools/perf/run_baseline.sh --install-debug  # 跑完重装 debug 包（不保留任何数据）
# 环境变量：ANDROID_SERIAL 指定设备；SKIP_BUILD=1 跳过编译与装包（只注入 + 跑）。
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT" || exit 1

APP_ID="com.hischedule.app"
SEED_ACTIVITY="com.hischedule.app/.benchmark.SeedDataActivity"
NOT_CLASS="com.hischedule.baselineprofile.BaselineProfileGenerator"
JANK_PKG="com.hischedule.baselineprofile.jank"
BENCH_APK="app/build/outputs/apk/benchmark/app-benchmark.apk"
OUT_ROOT="baselineprofile/build/outputs/connected_android_test_additional_output/benchmark/connected"

SCENARIO=""
INSTALL_DEBUG=0
while [ $# -gt 0 ]; do
  case "$1" in
    --install-debug) INSTALL_DEBUG=1 ;;
    -h|--help) sed -n '2,18p' "$0"; exit 0 ;;
    -*) echo "未知参数：$1"; exit 2 ;;
    *) SCENARIO="$1" ;;
  esac
  shift
done

if [ -n "${ANDROID_SERIAL:-}" ]; then ADB=(adb -s "$ANDROID_SERIAL"); else ADB=(adb); fi
SERIAL="$("${ADB[@]}" get-serialno 2>/dev/null | tr -d '\r')"
if [ -z "$SERIAL" ] || [ "$SERIAL" = "unknown" ]; then echo "没有找到设备（adb devices）"; exit 1; fi
ADB=(adb -s "$SERIAL")
echo "== 设备：$SERIAL"

# ---- 场景编号 / 方法名 → Class#method ------------------------------------------
scenario_target() {
  local arg="$1"
  case "$arg" in
    S01) echo "$JANK_PKG.StartupBenchmarks#startup_today" ;;
    S02) echo "$JANK_PKG.StartupBenchmarks#startup_shortcut_grades" ;;
    S03) echo "$JANK_PKG.StartupBenchmarks#startup_then_first_week_tab" ;;
    S04) echo "$JANK_PKG.DockBenchmarks#dock_drag_switch" ;;
    S05) echo "$JANK_PKG.DockBenchmarks#dock_tap_switch" ;;
    S06) echo "$JANK_PKG.WeekBenchmarks#week_pager_swipe" ;;
    S07) echo "$JANK_PKG.WeekBenchmarks#week_picker_open_select" ;;
    S08) echo "$JANK_PKG.WeekBenchmarks#week_plus_menu" ;;
    S09) echo "$JANK_PKG.WeekBenchmarks#course_detail_sheet" ;;
    S10) echo "$JANK_PKG.NavigationBenchmarks#today_to_grades" ;;
    S11) echo "$JANK_PKG.NavigationBenchmarks#today_to_empty_rooms" ;;
    S12) echo "$JANK_PKG.NavigationBenchmarks#mine_scroll_and_weeks_sheet" ;;
    S13) echo "$JANK_PKG.NavigationBenchmarks#exams_page" ;;
    S14) echo "$JANK_PKG.NavigationBenchmarks#add_course_form" ;;
    S15) echo "$JANK_PKG.NavigationBenchmarks#semester_manage" ;;
    S16) echo "$JANK_PKG.LayoutBenchmarks#rotate_today" ;;
    S17) echo "$JANK_PKG.WeekBenchmarks#rotate_week" ;;
    S18) echo "$JANK_PKG.DockBenchmarks#landscape_dock_drag" ;;
    S19) echo "$JANK_PKG.LayoutBenchmarks#landscape_weeks_sheet" ;;
    S20) echo "$JANK_PKG.LayoutBenchmarks#theme_toggle" ;;
    S21) echo "$JANK_PKG.LayoutBenchmarks#font_scale_20" ;;
    *'#'*|*'.'*) echo "$arg" ;;
    *) # 只给了方法名
      case "$arg" in
        startup_today) echo "$JANK_PKG.StartupBenchmarks#startup_today" ;;
        startup_shortcut_grades) echo "$JANK_PKG.StartupBenchmarks#startup_shortcut_grades" ;;
        startup_then_first_week_tab) echo "$JANK_PKG.StartupBenchmarks#startup_then_first_week_tab" ;;
        dock_drag_switch) echo "$JANK_PKG.DockBenchmarks#dock_drag_switch" ;;
        dock_tap_switch) echo "$JANK_PKG.DockBenchmarks#dock_tap_switch" ;;
        week_pager_swipe) echo "$JANK_PKG.WeekBenchmarks#week_pager_swipe" ;;
        week_picker_open_select) echo "$JANK_PKG.WeekBenchmarks#week_picker_open_select" ;;
        week_plus_menu) echo "$JANK_PKG.WeekBenchmarks#week_plus_menu" ;;
        course_detail_sheet) echo "$JANK_PKG.WeekBenchmarks#course_detail_sheet" ;;
        today_to_grades) echo "$JANK_PKG.NavigationBenchmarks#today_to_grades" ;;
        today_to_empty_rooms) echo "$JANK_PKG.NavigationBenchmarks#today_to_empty_rooms" ;;
        mine_scroll_and_weeks_sheet) echo "$JANK_PKG.NavigationBenchmarks#mine_scroll_and_weeks_sheet" ;;
        exams_page) echo "$JANK_PKG.NavigationBenchmarks#exams_page" ;;
        add_course_form) echo "$JANK_PKG.NavigationBenchmarks#add_course_form" ;;
        semester_manage) echo "$JANK_PKG.NavigationBenchmarks#semester_manage" ;;
        rotate_today) echo "$JANK_PKG.LayoutBenchmarks#rotate_today" ;;
        rotate_week) echo "$JANK_PKG.WeekBenchmarks#rotate_week" ;;
        landscape_dock_drag) echo "$JANK_PKG.DockBenchmarks#landscape_dock_drag" ;;
        landscape_weeks_sheet) echo "$JANK_PKG.LayoutBenchmarks#landscape_weeks_sheet" ;;
        theme_toggle) echo "$JANK_PKG.LayoutBenchmarks#theme_toggle" ;;
        font_scale_20) echo "$JANK_PKG.LayoutBenchmarks#font_scale_20" ;;
        *) echo "未知场景：$arg" >&2; return 1 ;;
      esac ;;
  esac
}

TARGET=""
if [ -n "$SCENARIO" ]; then
  TARGET="$(scenario_target "$SCENARIO")" || { echo "无法识别场景参数：$SCENARIO（可用 S01–S21 或方法名）"; exit 2; }
  echo "== 单场景：$SCENARIO → $TARGET"
fi

# ---- trap：恢复系统状态 --------------------------------------------------------
restore_device() {
  echo "== 恢复系统状态（竖屏 / 浅色 / 1.0 字号）"
  "${ADB[@]}" shell "am force-stop $APP_ID; settings put system accelerometer_rotation 1; settings put system user_rotation 0; settings put system font_scale 1.0; cmd uimode night no" >/dev/null 2>&1 || true
}
trap restore_device EXIT INT TERM

# ---- 1. 编译 + 安装 benchmark 包 ------------------------------------------------
if [ "${SKIP_BUILD:-0}" != "1" ]; then
  echo "== 编译 benchmark 包与测试 APK"
  ./gradlew :app:assembleBenchmark :baselineprofile:assembleBenchmark || { echo "编译失败"; exit 1; }
  echo "== 安装 benchmark 包（同包名同签名，覆盖已装的 debug / release）"
  "${ADB[@]}" install -r -t "$BENCH_APK" | tail -1
fi

# ---- 2. 清后台 + 等系统回落（减少后台扫描 / 内存回收对帧耗时的干扰） ----------------
echo "== 清理后台进程并等待系统回落"
"${ADB[@]}" shell "am kill-all" >/dev/null 2>&1 || true
sleep 15
"${ADB[@]}" shell "cat /proc/loadavg; free -m | sed -n 2p" | tr -d '\r' | sed 's/^/   /'

# ---- 3. 跑之前注入种子数据（用户要求：先注入好再跑） ----------------------------
echo "== 注入种子数据（$SEED_ACTIVITY）"
"${ADB[@]}" shell "am force-stop $APP_ID; logcat -c; am start -W -n $SEED_ACTIVITY" >/dev/null
SEED_LINE=""
for _ in $(seq 1 100); do
  SEED_LINE="$("${ADB[@]}" shell "logcat -d -s HiSeed:I" | tr -d '\r' | grep -E 'SEED_DONE|SEED_FAILED' | tail -1)"
  [ -n "$SEED_LINE" ] && break
  sleep 0.1
done
if ! echo "$SEED_LINE" | grep -q "SEED_DONE"; then
  echo "种子数据注入失败：${SEED_LINE:-（logcat 里没有 HiSeed 标记）}"
  exit 1
fi
echo "   $SEED_LINE"
"${ADB[@]}" shell "am force-stop $APP_ID"

# ---- 4. 跑 Macrobenchmark ------------------------------------------------------
ARGS=(-Pandroid.testInstrumentationRunnerArguments.notClass="$NOT_CLASS")
if [ -n "$TARGET" ]; then
  ARGS+=(-Pandroid.testInstrumentationRunnerArguments.class="$TARGET")
fi
# 清掉上一次的原始输出，避免汇总到旧 JSON
rm -rf baselineprofile/build/outputs/connected_android_test_additional_output 2>/dev/null || true

echo "== 开始跑测试（全套约 20–30 分钟，单场景 1–3 分钟）"
./gradlew :baselineprofile:connectedBenchmarkAndroidTest "${ARGS[@]}"
GRADLE_RC=$?
if [ "$GRADLE_RC" -ne 0 ]; then
  echo "== 测试失败（exit=$GRADLE_RC）；仍然尝试汇总已产出的结果"
fi

# ---- 5. 汇总：JSON → perf-results/<日期>/ + docs/perf/BASELINE-<日期>.md ----------
DATE="$(date +%F)"
RESULT_DIR="perf-results/$DATE"
mkdir -p "$RESULT_DIR"
JSON="$(ls -t "$OUT_ROOT"/*/*benchmarkData.json 2>/dev/null | head -1)"
if [ -n "$JSON" ]; then
  cp "$JSON" "$RESULT_DIR/benchmarkData.json"
  echo "== 原始 JSON：$RESULT_DIR/benchmarkData.json"
  if [ -z "$TARGET" ] || [ "$GRADLE_RC" -eq 0 ]; then
    python3 tools/perf/summarize_baseline.py --input "$RESULT_DIR/benchmarkData.json" --date "$DATE"
  fi
else
  echo "== 没有找到 benchmarkData.json，未生成基线表"
fi

# ---- 6. 可选：装回 debug 包 ----------------------------------------------------
if [ "$INSTALL_DEBUG" = "1" ]; then
  echo "== 安装 debug 包（空数据，需要时重新登录 / 导课）"
  ./gradlew :app:assembleDebug && "${ADB[@]}" install -r app/build/outputs/apk/debug/app-debug.apk | tail -1
else
  echo "== 测试收尾已卸载被测 App；要装回 debug 包请加 --install-debug"
fi

exit "$GRADLE_RC"
