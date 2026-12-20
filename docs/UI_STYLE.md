# UI 设计系统：组件、token 与硬规矩

> 这份文件是**唯一**的界面规范。写任何界面之前先读它；找不到需要的组件时，
> 加一个公共组件，而不是在页面里就地写。
>
> 校验：`./gradlew uiGuard`（等价 `python tools/ui_guard.py`，加 `--strict` 看历史遗留）。

---

## 1. 一句话原则

**页面里不出现数值、不出现色值、不出现新的控件长法。**
所有视觉只有两个来源：`ui/theme`（颜色）与 `ui/design` + `ui/components`（尺寸、组件）。

如果某个页面需要一种「还没有的设计」，那说明设计系统少了一件东西 ——
把它加进公共层，写清楚什么时候用，然后再用。**不要让页面自己长出第二种胶囊。**

---

## 2. 新界面怎么开第一步

1. 在下面第 4 节找有没有现成的骨架 / 组件。
2. 有 → 直接用，一个 `dp`、一个 `sp`、一个色值都不要在页面里写。
3. 没有 → 判断它属于哪一类：
   - 只是数值（间距、字号、圆角、时长）→ 补进 `ui/design/AppTokens.kt`（`AppSpacing` / `AppRadius` / `AppType` / `AppMotion`）。
   - 是一个控件（按钮、标签、提示、行）→ 加进 `ui/components/` 或 `ui/design/`，**public**，KDoc 写「什么时候用 / 什么时候别用」。
   - 是某页专用的业务面板（例如选学期、选周次）→ 仍放 `ui/components/`，命名带业务含义。
4. 更新本文件第 4 节的表。
5. 跑 `./gradlew uiGuard`，必须 0 错误。

---

## 3. Token（`ui/design/AppTokens.kt`）

### 间距 `AppSpacing`

| token | 值 | 用在哪 |
|---|---|---|
| `Hairline` | 1dp | 分割线、描边（实际是 1 物理像素，见 `SettingsDivider`） |
| `Xs` | 4dp | 图标与文字之间那档最小呼吸 |
| `Sm` | 8dp | 组内元素之间 |
| `Md` | 12dp | 卡片之间、段落之间 |
| `Lg` | 16dp | 页面左右留白、卡片内左右缩进 |
| `Xl` | 20dp | 一组内容与下一组之间 |
| `Xxl` | 28dp | 页面底部留白 |

### 圆角 `AppRadius`

`Card` 20dp（今日页卡片 / 课程块）· `Panel` 22dp（弹窗 / 大玻璃面板）· `Media` 14dp（图片块）·
`Tag` 6dp（`AppTag`）· `Chip` 10dp（提示条小按钮）· `Capsule`（正圆头，**不写具体半径**）

### 字号 `AppType`

`Metric` 44sp · `Display` 36sp · `Hero` 22sp · `Title` 17sp · `RowTitle` 15sp ·
`Body` 14sp · `BodySmall` 13sp · `Footnote` 12sp · `Micro` 10sp

**只有这九档。** 需要「差半号」的字号时，不要新开一档，改看是不是该用相邻那一档。
`Metric` 是 2026-12-19 今日页改版（方向 B「大字节目单」）开的展示档：只给一页出现一次的主视觉
大钟点，不是正文可以顺手借用的字号。同日曾开的 `Poster`（104 → 72sp 海报大日期）在用户要求
「月日放成一样大、现在的日太大」后整串日期 `12月19日` 退回 `Display` 36sp，该档已删。

### 等宽数字 `AppTabular` / `TabularDigits`

`TextStyle(fontFeatureSettings = "tnum")`，只带数字特性、不带字号——和 `AppType` 组合用：

```kotlin
Text("08:00", style = AppTabular, fontSize = AppType.Footnote)
```

**什么时候用**：数字成列、或数字会原地改写的地方——课表时间轴起止时间、日期列、
上课时间页的节次起止时刻、今日页倒计时与列表时间列、考试页日期列与时段、
课程详情卡钟点、成绩页汇总卡的绩点与指标及列表分数列、空教室结果数量与更新时间、统计数字。
**什么时候别用**：正文、标题、带中文的整句。等宽只对阿拉伯数字生效，套在整段上会让字距发松。
在已有 `TextStyle`（如 `MaterialTheme.typography.labelSmall`）里合并时用
`.copy(fontFeatureSettings = TabularDigits)`。

### 动效 `AppMotion`

`Press` 110 · `Fade` 180 · `Expand` 220 · `SheetIn` 160 · `SheetOut` 150 · `SubPage` 320（毫秒）

### 颜色（`ui/theme/Color.kt`）

语义色，全部是 `@Composable get()`，会随深浅色自动翻转：

`AppBackground` · `AppSurface` · `SurfaceLow` · `SurfaceContainer` · `SurfaceHigh` ·
`GlassDockFill` · `GlassButtonFill`（0.72，所有玻璃按钮的**唯一**底色）·
`GlassSheetFill` · `GlassSheetFadeFill`（空采样档 0.96）·
`DockInk` / `DockIdleIcon` · `Accent` / `AccentPressed` / `AccentPale` / `OnAccent` ·
`InteractionInk` / `OnInteractionInk` / `InteractionPale` / `InteractionFill` / `InteractionMuted` ·
`MenuOverlayFill` · `MenuHighlight`（菜单玻璃里的行高亮：浅 7% 黑 / 深 12% 白，**半透明，别拿 `InteractionPale` 顶替**）· `NavigationOverlayFill` / `NavigationOverlayStroke` ·
`TextPrimary` / `TextSecondary` / `Divider` / `CardDivider`（设置卡内分割线，比 `Divider` 淡一档；**别拿 `Divider` 画卡内线**） / `TimetableLine`（课表网格虚线，沿用旧淡灰；全局 divider 已换系统灰，浅色 #DCDCE0 比系统灰再淡一档） / `Outline` / `RowPressed` ·
`IdleCell` · `WarningBg` / `WarningInk` · `DangerInk` · `OnlineInk` / `OfflineInk`（头像右下角状态点：在线绿 / 离线灰）·
`ScoreExcellent` / `ScoreGood` / `ScoreAverage` / `ScorePass` / `ScoreFail` ·
`TopScrim` · `CourseTones` / `DimmedCourseTone`（每门课 `header` 顶部色带 / `body` 淡底 / `ink` 同色相文字）·
`AvatarTones` / `avatarTone`（账号头像八色，按名字稳定取色，圆底 + 反白字；深浅各一套，**不碰 `Accent` 交互色**）

**颜色分三层（2026-12-17 主题重做 · Apple 设计语言口径；同日晚按用户要求把课表页与课程色还原为旧画法，基底 / 强调色 / 去柔光 / SoftTone 退场保留）：**

1. **基底 —— 中性系统灰阶**：`AppBackground` 浅 `#F2F2F7` / 深 `#000000`（systemGroupedBackground），
   卡片 `surface` 浅 `#FFFFFF` / 深 `#1C1C1E`，其余 `surfaceContainer` / `surfaceHigh` 按
   systemGray 系列递进（深色越浮越亮）。层次只靠明度与留白，页面底不带色相。
   **数据页不铺环境柔光**（`AppAmbient.kt` 已删）：`AppRoot` 根、`SubPage`、`ScrollPage` 录制层、
   `AppRoot.glassBackdrop` 四处都只垫 `AppBackground` 纯色（仍须同源，否则模糊带错位）。
   欢迎页也用系统灰底 + 一团极淡 `Accent` 柔光（`WelcomePalette`，只属于首启），不再有暖纸底与三团彩光。
