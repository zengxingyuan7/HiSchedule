package com.hischedule.app.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.hischedule.app.MainActivity
import com.hischedule.app.ui.theme.LightAppColors

/**
 * 「今日」桌面挂件：一张白卡，上面是今天**还没上完**的课。
 *
 * 为什么是 Glance 而不是自绘 View：挂件跑在桌面进程里，只能交出一棵 RemoteViews 树，
 * 没有 backdrop、没有模糊、没有自绘阴影——所以这里不模仿 App 的液态玻璃，只沿用它的
 * 颜色语言（白卡 / 课程 body 底 / 课程 ink 条）和圆角。
 *
 * 版式规则（2026-12-15 修正）：
 * - 顶栏一行：`12.14 周一 · 第16周` + 右侧 `还有 N 节`（只数还没开始的）；
 * - **所有课等大排进同一张网格**：进行中 / 下一节靠 4dp 粗色条 + 行首状态标签区分，
 *   不独占一整行。曾经让主块独占 72dp，结果常见 4×2 挂件（约 140~160dp）算出来副块
 *   0 行、只剩主块一节课——焦点是有了，信息却没了，这是挂件不能接受的取舍；
 * - 块高 58dp、间距 8dp，块数由**可用高度**算，不写死；窄于 240dp 降成单列；
 * - **每一格都放课**，放不下的数量由顶栏「还有 N 节」统一表达，不画占满一行的
 *   overflow 横条（曾把 2 格砍成 1 块课 + 巨大横条，是真机「只有一节课」的直接原因）；
 * - 真正矮到放不下一整行（<116dp）才退化成一行紧凑态。
 */
class TodayWidget : GlanceAppWidget() {

    companion object {
        /**
         * 立刻重刷所有挂件。
         *
         * 保留这个入口供「只重画、不重排闹钟」的场合（如 updateAll 的直接调用点）；
         * 「数据变了」的路径一律走 [WidgetRefresh.refresh]——它还会重排下一批边界闹钟。
         */
        suspend fun updateAll(context: Context) {
            val widget = TodayWidget()
            widget.updateAll(context)
        }
    }

    // Exact：把「实际给了多大」交给版式自己算行列，用户随便拉都能填满。
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetState(context, toneCount = LightAppColors.courseTones.size)
        provideContent { TodayWidgetContent(state) }
    }
}

/** 顶栏高度：一行 13sp 文本 + 上下各一点余量。压紧到 20dp 给课块让高度。 */
private val HeaderHeight = 20.dp

/** 课块间距。8→6：省下的 2dp 在矮挂件里可能就是多一行。 */
private val BlockGap = 6.dp

/**
 * 挂件圆角——**外框和课块共用同一个值**，不再各读一套 token。
 *
 * 之前外框读 `system_app_widget_background_radius`（本机 24dp）、课块读
 * `system_app_widget_inner_radius`（本机 16dp→clamp 12），两套圆角不一致、看着别扭。
 * 现在统一读 inner_radius、统一 clamp 到 [WidgetRadiusMin, WidgetRadiusMax] = 4~8dp：
 * 本机落到 8dp（外框 24→8、课块 12→8，整体再缩小一档），外框内框一个圆角。
 * ColorOS 对第三方挂件不套官方那套系统裁剪，外框得自己画（同源值不会出现双重边缘）。
 * 读失败（ROM 没这个 dimen 或为 0）退回下限 4dp。
 */
private val WidgetRadiusMin = 4.dp
private val WidgetRadiusMax = 8.dp

@Composable
private fun widgetRadius(): Dp {
    val context = LocalContext.current
    val px = runCatching {
        context.resources.getDimensionPixelSize(android.R.dimen.system_app_widget_inner_radius)
    }.getOrDefault(0)
    // getDimensionPixelSize 返回 px，除 density 换回 dp。
    return (px / context.resources.displayMetrics.density).dp.coerceIn(WidgetRadiusMin, WidgetRadiusMax)
}

