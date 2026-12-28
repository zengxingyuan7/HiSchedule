package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.design.AppIcons
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.scaledByFontScale
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.TextPrimary

/**
 * 全屏二级页的顶栏：左返回、紧跟其后的左对齐标题、右侧文字动作（如「保存」「管理」）。
 *
 * 2026-12-28 用户要求标题由居中改为左对齐：Row 顺序排「返回键 → 间距 → 标题(weight 1) → 动作」，
 * 动作宽度不再靠写死的 72dp 内边距去猜，长标题也不会压到右侧按钮上。
 *
 * 返回键与右侧动作共用同一套液态玻璃材质：左边是 [RoundBackButton] 圆钮，
 * 右边「保存 / 管理 / 完成」是 [LiquidActionButton] 胶囊，配方逐项相同，
 * 同一行不会出现一边玻璃一边实色。顶栏属于导航层，符合 HIG 对玻璃层级的划分。
 * 顶栏下方不再画分割线：页面底色本身已经把顶栏和内容分开了，
 * 多一条贯穿全宽的线反而把层级压死。
 *
 * 二级页别再自己写 `Column { PageTopBar(...); LazyColumn(...) }`：
 * 用 [ScrollPage] 把顶栏和内容装在一起，内容才会在上拖时滑进状态栏、
 * 由顶部模糊带糊开；否则内容被顶栏挡在下面，永远得不到那层透视。
 *
 * @param actionIcon 右侧圆形图标按钮（与返回圆钮同一族），传了就优先于 [actionText]。
 * @param actionIconRotating 右侧图标持续转圈，表示「正在执行」（成绩 / 考试刷新）。
 *        只旋转圆钮里那枚 Icon，不动玻璃圆钮本身；配合 ViewModel 的 syncing 状态。
 *        起转前有 200ms 等待，瞬时失败不会闪一下（见 [TopBarActionIcon]）。
 * @param actionIconEnabled 右侧图标圆钮是否可点；false 时图标变灰、不可点（账号离线时
 *        考试 / 成绩 / 空教室的刷新禁用）。
 * @param backText 左侧返回键改成文字胶囊（如多选模式下的「取消」）。传了就顶替返回圆钮，
 *        材质仍是同一套液态玻璃，只把形状从圆改成胶囊、内容从箭头改成文字。
 * @param actionTextVariants 右侧动作会出现的那几串文案（如「管理 / 全选 / 取消全选」）。
 *        传了就按其中**最宽的一串**把胶囊定成固定宽度，切换时胶囊一动不动、只有文字在
 *        淡入淡出。不传则胶囊贴着文字收放，宽度补间期间文字会跟着往左/往右滑一段
 *        （2026-12-09 用户反馈「顶栏按钮切换还是会有移动」就是它）。
 */
