# 今日页 · 主视觉「聚焦卡」显示优化计划

> 状态：**已实施（2026-12-19，见 §3；§4 三项小项未动，按定稿图现状落地）**。定稿图：`design/focus-card-style.png`（源 `design/focus-card-style.html`；单课色 2×2 = 浅/深 × 下一节/进行中）。
> 早期四做法对照：`design/today-focus-card.html`（仅留作比较，以定稿图为准）。
> 现行实现：`ui/today/TodayScreen.kt` 的 `SongHero`。其余版式（页头入口、日期、节目单、页脚柱阵）不动。

## 1. 现在哪里难看

现行：整块铺 `tone.header`（如 `#C6DCFB` 天蓝、`#FBC3EC` 玫粉、`#FBD98A` 杏黄）+ 纯黑字。

1. **大面积高饱和粉彩**：`header` 本来是给 6dp 色带、小面积标记定的色阶，铺满整张卡像色卡 / PPT 色块，浅色刺眼、廉价。
2. **深色更糟**：深色 `header` 是压暗的中间调（#6B3057 玫紫、#6B531F 土黄），大面积发闷；不如染底 + 亮字干净。
3. **文字可读性打架**：黑字压在高饱和粉彩上发灰；主视觉和下面的白灰节目单像两个 App。

## 2. 最终样式（已定稿）

**`tone.body` 整块染底 + `tone.ink` 彩字 + 胶囊（`tone.header` 底 + `tone.ink` 字）+ 3dp `ink` 进度条。**

- **无顶部色带**（2026-12-19 用户看定稿图后指出「上面那个深色的长条太难看」）：满宽 6dp `header` 条在深浅两色下都像卡片顶上贴了根不同色的条；整块取消。
- **不加边框**：浅色下 `#F0F7FF` 染底在 `#F2F2F7` 上边界够区分；深色 `#172231` 在纯黑上更清楚。
- **全部文字用 `tone.ink`**（不用 `TextPrimary`）：大钟点 44sp、课名 22sp；倒计时 / meta 用 `ink` 降到 78% / 76%。
- **胶囊**：`AppTag(container = tone.header, content = tone.ink)`（浅色 `#C6DCFB` 淡底 + `#2A6FBC` 字；深色 `#2E4A6E` + `#A9C9F5`）。
- **进度条**（只在「进行中」出现；`progress == null` 不画空轨道）：高 3dp（现行 2dp 太细）、胶囊形；轨道 `ink` 16%、已过段 `ink`。不加「已上 42%」文字——右上角已有「还有 32 分钟」，同义重复。
- **钟点语义**：下一节报上课时间（`10:15`），进行中报下课时间（`11:50`）。
- **不新增颜色 token**：全部复用现有 `CourseTone(header, body, ink)` 三件套，深浅模式自动跟随。
- **考试日**：`background = WarningBg`，文字 / 胶囊按同一套用 `WarningInk`（待拍板 §4）。

## 3. 落地文件

| 文件 | 改动 |
|---|---|
| `ui/today/TodayScreen.kt` | `SongHero` 增加 `ink` 参数（不画顶带、不画边框）；`CourseHero` 传 `background = tone.body`、`ink = tone.ink`、胶囊 `tone.header` + `tone.ink`；`ExamFocusHero` 传 `WarningBg` + `WarningInk`；`heroPillContainer()` 删除；`ProgressHeight` 2dp → 3dp |
| `docs/UI_STYLE.md` | 课程色分工：「大面积柔和面」改为 `tone.body` 整块铺底 + `tone.ink` 彩字（无顶带）；补主视觉颜色规则（胶囊用 `header` + `ink`） |
| `docs/TODAY_INSPIRATION.md` §9 | 补本次配色修订 |
| `design/focus-card-style.png` / `.html` | 定稿图与源文件 |

## 4. 仍待拍板（小项，不影响主配色）

1. 考试日：`WarningBg` 底 + `WarningInk` 字（同套规则），还是保持黑字？
2. 进行中态大钟点要不要加「下课」小标（当前靠胶囊文字与倒计时理解）？
3. 右上角倒计时要不要把数字加粗（「还有 **26** 分钟」）？

拍板后按 §3 改 `TodayScreen.kt`，`assembleDebug` + `uiGuard` + 装机。