2. **强调色 —— 全 App 唯一交互色**：`Accent` = systemBlue（浅 `#007AFF` / 深 `#0A84FF`），
   只给可交互 / 选中 / 主操作：开关 `AppSwitch`、选周实心圆、空教室节次胶囊、
   学期 / 同步勾选、主按钮（实心 CTA 用 `Accent` 填充 + `OnAccent` 字，欢迎页主按钮同）。
   **成绩页选中标签与分页点 2026-12-19 按用户要求换回墨色**：标签用 `TextPrimary`、
   `PagerDots` 传 `activeColor = InteractionInk`，不再染蓝（组件默认值仍是 `Accent`）。
   `InteractionInk` 为正文墨色 / 黑白标记（不再做交互色）；正文文字不染蓝。
   底部 dock tab 选中态用 `DockInk`（浅色黑 / 深色白），不染蓝（2026-12-17 用户要求还原）。
3. **内容与语义色 —— 小面积**：课程 12 色三件套（下面单独说，已还原旧画法）、成绩五档
   （`Score*`：深绿 / 绿 / 蓝 / 橙 / 红 = 系统语义阶梯）、`OnlineInk`（绿）、`Warning*`（橙）、
   `DangerInk`（红）。**`SoftTone` 柔彩八色组已删除，图标也不再套底框**：设置行 / 今日页入口 /
   账号头像一律用裸描边图标（设置行与入口跟文字同色，头像用中性灰底首字、不套强调色）。
   不再做可换主题色预设。

**课程色的三件套按「尺寸」分工，别混用**（`CourseTone`，2026-12-17 晚已还原为旧画法）：

- 12 个粉彩色相（天蓝、薰衣草、玫粉、长春花、杏黄、橙、薄荷青、珊瑚红、嫩绿、雾蓝、藕紫、陶土），
  深浅各一套 `(header, body, ink)`，按课程创建顺序分配。
- **小尺寸识别标记 → `ink`（深）**：今日页议程条目行首 3dp 色条、进度条「已过」那一段、详情卡左色带
  （`courseBarBand`）。`header` 是 pastel，压在浅底上只有约 1.4:1，窄条几乎看不见；
  `ink` 是这门课自己的文字色，一眼就能把「这条颜色」和「这节课的文字」对起来。已结束退成
  `DimmedCourseTone.ink`。
- **大面积的柔和面 → `body` / `header`（浅）**：课表格子的底色（`body`）、格子顶部的横色带
  （`header`，单节 6dp / 连堂 9dp）、`AppTag` 的底（`body` + `ink` 字）、欢迎页迷你课表。
- **今日页 2026-12-19 晚改「白卡日视图」（方案 A）后不再有整块染底的课程色**：主视觉退回白卡
  （`AgendaCard`），课程色只留三处小记号——焦点格左上 8dp 实心圆点（`ink`）、进度条填充（`ink`）、
  条目行首 3dp 色条（`ink`）。状态字、大钟点、课名、meta 一律墨色 / 次级灰，层次靠字号与字重。
  考试日例外：焦点格铺 `WarningBg` + `WarningInk` 标记，是白卡里唯一染底的一格。
- **进度条轨道**：焦点格里用 `CardDivider`（白卡上的一层淡提示，不是标记），填充用 `ink`。
- 非本周灰块用 `DimmedCourseTone`（`header` / `body` / `ink` 中性灰三件套），课名与地点仍跟着
  `ink`（地点 70% 透明度）。
- 同一份 `CourseTone` 被课表页、今日页、详情卡、桌面挂件（`blockFills` = `body`、`blockBars` = `ink`，
  `toneCount = 12`）、欢迎页浮卡共用。别扩散到开关、按钮、选中态。

**周次的选中态分两种画法**（`WeekPickStyle`，别再统一成一种）：

- 周次网格的单选档（`Solid`）：蓝色实心圆 + 反色数字，全场只有一颗落点；本周页的「选择周次」底部面板走这一档，正在看的那一周同样是唯一一颗 `Accent` 实心圆。**未选中的圆保留 0.5dp 淡化灰边空心圆**（2026-12-19：用户嫌原先 1dp `Divider` 灰边脏、又嫌纯裸数字分不清边界，取中间值把线宽减半，既保住格子边界又降墨水）；已选实心圆与本周 1.5dp 蓝环走 `Accent`；点击热区仍是整格。
- 多选「课程周期」→ `Ring`：2dp 空心环 + Accent 加粗数字，不铺色。多选经常一选十几周，
  实心圆排三行就是一堵色块；环只留轮廓，墨水量降下来但仍闭合可辨。
- `Ring` 下的本周未选用 **1dp** 细环 + Accent 数字，靠线宽和字重与已选分开，**不另借颜色**。

**周次快捷项是文字动作，不是胶囊**（`WeekPresetTabs`）：三项等分铺满、与网格同宽，
选中 = `Accent` + Medium + 一条 2dp 横杠。横杠只有**一条**，切换时滑过去，三项都没命中时
原地淡出；别改回「每项各带一条」，也别改回实心胶囊（面板里会多出第二种「面」的选中语言）。
点击是**开关**：再点已生效的那一项 = 全部取消，这是唯一的一键清空入口。**别改成幂等**。

---

## 4. 公共组件目录

### 页面骨架

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `ScrollPage` | `components/ScrollPage.kt` | 所有可滚动页面。自带顶栏模糊（`topBlur = false` 可关，默认开；今日页 / 我的页也已恢复）、系统拉伸过卷、边缘渐隐。录制层垫的是 `AppBackground` 纯色（与 `AppRoot` / `SubPage` 同源）。**没有标题栏但要放悬浮圆钮**（如我的页右上角「更多」）：传 `topBar`（自己写 `statusBarsPadding` + 对齐）+ `topBarHeight = 0.dp`，内容不往下推、圆钮仍拿到玻璃采样源；位置与课表页「+」一致——状态栏下 64dp 高的行、右缘 16dp、垂直居中 |
| `PageTopBar` | `components/PageTopBar.kt` | 二级页顶栏（返回 + 居中标题 + 可选右动作）。换字用 `TopBarContentFade` |
| `RoundBackButton` | `components/RoundBackButton.kt` | 顶栏左侧圆玻璃返回键（`PageTopBar` 内部已用） |
| `FadeAwayTitle` | `components/FadeAwayTitle.kt` | 随滚动淡出的大标题容器（今日页海报日期即用它）：上划时按滚动进度慢慢缩小、变淡、往左上偏移，最后消失；不固定、不改布局，回顶原样回来 |
| `PageTopScrim` / `rememberTopBarInk` | `components/PageTopScrim.kt` | 固定顶栏 + 标题要反白的页面用（当前无页面使用：「我的」与今日页已改为标题随内容滚、不反白；课表页内联同一套曲线）。标题不反白、不固定的页面别用，多一层灰只会让顶栏发脏 |

