# 今日页视觉重做方案 · 把「今天」做成一块放大的课表

> 状态：**计划（2026-12-19），待拍板**。本轮只写方案 + 对照原型 `design/today-redesign.html`，不改代码。
>
> 范围：`ui/today/TodayScreen.kt`、`ui/design/AppTokens.kt`（新增一档字号）、`docs/UI_STYLE.md` 同步；新增两个今日页私有绘制件。
> 不动：`activeSemester` 取表口径、考试优先规则、每分钟 tick、数据层、玻璃 dock、其他页面、设计系统「颜色分三层」。

---

## 0. 先看原型

`design/today-redesign.html`（浏览器直接打开）：四台 412×915dp 机并排，**同一份数据**（周三 · 第 16 周 · 09:49，高等数学A 10:15 上课）：

1. **现状** —— 按 `TodayScreen.kt` 现版 1:1 重画
2. **新稿 · 浅色（下一节）**
3. **新稿 · 浅色（进行中）**
4. **新稿 · 深色（下一节）**

右上角「显示区块标注」可框出页头 / Hero / 今日清单 / 学期进度四块。

---

## 1. 先回答：不是缺功能，是缺主次

| 维度 | youwu 今日页 | 我们今日页（代码里的实际数值） | 读感差异 |
|---|---|---|---|
| 字号跨度 | 31 / 38 / **74sp** 三档分明 | 最大 22sp（课名），日期 28sp，倒计时 14–17sp | 没有「一眼落在哪」的主角 |
| 图形 | 96dp 24 刻度日表盘、20 周柱阵、分段条 | **0 个图形对象**，只有一根 2dp 进度线 | 整页只有字和圆角矩形 |
| 课程色面积 | 染色 Hero + 红条/红柱 + 着色数字 | 5dp 左色带 + 22dp 高小标签（占屏幕 < 2% 像素） | 有颜色，但压在最看不见的尺寸档 |
| 卡片节奏 | 画布 Hero → 单行列表 → 双格 Bento → 仪表盘 | 页头字 → 白卡 → 白卡（同圆角、同底色、同内边距） | 从头到尾一个形状 |
| 时间坐标 | 「今天过了 41%」「学期走到第 16/20 周」 | 只有「今天还剩 N 节」 | 看不到今天和学期的形状 |
| 页头 | 大标题 + 副标 + 右侧两枚圆钮 | 日期 28sp + 三个 76dp 入口挤左，右侧空约 150dp | 头重脚轻、左边挤 |

一句话：**一页里没有一个比别的更大的东西，没有一处被画出来的形状，颜色都缩在最小的尺寸档上。**

---

## 2. 六条具体原因

1. **没有主角。** 焦点卡 22sp 的课名只比清单行 15sp 大一号；整张卡约 140dp 高，清单卡也有 116dp 高——两张卡体量相近，白卡同色同圆角，页面就没有视觉焦点。youwu 的焦点是一个 74sp 的数字配 96dp 表盘，占屏宽的一半。
2. **没有一个图形。** 目光需要「形状」落脚。今日页所有信息都是文字 + 圆角矩形，连唯一的 2dp 进度条（仅进行中）也只有 2dp 高。
3. **课程色没出场。** `CourseTone` 有 `header / body / ink` 三件套，这里只用了 5dp 宽的 `ink` 竖带和一个 12sp 标签。浅色 `header`、`body` 被完全闲置。（规范里写得清楚：大面积柔和面用 `body`，小面积标记才用 `ink`——我们是把大面积留空了。）
4. **卡片节奏单一。** 所有块都是 `AppSurface` + 20dp 圆角 + 16dp 内边距，没有大小、明暗、疏密的变化，滚动起来像一列格式相同的表单。
5. **页头失衡。** 三个 76dp 入口从左排，总宽 228dp，屏幕内容宽 380dp，右侧空出 152dp；日期只有 28sp，撑不住这一页。
6. **最该放大的数字没放大。** 今日页唯一「活」的数字是倒计时/钟点，它只以 14–17sp 缩在卡片右上角。

---

## 3. 不照搬 youwu 的部分（守我们的规矩）

| youwu 的做法 | 为什么不搬 | 我们取什么 |
|---|---|---|
| 天气 / 待办 Bento 两格 | 我们没有天气与作业数据源，**不编假数据** | 用真实数据做「学期进度卡」 |
| 环境柔光 + 48dp 网格 + 玻璃卡片 | 2026-12-17 已定：数据页不铺柔光，基底是纯系统灰阶 | 保留灰底白卡；把层次交给一块**染课程色**的 Hero |
| 74sp Barlow 压缩体、工程仪表风 | 字体不是重点，「尺度对比」才是；字体沿用系统字 | 新增一档 52sp 等宽数字 token |
| 全局红色强调 | 我们只有 `Accent` 蓝一个交互色，课程色才是内容色 | Hero 用课程三件套染色；当前周用 `Accent`（和选周器同一语义） |
| 4 tab、不同底栏 | 底栏刚定稿，不动 | 原样 |

