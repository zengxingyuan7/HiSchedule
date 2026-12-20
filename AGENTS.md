# AGENTS.md — 给在这里写代码的人 / AI

HiSchedule（Hi 课表）：广东海洋大学教务课表 App，**仅 Android 原生**，Kotlin + Jetpack Compose，
包名 `com.hischedule.app`。界面语言固定简体中文（`MainActivity` 里 `zh-CN`）。

## 动手前必读

1. **`docs/UI_STYLE.md`** —— 设计系统：token、公共组件清单、硬规矩。**改任何界面之前先读**。
2. `.workbuddy/memory/MEMORY.md` —— 项目长期约定（发版流程、教务导入结论、玻璃踩坑清单），并按需读同目录专题分册。

## 记忆规范（所有 AI 工具统一，必须遵守）

- **唯一入口**：本文件（`AGENTS.md`）是所有 AI 工具的规范入口。根目录的 `CLAUDE.md`、`GEMINI.md`、
  `.cursor/rules/`、`.github/copilot-instructions.md`、`.windsurfrules` 只是指向这里的薄壳；
  **不要在任何工具私有文件里另写规则或另存记忆**。
- **长期记忆只在 `.workbuddy/memory/`**：
  - `MEMORY.md`：跨领域硬规则 + 分册索引，只写「现在生效」的约定，不写流水账。
  - 专题分册（`GLASS.md` / `SHEET.md` / `GESTURE.md` / `WIDGET.md` / `IMPORT.md` / `JW_PROTOCOL.md` / `SCREENS.md`）：
    当前有效结论；动手前读对应分册。
  - `YYYY-MM-DD.md`：只追加当天工作日志，是历史流水、不是规范；**可能含被推翻的旧结论或已删除的临时文件路径，
    不得作为现状依据**。现状以代码 + 专题分册 + `MEMORY.md` 为准。
- **结论被推翻时直接改掉旧结论**：同一主题只保留现行版本，不要让新旧两段并存；日志里记一句「推翻 X 日某条」即可。
- **不把截图 / 临时产物留进项目或记忆**：验证截图、抓包 HTML、dump、数据库、cookie 一律放系统临时目录，
  用完即删；记忆里不写截图路径，不引用图片作为必读。`.workbuddy/tmp/` 是可随时清空的暂存区，
  任务结束就清掉；文档与流程不得依赖其中任何文件。
- **不落敏感数据**：cookie / 票据 / 账号密码 / 带学号数据库绝不写进项目文件或记忆。
- **收尾检查**：`git status` 里不应出现 `.tmp*`、`$null`、图片等临时产物；`.workbuddy/tmp/` 已清空；
  当天日志与相关分册已更新。

## 命令

```bash
./gradlew assembleDebug                      # 构建
adb -s <序列号> install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew uiGuard                            # UI 风格校验，必须 0 错误
```

设备：PJX110（序列号 `36f654e2`）。debug 用 release 签名，可覆盖安装不丢数据。

## 界面相关的十条硬规矩

1. **不加新样式，只组合已有组件**：页面骨架 `ScrollPage` + `PageTopBar`；设置类页面 `SettingsCard` + `SettingsRow`；
   按钮 `SoftPillButton`（页面内）/ `LiquidActionButton`（顶栏、dock 等玻璃层）；标签 `AppTag`。
   玻璃按钮（顶栏圆钮 / 顶栏胶囊 / 贴底胶囊）的白色表面统一是 `GlassButtonFill`，
   **不要传 `null`、不要自己写 `copy(alpha = …)`**。
2. **不写数值**：间距 / 圆角取 `AppSpacing` / `AppRadius`，字号取 `AppType`，时长取 `AppMotion`。
3. **不写色值**：颜色只取 `ui/theme` 的语义色（`TextPrimary`、`TextSecondary`、`Divider`、`AppSurface`、`Accent`…）。
   **色彩分三层**（2026-12-17 主题重做，Apple 设计语言口径，详见 `docs/UI_STYLE.md`）：
   ① 基底 = 中性系统灰阶（`background` 浅 `#F2F2F7` / 深 `#000`，数据页不铺柔光；只 `AppBackground` 纯色）；
   ② 强调色 = `Accent`（systemBlue）是全 App 唯一交互色（选中 / 开关 / 动作字 / 主 CTA 都跟它，正文不染蓝）；
   ③ 内容与语义色 = 课程 12 色三件套（`CourseTone(header, body, ink)`；课表页 2026-12-17 晚已还原旧画法：body 底 + 顶部 header 色带 + ink 彩字）、
   成绩五档与红 / 橙 / 绿语义色；`SoftTone` 与图标底框已删，设置行、入口、账号头像一律用裸描边图标（不套框）。
4. **不用 Material 交互组件**：`Button` / `TextButton` / `AlertDialog` / `DropdownMenu` /
   `ModalBottomSheet` / `TopAppBar` / `FAB` —— 全仓 0 处，别引回来。
5. **弹窗只有一条路**：`AppDialog` / `AppConfirmDialog`，以及玻璃宿主上的 `confirm()`（由 `AppRoot`
   画在录制层外）。不要 `androidx.compose.ui.window.Dialog`。载体按**触发点位置**分：
   **按钮在底部胶囊 → `glassSheet.confirm()`（贴底面板）；按钮在屏幕中部 → `ConfirmDialog()`（居中卡片）；
   提示类（撞课、课表已存在、更新提示）→ `AppConfirmDialog`；挑值 / 勾选 → `GlassSheet` / `WheelPickerSheet`**。
   滚轮面板只加 `WheelPickerSheet` 的列规格
   （`WheelSpec`），不要新写 `GlassSheet + WheelFrame`；菜单直接调 `AnimatedPopupMenu`，别再包一层封装。
6. **玻璃五种禁用**：不用 `graphicsLayer` 做显隐；不挂 `clip` / `clipToBounds` / `shadow` /
   整体 alpha / `animateContentSize`；填色必须绘制期读；玻璃里不叠玻璃；底部玻璃面板与 dock 不同屏。
7. **按压反馈只有两种**：整行可点用 `pressHighlight`，文字入口用 `noRippleClick`，都不要涟漪。
8. **改风格只改 token / 公共组件**，不要在某个页面里为了迁就布局而改组件的视觉细节 —— 让页面迁就组件。
9. **找不到组件就补公共组件**：放 `ui/components/` 或 `ui/design/`，public、KDoc 写清「什么时候用 / 什么时候别用」，
   然后更新 `docs/UI_STYLE.md` 的目录表。
10. **不删公共组件、不改它的默认值来「试试效果」**：那些默认值背后是别的页面。

## 提交前

- `./gradlew assembleDebug` 通过 + `./gradlew uiGuard` 0 错误。
- **改完必须装真机**：`adb -s 36f654e2 install -r app/build/outputs/apk/debug/app-debug.apk`，不用问；
  设备没连就明说没装，其余照常交付。装机是默认交付动作。
- 不代用户跑真机点击 / 截图验证；构建只用来确认编译过。
- 改完在 `.workbuddy/memory/YYYY-MM-DD.md` 追加一条工作日志。