顶栏标题要读滚动位置时，从外面把 `scrollState` 传给 `ScrollPage(scrollState = …)`——
`ScrollPage` 默认自己新建一个，那种页面里的顶栏读不到滚动。

二级页一律这样注册（`AppRoot.kt`）：

```kotlin
subPage(ROUTE_X) { XScreen(onBack = { navController.popBackStack() }) }
```

### 卡片与行（设置类页面）

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `SettingsCard` | `components/settings/SettingsCard.kt` | 唯一的分组卡片（白底 20dp 圆角 + 可选组标题）。标题要能切本组取值时传 `titleAction`（标题整行可点 + 右侧双尖角）与 `titlePopup`（菜单锚在标题行）；不传则标题仍是静态灰字。卡内分割线走 `CardDivider`（比全局 `Divider` 淡一档，2 物理像素不变） |
| `SettingsStyle` | 同上 | 卡片 / 行 / 图标的全部尺寸常量 |
| `SettingsRow` | `components/settings/SettingsRow.kt` | 唯一的行（图标 + 标题 + 副标题 + 值 + 徽章 + 尾部 + 箭头）。图标是一枚**裸描边图标**（20dp、与标题同色，不套任何底框、不按行分色相）；行高 58dp / 双行 82dp（2026-12-18 与 WorkBuddy 对比后放宽）；`SettingsCard` 用默认 `dividerStart = SettingsStyle.DividerStart` 让分割线对齐标题。`titlePrefix` 是标题前同字号次级色的一段（考试页的 `12-10` 日期），**长度必须固定**才排得成一列，别拿它当第二段标题。值默认单行、最宽 170dp（防学期名挤掉标题）；学籍卡的长学院名传 `valueMaxWidth = 240.dp` |
| `AgendaCard` / `AgendaStatusCell` / `AgendaDivider` / `AgendaRow` | `components/AgendaCard.kt` | **一张白卡收住「此刻 + 接下来」**的议程纸（今日页，2026-12-19 方案 A）。卡内顺序：`AgendaStatusCell`（状态格：圆点 + 状态字、右上小字、44sp 数值 + 17sp 单位同基线、22sp 标题、12sp meta、底部进度槽；`agendaStatusCellHeight()` 给固定高度，空态卡读它保持等大）→ `AgendaDivider`（1dp `CardDivider`、左缩进 16dp）→ `AgendaRow`（68dp 行；50dp 时间列 + 3dp×30 `ink` 色条 + 课名 17sp SemiBold / 副行 12sp）→ 发丝线 → 下一条。状态格兼容有课 / 还没开学 / 学期已结束三种内容：假期传 `accent = TextSecondary`、`progress = null`，只有考试日传 `background = WarningBg` 染底。卡本身不带封面、不铺色、不投影；左右页边距由页面给。**别拿来当设置卡**（那是 `SettingsCard`），也**别把并列的几张卡硬塞进一张** |
| `AccountHero` | `components/settings/AccountHero.kt` | **我的页顶部居中账号区**（2026-12-18 取代 `AccountStatusRow`）：72dp 彩底字标头像（`ProfileAvatar`，按名字稳定取色，与账号页身份头同尺寸，不套描边环）+ 姓名 22sp SemiBold + **至多一行副行** 13sp（状态位：在线纯学号（不挂 @，2026-12-19 用户要求）/ 离线 `WarningInk`「离线 · 需重新登录」/ 未登录传 `null` 不渲染——2026-12-19 删掉引导语小字；**不显示学籍摘要**）。**不套白卡**，直接坐页面灰底、占原「我的」标题位置；点击热区只包内容、不通栏（`BoxWithConstraints` + `widthIn` 收宽、居中）；**按下不给底色反馈**（`noRippleClick`，2026-12-18 用户去掉卡片式按压块——这块区域本来就不是卡片，浮出一块圆角灰块像凭空插了张卡），在线点进账号页、离线/未登录点进登录页；正常态不写「在线」（绿点唯一）、异常态不另放按钮 |
| `SettingsSwitchRow` | 同上 | 带开关的行（不要自己拼 `Text` + `AppSwitch`） |
| `SettingsDivider` | 同上 | 组内细线，2 物理像素（比发丝线粗一点），缩进由卡片下发 |
| `HeroMetricCard` | `components/settings/HeroMetricCard.kt` | **一个主数字 + 最多三枚并排指标**的汇总卡（成绩页加权绩点）。标题交给 `SettingsCard` 放在卡片外，避免撑高卡片；主数字和指标行之间只用留白分组；只在「好几个数字里只有一个是要先看到的那个」时用；数字没有主次就用 `SettingsCard` + `SettingsRow` 一行一个，只有一个数字也别套。内容也单独导出为 `HeroMetricContent`（不带卡片外壳），给已经把内容放进自己卡片的调用方（成绩页「汇总 / 成绩分布」同卡左右滑） |
| `ScoreDistributionBar` | `components/ScoreDistributionBar.kt` | **一组有序区间 + 每段一个计数**的竖柱分布图（成绩页分数段）：每列自上而下是「数量 → 竖柱（浅色轨道兜底，柱高按最大档归一）→ 区间名」，三者同列居中；柱颜色由调用方传入，成绩页按 `ScoreExcellent → ScoreFail` 使用五档语义色；`active = true` 时柱子从 0 长到目标高度（360ms + 逐档错峰 28ms），切走再回来重播；只用于结构分布，不用于时间趋势或多系列对比 |
| `PagerDots` | `components/PagerDots.kt` | **2–5 页的分页导航点**：未选中 6dp 中性灰圆点（`InteractionInk` 22% 透明度，不用偏蓝的 `Outline`），当前页拉成 18dp 胶囊（默认 `Accent` 系统蓝，可用 `activeColor` 覆盖），切换时宽度 180ms 过渡；只是状态指示不做点击（切页入口留给标签或手势），只有一页时不渲染。成绩页「汇总 / 成绩分布」卡下方居中，选中点传 `activeColor = InteractionInk` 换墨色（2026-12-19 用户要求） |
| `TermRailPicker` | `components/TermRailPicker.kt` | **学年轨道 + 当前学年的学期并排**的二级选择器（成绩页 / 考试页）。学年点击落到该学年最新学期，学期点击精确切换；两级各共用一条 2dp 短线，宽度取选中文字实测宽度但封顶 18dp（居中短划，不通栏）、贴着文字下沿留 3dp，切换时滑动并同步变宽变窄；右侧可带一个结论数字（绩点 / 场次）；结论标签默认灰色小字，传 `trailingLabelEmphasized` 时与数字同色同字重（考试页「共 5 场」连成一句）。学期不是层级选择时不要用 |
| `EmptyRoomFilterBar` | `components/EmptyRoomFilters.kt` | 空教室查询页的四行条件栏：① 周次行左右等宽对称（`‹ 第 N 周 ›`，无日期区间小字、无「今天」按钮）；② 星期条（7 列 + 滑动下划线，高 48dp、底部留 4dp 让日期不贴着线）；③ 节次行（`节次` 标签 + 独立文字胶囊，未选无底色、选中 `Accent` 实心反白（`OnAccent` 字），无整条灰轨道、无红字警告）；④ 地点行（`地点` 标签 + `校区 · 楼栋` Body/Medium + Selector 尖角，无灰底无建筑图标）。前两行间距 6dp，后组 8dp，组间 12dp，卡片内边距 16/12，不用分隔线 |
| `EmptyRoomLocationSheet` | `components/EmptyRoomFilters.kt` | 空教室的校区 + 楼栋选择：一张 `GlassSheet` 上半 `CampusRail` 选校区、下半 `BuildingList` 单选楼栋（两段之间只用留白分隔，无分割线）；内容区固定高度 `LocationSheetBodyHeight`（校区轨 + 楼栋列表上限），切校区或加载中提示时面板不忽高忽低。换校区不关面板，楼栋换成新校区那份（`/cdjy/cdjyMobile_cxXqlhList.html`）；选中楼栋才关闭并开始查询。楼栋是查询条件（`lh`），没有「全部楼栋」 |
| `FormRow` + `InlineTextField` | `components/FormRow.kt` | 设置类表单的「左标签 + 右值输入」行：无边框、值右对齐，扫一列先看标签 |
| `AuthField` | `components/AuthField.kt` | **卡片表单行**（2026-12-17 登录页终稿）：左侧固定标签（学号 / 密码 / 验证码，13sp）+ 右侧无边框输入（15sp）+ 可选尾部部件（密码闭眼 / 睁眼、验证码图、重发文字动作）。自己不画底板与边框，行高 58dp / 左右缩进取 `SettingsStyle`，必须放在 `SettingsCard` + `SettingsDivider` 里；聚焦时标签与光标转 `Accent`，出错转 `DangerInk`，禁用整体压暗；常驻标签不消失，占位另传 `placeholder`。只给登录页用；设置页行内输入仍用 `FormRow` + `InlineTextField` |
| `ProfileAvatar` | `components/ProfileAvatar.kt` | 账号头像：圆形 + 姓名里的「名」（`givenNameOf(姓名)` 剥姓，含常见复姓表；无姓名退回中性灰底 + 描边人形）。**彩底按名字稳定取色**（`avatarTone(name, AvatarTones)`，八色深浅各一套，同一名字永远同一色；取 iOS 联系人 / Apple ID 默认头像做法，2026-12-19 用户嫌白底黑字太单调）；没有姓名时不给身份色，保持中性灰底。大字头像（≥64dp，资料页 / 我的页账号区 72dp）显示名全字、超过两字取前两字，字号单字 36sp（`Display`）/ 双字 22sp（`Hero`）；小头像（&lt;64dp）只显示名首字、17sp（`Title`）。72dp 圆内接正方形边长约 51dp，单字 36sp 四周仍留约 18dp、双字 22sp 并排约 44dp，饱满但不顶圆边（2026-12-19 用户嫌字小留白多后整体上提一档）。字 / 人形图标一律反白（`tone.ink`）。在线时右下角叠 `OnlineInk` 绿点 + **页面底色 `AppBackground` 描边环**（不取头像色：同色描边在头像外那半圈会露成彩弧），绿点往圆心收半个点径、**压住头像圆周**（贴外接方框会浮在圆外、不与头像重叠）。**绿点是全页唯一在线标记**，旁边不再配状态圆点 /「在线」文字；普通设置行行首图标别套它 |
| `courseBarBand` | `components/CourseBar.kt` | 白卡左缘的课程色带：中间贴边笔直、两端按比卡片圆角更平缓的弧被裁细到消失（课程详情卡用；今日页 2026-12-19 改版后不再用它）。**调用方必须已按同一圆角裁切卡片**，否则弯尾会探出卡外；课表格子里的横色带不用它 |
| `AppSwitch` | `components/AppSwitch.kt` | 唯一的开关 |
| `SuggestList` | `design/SuggestList.kt` | **输入框获得焦点后在下方列候选**（账号簿）：点一行即选中，行尾 × 删除（两步确认） |