/** 色带自身圆角：比卡片小一档，不做抢眼的圆头。 */
private val BarRadius = 2.dp

/**
 * 色带上下各留白：色带长度 = 块高 - 2 × 本值，垂直居中夹在左边缘和文字之间。
 *
 * 块高是自适应 40~56dp，写死长度会在矮块里碰边、在高块里又显短；按块高算则始终
 * 上下各留 8dp，既延长了色带又保证不触碰边界，像详情卡那样只做标识、不压内容。
 */
private val BarMarginV = 8.dp

/**
 * 色带宽度：3dp。详情卡的 `CourseBarWidth` 是 5dp（大卡、宽文字区），挂件一格只有百来 dp，
 * 5dp 的竖带视觉太重、还挤掉文字空间。这里用自己的细版，不复用详情卡的 token。
 */
private val WidgetBarWidth = 3.dp

/** 色带到左边缘、到文字的间距。 */
private val BarInsetStart = 6.dp
private val BarInsetEnd = 8.dp

/** 卡片内边距。 */
private val CardPadding = 10.dp

/**
 * 课块高度**自适应**，不再写死 58dp。
 *
 * 固定 58dp 时 140dp 挂件只放得下 1 行（2 块），用户看到「就两节，块还特别大」。
 * 现在按实际高度算最多几行，再把可用高度均分给每行：
 * - 最小 40dp：课名 14sp + 时间地点 12sp 两行字 + 上下各 3dp 的下限。
 *   取 40 而不是 46，是为了让 140dp 挂件（可用 94dp）能算成 2 行、显示 4 节课；
 * - 最大 56dp：挂件很高时块也别撑成一栋楼，多出来的高度留给行间距。
 */
private val MinBlockHeight = 40.dp
private val MaxBlockHeight = 56.dp

/**
 * 列数阈值：350dp 的标准挂件走 3 列，每块约 106dp 宽、49dp 高（2.2:1），
 * 不再是 2 列时 162×49 的 3.3:1 扁条，也更接近方形。
 * 低于 320dp 回 2 列、低于 240dp 回单列——窄挂件里文字区本就紧张，再切列会全变省略号。
 */
private val ThreeColumnMinWidth = 320.dp
private val TwoColumnMinWidth = 240.dp

/** 紧凑线：内边距 20 + 顶栏 20 + 一道间距 6 + 最小块 40 = 86dp。低于它连一行都放不下。 */
private val CompactBelowHeight = 86.dp

/** 课块内文字的上下内边距。块变矮后 6→3，别让 padding 吃掉两行字。 */
private val BlockPaddingV = 3.dp

/** 一行的排布：几行、每行多高。 */
private data class GridMetrics(val rows: Int, val blockHeight: Dp)

private fun columnsFor(width: DpSize) = when {
    width.width >= ThreeColumnMinWidth -> 3
    width.width >= TwoColumnMinWidth -> 2
    else -> 1
}

/**
 * 按挂件实际高度算网格：先按最小块高推出最多几行，再把可用高度均分给这些行。
 *
 * 例：140dp 挂件固定开销 20+20+6=46，可用 94 → (94+6)/46=2 行，每行 (94-6)/2=44dp；
 * 196dp 挂件可用 150 → (150+6)/46=3 行，每行 (150-12)/3=46dp。挂件越高行数越多。
 */
private fun gridFor(size: DpSize): GridMetrics {
    val fixed = CardPadding * 2 + HeaderHeight + BlockGap
    val usable = size.height - fixed
    val rows = ((usable + BlockGap) / (MinBlockHeight + BlockGap)).toInt().coerceAtLeast(1)
    // 全用 Float 算再转 Dp：Dp 的乘除对 Int 重载不全，直接混算会编译失败。
    val gapTotal = BlockGap.value * (rows - 1)
    val blockHeight = ((usable.value - gapTotal) / rows).dp.coerceIn(MinBlockHeight, MaxBlockHeight)
    return GridMetrics(rows, blockHeight)
}

