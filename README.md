# 海大课表（GDOU Schedule）

广东海洋大学课表 App，**仅 Android 原生**：Kotlin + Jetpack Compose（Material 3）。
中性白底 + 浅蓝点缀（全部冷白系，不含米黄）；UI 主体遵循 Material 3 官方组件，底部导航用 Backdrop 液态玻璃，内容区保持扁平。

## 环境与运行

- JDK 17（`JAVA_HOME` 指向 JDK 17）
- Android SDK：Platform **API 37.0**、build-tools 36.0.0
- Android Studio 2026.2.2 或更高；工程自带 Gradle Wrapper（当前 Gradle 9.6.0）
- AGP 9.5.3 / Kotlin 2.4.21 / KSP 2.3.14 / Compose BOM 2026.09.00
- `minSdk 31`（Android 12，Backdrop 的 RenderEffect 要求）、`targetSdk 37`
- Backdrop `io.github.kyant0:backdrop:2.0.1` + `io.github.kyant0:shapes:1.2.1`（Apache-2.0），底层 RenderEffect + AGSL

打开工程等待 Gradle Sync，点 ▶ 运行；或命令行：

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 使用说明

1. 首次进入先在「周课表」页通过右上角菜单 **切换学期 → 新建学期**（填写学期名与开学日）。
2. 导入课表二选一：
   - **教务系统导课**：在 App 内 WebView 登录 `jw.gdou.edu.cn`，进入课表页后点「我已进入课表页，开始识别」，
     核对预览后确认导入；导入会**覆盖当前学期**，不影响其他学期。
   - **手动添课**：填写课程名、周次表达式、星期与节次范围。
3. 主页看「现在/下一节」与今日课程；点课程卡片弹详情；设置页控制通知与一键清除数据。

周次表达式支持：`1-16周`、`单周`、`双周`、`1-8,10-16周`、`1-4周单周、5-8周双周`。
周课表整周 7 天常驻，横滑切上一周/下一周（顶部标题左侧下拉选周；左右箭头按钮已按需求移除）；超出教学周不显示当前周高亮，也不显示假期标注。

## 界面规范（Material 3 官方组件）

除底部 dock 外，所有页面按 Material 3 官方设计文档重做，统一使用官方组件与色彩角色：

- **主题**（`ui/theme/`）：`lightColorScheme` 全量角色（primary / primaryContainer / surface / surfaceContainerLow…
  / outlineVariant / errorContainer），中性白为主、浅蓝为 primary，**所有中性色均为冷白/浅蓝灰，无任何米黄暖色**；`Shapes` 用 M3 圆角梯度；`Typography` 直接使用
  M3 默认梯度，不再自定义 letterSpacing。旧的 `GlassSurface` 容器已删除，内容区一律用 `Card`。
  具体取值：页面底 `AppBackground #F7F9FB`、卡片 `AppSurface #FFFFFF`、分组/列表容器 `SurfaceLow #F2F6FA`
  ~ `SurfaceHighest #E1E8F1`（浅蓝灰阶，用来分层）、分隔线 `#E1E7EE`、次要文字 `#666D76`。
  **区分层次靠浅蓝灰与浅蓝 primary，不靠暖色**。
- **课程色板**（`ui/theme/Color.kt` 的 `CoursePalette`）：浅色马卡龙六色——粉 / 薄荷 / 薰衣草 / 天蓝 / 玫粉 / 雾紫，
  **不含黄色系**，避免课程块与白底撞色、整页发黄；课程名哈希取色，主页头像与课表块共用同一套。
- **主页**：`Scaffold` + `LargeTopAppBar` + `LazyColumn`。顶部是「现在 / 下一节」大卡片（`Card` + `primaryContainer`），
  今日课程是 `Card` + `ListItem`（圆形课程色头像、标题、时间地点、`进行中` 标记）；空状态是圆形图标 + 标题 + 说明。
- **周课表**：`Scaffold` + `TopAppBar`（标题内"第 N 周"可点开 `DropdownMenu` 选周，右侧设置与更多菜单）；
  星期表头用 `Surface` 药丸，今日是 `primary` 底色；课程块是 `Surface(onClick)` + `MaterialTheme.shapes.small`，
  含 1dp 描边；网格区可竖向滚动，底部留 104dp 避开 dock。
- **设置**：`LargeTopAppBar` + 分组 `Card` + `ListItem`（`Switch`、`TextButton` 作 trailing），危险操作用 `AlertDialog`
  带 icon，文案色取 `colorScheme.error`。