### 按钮

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `PrimaryPillButton` | `components/PrimaryPillButton.kt` | **一屏唯一的主行动**：全宽 56dp `Accent` 实心胶囊 + `OnAccent` 文字，按下轻缩 0.97，禁用降到 0.4 透明度（欢迎页「登录教务，导入课表」用；登录页 2026-12-17 改回贴底 `GlassDock`，不再用它）。页面内轻动作用 `SoftPillButton`，玻璃层动作用 `LiquidActionButton` |
| `SoftPillButton` | `design/SoftPillButton.kt` | **页面正文里**的动作：白底胶囊（primary）或纯灰字（secondary），纯文字、无前置图标。关于页「检查更新」即此样式，状态文案为检查更新 / 检查中… / 已是最新版本 / 下载中 N% / 点击安装，按最宽档（`已是最新版本` / `下载中 100%`）定宽、换字不横移 |
| `LiquidActionButton` | `components/LiquidActionButton.kt` | **功能层**（顶栏 / dock / 浮在滚动内容之上）的玻璃胶囊，默认填 `GlassButtonFill`；`shape` 默认正圆胶囊，登录卡主按钮传卡片圆角改圆角矩形并自给高度 |
| `TextActionButton` | `components/TextActionButton.kt` | 玻璃容器**内部**的「取消 / 确定」（glass on glass 禁止，退成纯文字） |
| `RoundIconButton` | `components/RoundIconButton.kt` | 圆形玻璃图标按钮（返回 / 更多 / 导入），默认填 `GlassButtonFill`。「更多」菜单的竖三点符用 `AppIcons.MoreVertical`（Lucide ellipsis-vertical 官方三圆几何）+ `AnimatedPopupMenu`（我的页右上角「登出」即此样式，点一下直接退、不走确认面板；菜单项 `iconTint = TextPrimary` 让图标与文字同色加黑） |
| `FlatIconAction` | `design/FlatIconAction.kt` | 页面正文里的扁平入口：**图标在上、文字在下**。竖排是为了让并排几个的图标落在同一水平线上，名字长短不齐也不会把图标推开。整格可点用 `pressHighlight`。图标是 22dp **裸描边图标**（主文字色，不套底框、不按入口分色相）。今日页「空教室 / 考试 / 成绩」2026-12-19 起改用页头 `InlineEntryRow`（与 `周六` 同一行右端），本组件保留给正文阅读流里的入口。玻璃层 / 主要动作别用它，见 KDoc |
| `InlineEntryRow` | `design/InlineEntryRow.kt` | **页头右侧的内联入口**（2–4 个同级跳页入口，如今日页「空教室 / 考试 / 成绩」，2026-12-19 起与 `周六` 同一行右端，`Row(SpaceBetween)` 左侧周六 / 右侧三入口）：图标 + 文字横排，不套壳、不分隔线。18dp 裸描边图标 + 13sp SemiBold；每个入口 44dp 触控高、`pressHighlight` 按压；条目间距 14dp，最右一条贴内容右缘。颜色默认 `TextPrimary`，传 `tint = Accent` 让入口按 iOS 导航栏按钮的做法「看得出是控件」（今日页 2026-12-19 方案 A 起）；**别按入口分色相**。**不另起满宽工具条**（那会和底栏 `GlassDock` 形成上下两根「三条」，2026-12-19 用户反馈太乱）。没有选中态，不当 segmented control / tab |
| `PillStyle` | `components/PillStyle.kt` | 胶囊尺寸（40dp 高 / 18dp 圆角），供上面两个复用 |
| `SoftPillHeight` / `SoftPillPaddingH` | `design/SoftPillButton.kt` | 需要给胶囊**定宽**时用来算宽度（换字不横移） |

