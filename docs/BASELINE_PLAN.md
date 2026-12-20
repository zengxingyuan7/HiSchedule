# Baseline Profile 采集与卡顿消除计划

> 状态：**已执行（2026-12-20）**。计划 + 测试数据 + 采集 + 校验 + 还原全流程已跑通，结果见第八节。
> 配套数据：`baselineprofile/test-data/baseline-fixture.json`（完整备份格式，备用；本次真机有真实数据，未用它）。
> 采集原理与命令以 `baselineprofile/README.md` 为准；本文只补「数据怎么造、流程怎么走、卡顿怎么消」。

---

## 一、目标与边界

**目标**

1. 采集一份「带真实数据」的 Baseline Profile，让 ART 预编译冷启动 + 首次进二级页走到的类，消除首次执行的 JIT 编译卡顿。
2. 建立一套可复用的「测量 → 定位 → 优化 → 验证」流程，用来消除其余卡顿。

**边界（必须先分清，否则会白优化）**

| 卡顿类型 | 表现 | 归谁解决 |
|---|---|---|
| 首次执行编译 | 冷启动慢、第一次进成绩页首帧 ~150ms | **Baseline Profile**（本计划主线） |
| 运行时重组 / 组合 | 切 tab 掉帧、滑动课表卡、翻周顿一下 | 代码优化线（见第五节），profile 帮不上 |
| IO / 网络等待 | 登录、刷新成绩转圈 | 不属于卡顿，属正常等待 |

Baseline Profile 只记录「这次跑到的类」，代码路径一改就过期；它不是万能加速。

---

## 二、现状盘点

- 生成器 `BaselineProfileGenerator.kt` 已覆盖四段：冷启动（含欢迎页跳过）→ 今日页 → 成绩页 → 课表页，且**每个跳转都有断言**（2026-12-20 修：过去用 `?.click()` 静默跳过，采出空 profile）。
- 生成器还有两条数据断言：今日页必须有「每周课量」、成绩页必须有「加权绩点」。空数据会直接失败——这是防止再采出只覆盖空页面的保险。
- 现有 `app/src/main/baseline-prof.txt` 24598 行，关键类覆盖计数：

  | 类 | 计数 | 类 | 计数 |
  |---|---|---|---|
  | `ui/grade/GradeScreenKt` | 106 | `GradeSummaryCard` | 4 |
  | `ui/week/WeekScreenKt` | 277 | `ScoreDistributionBar` | 9 |
  | `ui/today/TodayScreenKt` | 81 | `TermRailPicker` | 55 |
  | `HeroMetricCardKt` | 7 | | |

  这些是上一版的产物。今日页 2026-12-19 重做、更新双源 2026-12-19 改过，**页面路径已变，需要重采**。

- 硬性约束（踩过的坑，别退回去）：
  - macrobenchmark **≥ 1.4.x**：1.3.x 在 Android 16/17 上报 `Unable to confirm activity launch completion`。
  - 一加 / ColorOS：开发者选项开 **USB 调试（安全设置）** + **禁用权限监控**。
  - instrumentation 收尾会**卸载被测 App**：本机登录态、课表、成绩缓存一起没。采集前后必须备份 / 还原。

---

## 三、测试数据（已产出：`baselineprofile/test-data/baseline-fixture.json`）

**格式**：完整备份 JSON（`kind=backup`, `version=1`），与 `BackupJson.kt` 的 `backupToJson/parseBackup` 双向兼容。走 App 自带「我的 → 数据 → 恢复备份」导入，不改数据库、不碰 DataStore 二进制。

**内容**

| 项 | 值 | 为什么这样造 |
|---|---|---|
| 学期 | 1 张，开学日 `2026-11-30`（周一），20 周 | 今天 `2026-12-20` 落在第 3 周，`currentTeachingWeek` 在 1..20 内 → 页脚「每周课量」出现 |
| 课程 | 18 门，**周一到周日每天都排**，周日 4 门分散在 1/3/5/9 节 | 保证任意一天采集今日页都有课；周日覆盖早中晚，议程卡（焦点格 + 行）必被组合 |
| 周次 | 全部 `1-20周` | 每周课量柱阵每周都 > 0，page foot 稳定出现 |
| 成绩 | 72 条，跨 6 个学期，分数 55–96，五档齐全 | 触发汇总卡、`TermRailPicker`（多学期才能切）、`HeroMetricContent`、成绩分布五段、课程行 |
| 考试 | 3 场未来考试 | 教育页有内容（生成器路线不进考试页，纯备料）；不排今天，避免干扰今日页焦点格 |
| 作息 | 内置默认 10 节 | 与 `DEFAULT_PERIOD_TIMES` 一致，节次时间算得出来 |
| 设置 | 选中上面那张学期、`lastViewedWeek=3`、关自动更新 | 今日页/课表页有数据；关自动更新避免采集时后台网络请求抖动 |

