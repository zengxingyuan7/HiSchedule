# HiSchedule（Hi 课表）

适配广东海洋大学教务系统的课表 App，**仅 Android 原生**：Kotlin + Jetpack Compose。当前版本 **1.1.0-beta4**（`versionCode 18`）。

界面为中性冷白 + 浅蓝点缀，全部自绘组件；底部导航用 Kyant0 液态玻璃，内容区保持扁平。应用图标是白底手写体 `Hi` 的矢量描边。

## 界面预览

<table>
  <tr>
    <td align="center"><b>周课表</b></td>
    <td align="center"><b>我的</b></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/week-schedule.png" width="280" alt="周课表"></td>
    <td><img src="docs/screenshots/mine.png" width="280" alt="我的"></td>
  </tr>
</table>

## 功能

- **周课表**：整周 7 天常驻，横滑切周、顶部选周；课程块按学期内顺序取色，非本周课程走灰调。
- **教务导课**：App 内 WebView 登录教务，进入课表页后识别导入；支持正方 / 金智两套课表页，按页面特征自动选解析器。
- **学期管理**：新建学期、设置开学日、教学周配置；空课表导入后会询问真实开学日。
- **课程管理**：手动添课 / 编辑，周次表达式支持 `1-16周`、`单周`、`双周`、`1-8,10-16周`、`1-4周单周、5-8周双周`。
- **我的**：通知设置、课表设置、关于页（检查更新、更新日志）、一键清除数据。
- **应用内更新**：从 GitHub Releases 拉版本，支持正式版 / 预发布两个通道，后台下载并一键安装。
- **课前提醒**：精确闹钟（Android 12+ 无权限时自动降级为非精确闹钟）。

## 环境与运行

- JDK 17（`JAVA_HOME` 指向 JDK 17）
- Android SDK：Platform **API 37.0**、build-tools 36.0.0
- Android Studio 2026.2.2 或更高；工程自带 Gradle Wrapper（Gradle 9.6.0）
- AGP 9.5.3 / Kotlin 2.4.21 / KSP 2.3.14 / Compose BOM 2026.09.00
- `minSdk 31`（Android 12，Backdrop 的 RenderEffect 要求）、`targetSdk 37`
- Backdrop `io.github.kyant0:backdrop:2.0.1` + `io.github.kyant0:shapes:1.2.1`（Apache-2.0）

打开工程等待 Gradle Sync，点 ▶ 运行；或命令行：

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

正式签名用 `keystore.properties` + `hi-schedule.jks`（均不入库）；debug 构建也用同一签名，可直接覆盖安装不丢课表数据。

## 使用说明

1. 首次进入在「课表」页通过右上角菜单进入学期管理，新建学期（填写学期名与开学日）。
2. 导入课表二选一：
   - **教务系统导课**：在「我的」页进入教务导入，先选学校（目前支持广东海洋大学），在 App 内 WebView 登录；
     登录后**手动进入你自己的课表页**，出现「当前页面可识别」提示后再点识别导课，核对预览后确认导入。
     导入会覆盖当前学期，不影响其他学期。
   - **手动添课**：在学期管理里添加课程，填写课程名、周次表达式、星期与节次范围。
3. 「课表」页看整周课程；「我的」页控制通知、课表显示、检查更新与清除数据。

## 界面规范

全应用采用自绘组件体系：TopAppBar、AlertDialog、DropdownMenu、ModalBottomSheet、Button、
TextButton 等官方交互控件全部移除，一律换成项目自绘组件。Material 3 依赖仅保留
`Scaffold`、`Surface`、`Text`、`Icon`、`MaterialTheme`、`Switch`、`HorizontalDivider`、
`LinearProgressIndicator`、`SnackbarHost` 等结构性基元。

**所有界面只由 token 与公共组件拼装，页面里不写数值、不写色值、不新增控件长法：**