判定：**底下有没有真实内容可以折射？** 有 → 玻璃；页面灰底上 → 白底胶囊。

### 弹窗 / 面板

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `AppDialog` / `AppConfirmDialog` | `components/AppDialog.kt` | 唯一的**居中弹窗**入口（提示类：撞课、课表已存在、更新提示）。由 `AppRoot` 的 `AppDialogOverlay` 画在录制层外，**不是**独立 Dialog 窗口 |
| `ConfirmSheet` / `GlassSheetHost.confirm()` | `components/ConfirmSheet.kt` | 删除确认的**底部**载体：贴底玻璃面板 + 「取消 / 删除」。调用点用 `glassSheet?.confirm(...)`，不要自己写 `show { close -> … }` |
| `ConfirmDialog()` | 同上 | 删除确认的**居中**载体（参数与上面一一对应）。触发点在屏幕中部时用它 |
| `MenuOptionRow` | 同上 | 弹窗里的单选行（通道选择等） |
| `GlassSheet` / `GlassSheetCard` | `components/GlassSheet.kt` | 底部大面板（真 backdrop + vibrancy + blur 16dp）。标题下的说明传 `note`，不要自己写 `Text` |
| `WheelPickerSheet` / `WheelSpec` | `components/WheelSheets.kt` | **滚轮选择面板的唯一入口**：列数 / 列宽 / 行高 / 可见行数都是参数。`DurationSheet` 是它的单列特例 |
| `rememberWheelRangeState` | `components/WheelRange.kt` | **区间滚轮**（节数、时段起止）的联动状态：两侧各记「用户定下的值」，被顶开只是临时位移，滚回来会自己回原位 |
| `AnimatedPopupMenu` / `PopupMenuItem` | `components/AnimatedPopupMenu.kt` | 自绘下拉菜单（「更多」菜单）。**直接调用，不要再包一层 `XxxMenuPopup`**；由 AppRoot 的 `PopupMenuOverlay` 画在录制层外（真 backdrop + vibrancy + blur(16dp) + lens(24/48dp) + `MenuOverlayFill`）；**表面色半透明玻璃（浅 0.82 / 深 0.78，2026-12-19 用户反馈透明度太低调回；别低于 0.6）**，**不用独立 Popup 窗口 / `emptyBackdrop`** |
| `ExpandReveal` | `components/ExpandReveal.kt` | 从行下缘长出内容（手风琴） |
| `DialogType` | `components/DialogType.kt` | **弹窗排版的唯一出处**：标题 / 说明 / 按钮三档字号，居中弹窗与底部面板共用 |

**弹窗排版只有一档**（2026-12-11 定，`DialogType`）：标题 17sp SemiBold、说明 13sp、按钮 17sp
（主操作 SemiBold / 次操作 Medium，靠字重分主次）。间距固定为「标题→说明 8dp、说明→正文 12dp、
正文→按钮 20dp」，没有说明时「标题→正文 16dp」。

居中弹窗和底部面板取**同一套**：同一个确认动作不会因为在屏幕中间还是贴在底部而字不一样大。
两条禁忌：**别拿 Material 的 `titleLarge`(22sp) 当弹窗标题**（那是页面级大标题，只有关于页那种地方用）；
**别在面板里就地写 sp**——面板自己画壳时（`TermSyncSheet`）也从 `DialogType` 取。

**确认动作按「触发点在哪」定载体**（2026-12-10 定）：手指刚点过的位置离确认键越近越好，
倒一次手就是一次犹豫。

- **按钮在底部胶囊 → 贴底面板** `glassSheet.confirm()`：删课表、删课程。触发点就在屏幕下半部分，
  确认键留在拇指区，点完立刻能再点。
- **按钮在屏幕中部 → 居中卡片** `ConfirmDialog()`：时段行尾那颗「删除」（只剩一段时它删的是整门课，
  载体不变）。这种别硬做成底部面板——确认键落到屏底，手指反而要多够一次。
- **提示类 → 居中 `AppConfirmDialog`**：撞课、课表已存在、更新提示、开学日期提醒。这些是
  「读一句话、点知道了」，不需要连着操作。
- **挑一个值或勾一组 → `GlassSheet` / `WheelPickerSheet`**（周数、开学日期、时长、课程周期，以及本周页的周次切换）。
- **就地切一组等价入口 → 顶栏「当前值 + 上下双尖角」+ `AnimatedPopupMenu`**（2026-12-10）：
  文字写**现在是哪条**，右侧 `Icons.Outlined.UnfoldMore`（`<>` 竖起来）只表示「这里还能选」。
  别做成一颗写着「切换」的按钮——那是把「切换什么、现在在哪」拆成两处，用户得多读一遍；
  也别把它塞进右侧「⋯」菜单，入口不在这一页的主问题上。（导课页已改为本周页弹窗，通道全自动，不再有手动选择行。）

反过来的禁忌同样成立：**提示类别做成底部面板**（「知道了」不需要伸手）；**中部触发的删除也别做成底部面板**。

### 文本 / 标签 / 状态

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `AppTag` | `design/AppTag.kt` | 小标签（「预发布」「当前版本」「测试功能」）。**不要另写 Tag** |
| `AppIcons` | `design/AppIcons.kt` | **全 App 唯一的图标出处**：24 网格、2dp 描边、圆头圆角（几何取自 Lucide Icons，ISC；dock 水滴内选中态不换几何、不加粗，只靠着色区分）。新增图标加在这里，不要在页面里另找一套 |
| `PageNote` | `design/PageText.kt` | 卡片外的一段灰色说明 |
| `EmptyScheduleHint` | `components/EmptyScheduleHint.kt` | 课表类空态：细线日历 + 一句 13sp 灰字（「今天没有课」「本周没有课」「还没有课表」）。线稿与文字一律灰色（线稿 `TextSecondary` 55%）；不接染色参数，今日页空态卡也不染蓝（2026-12-17 用户要求还原）。加载中 / 失败别用它 |
| `EmptyHint` | `components/EmptyHint.kt` | 通用空态：**属于这一页的** `AppIcons` 线稿 + 一句 13sp 灰字（考试页 `ClipboardCheck`、成绩页 `ChartColumn`）。课表类空态仍用 `EmptyScheduleHint`；加载中 / 失败用 `HintSlot` |
| `PageFooterNote` | `design/PageText.kt` | 页面最后一行小字（版权、页脚） |
| `DialogNote` | `design/PageText.kt` | 弹窗正文的一段说明（13sp 居中）。当「结论」读的那句传 `color = TextPrimary` |
| `HintSlot` + `CenteredHint` | `design/StatusHint.kt` | 加载中 / 空 / 失败在滚动页里的居中落点 |
| `ReleaseNotes` | `components/ReleaseNotes.kt` | 更新说明的排版（Markdown 子集） |
| `FeatureBadge` | `components/FeatureBadge.kt` | 「测试功能」徽章（内部用 `AppTag` 的实现） |
| `Chevron` / `ChevronStyle` | `components/Chevron.kt` | 唯一的箭头（前进 / 展开 / 收起三个方向），几何取 `AppIcons` 的 Lucide `chevron-*`；行尾折角 20dp / 1.5dp 线，返回键箭头 24dp / 2dp（主操作，不弱化） |