@Composable
fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    actionText: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
    actionIcon: ImageVector? = null,
    actionIconDescription: String = "",
    actionIconEnabled: Boolean = true,
    actionIconRotating: Boolean = false,
    onActionIcon: () -> Unit = {},
    backText: String? = null,
    actionTextVariants: List<String> = emptyList(),
) {
    Box(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 顶栏行高随系统字号放大：2.0 字号下标题行高翻倍，定高 56dp 会把标题裁掉。
                // ScrollPage 的默认 topBarHeight 用同一个基准派生，内容静止位置同步下移。
                .height(PageTopBarBaseHeight.scaledByFontScale())
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 返回键：白色圆玻璃 + 黑色左箭头。符号和 [RoundBackButton] 同取
            // AppIcons.ArrowLeft，导入页那种自定义顶栏也走同一颗，三处不会再长得不一样。
            //
            // 多选模式下要变成「取消」文字胶囊：这里始终交给 [LiquidActionButton] 画，
            // 圆态就是「宽=高」的胶囊（圆角 50%），文字态自然摊成胶囊。切换时只让
            // 内容层交叉淡入、尺寸交给 [animateGlassSize] 补间——**不能换成两颗胶囊
            // 各播 fadeIn/fadeOut**：玻璃带自绘阴影，透明度动画会建离屏层、首帧阴影
            // 画成方角（「回到本周」胶囊那次的老问题）。
            //
            // 尺寸补间也**不能用 `animateContentSize()`**：它自带 `clipToBounds()`，
            // 等于给玻璃外面套一层 `graphicsLayer { clip = true }`，自绘阴影被按矩形
            // 裁掉，圆钮四角会多出一块正方形浅灰（2026-12-09 用户反馈「返回按钮被加
            // 了灰色方块」就是这个）。[animateGlassSize] 是去掉裁剪的同一套补间。
            LiquidActionButton(
                text = "",
                onClick = onBack,
                contentColor = InteractionInk,
                modifier = Modifier
                    // 返回圆钮 ↔「取消」胶囊之间补间宽度。刚度用 Medium 而不是
                    // animateGlassSize 默认的 MediumLow：后者要滑一秒才停，
                    // 换字时看着像按钮在慢慢挪（2026-12-09 用户反馈「切换会有移动」）。
                    .animateGlassSize(
                        // Reduce Motion（R1，2026-12-23）：关动画时弹簧直接跳终态。
                        animationSpec = MotionScale.springOrSnap(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                            visibilityThreshold = IntSize.VisibilityThreshold,
                        ),
                    ),
                content = { tint ->
                    TopBarContentFade(
                        target = backText,
                        label = "backButton",
                    ) { label ->
                        if (label == null) {
                            Box(modifier = Modifier.padding(horizontal = BackIconPaddingH)) {
                                // 槽位沿用返回圆钮那一档：30dp 槽 + 7dp×2 = 44dp 圆，
                                // 圆态直径与 [RoundButtonSize] 一致。
                                // 圆态 ↔「取消」文字胶囊之间补间宽度时才不会先跑偏。
                                Box(
                                    modifier = Modifier.size(ChevronStyle.Size),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowLeft,
                                        contentDescription = "返回",
                                        tint = tint,
                                        modifier = Modifier.size(ChevronStyle.GlyphSize),
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = tint,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = PillStyle.PaddingH),
                            )
                        }
                    }
                },
            )
            // 2026-12-28 用户要求顶栏标题改为左对齐：标题紧跟返回键，右侧动作由 Row 先量走，
            // 剩余宽度全给标题（最长两行、放不下省略），不再为了视觉居中牺牲左侧空间。
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                // 2026-12-28 用户反馈顶栏标题偏小：M3 titleMedium 只有 16sp，比设置行标题(17sp)还小；
                // 收到 18sp / 24sp 行高，比行标题大一档，与 44dp 圆钮也更协调（iOS 导航标题 17pt 粗体）。
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Start,
                // 大字号下长标题允许折两行，不裁字；返回 / 动作胶囊先占位，标题吃剩余宽度。
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (actionIcon != null) {
                // 图标动作和左上角返回同一颗白圆钮：一排按钮不分大小，标题在其左侧左对齐。
                Spacer(Modifier.width(8.dp))
                RoundIconButton(
                    onClick = onActionIcon,
                    enabled = actionIconEnabled,
                    modifier = Modifier,
                ) {
                    TopBarActionIcon(
                        imageVector = actionIcon,
                        contentDescription = actionIconDescription,
                        rotating = actionIconRotating,
                    )
                }
            } else if (actionText != null) {
                // 与左上角返回圆钮同一套液态玻璃配方，只是形状是胶囊、内容是文字。
                // 高度仍走 PillStyle.Height，和底部按钮、对话框按钮同高。
                //
                // 「管理 / 全选 / 取消全选」靠内容层 Crossfade 换字：三串字宽度不同，
                // 尺寸交给 [animateGlassSize] 补间，胶囊会平滑地摊开/收窄。
                // 不换组件、不对玻璃做透明度动画，理由同上（自绘阴影 + 离屏层 = 方角）；
                // 尺寸补间也不能用 `animateContentSize()`，它会带一层裁剪把阴影切成方形。
                //
                // 给了 [actionTextVariants] 就换成「固定宽度」：胶囊按最宽那串定死，
                // 换字时胶囊和文字都不动。原来是让宽度跟着文字补间，文字在补间那几百
                // 毫秒里会持续往左/往右滑（用户看到的就是「按钮切换还是有移动」）。
                val fixedWidth = rememberActionWidth(actionTextVariants)
                Spacer(Modifier.width(8.dp))
                LiquidActionButton(
                    text = "",
                    enabled = actionEnabled,
                    // 表面色**不传**：交给 LiquidActionButton 的默认（glassButtonFill），
                    // 它会按「有没有真采样」在薄白 0.4 / 厚白 0.72 之间自动选。
                    // 这里再钉一个 GlassButtonFill 会让它永远停在 0.72，采样那档就失效了。
                    contentColor = InteractionInk,
                    onClick = onAction,
                    modifier = Modifier.then(
                        if (fixedWidth != null) {
                            Modifier.width(fixedWidth)
                        } else {
                            Modifier.animateGlassSize()
                        },
                    ),
                    content = { tint ->
                        TopBarContentFade(
                            target = actionText,
                            label = "actionButton",
                        ) { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = tint,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = PillStyle.PaddingH),
                            )
                        }
                    },
                )
            }
        }
    }
}