- **对话框 / 弹层**：课表设置、选周、选校区用 `AlertDialog`（`ListItem` + `RadioButton` 单选）；
  新建学期用 `AlertDialog` + `DatePickerDialog`（官方日历）+ `SingleChoiceSegmentedButtonRow`（16/18/20 周）；
  手动添课、作息节次用 `ModalBottomSheet`，星期用 `FilterChip`，时间用官方 `TimePicker`。
- **导入页**：`TopAppBar`（返回箭头）+ 说明 `Card` + `Button`/`FilledTonalButton` + `LinearProgressIndicator`，
  识别结果用 `Card` + `ListItem`，冲突用 `errorContainer` 卡片提示，WebView 放在带描边的 `Surface` 里并避开 dock。
- **语言**：`MainActivity.attachBaseContext` 固定 `zh-CN`，保证官方组件（日期/时间选择器等）文案与界面一致。

## 教务导入与解析规则

- WebView 只用于现场登录与读取课表 DOM；**App 不保存、不回填、不上传账号密码**，导入结束清除 Cookie/会话。
- `scraper/JwParser.kt` 中的 `CAPTURE_JS` 注入页面取 DOM（含同源 iframe），Kotlin 侧用 jsoup 解析表格。
- 页面改版或识别失败时，改 `JwParser.parse()` 里的规则即可；失败界面提供「手动添课」兜底。
- 识别属非官方方式，教务页面改版可能导致导入失败；App 不执行选课/退课/改密等写操作。

## 液态玻璃（Kyant0/AndroidLiquidGlass）

- 玻璃方案唯一来源：GitHub `Kyant0/AndroidLiquidGlass`（Apache-2.0）。
  - 依赖：`io.github.kyant0:backdrop:2.0.1` + `io.github.kyant0:shapes:1.2.1` + `kotlinx-coroutines-android`。
  - **底部导航不是自己写的模糊**：直接移植官方 catalog 的 `LiquidBottomTabs.kt` / `LiquidBottomTab.kt`
    及其 `utils`（`DampedDragAnimation`、`InteractiveHighlight`、`DragGestureInspector`）到
    `app/src/main/java/com/gdou/schedule/glass/`，只改包名、主题色（accent 用项目浅蓝）与容器色。
    官方效果 `blur → lens`（**已去掉 `vibrancy()`**，见下）、高光/阴影/内阴影、拖动阻尼动画保留。
- **Backdrop 挂载位置**（`ui/AppRoot.kt`，共 2 处，已注释标注）：
  1. `rememberLayerBackdrop { drawRect(Cream); drawContent() }` 创建采样源，先铺不透明底色避免空洞，不额外加颜色；
  2. NavHost 上 `Modifier.layerBackdrop(glassBackdrop)` 把页面内容注册为采样源，供兄弟节点 `LiquidBottomTabs` 取样。
- **结构红线**：采样源（layerBackdrop）与消费者（drawBackdrop）必须是兄弟节点。绝不能把 layerBackdrop 套在
  drawBackdrop 之后，否则渲染树循环 → RenderThread SIGSEGV（官方明确警告）。
- 内容区不叠加任何玻璃层：页面各自用 Material 3 `Scaffold` + `Card`，只有 dock 是玻璃，避免多图层掉帧。
- dock 布局：水平 padding 72dp 收窄居中；图标 32dp，选中只变图标颜色（浅蓝），无蓝色圆底；
  官方组件自带的半透明玻璃滑块替代了旧的选中圆底。
- **按路由显示/隐藏 dock**（`ui/AppRoot.kt`）：`currentRoute` 取自
  `navController.currentBackStackEntryAsState()`，只有三个 Tab 路由在 `TAB_ROUTES` 里时才显示 dock。
  教务导入页（`ROUTE_IMPORT`）等全屏页面用 `AnimatedVisibility`（淡出 + 下滑）整条隐藏，
  返回后自动恢复。导入页自身的底部留白也随之从 96dp 改成 `navigationBarsPadding() + 8dp`。
- **图标层与玻璃层分离**（`glass/LiquidBottomTabs.kt`，关键修复）：
  官方把图标和玻璃画在同一个 Row 里，滑块（选中胶囊）绘制在最上层且模糊层不透明，
  会把选中图标整块盖住；而原本用于"图标颜色采样"的那层 `alpha(0f)` 副本在实测中并未真正隐藏，
  让未选中图标叠成淡蓝。现在拆成三层——① 玻璃胶囊（`content = {}`）② 选中滑块 ③ 最上层透明图标 Row，
  图标永远清晰、颜色只用 `LightBlue` / 灰；点击与横向拖拽手势挂在最上层图标 Row 上。
