package com.hischedule.app.scraper

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.hischedule.app.ui.components.DialogType
import com.hischedule.app.ui.components.GlassRecordingOverride
import com.hischedule.app.ui.components.GlassSheetCard
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.TextActionButton
import com.hischedule.app.ui.theme.Divider
import com.hischedule.app.ui.theme.GlassSheetFadeFill
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/**
 * 「选择要导入的学期」面板。
 *
 * 材质与其它选择面板同源（[GlassSheetCard]）：圆角、左右留缝、离底距离、表面填色、
 * 高光与投影全部一致，所以它看起来和「选择周次」「新建学期」是同一种板。
 *
 * 唯一的差别是**没有折射**：导课页为了 WebView 不撕裂退出了整屏玻璃采样
 * （见 `SuppressGlassRecording`），这一页拿不到采样源，卡片退化成 `emptyBackdrop`
 * ——高光、投影、半透明填色都在，只是背后不反射内容。这不是偷懒：那页背后要么是
 * 遮住网页的实色层，要么是不能被重录的 WebView，采自己所在的录制层会自引用崩溃。
 *
 * 玻璃里不再叠玻璃按钮：取消 / 导入退成 vibrant 文字标签（苹果的 glass on glass 规则）。
 *
 * 状态全部由调用方（导入页）持有：面板只负责画，不发任何请求。
 */