### 反馈与动效

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `pressHighlight(color)` | `components/PressHighlight.kt` | **整行可点**的行：按下铺纯色、松手淡出 120ms、无涟漪 |
| `noRippleClick` | `components/PressHighlight.kt` | **几个字可点**的文字入口：无任何按下反馈 |
| `AnimatedListRow` | `components/AnimatedListRow.kt` | 列表行的出现 / 移除动画 |
| `StateTransition` | `components/StateTransition.kt` | **加载中 / 空 / 失败 / 有内容**之间的状态切换：旧内容 120ms 淡出上移、新内容 180ms 淡入上浮 8dp，高度 220ms 补间且不裁剪；考试页、成绩页、空教室页和成绩分项加载都用它 |
| `ScrollEdgeFade` | `components/ScrollEdgeFade.kt` | 滚动区上下边缘渐隐 |
| `animateGlassSize` | `components/GlassSizeAnimation.kt` | 玻璃补间尺寸（**不能**用 `animateContentSize`） |
| `RubberBandScrollBox` / `RubberBandPagerBox` | `components/` | 回弹（纵向滚动 / 横向翻周），共用 `BandSpring` |

**回弹只有一条曲线 `BandSpring`**（阻尼 0.72 / 刚度 900 ≈ 210ms 收住、过冲 4%），
两个方向**只差行程**：纵向 64dp、横向 48dp。别给某一轴单独换弹簧——同一个手势换个方向
换脾气，比"两轴不同"更难解释。也别把阻尼调回 0.45（过冲 21%、晃半秒，整块网格跟着甩）。
位移只写进一个 float 状态，且只在**不搬走手指坐标**的地方读：

- 纵向（`RubberBandScrollBox`）被搬动的是滚动容器**里面**的 Column，手势挂在容器上，
  用 `graphicsLayer { translationY }` 没问题。
- 横向（`RubberBandPagerBox`）被搬动的 Box **套着 Pager 本身**，绝不能用 `graphicsLayer`：
  图层变换会把手指数一起搬走，Pager 算出的增量变成「真实位移 − 刚推出去那段」，等于
  自己吃自己的手势（实测只有标称的四成跟手，且吃掉多少取决于掉不掉帧 → 拉过了发涩、
  顿一下才继续）。改用 `drawWithContent { translate(left = offset) { drawContent() } }`，
  只搬绘制、不动坐标。**判断依据：要搬的这层里有没有正在处理手势的控件。**

**一支轴只收自己那一下手势（`DragAxisLock`）**。嵌套滚动只按轴分发、不认手势方向：格子停在
顶上时横着划一下，手指带一点往下，这点 y 谁都不收，全落进纵向橡皮筋 —— 整页下沉几像素再弹回。
网格线是长直线看不出来，压在上面的 13sp 小字一动就像在「晃」。所以手指落下后按**累计位移**
定方向（超过 `touchSlop` 且压过另一支 `AXIS_DOMINANCE`=1.5 倍就定死，整个手势不再改），
只让对应轴收：横向手势里纵向一个像素都不动（iOS `directionalLockEnabled` 同一件事）。
方向锁在 `trackDragAxis` 里走 **Initial** 通道读 —— 父节点先于子节点拿到同一次事件，
Main 通道是子先父后，第一段位移会白丢一帧。

**位移讲给绘制时对齐整像素**（`RubberBand.pixelOffset`）。Pager 排页用整数像素，正常翻周的
字永远落在整像素上；橡皮筋是手指的连续值，停在半像素时 Skia 只能按 1/4 像素重算字模，
13sp 灰字一帧一个样（看着在闪），而且每帧重光栅化正是「拉到头顿一下」的成本。
累加仍走浮点（`offsetState`），只把绘制值取整，否则慢拖会丢步。

**底部面板入场（`GlassSheetOverlay`）三条**，缺一条就会「点下去像卡了一下」：

- 位移按**实测高度**（`onSizeChanged`），不用固定值。固定 520dp 比面板本身高一截，面板要先在
  屏幕外空走 60ms 才露头，那几十毫秒里屏幕上什么都不会发生；面板比固定值更高时又会反过来，
  进度 0 就露出半个脑袋。换面板时把高度清零，让这一帧重新量。
- 动画**晚一帧**起（`withFrameNanos`）：这一帧要把内容组合完（周次网格是 20~30 颗圆，每颗 4 条
  动画 + 一段文字），和动画首帧挤同一帧就是那记顿。此刻面板整个在屏幕下沿以外，花这一帧没人看见。
- 遮罩浓度写进**绘制期颜色**（`drawBehind`），不用 `graphicsLayer { alpha }` —— 后者给整屏建
  一张离屏层、每帧清一次，只为让一层纯色变淡。

### 玻璃基础设施

**弹窗的取消方式只有三条：点空白处、卡片上的按钮、系统返回。** 居中弹窗（`AppDialogOverlay`）
与底部面板（`GlassSheetOverlay`）的遮罩点击都走这条，调用点只要给了 `onDismiss` 就一定生效。

- **没有「下滑关闭」**：面板不是 iOS 的 sheet，卡片上没有拖拽手势，遮罩也只认一次轻触
  （`clickable` 会把拖动判成移动、不触发点击）。别给卡片加 `draggable` 去做下拉关闭。
- **禁止在面板里包一层整屏 `pointerInput { detectTapGestures { } }` 去吃空白点击** ——
  那等于把这张面板的空白取消锁死（导课的「选择要导入的学期」这么干过，用户只能去找
  「取消」或按返回）。要在卡片范围内挡点击，就把挡点击挂在**卡片自己**身上。
- 遮罩只画一次：面板内容不要自己再叠一层 0.18 黑，两片叠起来是 0.33。

| 组件 | 文件 | 什么时候用 |
|---|---|---|
| `SuppressGlassRecording` | `components/GlassRecording.kt` | 含 WebView 的页面**必须**调用，否则采样撕裂闪屏 |
| `LocalGlassSamplingBackdrop` / `GlassSampling` | `components/GlassSampling.kt` | 玻璃**按钮**（圆钮 / 顶栏胶囊 / 贴底胶囊）的真采样开关与采样源。**只由「录制层与该按钮互为兄弟」的地方下发**（`ScrollPage` 的顶栏/底栏、`WeekScreen` 的顶栏）；下发错了就是自引用 native 崩溃。不传 = 空采样（改动前的行为）。总开关 `GlassSampling.ButtonsSampleBackdrop` 一行回退 |
| `GlassDock` | `components/GlassDock.kt` | 贴底玻璃胶囊（新建 / 删除 / 添加时段 / 获取课表 / 去登录 / **教务登录页主行动：登录 / 验证 / 发送**），**图标 + 文字两行**；登录页配 `GlassDockSlot` + `DockPillWidth` 居中贴底，随 `imePadding` 上推 |
| `DOCK_PILL_ICON_SIZE` / `DOCK_PILL_LABEL_SIZE` / `DOCK_PILL_GAP` | `ui/DockMetrics.kt` | 贴底胶囊两行内容的尺码（24dp / 10sp / 2dp）。**dock tab 不读它** |

