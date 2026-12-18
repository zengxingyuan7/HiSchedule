# 首启欢迎页 · 参考图风格登录面板 计划

> 状态：**计划（2026-12-17），待动手**。本轮只写计划，不改代码。
>
> 范围：`JwLoginScreen`（加首启模式 + 视觉重排）、`AppRoot` 首启分支、`OnboardingScreen`（移除）、补一个公共登录字段组件。
> 不动：登录协议、认证逻辑、设计系统 token 语义。

## 1. 一句话目标

首启页做成参考图那种「居中欢迎 + 一张登录卡 + 登录 / 跳过」的样子，进来就能直接登录；登录逻辑仍只有一份。

## 2. 为什么这样改

- 用户给参考图（SchedR 登录页），要求「美化点，类似这种」：居中图标方块 + 大标题 + 副标题 + 白卡登录表单 + 实心主按钮 + 跳过 + 底部说明小字。
- 登录表单 + 认证逻辑（验证码、二次认证、票据续期）已完整存在于 `JwLoginScreen`，复用它——**不复制第二份登录逻辑**。
- 少一次跳转：首启直接在这一页完成认证，不经过 `ROUTE_LOGIN` 独立页。

## 3. 视觉目标（对齐参考图，颜色守设计系统）

页面自上而下：

1. **居中图标方块**：`AppIcons.School`（学士帽，替代原盾牌）放进一个圆角方块（`InteractionPale` 底 + `InteractionInk` 图标）。
2. **欢迎大字**：「欢迎使用 Hi 课表」`AppType.Display` 加粗、居中。
3. **副标题**：「登录教务系统，导入本学期课表」`AppType.Body`、`TextSecondary`、居中。
4. **白卡登录表单**：一张 `SettingsCard`，纵向字段——标签在上、描边输入框在下：学校（值 + 通道标签）、学号、密码（带显隐切换）。验证码 / 二次认证按需在这张卡里展开。
5. **登录主按钮**：卡片下方一颗通栏实心胶囊，**用 `InteractionInk` 深色**（不用蓝——`Accent` 在本项目专用于"课表选中周次"）。
6. **跳过**：登录按钮下「暂不登录，先看看」次要文字按钮。
7. **底部说明**：`PageFooterNote` 风格的灰色小字——「账号密码仅保存在本机，课表数据直连教务系统获取」。

### 3.1 相对参考图的两处退化（用户已确认）

- 蓝色实心按钮 → 深色实心（`InteractionInk`，设计系统允许的主操作例外），不改 `Accent` 语义。
- 参考图「记住密码」勾选框**不做**：App 本来就用 `JwAccountStore` 自动记住账号密码，勾选是重复劳动。

## 4. 方案：给 `JwLoginScreen` 加「首启模式」

### 4.1 `JwLoginScreen` 新增两个参数

```kotlin
welcomeMode: Boolean = false,   // true = 首启欢迎页内嵌
onSkip: (() -> Unit)? = null,   // 首启模式的「暂不登录，先看看」
```

`welcomeMode = true` 时：

- **顶栏**：不显示 `PageTopBar`（教务登录 + ⋯ 菜单），换成 §3 的欢迎头（图标方块 + 大字 + 副标题）、居中。
- **内容区**：§3 的白卡登录表单（纵向字段）。验证码、二次认证按需在这张卡里展开；**认证状态与逻辑一行不改**。
- **底部**：§3 的深色实心登录胶囊 + 「暂不登录，先看看」跳过（点它调 `onSkip`）+ 底部说明小字。
- **返回键**：首启没有上一页，不显示返回箭头（`onBack` 由调用方传等价于 skip 的空操作）。

`welcomeMode = false`（独立登录页）时：行为与现在完全一样——`.kt` 里所有现有分支保持默认，我的页 / 功能页入口零影响。

### 4.2 补一个公共登录字段组件

参考图是「标签在上、描边输入框在下」的纵向字段，现有 `FormRow` + `InlineTextField` 是「左标签右值、无边框」，两者不是一回事。按设计系统§2「找不到组件就补公共组件」：