@Composable
internal fun TermSyncSheet(
    visible: Boolean,
    scanning: Boolean,
    progress: String?,
    found: List<JwTermSync.Found>,
    selected: Set<String>,
    canScanMore: Boolean,
    onToggle: (String) -> Unit,
    onScanMore: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    // 进出场自己算，不用 AnimatedVisibility：
    // 它给的 fade 是整块 alpha，而**对玻璃做透明度动画会建离屏层**，自绘阴影首帧会按
    // 矩形画成方角（dock 和「回到本周」胶囊都踩过）。所以只淡遮罩、卡片走位移。
    var rendered by remember { mutableStateOf(visible) }
    val entrance = remember { Animatable(if (visible) 1f else 0f) }
    val slidePx = with(LocalDensity.current) { PANEL_SLIDE.toPx() }
    LaunchedEffect(visible) {
        if (visible) {
            rendered = true
            entrance.snapTo(0f)
            entrance.animateTo(1f, tween(PANEL_ENTER_MS, easing = FastOutSlowInEasing))
        } else {
            entrance.animateTo(0f, tween(PANEL_EXIT_MS, easing = FastOutSlowInEasing))
            rendered = false
        }
    }
    if (!rendered) return

    // 面板开着时，系统返回（三键 / 侧滑手势）只关面板，不退导课页。
    BackHandler(enabled = visible) { onDismiss() }

    Box(
        Modifier
            .fillMaxSize()
            // 点面板外面那一圈就是「取消」：和「取消」按钮同一条路，什么都不会导入。
            //
            // 这里原来是一句 `detectTapGestures { }` 把整屏触摸吃掉，为的是「面板外的轻触
            // 不能穿透到宿主遮罩上把面板关掉」—— 结果这张面板成了全 App 唯一一张点空白
            // 关不掉的，用户只能去找「取消」或按返回。空白取消是弹窗的基本动作，不该锁。
            //
            // **下滑仍然不关**：只认一次轻触（拖动会被 clickable 判成移动而作废），
            // 卡片上也没有任何拖拽手势 —— 面板不是 iOS 的 sheet，不做往下甩就关。
            .clickable(interactionSource = null, indication = null) { onDismiss() },
    ) {
        GlassSheetCard(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset {
                    IntOffset(0, ((1f - entrance.value) * slidePx).roundToInt())
                }
                // 面板自己拿住触摸，别让滑动漏到遮罩那一层：
                // 空实现就行，它唯一的作用是成为命中目标（手势不再落到下面）。
                // 列表滚动、行与按钮的点击都在子节点里先行处理，不受影响。
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Text(
                text = "选择要导入的学期",
                // 这张面板是自己画壳（不用 GlassSheet），标题也必须走弹窗那一档，
                // 否则会和「选择周次」这类面板差一号。
                style = DialogType.Title,
                fontWeight = FontWeight.SemiBold,
                color = InteractionInk,
            )

            // 列表最多撑 420dp（原来 320 只够 5 行，六个学期就要滚）。屏幕装得下时
            // 学期一次摆完，不用滚动就不会出现「半行字被边界切断」。
            val listScroll = rememberScrollState()
            // 顶部渐隐的起始色必须与面板表面同值（0.96 的空采样填色），
            // 所以不写字面量，直接取主题里那一个 token。
            val fadeTop = GlassSheetFadeFill
            // 比「现在这个学期」还晚的学期，是教务提前排好的未来课表：标一句「未开学」，
            // 否则看门数分不出它是已经上过的还是还没开始的。
            val nowSortKey = remember { JwTerm.guess().sortKey }
            Box(Modifier.padding(top = 12.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    // 扫描进度只占「列表还没长出来」的那个位置：第一行到货就让位给真数据。
                    // 放到标题下会多一句常驻小字（面板一打开就在，扫完又消失，列表跟着跳）。
                    if (found.isEmpty() && scanning) {
                        Text(
                            text = progress ?: "正在查找学期…",
                            fontSize = 13.sp,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(listScroll),
                    ) {
                        found.forEachIndexed { index, item ->
                            if (index > 0) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(0.5.dp)
                                        .background(Divider),
                                )
                            }
                            TermRow(
                                label = item.term.label,
                                hint = if (item.term.sortKey > nowSortKey) {
                                    "${item.courseCount} 门课 · 未开学"
                                } else {
                                    "${item.courseCount} 门课"
                                },
                                checked = item.term.key in selected,
                                onClick = { onToggle(item.term.key) },
                            )
                        }
                    }
                }
                // 真要滚很长时，顶上盖一条面板同色的渐隐：被切掉的那半行是「淡进面板边」，
                // 而不是齐刷刷被裁断。只在已经滚上去之后画，没滚时第一行完整可见。
                if (listScroll.value > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(16.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(fadeTop, fadeTop.copy(alpha = 0f)),
                                ),
                            ),
                    )
                }
            }

            if (canScanMore) {
                // 只留动词和对象：「向前」那个方向词去掉——它指的是列表往下长，
                // 和「更早」的时间方向打架，读一遍要在脑子里换算一次。
                Text(
                    text = "查找更早的学期",
                    fontSize = 13.sp,
                    color = TextSecondary,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = onScanMore,
                        )
                        .padding(vertical = 10.dp),
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    contentColor = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                TextActionButton(
                    text = if (selected.isEmpty()) "导入" else "导入 ${selected.size} 个学期",
                    onClick = onConfirm,
                    enabled = selected.isNotEmpty() && !scanning,
                    contentColor = InteractionInk,
                    emphasized = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 入场位移基准：固定值而不是实测高度，卡片首帧还没测量完，读 size 会从 0 起跳闪一下。 */
private val PANEL_SLIDE = 520.dp
private const val PANEL_ENTER_MS = 260
private const val PANEL_EXIT_MS = 180

/**
 * 一行可选学期：左标签、右课程数、最右勾选圈。 * 选中用 `InteractionInk` 实心 + 白勾，未选是一圈 `Divider` 描边 —— 不用主题 Accent：
 * 那个蓝是全 App 唯一的强调色，专指「课表里被选中的周次」，别扩散到别处。
 */
@Composable
private fun TermRow(
    label: String,
    hint: String,
    checked: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = label, fontSize = 15.sp, color = TextPrimary)
            Text(
                text = hint,
                fontSize = 12.sp,
                color = TextSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .background(if (checked) InteractionInk else Color.Transparent, CircleShape)
                .then(
                    if (checked) {
                        Modifier
                    } else {
                        Modifier.border(1.dp, Divider, CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/**
 * 两个导课页共用的学期面板入口：统一从外层 [LocalGlassSheetHost] 弹，
 * 这样网页导课页和原生导课页画出来的是**同一块板、同一套真采样玻璃**。
 *
 * 原来网页页是在自己页面里直接调 [TermSyncSheet]（在录制层内部），拿不到采样源，
 * 只能退化成 `emptyBackdrop` + 0.96 实底；两边看起来就不一样。现在都走宿主，
 * 面板画在录制层外面，材质完全相同。
 *
 * [forceRecording] 只给网页页传 true：它的 WebView 平时退出采样（会撕裂闪屏），
 * 面板开着期间临时恢复一次，关掉立刻复原。
 *
 * @param onDismiss 面板「取消」的语义（原生页只关面板，网页页还要退出那一页）。
 * @param onClosed  只把页面的「面板开着」状态复位；宿主返回键 / 被别的面板替换时走它。
 */
@Composable
internal fun HostedTermSyncSheet(
    open: Boolean,
    scanning: Boolean,
    progress: String?,
    found: List<JwTermSync.Found>,
    selected: Set<String>,
    canScanMore: Boolean,
    onToggle: (String) -> Unit,
    onScanMore: () -> Unit,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    onConfirm: () -> Unit,
    forceRecording: Boolean = false,
) {
    val host = LocalGlassSheetHost.current
    // 宿主里的卡片只在面板打开那一刻被捕获一次；页面里的扫描进度、学期列表、勾选状态
    // 之后还会变，所以这里用 State 包一层——宿主重组时读到的永远是最新值。
    val scanningNow = rememberUpdatedState(scanning)
    val progressNow = rememberUpdatedState(progress)
    val foundNow = rememberUpdatedState(found)
    val selectedNow = rememberUpdatedState(selected)
    val canScanMoreNow = rememberUpdatedState(canScanMore)
    val onToggleNow = rememberUpdatedState(onToggle)
    val onScanMoreNow = rememberUpdatedState(onScanMore)
    val onDismissNow = rememberUpdatedState(onDismiss)
    val onConfirmNow = rememberUpdatedState(onConfirm)
    DisposableEffect(Unit) {
        onDispose {
            if (forceRecording) GlassRecordingOverride.active = false
            host?.dismiss()
        }
    }
    LaunchedEffect(open) {
        if (!open) {
            if (forceRecording) GlassRecordingOverride.active = false
            host?.dismiss()
            return@LaunchedEffect
        }
        if (forceRecording) GlassRecordingOverride.active = true
        host?.show { close ->
            // 宿主自己按返回 / 点遮罩关掉面板时不会调调用方的 onDismiss，
            // 这里把页面状态同步回去；「取消」那条路还会另调 onDismiss。
            DisposableEffect(Unit) {
                onDispose { onClosed() }
            }
            TermSyncSheet(
                visible = true,
                scanning = scanningNow.value,
                progress = progressNow.value,
                found = foundNow.value,
                selected = selectedNow.value,
                canScanMore = canScanMoreNow.value,
                onToggle = { onToggleNow.value(it) },
                onScanMore = { onScanMoreNow.value() },
                onDismiss = {
                    close()
                    onDismissNow.value()
                },
                onConfirm = {
                    close()
                    onConfirmNow.value()
                },
            )
        }
    }
}