### 业务面板（仍属公共层，不要复制）

`CourseDetailSheet`、`CreateSemesterSheet`、`WeekPickerGrid`、`WheelPicker` / `WheelSheets` /
`WheelFrame`、`TermSyncSheet`、`HostedTermSyncSheet`

**区间滚轮仍各自组合 `WheelFrame`**（课程节数、时段起止）：它们是「两列数字 + 归一规则 +
中间短横」，联动逻辑各页不同，不塞进 `WheelPickerSheet`。但**联动规则本身只有一份**：
`rememberWheelRangeState`（`components/WheelRange.kt`）。

- 两侧各记一个「用户自己定下的值」，屏幕上的显示值由「两边各记的值 + 让开规则」算出来。
  所以「顶开」是临时位移：时段结束定在 08:00、开始滚到 10:00，结束临时到 10:45，但结束
  记住的仍是 08:00；开始退回 07:00，结束自己回 08:00。
- **让开量两侧分开给**：`gapForStart`（滚开始列时结束列让多少）/ `gapForEnd`（滚结束列时
  开始列让多少）。课程节数传 **1 和 0**——开始列推着结束列走一格（两列不粘成同一节），
  结束列可以收到和开始同一节（「只上第 2 节」= 2–2）；时段起止两侧都传 `classMinutes`
  （课堂不能短于一节课）。**两个都传 0 会让两列贴在一起**：开始列往右滚、结束列跟着走，
  永远只能选出一节（2026-12-10 反馈）。
- 面板刚打开（用户还没动过任何一列）只做数据归一、不套让路规则：本来就只有一节的课，
  进来仍是 2–2，不会被撑成 2–3。
- **不要把顶开后的值写回基线**（老写法：一被顶开就覆盖）——滚过头再滚回来会留下一段谁都
  没选过的位移，来回几次就漂到最后一节。
- `WheelColumn` 只上报**手指摆出来的位置**（`byUser`）；联动动画摆上去的行不报，否则
  调用方会把自己刚摆好的值再改一遍，顶开→回弹→再顶开，来回打架。

---

## 5. 硬规矩（违反会被 `uiGuard` 拦下或 code review 打回）

### 颜色与字号

- 不写 `Color(0xFF…)`、不写 `fontSize = 13.sp`。取 `ui/theme` 与 `AppType`。
- 唯一允许的纯黑白：遮罩/渐变的 `Color.Black.copy(alpha = …)`、开关白圆点、白勾。

### 组件

- 不用 Material 的 `Button` / `TextButton` / `AlertDialog` / `DropdownMenu` /
  `ModalBottomSheet` / `TopAppBar` / `FloatingActionButton`（全仓 0 处，别再引回来）。
- 不用独立 `Dialog` 窗口；弹窗一律 `AppDialog`。
- 不新增第二种胶囊、开关、卡片、标签、箭头、图标：图标只从 `AppIcons` 取，
  网格 / 线帽已定死（24 / 圆头），线宽主图标 2dp、行尾折角 1.5dp，不要在调用处改。
- 带**系统阴影**（`Surface(shadowElevation)` / `shadow()`）的卡片，进出场只用
  `Modifier.offset` 位移，不包 `expandVertically` / `shrinkVertically` / 淡入 / `scale`：
  前者自带 `clipToBounds`、后两者建离屏层，会把圆角阴影沿矩形边界裁成方角（卡片圆角、
  阴影方角的老毛病）。显隐由组件自己管挂载（动画结束后卸载）。
- 用 `drawBackdrop` **自绘阴影**的玻璃浮层（`AnimatedPopupMenu`、玻璃面板）
  不受上一条限制：阴影随图层一起缩放，进出场用 `graphicsLayer` 缩放 + 淡入（从触发点弹开）。
  别给它们套 `expandVertically`（那是硬裁剪，不是弹开）。

### 玻璃

1. **显隐只用 `offset` 平移**，绝不用 `graphicsLayer` 的 alpha / scale / translation
   （会建离屏层，阴影首帧按矩形画成方角）。
2. 玻璃控件**不挂** `clip()` / `clipToBounds()` / `shadow()` / 整体 alpha / `animateContentSize()`
   （前两者四角多出浅灰方块）。
3. 玻璃表面填色必须**绘制期读**：`rememberUpdatedState(color)` + `onDrawSurface = { drawRect(c.value) }`。
4. **玻璃里不叠玻璃**：玻璃容器内的操作退成 `TextActionButton` 纯文字。
5. **底部玻璃 dock 与贴底玻璃面板不同屏**：面板打开时 dock 用 `offset` 滑出屏 + `enabled = false`。
6. **贴底胶囊一律「图标大、文字小」的两行**：读 `DOCK_PILL_*`（24dp 图标 / 10sp 文字 /
   2dp 间距）。自绘内容（如课表管理「新建 ↔ 删除」的 Crossfade）也必须读这组，
   不许另写 `14.sp` 或 `20.dp`。**dock tab 例外**：`AppRoot.NavIcon` 单独一套
   （21dp / 9sp），用户明确要求不动，别再并进来。
7. **所有玻璃按钮都铺同一层底色 `GlassButtonFill`**（`GlassDockFill` 的 0.72）：
   顶栏圆钮 / 顶栏动作胶囊 / 贴底胶囊。`LiquidActionButton` 与 `RoundIconButton` 的
   `surfaceColor` 默认值就是它，调用处不要传 `null`（会退回透明玻璃，和底部白胶囊
   同屏是两种颜色），也不许自己写 `copy(alpha = …)`。例外只有两种：主操作传
   `Accent`（系统蓝主操作）、导入遮罩上的按钮传 `MenuOverlayFill`（遮罩本身是实色）。

### 交互

- 整行可点 → `pressHighlight`；文字入口 → `noRippleClick`；**都不要 Material 涟漪**。
  - 松手不是归零，而是**淡出 120ms**（`PRESS_FADE_MS`）：一次轻点只有 60~90ms，
    归零等于没反馈。这正是「通道有灰色反馈、更新渠道没有」的原因 ——
    前者当初还留着 Material 涟漪，涟漪在松手后继续扩散一段；后者用色块，一闪就没。
  - `RowPressed` 是按压色的唯一出处（浅 `#EAEAEA` / 深 `#2E2E2E`），
    强度对齐涟漪在浅色下的观感（≈8~10% 黑）。别再调回 `#EFF0F2`（白卡上只差 5%，看不见），
    也别再用带色相的灰（`#E8EAEE` 蓝通道高 6，整行铺在白卡上会被读成淡蓝）。
  - 表单行（`FormRow`）、学期行、时刻表的「标题 + 值」行、节数加减圆钮、
    课程时段里的「删除」胶囊，全部走同一套；**新写可点行时先看这里，别用默认 `clickable()`**。