/**
 * 顶栏右侧圆钮里的图标：转圈表示「正在执行」，静止表示可点。
 *
 * 旋转只作用在 Icon 这一个矢量上，**不动外层玻璃圆钮**——给玻璃套 `graphicsLayer`
 * 会建离屏层、把它自绘的阴影按矩形裁出方角（见 MEMORY 的玻璃禁用清单）。Icon 没有
 * 阴影，转它是安全的；玻璃圆钮连按压形变都照常工作。
 *
 * 用 [Animatable] 而不是 infiniteTransition：`rotating` 是外部状态，条件分支里不能调
 * 组合 API。这里动画对象常驻，`LaunchedEffect` 跟着 `rotating` 启停——转起来就匀速
 * 循环，停下来 angle 归零，图标回到正朝向（否则会停在某个歪角度上）。
 *
 * **起转前先等 [TopBarSpinDelayMs]**：「登录已过期」这类在几十毫秒内就失败的刷新，
 * 若 `rotating` 一 true 就起转，会刚转过几度就被取消、`snapTo(0)` 弹回原位——看起来是
 * 图标「微微抖一下」（2026-12-19 用户对比成绩页：瞬间失败本就不该转）。等过这一小段
 * 仍没结束才真正起转：瞬时失败全程不动，正常网络请求才看得出在转圈。
 */
@Composable
private fun TopBarActionIcon(
    imageVector: ImageVector,
    contentDescription: String,
    rotating: Boolean,
) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(rotating) {
        if (rotating) {
            // Reduce Motion（R1，2026-12-23）：关动画时不转。「重复动画」是 HIG 明文
            // 要减少的类别；加载状态仍由调用方的文字 / 读屏表达，图标静止不算丢信息。
            if (MotionScale.isOff) {
                angle.snapTo(0f)
                return@LaunchedEffect
            }
            delay(TopBarSpinDelayMs.toLong())
            angle.animateTo(
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            )
        } else {
            angle.snapTo(0f)
        }
    }
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = Modifier
            .size(RoundButtonIconSize)
            .graphicsLayer { rotationZ = angle.value },
    )
}

/** 顶栏两侧内容的交叉淡入时长：比整页转场（220ms）快一档，换字先落位。 */
private const val TopBarContentFadeMs = 160

/**
 * 刷新图标起转前的等待：`rotating` 持续超过这段时间才真的开始转。
 * 瞬时失败（会话已过期、本地无票据）不闪不抖，正常刷新仍然看得到转圈。
 */
private const val TopBarSpinDelayMs = 200

/**
 * 动作胶囊的固定宽度 = 那几串文案里最宽的一串 + 左右内边距。
 *
 * 用 [TextMeasurer] 现量而不是写死 dp：系统字体缩放调大之后，写死的宽度会把
 * 「取消全选」裁掉一半。
 *
 * 少于两串时返回 null，调用方继续用贴着文字的宽度：单串文案本来就不会变宽，
 * 定死反而可能因为测量和实际排版差半个像素把字裁掉。
 */
@Composable
private fun rememberActionWidth(variants: List<String>): Dp? {
    if (variants.size < 2) return null
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    return remember(variants, style, density) {
        val widestPx = variants.maxOf { text ->
            measurer.measure(text = text, style = style, maxLines = 1).size.width
        }
        with(density) { widestPx.toDp() } + PillStyle.PaddingH * 2
    }
}

/**
 * 顶栏玻璃按钮里的内容换字：淡出旧的、淡入新的，**两份内容都居中**。
 *
 * 为什么不用 [androidx.compose.animation.Crossfade]：它内部是个默认 `TopStart` 的 Box，
 * 换字那 160ms 里容器宽度取两份文案的最大值，短的那串（「取消全选」→「全选」）会贴在
 * **左边**，等旧文案淡完、容器收窄才跳回中间——看着就是按钮「从左边再回到原位」
 * （2026-12-09 用户反馈）。这里换成 [AnimatedContent] 并显式给 `contentAlignment = Center`，
 * 新旧文案始终以同一中心对齐，胶囊收窄时字是跟着中心一起平移的，不会先跑偏再弹回。
 *
 * `sizeTransform = null`：尺寸补间交给外面的 [animateGlassSize]，这里不再自己补一次
 * （两套尺寸动画会互相抢宽度；而且 AnimatedContent 的尺寸补间默认带 `clipToBounds`，
 * 会引出玻璃阴影被裁成方形那一族问题）。
 */
@Composable
private fun <T> TopBarContentFade(
    target: T,
    label: String,
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = target,
        transitionSpec = {
            (fadeIn(tween(MotionScale.of(TopBarContentFadeMs))) togetherWith
                fadeOut(tween(MotionScale.of(TopBarContentFadeMs)))) using null
        },
        contentAlignment = Alignment.Center,
        label = label,
    ) { state -> content(state) }
}

/**
 * 返回圆态图标左右的内边距：30dp 的图标槽 + 两侧各 7dp = 44dp，
 * 正好等于 [RoundButtonSize]，LiquidActionButton 的「胶囊」在这个宽高比下就是一个圆。
 * 圆态和文字态之间切换时只差这几像素的内边距，宽度补间因此很轻。
 */
private val BackIconPaddingH = 7.dp

/** 顶栏标题行的基准高度（不含状态栏）。ScrollPage 的默认 topBarHeight 与它同源。 */
internal val PageTopBarBaseHeight = 56.dp