---

## 4. 方案：三个动作

1. **给一个主角 —— 把焦点课做成「放大的课表格子」。**
   课表格子的语言是 `body` 底 + 顶部 `header` 横带 + `ink` 彩字。Hero 原样放大这套语言：整张卡 `tone.body` 染底、顶部 6dp `tone.header` 横带、大钟点用 `tone.ink`，旁边配 96dp 的 24 小时日表盘。一眼认得出是哪门课——**和课表里那块格子同色、同结构**。
2. **画两个真实图形 —— 让时间和学期看得见。**
   - **DayDial**：今天过了多少（百分比 + 圆弧）、现在几点（24 根整点刻度 + 当前点）。
   - **20 周柱阵**：每周课时数（用 `weeksExpr` 真算），已过 / 本周 / 未到三档，和 youwu 的学期仪表盘同一个功能位。
3. **重排节奏 —— 四块不同重量。**
   页头（画布大字）→ Hero（染底、最大）→ 白卡清单（28% 安静）→ 白卡仪表盘（图形收尾）。有起、有落、有收。

---

## 5. 版面规格（自上而下）

### 5.1 页头

- 日期：`headlineMedium`（28sp）→ **`AppType.Display` 36sp / lineHeight 42sp / Bold**；副标「周三 · 第 16 周」12sp `TextSecondary` 不变。
- 三入口：`Row` 里每格 **`Modifier.weight(1f)` 三等分整行**；`FlatIconAction` 组件本身不动（22dp 裸描边图标 + 12sp Medium 文字 + 64dp 高）。
  - 这会改写 `TodayScreen.kt` 里「每格定宽 76dp、从左往右排」的旧约定（见 §9 拍板 ③）。
- `FadeAwayTitle` 保留，`distance = 96.dp` 先不动，上真机看大字缩小的落点再定。

### 5.2 Hero「此刻」卡

外形：`Surface(shape = RoundedCornerShape(AppRadius.Card), color = tone.body)`，左右外边距 `ScreenPadding`（16dp），无阴影。卡片顶部 **6dp `tone.header` 横带**（与课表单节横带同厚，被卡片圆角裁切）。内容内边距 14/16/16。

| 行 | 内容 | 规格 |
|---|---|---|
| ① | 状态标签 ｜ 倒计时 | 左：`AppTag(container = AppSurface, content = tone.ink)`（白/深灰小胶囊，不用实心色块：深色模式下实心浅色底会刺眼）；右：`AppTabular` 13sp SemiBold `tone.ink` |
| ② | 大钟点 ｜ 日表盘 | 左：`AppType.Metric` 52sp / 56sp / Bold / `tone.ink` / `AppTabular`，下方 12sp Medium caption（`tone.ink` 80%）；右：`DayDial` 96dp |
| ③ | 课名 | `AppType.Hero` 22sp / 28sp / Bold / `TextPrimary`，最多 2 行省略 |
| ④ | 节次 · 时刻 | 13sp `TextSecondary`：`第 3–4 节 · 11:50 下课`（进行中写「10:15 上课」；**不重复**大数字那个时刻） |
| ⑤ | 地点 · 老师 | 沿用现实现：`MapPin` 14dp + 完整地点原文（`TextPrimary`）+ `· 老师`（`TextSecondary`） |
| ⑥ | 进度条（仅进行中） | `ThinProgress` 2dp，轨道 `tone.header`、已过 `tone.ink`，保留 |

**大钟点取哪个时刻**：取「下一个关键时刻」——下一节/即将开始 = **上课时刻**，进行中 = **下课时刻**；倒计时仍按原来的 `startCountdown` / `nowCountdown` 文案放右上。

| 状态 | 标签 | 右上倒计时 | 大数字 | caption | ④ 行 | ⑥ 进度条 |
|---|---|---|---|---|---|---|
| NEXT（> 30 分） | 下一节 | `X 小时后开始` | 上课时刻 | 上课时间 | 第 X–Y 节 · 下课时刻 | 无 |
| NEXT（≤ 30 分） | 即将开始 | `X 分钟后开始` | 上课时刻 | 上课时间 | 同上 | 无 |
| NOW | 进行中 | 还剩 X 分钟 | 下课时刻 | 下课时间 | 第 X–Y 节 · 上课时刻 | 有 |
| 缺时刻 | 照旧 | 不出倒计时 | 能取到的一端；两端都缺则显示 `第 X–Y 节`（`AppType.Title`） | 省略 | 只留节次 | 无 |