**数据纯度**：全部编造，姓名为常见姓氏占位，无学号、无密码、无 CAS 票据、无真实学期码。符合「不落敏感数据」约定。

**校验结果**（已跑）：结构符合 `parseBackup` 全部约束；`termKey` 匹配 `TERM_KEY_PARTS` 正则；今天第 3 周周日；五档分数 14/19/19/16/4 —— 两个断言 + 全部目标组件都能触发。

---

## 四、执行流程

### 阶段 0 · 前置（一次性）

1. 确认设备 `36f654e2` 已连、ColorOS 两个开关已开。
2. 确认 `gradle/libs.versions.toml` 里 benchmark macro ≥ 1.4.x。
3. **备份用户真实数据**（恢复测试数据会整库覆盖）：
   ```bash
   adb -s 36f654e2 shell am force-stop com.hischedule.app
   adb -s 36f654e2 exec-out run-as com.hischedule.app tar cf - databases files shared_prefs > hs-user-backup.tar
   ```
4. 编译 debug 包装上（debug 用 release 签名，可覆盖不丢数据）。

### 阶段 1 · 导入测试数据

```bash
adb -s 36f654e2 push baselineprofile/test-data/baseline-fixture.json /sdcard/Download/
```
App 内：「我的 → 数据 → 恢复备份」→ 选 `baseline-fixture.json` → 确认「替换本机数据」。
导入后人工确认：今日页有课 + 底部「每周课量」、成绩页显示「加权绩点」、课表页有课程格子。

### 阶段 2 · 测基线（推荐，用于量化「卡顿消除了多少」）

新增一个 `StartupBenchmark`（`StartupTimingMetric` + `FrameTimingMetric`），在**导入测试数据后**跑一次，记录 `timeToFullDisplay` / `startupDuration` 和首帧 jank 作为对照基线。这一步是「消除卡顿」的度量尺，没有它只能凭手感。

> 若本轮只要 profile、不量化，可跳过；但后面无法证明优化有效。

### 阶段 3 · 采集

```bash
./gradlew :baselineprofile:connectedBenchmarkAndroidTest
```
采集会卸载 App。**跑之前先 `force-stop`**，确保冷启动。

### 阶段 4 · 取产物 + 校验覆盖

```bash
D="baselineprofile/build/outputs/connected_android_test_additional_output/benchmark/connected"
cp "$D/<设备>/BaselineProfileGenerator_generate-startup-prof.txt" app/src/main/baseline-prof.txt

# 关键类计数必须全部 > 0，否则说明路线没走全，别发版
for s in ui/grade/GradeScreenKt ui/week/WeekScreenKt GradeSummaryCard \
         ScoreDistributionBar TermRailPicker HeroMetricCardKt ui/today/TodayScreenKt; do
  printf "%-34s %s\n" "$s" "$(grep -c "$s" app/src/main/baseline-prof.txt)"
done
```

### 阶段 5 · 打包验证

```bash
./gradlew assembleRelease
unzip -l app/build/outputs/apk/release/app-release.apk | grep dexopt   # 应有 assets/dexopt/baseline.prof
```

### 阶段 6 · 还原用户数据

```bash
adb -s 36f654e2 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s 36f654e2 push hs-user-backup.tar /data/local/tmp/hs-user-backup.tar
adb -s 36f654e2 shell run-as com.hischedule.app tar xf /data/local/tmp/hs-user-backup.tar
adb -s 36f654e2 shell rm /data/local/tmp/hs-user-backup.tar
```
`hs-user-backup.tar` 含真实凭据，用完即删，不进项目、不进记忆。

---

## 五、消除卡顿的闭环（profile 之外的另一条线）

Baseline Profile 只解决「首次执行编译」。剩下的卡顿按下面循环处理：

1. **测量**：用 Macrobenchmark 的 `FrameTimingMetric` / `JankStats` 记录各页掉帧率，配合 `perfetto` / System Trace 看主线程堆栈。先有数字，再动手。
2. **定位**：区分是「首次编译」「过度重组」「首帧组合量过大」还是「IO 阻塞」。
   - 组合量过大的典型：成绩页曾把 65 门课 × 所有学期一次性塞进 Column → 首帧卡；已改成只组合当前学期。
   - 切 tab 延迟的典型：未预热 tab 第一次点开要现组合整页 → 已加启动预热两页。
