package com.hischedule.app.ui.welcome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.ui.components.PrimaryPillButton
import com.hischedule.app.ui.design.AppMotion
import com.hischedule.app.ui.design.AppRadius
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.theme.LocalWelcomeColors
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

// 欢迎页专属尺寸：只属于这一种版式，文件内私有，不扩散成全局 token。
private val WelcomeTitleLineHeight = 46.sp
private val WelcomeSkipHeight = 48.dp
private val WelcomeCardMaxWidth = 316.dp
// 底部操作区到屏幕底边的留白：比通用档大一档，避免主按钮贴着导航条、显得太低。
private val WelcomeActionBottomInset = 48.dp
private const val WelcomeRevealMs = 980

/**
 * 浮卡入场层的留白：把旋转（-7°）后伸出的角与 20dp 阴影一起包进 graphicsLayer 的边界。
 * alpha < 1 时离屏缓冲按图层矩形裁剪，不留白就会裁掉左下角与阴影的圆角（2026-12-04 记忆同因）。
 */
private val WelcomeCardLayerPad = 56.dp

/** 退场衔接：点两个按钮都先让整页淡出 + 轻缩上浮，再交给 AppRoot 接上下一屏。 */
private const val WelcomeExitMs = 180
private const val WelcomeExitScale = 0.98f
private val WelcomeExitRise = 8.dp

/** 退场后要去哪：登录页 / 主界面（跳过）。 */
private enum class WelcomeExitTarget { Login, Skip }

/**
 * 首启入场是否已经播过（进程内）。
 *
 * 欢迎页首次组合后会播一次「浮卡升起 → 课表落座 → 划痕画出 → 文案入场」；
 * 从欢迎页去登录页再返回时（onboardingDone 还没写）不该重播，
 * 所以用进程级标记记住已播过，回来直接按终态画。
 */
private object WelcomeIntroState {
    @Volatile var played: Boolean = false
}

/**
 * 首启欢迎页（2026-12-17 v2 · 海报式）：系统灰底 + 淡 Accent 柔光 + 漂着的周课表浮卡 +
 * 大标题与手绘划痕 + 唯一主操作「登录教务，导入课表」+ 「暂不登录，先看看」。
 *
 * 顶部不放品牌图标行：页面就是一张海报，浮卡与标题直接承担开场的视觉重心。
 *
 * 只负责「欢迎」这一屏：点主按钮只是回调 [onLogin]（由 `AppRoot` 送去独立登录页），
 * 点到认证逻辑一行不沾；跳过同样只回调 [onSkip]。
 *
 * 页面本身不挂键盘：登录表单在独立登录页里，不在这里。
 */