- 大数字只显示 `HH:mm`（`TimeLabel`），判断 `end` 为空时退回 `start`；都空走降级，不显示 `--:--`。
- 右上倒计时、标签、进度条全部沿用现有函数（`nowCountdown` / `startCountdown` / `progressAt` / `isStartingSoon`），只换排布。

### 5.3 DayDial（24 小时日表盘，96dp，新增私有绘制件）

- 圆环：半径 33dp、粗 4dp，从正上方（00:00）顺时针。
  - 轨道 `tone.header`；已过弧 `tone.ink`，圆头；角度 = `当日已过分钟 / 1440`。
- 外圈 24 根整点刻度：半径 40.2 → 45.2dp、粗 2dp、圆头；已过的整点 `tone.ink`，其余 `tone.ink.copy(alpha = 0.24f)`。
- 当前时刻点：半径 4.6dp `tone.ink`，2.5dp `tone.body` 描边（把弧线断开的那一下）。
- 中心：`41%`（`AppType.Title` 17sp / Bold / `AppTabular` / `tone.ink`）＋ `今天`（`AppType.Micro` 10sp / Medium / `tone.ink` 78%）。
- 数据：`dayProgress = (now.toLocalTime().toSecondOfDay()) / 86400f`，只依赖已有的每分钟 `now`，不加定时器。
- 语义：`contentDescription = "今天已过 41%"`；Canvas 自绘；颜色全部参数传入（来源 `ui/theme`），绘制件里不写色值。
- 考试日：同骨架，参数换 `ink = WarningInk`、`track = InteractionPale`、`hole = WarningBg`（浅色会偏淡，实施时看真机再决定考试日是否省略表盘）。

### 5.4 今日清单（不动）

白卡、58dp 行高、3×34dp 色条、36dp 时间列、`CardDivider` 缩进 71dp、文案「今天还剩 N 节」全部保持。Hero 是唯一的大色块，清单越安静越衬得出来。

### 5.5 学期进度卡（新增，只用已有真实数据）

- 数据：
  - `currentWeek = currentTeachingWeek(semester, today)`（已有）
  - `weekCounts[w] = courses.count { w in WeekExpression.parse(it.weeksExpr, totalWeeks) }`，`w = 1..totalWeeks`
  - 本周课时 = `weekCounts[currentWeek - 1]`
- **显示条件**：`semester != null && currentWeek in 1..totalWeeks && weekCounts.any { it > 0 }`。没有开学日、今天在学期外、空表 → 整张卡不画，不编数据、不猜周次。
- 外观：`Surface(AppSurface, AppRadius.Card)`，padding 16，margin-top 16。
  - 两列统计：
    - 左：`16`（36sp / 40sp / 700 / `AppTabular` / `TextPrimary`）+ `/ 20 周`（13sp `TextSecondary`）；标签 `教学周`（12sp `TextSecondary`）
    - 右：`14` + `节`；标签 `本周课时`
  - 柱阵：高 52dp，`totalWeeks` 根等宽（间距 3dp，圆角 3dp）；高度 = `value / max × 52`，0 值最少 4dp 短桩。
  - 配色：已过 `InteractionInk` 86%、**本周 `Accent`**、未到 `InteractionPale`。本周用 `Accent` 是「当前选中」语义，和选周器里唯一的蓝一致；不新增图表色。
  - 轴标：只标两端 `第 1 周` / `第 20 周`（10sp Medium `TextSecondary`）。
- 入场：首帧柱子自下长到目标高度（一次，不循环；做法可参照 `ScoreDistributionBar.active` 的错峰）。
- 若 `totalWeeks > 20`（最多 25），柱更窄仍排得下；`totalWeeks` 很小时退化为「少几根宽柱」，不特殊处理。

### 5.6 其他状态

| 状态 | 画法 |
|---|---|
| 有表有课、今天没课 | 白卡占原 Hero 位（`AppSurface`、`AppRadius.Card`、最小高 148dp）：居中 `EmptyScheduleHint("今天没有课")` + 下一节一行（沿用现文案）；不画清单；学期卡照常 |
| 今天的课都上完 | 白卡「收尾卡」：`今天的课都上完了`（`AppType.Title` 17sp `TextPrimary`）＋ 下一节 `dayLabel HH:mm` 用 `AppType.Display` 36sp 显示（如「周一 08:10」）+ 课名 15sp `TextPrimary`；没有下一节只留第一句；学期卡照常 |
| 没有课表 / 空表 | 维持现白卡 + 现有三档 `EmptyScheduleHint` 文案；不显示学期卡 |
| 考试日 | Hero 同骨架换 Warning 色组：`WarningBg` 底 + `WarningInk` 6dp 顶带、大数字 `WarningInk`；标签「期末考 · 待考 / 即将开考 / 进行中」；大数字 = 开考时刻（进行中 = 结束时刻）；其余考试仍走 `TodayExamList`，课程只留清单 |
| 深色模式 | 自动跟随语义色：Hero 用 `DarkCourseTones`（`body` 深染底 / `header` 深色带 / `ink` 亮彩字）；原型第 4 台已验 |

