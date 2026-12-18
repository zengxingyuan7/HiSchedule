# 周次切换改版计划（`WeekRibbonPicker` → 周历网格卡）

> 状态：**最终采用方案 B（底部玻璃面板）**（2026-12-18）——先按方案 A 实施过「顶栏下周历网格卡」，用户反馈不好看，改为用回方案 B：本周页周次切换回到底部 `GlassSheet(title = "选择周次")` + `WeekPickerGrid(Solid)` 面板，`WeekRibbonPicker` 已删除；点周仍翻周并收起面板，网格圆径回到 50dp。只改本周页的周次切换，不动其余页面。
> 不动：`goToWeek` 翻周动画与 Pager 逻辑、课程周期多选网格的视觉口径（`WeekPickerGrid` Ring 档）、底部 `BackToWeekPill`、dock、其他页面。

---

## 1. 现状为什么"不好看、不方便"

现在 `app/.../ui/components/WeekRibbonPicker.kt` 是顶栏「第 X 周 ⌄」下的一张横向玻璃浮卡：

- 头行：一行 13sp 灰色日期区间（`12.1 – 12.7`），右侧文字「回到本周」；
- 下方：横向时间轴，**一屏只排 6 周**（`WeeksPerWeekRow = 6`），36dp 圆 + 选中 `Accent` 实心圆，当前周在数字下 4dp 小圆点；首尾贴视口两端、两侧 20dp 渐隐；要横滑才能看后面的周。

具体问题：

1. **看不全**：一学期 18–20 周，一屏 6 周，跳远要横滑 2–3 屏；两端渐隐切出半个圆，像被裁断的纸条，没有「整学期」的完整感。
2. **没有主角**：卡片里看不到「第 X 周」本身（它在卡片外的顶栏），头行只是一行灰色小字；信息层级平，像一条工具栏而不是一个选择器。
3. **白底上玻璃退化成白糊片**：本周页底色是纯白 `AppSurface`（格子也多为白 / 极淡彩），玻璃采到均匀色 → `vibrancy / blur / lens` 都不可见，只剩一层白卡面 + 阴影，显得闷、脏（和 12-18 查清的 dock「不透明」同源）。
4. **跳周费手**：没有 ±1 步进；跳远必须横滑；点一周就收起，想连看 2–3 周要反复「点标题 → 滑 → 点周」。

---

## 2. 目标 / 非目标

**目标**

- 打开即看到本学期全部周次，**零横滑**；
- 一眼分出「当前查看（唯一 Accent 实心圆）/ 本周（独立标记）/ 其他周」；
- 常见操作一步完成：回本周、±1 周、直接点某一周；
- 保留「不铺暗幕、不整屏遮住课表」的起发点，玻璃材质沿用现有库配方；
- 只组合现有设计 token 与组件，不发明新视觉语言。

**非目标**

- 不改翻周手势（左右滑 Pager 保留）、不改 `goToWeek` 的跨周落点逻辑；
- 不加「考试周 / 调休」等新语义（此前明确不做手动标注）；
- 不动 dock 两侧入口、不动「回到本周」悬浮胶囊。

---

## 3. 三个候选样式

### 方案 A（推荐）· 顶栏下「周历卡」：全周网格 + 步进

- 仍在「第 X 周 ⌄」下方弹开，吸附在标题下的玻璃浮卡（左右 16dp，不压暗全屏，课表始终露在下方）；
- 卡内顶部：大号「第 X 周」+ 日期区间，两侧 ‹ › 步进，右侧「回到本周」；
- 下方 5 列圆形周历网格，一屏看全所有周（20 周 4 行）；
- 点周：翻周并收起；‹ ›：±1 周，**卡片保持展开**；
- 玻璃配方沿用现在的 `drawBackdrop`（vibrancy + blur16 + lens24/48 + `Highlight.Plain` + `GlassSheetFill`）。