- **静止态液态玻璃 + 不发黄的白色 dock**：官方默认只在按压/拖动时开明显 lens，静止时接近白色胶囊。
  在官方 `LiquidBottomTabs` 里给容器与滑块加常驻 `Highlight`/`Shadow`/`InnerShadow` 和 lens 基础值，保留折射厚度感。
  **发黄的根因**：① 容器表面色用了偏暖的 `0xFFFDFBF6`；② 采样背景曾是暖调米白 `Cream`，而 `vibrancy()`
  会把偏暖饱和放大。处理方式：容器表面换成中性冷白 `0xFFFCFDFF`（alpha 0.58，提高不透明度压住暖底）、
  **去掉 `vibrancy()`**，只留 blur + lens。dock 现在是干净的白色玻璃，仅选中图标用主题浅蓝点缀，不引入任何彩色。
- **系统栏间距**：`MainActivity` 开了 edge-to-edge。`AppRoot` 的外层 `Scaffold` 用
  `contentWindowInsets = WindowInsets(0,0,0,0)`，由各页面自己的 `Scaffold` + `TopAppBar` 处理状态栏，
  底部内容统一留 96~108dp 避开 dock；dock 自身用 `navigationBarsPadding()` 再叠 8dp 与手势横条拉开距离。
  根 Box 与采样源铺满全屏，中性白底盖过状态栏区域。
- 已彻底移除 haze、cloudy、Miuix 等玻璃库。验证：模拟器 API 37 连续 20 轮（60 下）Tab 切换 PID 稳定、零崩溃。

## 版本号

唯一来源是 `app/build.gradle.kts` 的 `defaultConfig`；关于页读 `versionName` 显示，后缀统一用英文（`1.0.0-alpha01` → `1.0.0 Alpha1`）。

- `versionCode` 只增不减，每发一个新包 +1 —— 退回旧号会让已经装了新版的用户无法覆盖安装。
- `versionName` 用 `主.次.补` + 渠道后缀：`1.0.0-alpha01`（内测）→ `1.0.0-beta01`（公测）→ `1.0.0`（正式）。
- 阶段判断：功能还在改、基本只有自己装机 = 内测；功能冻结、开始发给同学收反馈 = 公测；正式发布去掉后缀。

## 数据与迁移

- Room 数据库 `gdou-schedule.db`，当前 **version 1**，表 `semesters` / `courses`，课程通过 `semesterId` 外键按学期隔离。
- 设置项存 DataStore Preferences（`settings`），不保存任何教务凭证。
- 后续 schema 变更必须递增数据库版本并提供 `Migration`，禁止破坏性迁移；用户可用设置页一键清除全部数据。

## 实现注意（踩过的坑）

- **课程颜色**：取色必须用 `Color.toArgb()`；新版 Compose 的 `Color.value` 把色空间 id 放在低位，
  写 `value.toInt()` 会让 sRGB 颜色变成 0（全透明），课程块看起来"消失"。渲染时对 0 做了兜底重算。
- **周次下拉菜单**：`DropdownMenu` 内部已是可滚动容器，里面再放 `LazyColumn` 会在 intrinsic 测量时崩溃，
  再套 `verticalScroll` 会因无限高度约束崩溃；菜单内容只能用普通 `Column`，高度交给 `heightIn`。
- **明文 HTTP**：教务登录会从 https 跳到 http 的 authserver。已加 `res/xml/network_security_config.xml`，
  只对 `gdou.edu.cn` 放开明文，其余域名仍强制 HTTPS。
- **精确闹钟**：Android 12+ 无 `SCHEDULE_EXACT_ALARM` 时 `setExactAndAllowWhileIdle` 会抛
  `SecurityException` 直接崩溃；现按 `canScheduleExactAlarms()` 判断并降级为非精确闹钟。
- **日期/时间选择器语言**：官方组件跟随系统语言，`MainActivity.attachBaseContext` 里固定 `zh-CN` 避免中英混排。

## 已知限制

- P1「空课表视图」与 P2「导出课表图片」尚未实现。
- 国内 ROM 可能限制后台 Alarm，课前提醒建议将 App 加入电池优化白名单。
- 寒暑假期间不显示当前周高亮，数据仍可查看。