---

## 6. 设计系统改动

1. **`AppType.Metric = 52.sp`（新增第 9 档）**：只给「一屏一个的即时数字」（今日页 Hero 钟点）。
   - `ui/design/AppTokens.kt` 的 KDoc 同步；`docs/UI_STYLE.md` §3 字号表加一行、「只有这八档」改「九档」；`ui_guard.py` 若校验档位列表需一并确认（只校验色值/字号常量是否来自 AppType 的话无需改）。
2. **不新增颜色 / 间距 / 圆角 token**：Hero 用课程三件套，表盘与柱阵只用现有语义色。
3. **新增页面私有绘制件**：
   - `DayDial`（今日页专用，Canvas）
   - `SemesterPulseCard` + 柱阵（今日页专用，Canvas 或 Box 列）
   - 可放 `ui/today/TodayScreen.kt` 末尾；若嫌文件大，拆 `ui/today/TodayHero.kt` / `ui/today/SemesterCard.kt`（数据与逻辑仍留 `TodayScreen.kt`）。**别**在只有这一页用的时候往 `ui/components/` 塞业务件。
4. **`FlatIconAction` 不改**：只改调用处的排布（`width(ShortcutCellWidth)` → `weight(1f)`），删掉 `ShortcutCellWidth`，同步改 KDoc 与 `UI_STYLE.md` 里的入口描述。
5. 收尾更新 `.workbuddy/memory/`（当日日志 + 相关分册）。

---

## 7. 实施步骤（按提交粒度）

1. **Token**：`AppTokens.kt` 加 `Metric`；`UI_STYLE.md` 字号表同步；`./gradlew uiGuard` 仍 0。
2. **Hero**：新增 `DayDial`；重写 `FocusCard`（染底、顶带、大钟点、表盘、时刻文案）；先把 NEXT / NOW 两态跑通。
3. **页头**：日期换 `AppType.Display`；三入口改三等分。
4. **学期卡**：算 `weekCounts`、加 `SemesterPulseCard`、接在清单后；无数据不渲染。
5. **状态收口**：收尾卡、空态卡（对齐 Hero 占位与间距）、考试 Hero（Warning 色组）、深色走查。
6. **验证**：`./gradlew uiGuard` → `./gradlew assembleDebug` → `adb -s 36f654e2 install -r …`（debug 覆盖安装）；真机观感由用户本人看。
7. 文档与记忆归档。

---

## 8. 验收

- `./gradlew uiGuard` 0 错误；`assembleDebug` 通过；不新增依赖；不改数据层与业务口径。
- 页面代码里无 `Color(0x…)`、无 `N.sp`、无 `N.dp` 魔法数（除本页私有常量的表盘直径等，按现有 `private val` 惯例）。
- 状态逐项过一遍：NEXT / 即将开始 / NOW / 缺时刻 / 缺结束时间 / 今天没课 / 课都上完 / 无课表 / 空表 / 考试日 / 深色。
- 360dp 宽度不挤（`10:15` 52sp + 表盘 96dp 仍在一行内）；课名两行省略不撑破卡。
- 不新增说明性小字、不出现「今天已过 41%」之外的装饰文案（表盘中心「今天」除外）、不编造天气/待办等假数据。

---

## 9. 要你拍板的五件事

| # | 事项 | 推荐 | 备选 / 代价 |
|---|---|---|---|
| ① | Hero 的大数字放什么 | **关键时刻钟点**（`10:15` 上课 / `11:50` 下课），倒计时留在右上 13sp | 倒计时分钟数当大数字（更「急」，但超过 1 小时读数别扭） |
| ② | Hero 底色 | **`tone.body` 整块染底 + 顶部 6dp `tone.header`**（和课表格子同语言） | 保持白卡，只把顶部色带加粗（更保守，但颜色仍然不够） |
| ③ | 页头 | **日期升 `Display` 36sp；三入口改三等分整行**（改写「76dp 定宽左排」旧约定） | 保持现状（不动旧约定，但页头右侧仍空 150dp） |
| ④ | 学期进度卡 | **加**（有开学日且该学期有课才显示） | 不加，只做 Hero 与页头 |
| ⑤ | 考试日 Hero | **同骨架换 Warning 暖色**（与课程 Hero 一致） | 保持现考试焦点卡 |

> 本轮不做：成绩 / 绩点 Bento（等确定它该不该出现在今日页）、天气、周课表改动、底栏改动。