```
┌─────────────────────────────────────┐
│  ‹  第 12 周  ›            回到本周  │   大号周号 22sp，折角 2dp
│     12.1 – 12.7                     │   日期 12sp TextSecondary
│                                     │
│   ○   ○   ○   ○   ○                 │   5 列，圆 48dp，gap 8dp
│   ○   ○   ○   ○   ○                 │   选中：Accent 实心圆 + 反白字
│   ○   ○   ○   ●   ○                 │   本周：Accent 细环 + Accent 字
│   ○   ○   ○                         │   其余：发丝圆环 + 常态字
└─────────────────────────────────────┘
```

- **美观点**：有主角（大号周号）、有完整节奏（周历网格）、有唯一焦点（一颗 `Accent` 实心圆），不再靠白色玻璃硬撑。
- **方便点**：全程无横滑；点周、±1、回本周都是一步。

### 方案 B · 底部玻璃面板（复用 `GlassSheet` + `WeekPickerGrid`）

- 复用现成的 `GlassSheet(title = "选择周次")` + `WeekPickerGrid(Solid)`（5 列 / 54dp 圆）；和其他「选择学期 / 选周次 / 课程周期」面板完全同款。
- 优点：实现最快、零新样式、拇指更近、主按钮区一致；选中 / 本周标识现成。
- 代价：面板贴底 + 遮罩盖住下半屏课表（与原组件「选周时想看到目标周」的取舍冲突）；视觉上等于又一块「设置面板」，和课程周期选择几乎一样，不像周切换；点周即关闭，同样没法连续预览多周。

### 方案 C · 横向「周次标尺」拖条

- 一条 1–`totalWeeks` 的刻度尺，拖动拇指连续滑周；顶部大号显示「第 X 周 · 日期」；松手吸附并翻周 + 触感震动。
- 优点：最紧凑（卡高约 150dp，比 A 矮一半）；跨 10 周一把拖到位；观感最接近 Apple 的刻度盘，最有「高级感」。
- 代价：要精确点某一周不如网格直观；依赖触感 / 拖动手感，可访问性最差；实现量最大（拖动吸附、刻度绘制、震动）；拦截横滑时要和 Pager 手势划清边界。

### 对比

| | A 顶栏周历卡（推荐） | B 底部玻璃面板 | C 刻度拖条 |
|---|---|---|---|
| 一次看全所有周 | ✅ 网格 4 行 | ✅ 网格 4 行 | ⚠️ 只看清当前 |
| 是否遮住课表 | 只占顶栏下 ~300dp | 挡住下半屏 + 遮罩 | 最不占地方 |
| 跳远便捷 | ✅ 直接点 | ✅ 直接点 | ✅ 一拖到位 |
| 相邻微调 | ✅ ‹ › 步进 | ⚠️ 只能重点 | ⚠️ 拖动一格 |
| 视觉独特性 | ✅ 大号周号 + 周历网格 | ❌ 与课程周期面板同脸 | ✅ 标尺最独特 |
| 实现成本 | 中（复用网格 + 改版式） | 低（拼现有组件） | 高（手势 + 绘制） |
| 与现有设计体系一致 | ✅ | ✅ | ⚠️ 新交互语言 |

---

## 4. 推荐方案 A 规格

### 4.1 卡片结构（宽度 = 屏宽 − 2×`AppSpacing.Lg`）

- 卡片：沿用 `RoundedRectangle(24.dp)`、阴影 24dp / 4dp / 黑 12%、`GlassSheetFill` 填色，内边距 `AppSpacing.Lg`。
- **头行**（高约 48dp）：
  - 左：`‹`（36dp 热区，`AppIcons.ChevronLeftTitle`）+ 大号 `第 12 周`（`AppType.Hero` 22sp SemiBold `TextPrimary`）+ `›`（`AppIcons.ChevronRightTitle`）。折角与粗体标题同行，按 `ChevronWeight` 用 Title 档 2dp；到第 1 周 / 最后一周时对应折角置 `Outline` 且不可点。
  - 右：`回到本周`（`AppType.Body` 14sp Medium `Accent`，`pressHighlight(InteractionPale)` 胶囊，仅当正在看的不是本周时出现，与标题同一行居中对齐）。
  - 标题正下方：日期区间 `12.1 – 12.7`（`AppType.Footnote` 12sp `TextSecondary`，与标题左缘对齐）。