- 在 `ui/components/` 新增一个纵向登录字段组件（标签用 `AppType.BodySmall`、描边框用 `Outline`、圆角 `AppRadius.Card`、密码可带显隐切换）。
- public + KDoc 写清「什么时候用 / 别用」，更新 `docs/UI_STYLE.md` 组件表。
- 只用于首启欢迎模式的登录卡；独立登录页仍用原 `FormRow`（不为它改结构，避免动到既有交互）。

### 4.3 `AppRoot` 首启分支改画登录页

现在首启覆盖层画的是 `OnboardingScreen`，改成画 `JwLoginScreen(welcomeMode = true)`：

- `school` 取 `schoolForJw()`（与各登录入口同一所学校口径）。
- `onSuccess`：写 `settingsStore.setOnboardingDone()` + `showOnboarding = false` + `loginOrigin = LOGIN_ORIGIN_ONBOARDING` + 调 `finishLogin()`。
  → 沿用现有回跳：登录后落进导课页做首次导课，行为不变。
- `onSkip`：写 `onboardingDone` + `showOnboarding = false`（文案与时机都不变）。
- `onOpenWeb`：沿用现有网页导入逻辑。

### 4.4 `OnboardingScreen`

欢迎头已并入 `JwLoginScreen` 的首启模式，`OnboardingScreen.kt` 全仓只有 `AppRoot` 一处引用（已核），**删除该文件**，删掉原「五层文字」与私有组件 `FeatureLine`。

## 5. 不动的东西

- `JwLoginScreen` 里的**认证逻辑**：`resumeWithTicket` / `doLogin` / `sendCode` / `submitCode` / 验证码 / 二次认证 / 票据与 Cookie 处理——一行不改，只加 UI 分支与两个参数。
- `JwNativeSession` 及全部教务协议。
- 独立登录页（Standalone 模式）：我的页、考试 / 成绩 / 空教室「去登录」、导课页「去登录」全部照旧。
- `onboardingDone` 的写入时机（登录成功或跳过时写）、强引导可跳过的口径。
- 设计系统 token 语义与公共组件默认值（`Accent` 仍只表示选中周次，不改）。

## 6. 验收

- `./gradlew assembleDebug` 通过。
- `./gradlew uiGuard` 0 错误。
- 按项目约定，不代跑真机点击 / 截图验证。
- 收尾在 `.workbuddy/memory/YYYY-MM-DD.md` 追加一条工作日志。

## 7. 实施时确认的细节

- 首启 `school` 的取值：`schoolForJw()` 在冷启动首帧是否已就绪；若为 null，沿用独立登录页的兜底（跳过登录页并写标记）。
- 图标方块底色/图标色用 `InteractionPale` / `InteractionInk` 是设计系统允许的中性强调（与登录主按钮同一族），不动 `Accent`。
- 新增字段组件的描边框用 `Outline`，聚焦态是否加粗描边由实现时按现有 token 决定，不自造新色。

## 8. 已确认决策（2026-12-17 用户拍板）

| # | 决策 | 结论 |
|---|---|---|
| ① | 页面形态 | 首启页做成**参考图风格**：居中欢迎头 + 白卡登录表单 + 登录 / 跳过 + 底部说明 |
| ② | 跳过按钮 | **保留**「暂不登录，先看看」 |
| ③ | 顶部图标 | `ShieldCheck` → `AppIcons.School`（学士帽），放进圆角方块 |
| ④ | 登录按钮色 | **深色实心** `InteractionInk`（守规矩），不用参考图的蓝色，不改 `Accent` 语义 |
| ⑤ | 辅助文字 | **加**：副标题「登录教务系统，导入本学期课表」+ 底部说明小字，跟参考图一致 |
| ⑥ | 记住密码勾选 | **不做**：App 已自动记住账号密码，勾选是重复劳动 |
| ⑦ | 登录逻辑 | **只留一份**，复用 `JwLoginScreen`，不复制到欢迎页 |
