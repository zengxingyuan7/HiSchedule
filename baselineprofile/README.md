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
所以生成器里已经断言「加权绩点」和「每周课量」必须出现，没数据直接失败。

## 采集（会清空 App 数据，先备份）

instrumentation 收尾会**卸载被测 App**，本地登录态、课表、成绩缓存一起没。
所以顺序是：先让 debug 包登录并导入好 → 备份 → 采集 → 装回 debug 包 → 还原。

```bash
# 0. App 必须是 debug 安装（run-as 需要 debuggable），且已登录、有课表与成绩缓存
adb -s 36f654e2 shell am force-stop com.hischedule.app

# 1. 备份
adb -s 36f654e2 exec-out run-as com.hischedule.app tar cf - databases files shared_prefs > hs-data.tar

# 2. 采集（数据还在，页面会走真实内容）
./gradlew :baselineprofile:connectedBenchmarkAndroidTest

# 3. 装回 debug 包并还原数据
adb -s 36f654e2 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 36f654e2 push hs-data.tar /data/local/tmp/hs-data.tar
adb -s 36f654e2 shell run-as com.hischedule.app tar xf /data/local/tmp/hs-data.tar
adb -s 36f654e2 shell rm /data/local/tmp/hs-data.tar
```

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
