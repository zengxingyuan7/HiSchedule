package com.hischedule.app.debug

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.hischedule.app.ui.components.AppDialogOverlay
import com.hischedule.app.ui.components.GlassSheetHost
import com.hischedule.app.ui.components.GlassSheetOverlay
import com.hischedule.app.ui.components.LocalGlassSheetHost
import com.hischedule.app.ui.components.LocalPopupMenuHost
import com.hischedule.app.ui.components.PopupMenuHost
import com.hischedule.app.ui.components.PopupMenuOverlay
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.LocalAppWindowWidth
import com.hischedule.app.ui.design.MotionScale
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.AppBackground
import com.hischedule.app.ui.theme.HiScheduleTheme
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 仅 debug 构建存在的状态演练工具箱：用假数据直接驱动正式版的真实组件，
 * 不必等真实上课时刻、网络状态、教务会话或新版本发布就能反复观察条件动画与状态机。
 *
 * 正式版不合并本 Activity（见 app/src/debug/AndroidManifest.xml），也不影响主界面代码。
 */
internal enum class DebugPage(val label: String) {
    FOCUS("聚焦卡"),
    UPDATE("更新流程"),
    STATE("页面状态"),
    CLOCK("虚拟时钟"),
    OVERLAY("弹窗提示"),
}

class DebugLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MotionScale.read(this)
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        setContent {
            var env by remember { mutableStateOf(DebugEnv(animatorScale = readAnimatorScale(this))) }
            HiScheduleTheme(dark = env.dark ?: dark) {
                DebugToolbox(env = env, onEnvChange = { env = it })
            }
        }
    }
}

@Composable
private fun DebugToolbox(env: DebugEnv, onEnvChange: (DebugEnv) -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var page by remember { mutableStateOf(DebugPage.FOCUS) }
    var envExpanded by remember { mutableStateOf(false) }
    var motionHint by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()
    LaunchedEffect(page) { scrollState.scrollTo(0) }

    val glassSheet = remember { GlassSheetHost() }
    val popupMenu = remember { PopupMenuHost() }
    val pageBackground = AppBackground
    val glassBackdrop = rememberLayerBackdrop {
        drawRect(pageBackground)
        drawContent()
    }

    Box(Modifier.fillMaxSize().background(AppBackground)) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .layerBackdrop(glassBackdrop),
        ) {
            CompositionLocalProvider(LocalAppWindowWidth provides maxWidth) {
                DebugToolboxContent(env, page, scrollState, glassSheet, popupMenu,
                    onPageChange = { page = it },
                    onEnvChange = onEnvChange,
                    envExpanded = envExpanded,
                    onToggleExpanded = { envExpanded = !envExpanded },
                    motionHint = motionHint,
                    onToggleMotion = {
                        val cmd = writeAnimatorScale(context, env.animatorScale != 0f)
                        motionHint = cmd
                        onEnvChange(env.copy(animatorScale = readAnimatorScale(context)))
                    },
                )
            }
        }
    }

    PopupMenuOverlay(host = popupMenu, backdrop = glassBackdrop)
    GlassSheetOverlay(host = glassSheet, backdrop = glassBackdrop)
    AppDialogOverlay(backdrop = glassBackdrop)
}

@Composable
private fun DebugToolboxContent(
    env: DebugEnv,
    page: DebugPage,
    scrollState: ScrollState,
    glassSheet: GlassSheetHost,
    popupMenu: PopupMenuHost,
    onPageChange: (DebugPage) -> Unit,
    onEnvChange: (DebugEnv) -> Unit,
    envExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    motionHint: String?,
    onToggleMotion: () -> Unit,
) {
    val density = LocalDensity.current
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Md),
    ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.Lg)
                    .padding(top = AppSpacing.Md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
            ) {
                Text(
                    text = "状态演练台",
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                )
                Text(
                    text = "假数据驱动真实组件，不碰网络、安装与真实课表。",
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
                ) {
                    DebugPage.entries.forEach { candidate ->
                        SoftPillButton(
                            text = candidate.label,
                            primary = page == candidate,
                            onClick = { onPageChange(candidate) },
                        )
                    }
                }
                DebugEnvBar(
                    env = env,
                    expanded = envExpanded,
                    onToggleExpanded = onToggleExpanded,
                    onEnvChange = onEnvChange,
                    onToggleMotion = onToggleMotion,
                )
                if (motionHint != null) {
                    Text(
                        text = "应用内无系统设置写权限，请执行：$motionHint",
                        fontSize = AppType.Footnote,
                        color = TextSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = AppSpacing.Lg)
                    .padding(bottom = AppSpacing.Xl),
            ) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale = env.fontScale),
                    LocalGlassSheetHost provides glassSheet,
                    LocalPopupMenuHost provides popupMenu,
                ) {
                    when (page) {
                        DebugPage.FOCUS -> FocusLabPage(env)
                        DebugPage.UPDATE -> UpdateLabPage(env)
                        DebugPage.STATE -> StateLabPage(env)
                        DebugPage.CLOCK -> ClockLabPage(env)
                        DebugPage.OVERLAY -> OverlayLabPage(env)
                    }
                }
            }
        }
}