- 弹窗/面板关闭要有退场动画（`Animatable`，入 160 / 退 150）。
- 覆盖层里的 `BackHandler` 必须用 `key(...)` 包住，否则被 NavHost 抢走。
- 列表 `forEachIndexed` 必须 `key(稳定 id)`，不能用下标（删行会串）。
- **一组已存的候选跟着输入框走，不另开弹窗**：需要「从已存的东西里挑一个」时
  （账号簿），候选在输入框获得焦点时贴着它下方展开（`ExpandReveal` + `SuggestList`），
  边打字边筛，行尾 × 删除（红色）。**不要再做成「行尾一颗按钮 + 一整张弹窗」**——那比这一栏的
  值多绕两步，账号簿为空的人还根本看不出那里能建第一份。也不用 `AnimatedPopupMenu`：
  它是 `focusable` 的独立窗口，一弹就把焦点和键盘抢走，没法边打边筛。
- **候选行不标「当前是哪一个」**：整行本来就可点，一枚勾、一枚「当前使用」标签都会被读成
  「点它才切换」。现在是谁看输入框里的值就够。
- **候选行的 × 只触发「确定删哪一条」，删除由居中 `ConfirmDialog` 回答**（不要行内两步确认，
  也不要在列表里展开一句红字）：删账号要连票据一起清，代价够大，值得一次正经确认。
- **输入状态下点任何空白处就退出输入**（收键盘 + 放焦点）：**全 App 只在 `AppRoot` 根部挂一处**
  （根 Box 的 `pointerInput` + `detectTapGestures` → `clearFocus`）；页面里**不要再各写一遍**，
  新页面和新输入框天然具备。别用「整页加一层 clickable」代替——那会把整屏变成一个有按下反馈的
  可点节点，无障碍读出来是「按钮」。子元素消费掉 `down` 时根部不会启动，所以按钮、可点行、
  另一个输入框都不受影响。
- **轻提示只有一条，新提示顶掉旧的**：`MessageCenter.post` 发、`AppRoot` 的 snackbar 画。
  收集端必须先 `cancel` 上一条 + `dismiss` 当前胶囊再显示新的——`SnackbarHostState`
  内部是 mutex，各条 `launch` 会排成一队，三条连着来最后一条要等十几秒。
  同一句文案还在屏幕上时忽略重复（连点同一个按钮不该闪两下）。
  **只发失败 / 关键结果**（2026-12-19 用户嫌打扰太多）：过程播报（正在读取 / 正在更新 /
  正在刷新 / 会话恢复阶段日志）与常规成功播报（同步完成 / 已更新 N 条 / 已导出备份 /
  已恢复 N 张 / 更新包已下载 / 已在课表里了）全删——界面当场变了就是反馈，只有界面上
  看不出的（导入失败、课表不完整、跳过记录、恢复失败）才弹。提示只有纯文字，**没有动作按钮**：
  会话失效由各页内横条（`LoginRequiredHint`）承载，`UiMessageAction` 链路已删。

### 内容

- 文案不重复同一件事（页脚不再重复卡片里已有的许可名、版本号等）。
- 空状态用克制线稿，不用拟人笑脸。
- **今日页空态按「为什么空」分四种，不能一律说「今天没有课」**（2026-12-19）：① 没有课表 / 没选课表 / 这张表没课 → 说明 + 一句去处（**不放按钮**，真入口在「我的」）；② 还没开学 → 状态格报 `距开学 N 天` + 学期名 + 开学第一天几节；③ 学期已结束 → `共 N 周` + 开学 / 结课日 + 一句「新学期课表导入后…」；④ 学期中今天没课 / 今天的课都上完了 → 线稿 + 卡内一行「下次」（`AgendaRow`，往后找 14 天）。②③ 页脚不画（没有「本周」）。
- **空状态下不给「点了必然失败」的入口**：「+」菜单里的「手动添课」在没有课表时不出现。
  宁可少一个按钮，也不要留一个点完只能弹「还没有课表」的按钮。
- 深色模式只翻颜色，**不改布局数值**；WebView 一律按网页原样，不做深色。

---

## 6. 当前待迁移（欠账，别扩大）

### 6.1 已登记白名单

| 位置 | 问题 | 说明 |
|---|---|---|
| `components/CourseDetailSheet.kt` | 仍用独立 `Dialog` 窗口 | 自绘卡片 + 独立绘制路径，迁移到 `AppDialog` 会动交互，留待单独一轮。进出场已用 retained 快照补齐，**窗口 dim 也一并接管**（`setDimAmount` 跟着退场淡，否则卡片淡完屏幕才「啪」地变亮） |
| 全仓约 60 处 | `fontSize = N.sp` 硬编码 | 逐页换成 `AppType`；`--strict` 有完整列表 |
| 少量 | 纯白/纯黑字面量、直读 `MaterialTheme.colorScheme` | 属可接受范围，改到就顺手换语义色 |

### 6.2 页面内还存在的私有组件（下一步要抽成公共）

这些是**同一种东西的第二份实现**，已经确认语义重复，但因为改动会动到各自页面的布局，
按页面逐个迁移，不要一次性重写：

| 页面 | 私有实现 | 应该变成 |
|---|---|---|
| `course/AddCourseScreen.kt` | `FormCard` / `CardDivider` / `HintArrow` | `SettingsCard` / `SettingsDivider` / `Chevron` |
| `course/AddCourseScreen.kt` | `SlotDeletePill` / `SuggestionChips` | 通用删除胶囊 / 建议标签行（待新增公共组件） |
| `settings/TimetableSettingsScreen.kt` | `EditorCard` / `RowDivider` / `EditorValueRow` | `SettingsCard` / `SettingsDivider` / `SettingsRow` |
| `settings/TimetableSettingsScreen.kt` | `CircleIconButton` / `GroupIcon` | `RoundIconButton` / `SettingsStyle.IconSize` |
| `semester/SemesterScreen.kt` | `RowAction`（整行右侧动作） | 通用行尾动作（待新增） |
| `semester/SemesterScreen.kt` | `CurrentSemesterBadge` / `BrowsingBadge` | `AppTag` |
| `components/CourseDetailSheet.kt` | `EditPill` | 统一的小动作胶囊（`SoftPillButton` 的紧凑档，待新增） |
| `settings/ChangelogScreen.kt` | `ExpandArrow` | `Chevron`（`ExpandReveal` 已用同一枚） |
| `week/WeekScreen.kt` | `BackToWeekPill` | 通用浮动胶囊（待新增） |

迁移顺序建议：先 `TimetableSettingsScreen` 与 `AddCourseScreen`（同属表单页，抽完两类页面就统一了），
再 `SemesterScreen`，最后动 `CourseDetailSheet`（牵涉独立窗口那笔欠账）。

---

## 7. 命令

```bash
./gradlew assembleDebug        # 构建（只确认编译过，不代跑真机）
./gradlew uiGuard              # UI 风格校验（0 错误才提交）
./gradlew uiGuard --strict     # 同上 + 列出历史遗留
```