3. **优化**：只改 token / 公共组件、让页面迁就组件；复用项目已有约定（见 `MEMORY.md`「tab 切换性能」「界面 = 设计系统」）：
   - `AppRoot` 不在组合体直接读 `tabIndex`，交给 lambda / `snapshotFlow`；
   - `LocalTabVisible` 下发稳定对象，切 tab 不标脏整页；
   - 正则 / 解析器提常量（`WeekExpression` 已做）；
   - 玻璃层遵守五条禁令（见 `GLASS.md`）。
4. **验证**：同一台设备、同一套测试数据，优化前后跑同一组 benchmark 对比；`uiGuard` 0 错误、`assembleDebug` 通过、装真机。
5. **固化**：页面结构大改或依赖升级后重采 profile（见 `README.md`「什么时候要重采」）。

---

## 六、验收清单

- [ ] 测试数据导入后两个断言页面都有内容（每周课量 / 加权绩点）。
- [ ] profile 六个关键类计数全部 > 0。
- [ ] release APK 含 `assets/dexopt/baseline.prof`。
- [ ] （若测基线）冷启动 / 首帧指标优于优化前，有数字对比。
- [ ] 用户真实数据已还原，临时 tar 已删除。
- [ ] 当天工作日志已追加，`.workbuddy/tmp/` 已清空。

---

## 七、风险与建议

- **时间敏感**：测试数据按 `2026-12-20` 造（开学日 11-30 → 第 3 周）。若很久以后重跑，`currentTeachingWeek` 可能超出 20 周 → 页脚「每周课量」消失 → 断言失败。重跑前按当天日期改 `startDate`（改成采集日往前 2~3 周的周一即可）。
- **生成器可增强（本轮未改）**：成绩页汇总卡是 `HorizontalPager` 两页（汇总 / 分布），生成器目前只断言「加权绩点」、未滑到分布页。现有 profile 里 `ScoreDistributionBar=9` 说明相邻页被组合到了，但为稳妥，建议后续在生成器里加一步左右滑 Pager，把分布页显式跑一遍。
- **不要把 fixture 当正式数据**：它是编造的，只用于采集；采集后务必还原用户备份。

---

## 八、执行结果（2026-12-20）

**数据采集用真实数据，不用 fixture**：真机 v1.4.2 上有 25 门课 / 65 条成绩 / 1 张学期，成绩页断言（加权绩点）本就满足。但今天 `12-20` 是第 16 周周日，原周日课程周次是「3周」「6-10周」，今天排不上课 → 今日页议程卡课程行不会被组合。所以**完整备份后，往库里临时注入 5 门「周日、1-19周、节次分散（1/3/5/7/9）」的基线课**，让议程卡焦点格 + 多行动作都走到；采集后整套还原，注入课清零。

**生成器增强**：成绩页断言「加权绩点」之后，新增一步点「成绩分布」标签切到分布 Pager，并断言「累计 X 门」统计行——把 `ScoreDistributionBar` 的 `active=true` 柱子生长路径显式跑实（过去只靠 Pager 预组合相邻页，不稳定）。

**关键类覆盖计数**（新 profile vs 旧）：

| 类 | 旧 | 新 | 类 | 旧 | 新 |
|---|---|---|---|---|---|
| `ui/grade/GradeScreenKt` | 106 | 123 | `ScoreDistributionBar` | 9 | **20** |
| `ui/week/WeekScreenKt` | 277 | 281 | `TermRailPicker` | 55 | 55 |
| `ui/today/TodayScreenKt` | 81 | 96 | `HeroMetricCardKt` | 7 | 7 |
| `GradeSummaryCard` | 4 | 15 | | | |
| `AgendaCard` / `AgendaRow` | 0 / 0 | **15 / 1** | `TodaySlot` | 0 | **16** |

全部 > 0；议程卡（`AgendaCard`/`AgendaStatusCell`/`AgendaRow`/`TodaySlot`）是本次从 0 补上的最大缺口。

**打包**：`assembleRelease` 通过，APK 内确认 `assets/dexopt/baseline.prof`（9701 B）+ `baseline.profm`。

**还原校验**：采集卸载 App → 装回 debug 包 → 从备份整套还原（数据库 / DataStore / 登录态 / 票据 / WorkManager 库）。还原后核对：25 门课 / 65 条成绩 / 1 学期 / 注入残留 0 —— 与采集前完全一致，零污染。含凭据的临时 tar 已删除，设备 `/data/local/tmp` 无残留。

**验收清单**：全部勾选（见第六节）——两个断言页面有内容、七个关键类计数 > 0、release APK 含 baseline.prof、用户数据已还原、临时文件已清、日志已记。测基线（阶段 2）本轮未做：用户要的是「跑 baseline + 消除卡顿流程」，profile 已落地；量化对照可后续加 `StartupBenchmark` 再补。