- **网格**（头行下 `AppSpacing.Md`）：
  - 直接复用 `WeekPickerGrid`：5 列（`columns = 5`）、`style = WeekPickStyle.Solid`、`currentWeek = currentWeek`；
  - 圆直径定为 **48dp**（`WeekPickerGrid` 的 `CellSize` 从 54dp → 48dp，间隔 `CELL_GAP = 8dp`；同组件多选 Ring 档也一起变窄 24dp，视觉口径不变）；
  - 20 周 = 4 行（216dp）；16 周 = 4 行；≤15 周 = 3 行（168dp）；
  - 卡总高约 16 + 48 + 12 + 216 + 16 ≈ **308dp**（20 周）；≤15 周约 260dp。
- **状态**：
  - 当前查看周：`Accent` 实心圆 + `OnAccent` 数字（SemiBold）——全场唯一实心；
  - 本周未查看：`Accent` 1.5dp 圆环 + `Accent` 数字（Medium）；
  - 其他：`Divider` 发丝圆环 + `TextPrimary`；
  - 边界：第 1 周禁用 `‹`，最后一周禁用 `›`；
  - 按压：格子微缩 0.92（90ms）；不改色、不留涟漪。

### 4.2 交互

| 动作 | 行为 |
|---|---|
| 点顶栏「第 X 周 ⌄」 | 开 / 关卡片（沿用） |
| 点某一周 | 翻到该周 + 收起卡片（最短路径，沿用现状） |
| 点 `‹` / `›` | 翻到 ±1 周，**卡片保持展开**，选中圆跟着变，可连续点；到边界无响应 |
| 点「回到本周」 | 等价于点本周：翻到本周 + 收起 |
| 点卡片外 / 返回键 / 翻到非课表 tab / 切课表 | 收起（沿用现有逻辑） |

- **收起 / 展开动效**：沿用现有 `RibbonGrowX/Y = spring(0.68/0.76, 480)` + fade 130/100ms，从标题处缩放弹开（`RibbonGrowOrigin` 保持），收起等缩到 1% 再卸载。
- 选周翻页：由 `goToWeek` 照旧播 Pager 滑动，本组件不新增位移。
- **可选微交互**：选中圆切换加 150ms 颜色过渡（沿用 `WeekPickerGrid` 已有过渡时长口径）。

### 4.3 材质

- 采样源沿用 `WeekScreen` 的 `topBlurBackdrop`（录制课表滚动区）+ `ribbonBackdropAttached` 保持到收起动画播完；
- 效果：`vibrancy() + blur(16dp) + lens(24dp, 48dp, depthEffect = true)` + `Highlight.Plain` + `GlassSheetFill`；
- 白底上玻璃本身出不了彩，**美观由排版承担**：大号周号、完整网格节奏、唯一 `Accent` 实心圆、均匀留白；若仍觉白卡发闷，可另拍板「卡面不透明度/阴影加深一档」，但不改结构。

### 4.4 无障碍

- 每格语义沿用现状：`第 N 周，M月D日，[本周]，[当前查看]`，`Role.Button`，选中态 `selected = true`；
- `‹` / `›` 内容描述「上一周 / 下一周」；「回到本周」文字本身可读；
- 卡片展开后返回键收起（由 `WeekScreen` 的 `BackHandler` 处理，保持不变）。

---

## 5. 实现步骤

