# Baseline Profile 采集

`:baselineprofile` 是一个 Macrobenchmark 模块，只做一件事：在真机上把 App 的热路径跑一遍，
产出 `app/src/main/baseline-prof.txt`，让 ART 预编译这些类，冷启动和首次进二级页不再现编译。

## 前置

- macrobenchmark **必须 ≥ 1.4.x**：1.3.x 在 Android 16/17 上解析不了 `am start -W`，
  报 `Unable to confirm activity launch completion`（一加 Ace 3 Pro / Android 17 实测）。
- 一加 / ColorOS：开发者选项里开 **USB 调试（安全设置）** 和 **禁用权限监控**。
- 拉 Google Maven 慢时先解决网络，否则 `benchmark-macro` 那个 aar 会 Read timed out。

## 必须先有数据

空数据采出来的 profile 只覆盖启动和导航：

| 类 | 空数据 | 有数据 |
|---|---|---|
| `GradeSummaryCard` / `HeroMetricCardKt` | 0 | > 0 |
| `ScoreDistributionBar` / `TermRailPicker` | 0 | > 0 |
| `TodaySlot`（议程卡里的课） | 0 | > 0 |

原因：成绩缓存为空时页面渲染的是 `LoginRequiredHint`，汇总卡与列表根本不组合。
所以生成器里断言「加权绩点」「共 55 门」「累计 55 门课程」「即将进行 · 12 场」等必须出现，没数据直接失败。

## 采集（无需备份，生成器自己注入种子数据）

生成器开头用 benchmark 变体里的 `SeedDataActivity` 把 `perf-fixture.json` 整库覆盖注入
（3 学期 / 64 时段 / 19 门课 / 35 场考试 / 56 条成绩，未登录、浅色、1.0 字号），
**不依赖手机上原有的数据，也不用先登录或备份**；测试收尾 UTP 会卸载被测 App。

```bash
./gradlew :baselineprofile:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.hischedule.baselineprofile.BaselineProfileGenerator
```

生成器只走**正常使用**路线：冷启动 → 今日页 → 成绩 / 成绩分布 / 考试 / 空教室 → 课表（翻周、选周浮层、
加号菜单、课程详情、手动添课 + 节数滚轮）→ 我的（教学周数、课表管理）→ 回今日。
不录横屏旋转、深浅色切换、字号切换这类改系统设置的路径（预热只服务日常打开即用的场景）。

注意：

- `BaselineProfileRule.collect` 会重复迭代直到 profile 稳定（最多 15 轮），每轮约 40–50 秒，
  实测约 10 轮 / 10 分钟，成功日志里有 `Profiles stable in iteration N`。
- 一加 / ColorOS 装完被测包后可能弹系统「安装完成」页挡住 App（测试会卡在等首屏），
  跑的时候留意一下，弹出来按返回关掉即可。
- 采集期间不要动手机；跑完 `finally` 会恢复竖屏 / 浅色 / 1.0 字号。

## 取产物并核对

```bash
D="baselineprofile/build/outputs/connected_android_test_additional_output/benchmark/connected"
cp "$D/<设备>/BaselineProfileGenerator_generate-startup-prof.txt" app/src/main/baseline-prof.txt
```

核对这几个计数都 **> 0**，否则说明路线没走全、别发版：

```bash
for s in ui/grade/GradeScreenKt ui/week/WeekScreenKt GradeSummaryCard \
         ScoreDistributionBar TermRailPicker HeroMetricCardKt ui/today/TodayScreenKt; do
  printf "%-34s %s\n" "$s" "$(grep -c "$s" app/src/main/baseline-prof.txt)"
done
```

最后 `./gradlew assembleRelease`，确认 `unzip -l app/build/outputs/apk/release/app-release.apk | grep dexopt`
里有 `assets/dexopt/baseline.prof`。

## 什么时候要重采

页面结构大改（尤其首屏、成绩页、课表网格）、或主要依赖升级之后。profile 只是「这次跑到的类」，
代码换了路径它就过期了。

---

# Jank 性能基线套件（S01–S21）

同一个 `:baselineprofile` 模块里还有一套**帧耗时 / 掉帧**基线用例（`com.hischedule.baselineprofile.jank.*`），
和上面的 profile 采集互不影响；跑基线时用 `notClass` 把 `BaselineProfileGenerator` 排除掉。
说明见 `docs/PERF_BASELINE.md`，方案与场景表见 `docs/PERF_BASELINE_PLAN.md`。

```bash
# 一键：装 benchmark 包 → 清后台 → 注入种子数据 → 跑 S01–S21 → 汇总 docs/perf/BASELINE-<日期>.md
tools/perf/run_baseline.sh

# 单场景（编号 / 方法名 / Class#method）
tools/perf/run_baseline.sh S04
tools/perf/run_baseline.sh dock_drag_switch

# 跑完装回 debug 包（空数据）
tools/perf/run_baseline.sh --install-debug
```

注意事项：

- **不需要备份数据**：用例数据来自 `app/src/benchmark/assets/perf-fixture.json`（由 `tools/perf/gen_fixture.py`
  生成），由 benchmark 变体里的 `SeedDataActivity` 整库覆盖注入；脚本在跑之前先注入好，每个用例也会自己再注入一次。
  测试收尾 UTP 会卸载被测 App，跑完手机上不再有 App。
- 种子入口只在 `benchmark` 变体里（`app/src/benchmark/` 源集），debug / release 包不含它。
- S16–S21 会临时改系统方向 / 深浅色 / 字号，用例 `finally` 与脚本 `trap` 都会恢复（竖屏、浅色、1.0 字号）。
- 改 fixture 后同步改 `PerfHarness.kt` 顶部的 `SEED_*` 断言常量。
- `BaselineProfileGenerator` 已重写为只走正常使用路线（不带横屏 / 深浅色 / 字号切换），
  开头自动注入种子数据；今日页就绪断言与 Jank 套件共用 `waitTodayReady`（议程卡状态字 / 当日空态文案 + 快捷入口 + dock 三项）。
- 今日页内容随运行时刻变化：当天还有课时是议程卡（「进行中 / 下一节」+「今天 5 节 · 21:10 结束」），
  21:10 之后换成「今天的课都上完啦」空态。以今日页为起点的场景（S01 / S04 / S05 / S18 等）对比基线时尽量选同一时段。