@Composable
fun WelcomeScreen(
    onLogin: () -> Unit,
    onSkip: () -> Unit,
) {
    // 冷启动开屏由系统默认 splash 接管：首帧画好后系统直接撤掉 splash、露出欢迎页，
    // 这里不再等任何图标交接信号，组合后就播入场动效。
    val alreadyPlayed = WelcomeIntroState.played
    val reveal = remember { Animatable(if (alreadyPlayed) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (WelcomeIntroState.played) return@LaunchedEffect
        WelcomeIntroState.played = true
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = MotionScale.of(WelcomeRevealMs), easing = LinearEasing),
        )
    }

    // 主进度（0..1，980ms 线性走完）里按时间段取各自进度，统一缓动，节奏才咬得准。
    fun seg(start: Float, end: Float): Float {
        val raw = ((reveal.value - start) / (end - start)).coerceIn(0f, 1f)
        return FastOutSlowInEasing.transform(raw)
    }

    val backdrop = LocalWelcomeColors.current

    // 退场衔接：两个按钮都不再「按下去就瞬切」。先让欢迎页自己淡出 + 轻缩上浮，
    // 播完再回调 AppRoot：跳过去的是 App 淡入上浮（跳过）或登录页从右滑入（去登录）。
    // 退场中忽略再次点击，避免连点把两套衔接各触发一次。
    val exitScope = rememberCoroutineScope()
    var exitTarget by remember { mutableStateOf<WelcomeExitTarget?>(null) }
    val exit = remember { Animatable(0f) }
    val leave: (WelcomeExitTarget) -> Unit = { target ->
        if (exitTarget == null) {
            exitTarget = target
            exitScope.launch {
                exit.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = MotionScale.of(WelcomeExitMs), easing = FastOutSlowInEasing),
                )
                when (target) {
                    WelcomeExitTarget.Login -> onLogin()
                    WelcomeExitTarget.Skip -> onSkip()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop.base)
            .graphicsLayer {
                // 整页（含背景）一起淡出；底下 AppRoot 的底色与 backdrop.base 同色，
                // 淡到透明只是「内容退场」，不会闪一下别的颜色。
                val e = exit.value
                alpha = 1f - e
                val scale = 1f - (1f - WelcomeExitScale) * e
                scaleX = scale
                scaleY = scale
                translationY = -WelcomeExitRise.toPx() * e
            },
    ) {
        WelcomeBackdrop(Modifier.matchParentSize())

        val compact = maxHeight < 680.dp
        val cardScale = (maxHeight.value / 780f).coerceIn(0.68f, 1f)
        val cardWidth = minOf(maxWidth * 0.78f, WelcomeCardMaxWidth) * cardScale

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.Xl),
        ) {
            Spacer(Modifier.height(if (compact) AppSpacing.Sm else AppSpacing.Lg))

            // ------------------------------------------------------ Hero 周课表浮卡
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                val cardReveal = seg(0f, 0.36f)
                // 入场层：留白把旋转后的卡角与阴影包住，再做「淡入 + 上浮 + 0.93→1 放大」的
                // 整卡入场（保留最初效果）。留白保证 alpha < 1 时离屏缓冲不会裁掉左下角与阴影。
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = AppSpacing.Xl + WelcomeCardLayerPad)
                        .graphicsLayer {
                            alpha = cardReveal
                            translationY = (1f - cardReveal) * 26.dp.toPx()
                            val scale = 0.93f + 0.07f * cardReveal
                            scaleX = scale
                            scaleY = scale
                        }
                        .padding(WelcomeCardLayerPad),
                ) {
                    WelcomeWeekCard(
                        cardWidth = cardWidth,
                        tileProgress = { index ->
                            seg(
                                start = 0.14f + index * 0.030f,
                                end = 0.14f + index * 0.030f + 0.14f,
                            )
                        },
                        liftedProgress = seg(0.58f, 0.72f),
                    )
                }
            }

            // ------------------------------------------------------ 大标题 + 副标题
            val textReveal = seg(0.40f, 0.72f)
            Column(
                modifier = Modifier.graphicsLayer {
                    alpha = textReveal
                    translationY = (1f - textReveal) * AppSpacing.Md.toPx()
                },
            ) {
                Text(
                    text = "一整周的课，",
                    fontSize = AppType.Display,
                    lineHeight = WelcomeTitleLineHeight,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                )
                Box {
                    MarkerSwash(
                        progress = seg(0.60f, 0.86f),
                        modifier = Modifier.matchParentSize().padding(horizontal = AppSpacing.Xs),
                    )
                    Text(
                        text = "一眼看明白。",
                        fontSize = AppType.Display,
                        lineHeight = WelcomeTitleLineHeight,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                }
                Spacer(Modifier.height(AppSpacing.Sm))
                Text(
                    text = "登录教务，自动导入本学期课表",
                    fontSize = AppType.Body,
                    color = TextSecondary,
                )
            }

            // ------------------------------------------------------ 底部操作区
            Spacer(Modifier.height(if (compact) AppSpacing.Lg else AppSpacing.Xl))
            val actionReveal = seg(0.64f, 0.94f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = actionReveal
                        translationY = (1f - actionReveal) * 14.dp.toPx()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PrimaryPillButton(
                    text = "登录教务，导入课表",
                    icon = com.hischedule.app.ui.design.AppIcons.ChevronRight,
                    onClick = { leave(WelcomeExitTarget.Login) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(AppSpacing.Xs))
                WelcomeSkipButton(onClick = { leave(WelcomeExitTarget.Skip) })
            }
            Spacer(Modifier.height(if (compact) AppSpacing.Xl else WelcomeActionBottomInset))
        }
    }
}

/** 轻出口：只有文字本身可点，按下淡到 0.55 再回弹（不铺底色）。 */
@Composable
private fun WelcomeSkipButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.55f else 1f,
        animationSpec = tween(MotionScale.of(AppMotion.Press)),
        label = "welcomeSkipPress",
    )
    Box(
        modifier = Modifier
            .heightIn(min = WelcomeSkipHeight)
            .graphicsLayer { this.alpha = alpha }
            .clip(AppRadius.Capsule)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = AppSpacing.Xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "暂不登录，先看看",
            fontSize = AppType.Body,
            color = TextSecondary,
            maxLines = 1,
        )
    }
}