1. **`app/.../ui/components/WeekPickerGrid.kt`**
   - `CellSize` 54dp → 48dp（与方案 A 规格同步；Ring 档跟随变窄 24dp）；
   - `Solid` 档补按压反馈（按下格缩小 0.92 / 90ms）与逐格无障碍语义。当前 `SolidWeekGrid` 是一个 Canvas 单节点、无法逐格朗读——方案：改为与多选同构的逐格节点（20 格以内，规模可接受），或在 Canvas 上叠加只带语义的透明节点；实施时二选一并保真机首开无闪顿；
   - 保留 `Ring` 多选行为、`currentWeek = null` 不标本周等既有口径不动。
2. **`app/.../ui/components/WeekRibbonPicker.kt`**
   - 删除 `WeekRibbonRail` / `WeekRibbonItem` / 横向滚动 / 边缘渐隐（`DstIn`）与 `WeeksPerWeekRow`、`WeekRailGap`、`WeekRailCircle`、`WeekRailItemHeight`、`WeekRailDot`、`WeekRailHeaderHeight`、`WeekRailEdgeFade` 等常量；
   - `WeekRibbonCard` 改为 §4.1 结构：头行（‹ 第 X 周 › + 日期 + 回到本周）+ `WeekPickerGrid`；
   - API：在现有参数上新增 `onStepWeek: (Int) -> Unit`（供 ‹ › 调用，不改可见性）；`onPick` 仍= 翻周 + 收起由调用方决定；`selectedWeek: () -> Int` 保持 lambda（避免外层整页重组）；`backdrop` / `visible` 不变；
   - 组件与文件是否改名 `WeekGridPicker`（`WeekRibbonPicker` 名字里的 ribbon 已不成立）——待拍板。
3. **`app/.../ui/week/WeekScreen.kt`**
   - 调用点新增 `onStepWeek = { goToWeek(it) }`（不收起）；`onPick = { weekPickerVisible = false; goToWeek(week) }` 不变；
   - `WeekTitle` 的标题行、折角翻转、`BackHandler`、`LaunchedEffect(tabVisible / semester?.id)` 收起逻辑全部保持；
   - `ribbonBackdropAttached` / `glassBackdropAttached` 采样挂接不变。
4. **文档与记忆**
   - `docs/UI_STYLE.md` 更新组件表 `WeekRibbonPicker` 行说明（改为周历网格卡）与「挑一个值…」一处；
   - `.workbuddy/memory/GLASS.md` / `SHEET.md` 同步周次面板现行口径；若改名一并改；
   - `.workbuddy/memory/2026-12-18.md` 追加实施日志。
5. **验证**
   - `./gradlew assembleDebug uiGuard --console=plain`（0 错误）；
   - 连机则 `adb -s 36f654e2 install -r app/build/outputs/apk/debug/app-debug.apk`（不代替真机点击 / 截图验证）；
   - 收尾检查无临时文件，`git status` 干净（除既有改动）。

---

## 6. 验收清单

- [ ] 打开周次卡无需任何滑动即可看到本学期全部周；
- [ ] 当前查看周 = 唯一 `Accent` 实心圆；本周未查看 = `Accent` 细环 + 字色区分；两者不混淆；
- [ ] `‹` / `›` 可连续 ±1 周且卡片不收起；到边界禁用；
- [ ] 点周即翻周并收起；点卡片外 / 返回 / 再点标题收起；「回到本周」可用；
- [ ] 深浅色均成立；无新增裸色值 / 裸数值（`uiGuard` 0 错误）；
- [ ] 逐格可被读屏朗读；按压缩放反馈正常。

---

## 7. 待拍板

1. **样式**：A 顶栏周历网格卡（推荐）/ B 底部玻璃面板 / C 刻度拖条？
2. **点周后的行为**：即翻即收（推荐，沿用现状）/ 翻周后卡片留在原地可连续点、点外再收起？
3. **密度**：5 列 48dp 圆（推荐，4 行）/ 沿用 5 列 54dp（改动最小，卡再高约 24dp）/ 7 列 42dp（3 行更矮）？
4. **组件改名**：顺手把 `WeekRibbonPicker` 改名 `WeekGridPicker`（推荐，名实相符）/ 保留原名少改文档？