- 规范全文与组件清单：[docs/UI_STYLE.md](docs/UI_STYLE.md)
- 给 AI / 新人的入口：[AGENTS.md](AGENTS.md)
- 机械校验：`./gradlew uiGuard`（原始色值、Material 组件、独立 Dialog 会被直接拦下）

- **主题**（`ui/theme/`）：`lightColorScheme` 提供色彩角色。页面底 `AppBackground #F7F9FB`、
  卡片 `AppSurface #FFFFFF`、分组容器 `SurfaceLow #F2F6FA` ~ `SurfaceHighest #E1E8F1`、
  分隔线 `#E1E7EE`、次要文字 `#666D76`；全部为冷白 / 浅蓝灰，无米黄暖色。
- **课程色板**（`ui/theme/Color.kt` 的 `CourseTones`）：12 组「顶条 + 浅底 + 深色文字」三件套——
  天蓝、薰衣草、玫粉、长春花、杏黄、橙、薄荷青、珊瑚红、嫩绿、雾蓝、藕紫、陶土。
  课程按添加顺序依次取色，同一学期内不同课程配色不重复；非本周课程用同一结构的灰调
  （`DimmedCourseTone`），比彩色块明显后退一层。
- **设计 token**（`ui/design/AppTokens.kt`）：间距 `AppSpacing`、圆角 `AppRadius`、字号 `AppType`
  （只有 22/17/15/14/13/12/10 七档）、动效 `AppMotion`。
- **公共自绘组件**：`ui/design/` 的 `AppTag` / `PageNote` / `PageFooterNote` / `SoftPillButton` /
  `HintSlot`；`ui/components/` 的 `ScrollPage` / `PageTopBar` / `AppDialog` / `GlassSheet` /
  `AnimatedPopupMenu` / `AppSwitch` / `LiquidActionButton` / `TextActionButton` / `Chevron` /
  `ExpandReveal` / `WheelSheets` / `settings/SettingsCard` + `SettingsRow` 等。
  弹层统一为「底部面板 + 滚轮」交互。
- **页面**：底部两个 Tab——「课表」（`WeekScreen`）与「我的」（`MineScreen`），玻璃 dock 只在这两个路由显示。
  学期管理、教务导入、学校选择 / 搜索、通知设置、课表设置、开学日、教学周、课程编辑、关于页均为独立子页。
- **语言**：`MainActivity.attachBaseContext` 固定 `zh-CN`，保证界面文案一致。
- **应用图标**：Adaptive Icon，前景为 `drawable/ic_launcher_foreground.xml`（手写体 `Hi` 纯描边），
  背景纯白，`mipmap-anydpi-v26/ic_launcher.xml` 提供圆形 / 圆角方遮罩与主题图标层。

## 教务导入与解析规则

- 学校入口登记在 `scraper/JwSchools.kt`，登录地址与展示信息集中管理；新增学校在此加一项即可。
- `JwAdapters` 按进入后页面的 DOM 特征自动判断解析器（正方 `JwAdapterZf` / 金智 `JwAdapterJinZhi`），
  同一所学校可能同时存在两套课表页。
- 导入只抓**学期课表**全量数据；抓不到即明确失败，不用当前周残缺数据凑数。
- 数据解析在 `scraper/JwParser.kt`，字段 `kcmc` / `xqj` / `jc` / `zcd` / `xm` / `cdmc`；
  支持多段节次与「第 N 周」等周次写法。
- 「当前页面可识别」提示以接口实测数据为准，即便当前周无课也能识别。
- **App 不保存、不回填、不上传账号密码**，不执行选课 / 退课 / 改密等写操作。
- 识别属非官方方式，教务页面改版可能导致导入失败；失败时可用「手动添课」兜底。

## 液态玻璃（Kyant0/AndroidLiquidGlass）

玻璃方案唯一来源：GitHub `Kyant0/AndroidLiquidGlass`（Apache-2.0）。
依赖 `backdrop:2.0.1` + `shapes:1.2.1` + `kotlinx-coroutines-android`。

