package com.hischedule.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.theme.InteractionInk
import com.hischedule.app.ui.theme.GlassButtonFill
import com.hischedule.app.ui.theme.OnInteractionInk
import com.hischedule.app.ui.theme.TextPrimary

/**
 * 全屏二级页的顶栏：左返回、居中标题、右侧文字动作（如「保存」「管理」）。
 *
 * 标题用独立的 Box 居中，不靠 weight 挤出来——右侧动作宽度随文字变化，
 * 用 weight 会让标题偏左；也不能给动作固定宽度，「保存」两个字放不下会竖排折行。
 *
 * 返回键与右侧动作共用同一套液态玻璃材质：左边是 [RoundBackButton] 圆钮，
 * 右边「保存 / 管理 / 完成」是 [LiquidActionButton] 胶囊，配方逐项相同，
 * 同一行不会出现一边玻璃一边实色。顶栏属于导航层，符合 HIG 对玻璃层级的划分。
 * [actionPrimary] 需要「黑块压场」时给胶囊加深色表面，默认走透明玻璃。
 * 顶栏下方不再画分割线：页面底色本身已经把顶栏和内容分开了，
 * 多一条贯穿全宽的线反而把层级压死。
 *
 * 二级页别再自己写 `Column { PageTopBar(...); LazyColumn(...) }`：
 * 用 [ScrollPage] 把顶栏和内容装在一起，内容才会在上拖时滑进状态栏、
 * 由顶部模糊带糊开；否则内容被顶栏挡在下面，永远得不到那层透视。
 *
 * @param actionPrimary 右侧动作是否为主操作：true 用黑胶囊，false（默认）用白胶囊。
 *        目前各页都用默认值——顶栏里一块纯黑太重，压得整页都往下沉。
 * @param actionIcon 右侧圆形图标按钮（与返回圆钮同一族），传了就优先于 [actionText]。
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
    actionPrimary: Boolean = false,
    onAction: () -> Unit = {},
    actionIcon: ImageVector? = null,
    actionIconDescription: String = "",
    onActionIcon: () -> Unit = {},
    backText: String? = null,
    actionTextVariants: List<String> = emptyList(),
) {
    Box(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            // 返回键：白色圆玻璃 + 黑色尖括号。具体样式收在 [RoundBackButton]，
            // 导入页那种自定义顶栏用的是同一颗，两处不会再长得不一样。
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
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    // 圆钮 ↔「取消」胶囊之间补间宽度。刚度用 Medium 而不是
                    // animateGlassSize 默认的 MediumLow：后者要滑一秒才停，
                    // 换字时看着像按钮在慢慢挪（2026-12-09 用户反馈「切换会有移动」）。
                    .animateGlassSize(
                        animationSpec = spring(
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
                                // 尺寸不传：返回键一直是「40dp 圆钮 + 里面 30dp 的符号」
                                // （见 ChevronStyle.Size 的注释），这里跟着那一档走。
                                Chevron(
                                    direction = ChevronDirection.Left,
                                    tint = tint,
                                    contentDescription = "返回",
                                )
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
            if (actionIcon != null) {
                // 图标动作和左上角返回同一颗白圆钮：一排按钮不分大小，标题仍按整行居中。
                RoundIconButton(
                    onClick = onActionIcon,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp),
                ) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = actionIconDescription,
                        modifier = Modifier.size(RoundButtonIconSize),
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
                LiquidActionButton(
                    text = "",
                    enabled = actionEnabled,
                    // 需要「黑块压场」时填深色表面；默认填 [GlassButtonFill]，
                    // 与左上返回圆钮、底部贴底胶囊同一层白玻璃（顶栏以前是透明的，
                    // 和底部白胶囊同屏时能看出两种颜色）。
                    surfaceColor = if (actionPrimary) InteractionInk else GlassButtonFill,
                    contentColor = when {
                        actionPrimary -> OnInteractionInk
                        else -> InteractionInk
                    },
                    onClick = onAction,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                        .then(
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

/** 顶栏两侧内容的交叉淡入时长：比整页转场（220ms）快一档，换字先落位。 */
private const val TopBarContentFadeMs = 160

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
            (fadeIn(tween(TopBarContentFadeMs)) togetherWith
                fadeOut(tween(TopBarContentFadeMs))) using null
        },
        contentAlignment = Alignment.Center,
        label = label,
    ) { state -> content(state) }
}

/**
 * 返回圆态图标左右的内边距：30dp 的折角 + 两侧各 5dp = 40dp，
 * 正好等于 [RoundButtonSize]，LiquidActionButton 的「胶囊」在这个宽高比下就是一个圆。
 * 圆态和文字态之间切换时只差这几像素的内边距，宽度补间因此很轻。
 */
private val BackIconPaddingH = 5.dp