@Composable
private fun TodayWidgetContent(state: WidgetState) {
    val palette = WidgetPalette.of()
    val size: DpSize = LocalSize.current
    val outerRadius = widgetRadius()
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surface)
            // 外框圆角和课块圆角用同一个值 widgetRadius()（本机 8dp），内外统一。
            // 自己画：ColorOS 对第三方挂件不套官方那套系统裁剪，指靠它就成了方角。
            //
            // 挂件本身不可交互，点一下进 App 是它唯一能做的事。
            .cornerRadius(outerRadius)
            .clickable(actionStartActivity<MainActivity>())
            .semantics { contentDescription = "今日课程挂件，点击打开 Hi 课表" },
    ) {
        if (size.height < CompactBelowHeight) {
            CompactBody(state, palette)
        } else {
            Column(modifier = GlanceModifier.fillMaxSize().padding(CardPadding)) {
                HeaderRow(state, palette)
                Spacer(GlanceModifier.height(BlockGap))
                if (state.isEmpty) {
                    EmptyBody(state, palette, GlanceModifier.fillMaxWidth().defaultWeight())
                } else {
                    CourseGrid(state, palette, size)
                }
            }
        }
    }
}

@Composable
private fun HeaderRow(state: WidgetState, palette: WidgetPalette) {
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(HeaderHeight),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(
            text = state.header,
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.defaultWeight())
        if (state.countLabel.isNotEmpty()) {
            Text(
                text = state.countLabel,
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                maxLines = 1,
            )
        }
    }
}

/**
 * 一块课：浅色底 + 上下留空的短色带 + 课名（可带状态前缀）+「时间 地点」。
 *
 * 色带不再贴边贯穿整块高：夹在左边缘和文字之间、垂直居中、上下留空，只做颜色标识。
 * 文字块整体垂直居中（Row 的 verticalAlignment），不再贴顶留下半截空白。
 *
 * [status] 只给第一块（进行中 / 下一节）：行首小标签 + 课名放大到 15sp 分主次，
 * 而不是让它独占一行——那样同样高度能显示的课会少一半。
 */