- 底部 dock 直接移植官方 catalog 的 `LiquidBottomTabs.kt` / `LiquidBottomTab.kt` 及其 utils，
  只改包名、主题色与容器色；官方的 lens / 高光 / 阴影 / 拖动阻尼保留。
- **节点层级约束**：采样源（`layerBackdrop`）与消费者（`drawBackdrop`）必须为兄弟节点，
  避免渲染树循环导致 RenderThread 异常。
- 内容区不叠加玻璃层，只有 dock 是玻璃，避免多图层掉帧。
- dock 水平 padding 72dp 收窄居中；选中态仅变更图标颜色（浅蓝），选中指示由玻璃滑块呈现。
- 容器表面用中性冷白 `0xFFFCFDFF`，不启用 `vibrancy()`，仅保留 blur + lens 以保持冷白观感。
- 按路由显示 / 隐藏 dock：只有「课表」「我的」两个 Tab 路由常驻，教务导入等子页用 `AnimatedVisibility`
  淡出 + 下滑整条隐藏，返回后恢复。
- 系统栏 edge-to-edge：外层 `Scaffold` 用 `WindowInsets(0,0,0,0)`，由各页面自绘顶栏处理状态栏；
  dock 自身用 `navigationBarsPadding()` 叠 8dp 与手势横条拉开距离。

## 版本号

唯一来源是 `app/build.gradle.kts` 的 `defaultConfig`；关于页读 `versionName` 显示。

- `versionCode` 只增不减，每发一个新包 +1，保证新包可覆盖安装。
- `versionName` 采用 `主.次.补` 语义化格式（如 `1.0.0`）。
- 检查更新通道：`STABLE` 只认正式版，`PRE_RELEASE` 同时认预发布与正式版。

## 数据与迁移

- Room 数据库 `hischedule.db`，当前 **version 1**，表 `semesters` / `courses`，
  课程通过 `semesterId` 外键按学期隔离。
- 设置项存 DataStore Preferences（`settings`），不保存任何教务凭证。
- 后续 schema 变更必须递增数据库版本并提供 `Migration`，禁止破坏性迁移；
  用户可在「我的」页一键清除全部数据。

## 实现约束

- **课程颜色**：统一通过 `Color.toArgb()` 取色，保证 sRGB 色值正确（`Color.value` 含色空间 id，不可直接转型）。
- **周次选择浮层**：采用自绘 `Popup`（`PopupProperties(focusable=true)`，支持点击外部关闭），内容为普通 `Column` + `heightIn`。
- **明文 HTTP**：仅对 `gdou.edu.cn` 放开明文（`res/xml/network_security_config.xml`），其余域名强制 HTTPS。
- **精确闹钟**：通过 `canScheduleExactAlarms()` 判断权限，无 `SCHEDULE_EXACT_ALARM` 时降级为非精确闹钟。
- **界面语言**：`MainActivity.attachBaseContext` 固定 `zh-CN`，保证日期 / 数字文案一致。

## 已知限制

- 「保存课表图片」只写入相册（`Pictures/Hi课表`），不提供系统分享入口。
- 国内 ROM 可能限制后台 Alarm，课前提醒建议将 App 加入电池优化白名单。
- 寒暑假期间不显示当前周高亮，数据仍可查看。
- 教务识别依赖页面结构，学校教务改版后需更新对应适配器。

## 开源许可

本项目以 **GNU General Public License v3.0**（GPL-3.0）发布，许可证全文见 [LICENSE](LICENSE)。

Copyright (C) 2026 zengxingyuan7

- 可以自由使用、修改、再分发；但一旦**分发**（发 APK、上架应用商店、提供下载链接），
  就必须同样以 GPL-3.0 开源，并提供对应版本的完整源码。
- 只是自己使用、不做分发时，不受「必须开源」的约束。
- 修改版请保留本许可证与版权声明，不得改为闭源许可。
- 第三方依赖（Kyant0 Backdrop / Shapes、AndroidX 等）保留其原有许可（Apache-2.0 等）。