@Composable
private fun CourseBlock(
    slot: WidgetSlot,
    palette: WidgetPalette,
    modifier: GlanceModifier,
    blockHeight: Dp,
    status: String? = null,
) {
    val fill = palette.blockFills[slot.toneIndex % palette.blockFills.size]
    val bar = palette.blockBars[slot.toneIndex % palette.blockBars.size]
    val emphasized = status != null
    val radius = widgetRadius()
    val label = buildString {
        if (status != null) append(status).append(' ')
        append(slot.name).append(' ').append(slot.timeLabel)
        if (slot.location.isNotBlank()) append(' ').append(slot.location)
    }
    Row(
        modifier = modifier
            .height(blockHeight)
            .background(fill)
            .cornerRadius(radius)
            .semantics { contentDescription = label },
        // 内容整体垂直居中：原来没设，文字贴着顶、下面空一大截。
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        // 左边缘留白 → 短色带 → 到文字的间距。色带随块高延长，上下各留 8dp 不碰边。
        // 5dp（详情卡宽度）在挂件一格太粗，这里用 WidgetBarWidth 3dp；颜色仍是同色系 ink。
        Spacer(GlanceModifier.width(BarInsetStart))
        Box(
            modifier = GlanceModifier
                .width(WidgetBarWidth)
                .height(blockHeight - BarMarginV * 2)
                .background(bar)
                .cornerRadius(BarRadius),
        ) {}
        Spacer(GlanceModifier.width(BarInsetEnd))
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .padding(start = 0.dp, top = BlockPaddingV, end = 10.dp, bottom = BlockPaddingV),
        ) {
            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                if (status != null) {
                    Text(
                        text = status,
                        style = TextStyle(color = bar, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.width(4.dp))
                }
                Text(
                    text = slot.name,
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = if (emphasized) 15.sp else 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
            Text(
                // 时间与地点同一行，地点太长时由 Glance 自己收省略号。
                // 12sp（原来 11sp）：挂件是远距离、扫一眼就读的场景，11sp 在桌面上偏小。
                text = if (slot.location.isBlank()) slot.timeLabel else "${slot.timeLabel} ${slot.location}",
                style = TextStyle(color = palette.textSecondary, fontSize = 12.sp),
                maxLines = 1,
            )
        }
    }
}

/**
 * 课块网格：正在上的（若有）+ 还没开始的，一起排。逐行拼 Row，每块 `defaultWeight()` 等宽。
 *
 * 不用 LazyVerticalGrid：Glance 没有滚动容器，而且这里要的就是「固定几行、多的收成一句话」。
 */
@Composable
private fun CourseGrid(state: WidgetState, palette: WidgetPalette, size: DpSize) {
    val columns = columnsFor(size)
    val metrics = gridFor(size)
    val rows = metrics.rows
    val blockHeight = metrics.blockHeight
    val capacity = rows * columns

    // 第一块给「进行中」（有）或「下一节」（无），其余照原顺序。
    val all = listOfNotNull(state.ongoing) + state.slots
    // 每一格都放课，一格都不留给横条。放不下的由顶栏「还有 N 节」统一表达——
    // 老代码 take(capacity-1) 让 2 格挂件只画 1 块课 + 一条占满整行的巨大横条。
    val visible = all.take(capacity)

    val indexed = visible.mapIndexed { index, slot -> index to slot }
    indexed.chunked(columns).forEachIndexed { rowIndex, rowSlots ->
        if (rowIndex > 0) Spacer(GlanceModifier.height(BlockGap))
        Row(modifier = GlanceModifier.fillMaxWidth().height(blockHeight)) {
            rowSlots.forEachIndexed { columnIndex, (index, slot) ->
                if (columnIndex > 0) Spacer(GlanceModifier.width(BlockGap))
                val status = when (index) {
                    0 -> if (state.ongoing != null) "进行中" else "下一节"
                    else -> null
                }
                CourseBlock(slot, palette, GlanceModifier.defaultWeight(), blockHeight, status)
            }
            // 最后一行不足列数时补空白，保持和上面各行一致的「一行两格」宽度，
            // 不让孤零零那块撑满整行显得比其它块大一圈。
            repeat(columns - rowSlots.size) {
                Spacer(GlanceModifier.width(BlockGap))
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

/**
 * 矮尺寸紧凑态：只有一行，报「现在 / 下一节」。
 *
 * 低于 86dp 时连 40dp 的最小块都放不下，硬画会被裁掉半截——
 * 用户看到的是一条读不出课名的色条。宁可少显示，也别显示错的。
 */
@Composable
private fun CompactBody(state: WidgetState, palette: WidgetPalette) {
    val slot = state.ongoing ?: state.slots.firstOrNull()
    val text = when {
        slot != null -> buildString {
            append(if (state.ongoing != null) "进行中 · " else "下一节 · ")
            append(slot.name)
            if (slot.location.isNotBlank()) append(" · ").append(slot.location)
        }
        else -> state.emptyText ?: "今天没有课"
    }
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(horizontal = CardPadding)
            .semantics { contentDescription = text },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = TextStyle(
                color = if (slot != null) palette.textPrimary else palette.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (slot != null) FontWeight.Medium else FontWeight.Normal,
            ),
            maxLines = 2,
        )
    }
}

/** 空态：没有剩余课时只说一句话，不画空块占位；位置由调用方给（现在是「剩余区域正中」）。 */
@Composable
private fun EmptyBody(state: WidgetState, palette: WidgetPalette, modifier: GlanceModifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = state.emptyText ?: "今天没有课",
            style = TextStyle(color = palette.textSecondary, fontSize = 13.sp),
            maxLines = 1,
        )
    }
}
