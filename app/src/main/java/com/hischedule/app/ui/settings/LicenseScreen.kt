package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hischedule.app.update.Updater
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppLineHeight
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTag
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.CenteredHint
import com.hischedule.app.ui.design.HintSlot
import com.hischedule.app.ui.design.PageNote
import com.hischedule.app.ui.design.SoftPillButton
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 随包分发的几份许可证。`asset` 指向 `assets/licenses/` 下的正文（不是链接）。
 *
 * 为什么不直接跳 GitHub：GPL-3.0 §1/§4 要求分发时把许可证正文一起交给用户，
 * §6 要求指明对应源码的位置。只给一个网页链接，等于把「能不能读到自己的权利」
 * 挂在对方的网络和仓库是否还活着上。正文打进包里，断网、仓库改名都不影响。
 */
enum class LicenseDoc(
    val key: String,
    val title: String,
    val asset: String,
) {
    GPL_3_0("gpl-3.0", "GPL-3.0 许可证", "licenses/gpl-3.0.txt"),
    APACHE_2_0("apache-2.0", "Apache 许可证 2.0", "licenses/apache-2.0.txt"),
    MIT("mit", "MIT 许可证", "licenses/mit.txt"),
    LUCIDE_ISC("lucide-isc", "Lucide Icons 许可证（ISC）", "licenses/lucide-isc.txt");

    companion object {
        /** 路由参数反查。未知 key 返回 null，不静默冒充 GPL 正文（让正文页如实说明）。 */
        fun fromKey(key: String?): LicenseDoc? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 开源许可：把「本应用以什么许可给你用」「用了谁的代码」一次说清。
 *
 * 这不是审美决定，是 GPL-3.0 的几条硬要求落地：
 * - §1/§4 复制分发：许可证正文与版权声明随程序交付 —— 四份全文都在 `assets/licenses/`，
 *   版权与再分发义务白话说明放在 GPL 正文页顶部。
 * - §6 对应源码：必须指明源码从哪取 —— 「对应源码」一行直达本版本的 tag，
 *   而不是丢一个仓库首页让用户自己翻历史。
 * - §5 修改版：必须沿用同一许可 —— 用一句白话写在 GPL 正文页顶部，
 *   全文六百行放在那里，没人会读完再去找义务条款。
 * - 第三方组件（Apache-2.0 §4、MIT）：必须随附其许可证副本并保留声明。
 *
 * 版式沿用关于页：圆角卡片分组 + 组内缩进细线，没有新造控件。
 * 层级上先答「本应用怎么授权」，再列第三方组件清单（2026-12-29 HIG 重构）。
 */
@Composable
fun LicenseScreen(
    onBack: () -> Unit,
    /** 第二个参数是入口标题：第三方组件行传组件名，让正文页顶栏与所点项一致。 */
    onOpenText: (LicenseDoc, String?) -> Unit,
) {
    val context = LocalContext.current
    // 源码链接要落到「这一版」的 tag 上，所以拿的是原始 versionName（1.1.0-beta4），
    // 不是已美化的展示串（1.1.0 Beta4）——后者拼不出合法的 tag。
    val version = remember(context) { Updater.currentVersionName(context) }
    val sourceUrl = remember(version) { "${Updater.REPO_URL}/tree/v$version" }

    ScrollPage(
        topBar = { PageTopBar(title = "开源许可", onBack = onBack) },
        contentPadding = PaddingValues(top = SettingsStyle.FirstCardGap, bottom = 28.dp),
        spacing = SettingsStyle.CardGap,
    ) {
        SettingsCard(title = "本应用", dividerStart = SettingsStyle.DividerStartNoIcon) {
            SettingsRow(
                title = "许可协议",
                value = "GPL-3.0",
                clickLabel = "查看 GPL-3.0 许可证正文",
                onClick = { onOpenText(LicenseDoc.GPL_3_0, null) },
            )
            SettingsDivider()
            // 带版本号的源码地址：GPL 要求的是「对应源码」（这一版编译出来的那份），
            // 仓库首页只能看到最新代码，对不上手里这个安装包。
            SettingsRow(
                title = "对应源码",
                subtitle = "v$version 的完整源码",
                value = "GitHub",
                clickLabel = "在 GitHub 查看 v$version 完整源码",
                onClick = { openUrl(context, sourceUrl) },
            )
        }

        // 右侧是许可标签（不是「当前值」），三行 Apache 共用一份正文。
        SettingsCard(
            title = "第三方组件",
            dividerStart = SettingsStyle.DividerStartNoIcon,
        ) {
            val apacheLabel = "查看 Apache 许可证 2.0 正文"
            SettingsRow(
                title = "AndroidX · Jetpack Compose",
                subtitle = "界面、导航、Room 数据库、本地存储",
                titleMaxLines = 2,
                trailingBelowTitle = true,
                trailing = { AppTag("Apache-2.0") },
                clickLabel = "$apacheLabel（AndroidX · Jetpack Compose）",
                onClick = { onOpenText(LicenseDoc.APACHE_2_0, "AndroidX · Jetpack Compose") },
            )
            SettingsDivider()
            SettingsRow(
                title = "Kotlin · 协程",
                subtitle = "语言运行时与协程库",
                titleMaxLines = 2,
                trailingBelowTitle = true,
                trailing = { AppTag("Apache-2.0") },
                clickLabel = "$apacheLabel（Kotlin · 协程）",
                onClick = { onOpenText(LicenseDoc.APACHE_2_0, "Kotlin · 协程") },
            )
            SettingsDivider()
            SettingsRow(
                title = "Kyant0 Backdrop · Shapes",
                subtitle = "液态玻璃与形状库",
                titleMaxLines = 2,
                trailingBelowTitle = true,
                trailing = { AppTag("Apache-2.0") },
                clickLabel = "$apacheLabel（Kyant0 Backdrop · Shapes）",
                onClick = { onOpenText(LicenseDoc.APACHE_2_0, "Kyant0 Backdrop · Shapes") },
            )
            SettingsDivider()
            SettingsRow(
                title = "jsoup",
                subtitle = "教务页面解析",
                titleMaxLines = 2,
                trailingBelowTitle = true,
                trailing = { AppTag("MIT") },
                clickLabel = "查看 MIT 许可证正文（jsoup）",
                onClick = { onOpenText(LicenseDoc.MIT, "jsoup") },
            )
            SettingsDivider()
            SettingsRow(
                title = "Lucide Icons",
                subtitle = "界面图标（ISC，部分源自 Feather MIT）",
                titleMaxLines = 2,
                trailingBelowTitle = true,
                trailing = { AppTag("ISC") },
                clickLabel = "查看 Lucide Icons 许可证正文",
                onClick = { onOpenText(LicenseDoc.LUCIDE_ISC, "Lucide Icons") },
            )
        }

        // 参考实现不是依赖包，但它也是别人的作品：GPL-3.0 §5 要求保留来源与改动说明，
        // 而导课的 CAS / 微门户流程确实是照着它重写的，所以单独标「致谢」，不塞进组件表里冒充依赖。
        Text(
            text = "致谢",
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = TextPrimary,
            modifier = Modifier.padding(
                start = SettingsStyle.ScreenPadding + 4.dp,
                bottom = 4.dp,
            ),
        )
        PageNote(
            text = "教务系统登录（CAS / 微门户）流程参考了开源项目 GDOU-haida-schedule（GPL-3.0）。",
        )
    }
}

/**
 * 许可证正文：一份纯文本，整页可读、可长按选择复制。
 *
 * 用 `SelectionContainer` 是有意的 —— GPL 允许、也鼓励用户把许可证随自己的分发带走，
 * 能直接选中复制，比「请去网页复制」省一步。正文按原样排版（含缩进与空行），
 * 所以不做 Markdown 处理，`Text` 里连行首空格都保留。
 *
 * 字号取 [AppType.Title] 17sp + [AppLineHeight.Document] 26sp：600 行法条是这页的主内容，
 * 原来 13sp 在标准字号下明显偏小，且与 17sp 设置行反差过大（2026-12-29 HIG 重构）。
 * 读取放在 IO 线程：GPL 全文 35KB，主线程解压 + 解码会掉帧；读失败就如实说读不到，
 * 并给出可达替代（打开项目仓库），不静默退回空页或错文档。
 */
@Composable
fun LicenseTextScreen(doc: LicenseDoc?, title: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) { Updater.currentVersionName(context) }
    val repoUrl = remember(version) { "${Updater.REPO_URL}/tree/v$version" }
    var body by remember(doc) { mutableStateOf<String?>(null) }
    var failed by remember(doc) { mutableStateOf(false) }

    LaunchedEffect(doc) {
        if (doc == null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(doc.asset).use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
        }
        body = loaded
        failed = loaded == null
    }

    ScrollPage(
        // 从第三方组件进正文时顶栏沿用所点组件名；从「许可协议」进则显示许可证名。
        topBar = { PageTopBar(title = title ?: doc?.title ?: "许可证正文", onBack = onBack) },
        contentPadding = PaddingValues(top = SettingsStyle.FirstCardGap, bottom = 28.dp),
    ) {
        when {
            doc == null -> LicenseHint(
                title = "未找到该许可证文档",
                detail = "链接可能已失效，可到项目仓库查看 LICENSE 文件。",
                onOpenRepo = { openUrl(context, repoUrl) },
            )

            failed -> LicenseHint(
                title = "许可证正文读取失败",
                detail = "随包正文暂不可用，可到项目仓库查看 LICENSE 文件。",
                onOpenRepo = { openUrl(context, repoUrl) },
            )

            body == null -> HintSlot { CenteredHint("正在读取…") }

            else -> {
                // 正文上方一行说明：GPL 正文给白话义务与免责，第三方组件给对应许可名。
                val headerNote = when {
                    doc == LicenseDoc.GPL_3_0 ->
                        "© 2026 Hi 课表 · 本应用按 GPL-3.0 授权，全文如下。" +
                            "再分发请保留许可与版权声明并提供对应源码；不提供任何担保。"
                    title != null -> "对应许可：${doc.title}"
                    else -> null
                }
                if (headerNote != null) {
                    Text(
                        text = headerNote,
                        fontSize = AppType.BodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(
                            start = SettingsStyle.ScreenPadding + 4.dp,
                            end = SettingsStyle.ScreenPadding + 4.dp,
                            bottom = AppSpacing.Sm,
                        ),
                    )
                }
                SettingsCard {
                    SelectionContainer {
                        Text(
                            text = body.orEmpty(),
                            fontSize = AppType.Title,
                            lineHeight = AppLineHeight.Document,
                            // 全文以正文色呈现：四百多行的法条用次要灰会读得吃力，
                            // 而它出现在这个页面上时，本身就是这条信息的主角。
                            color = TextPrimary,
                            modifier = Modifier.padding(
                                start = SettingsStyle.RowPaddingStart,
                                end = SettingsStyle.RowPaddingEnd,
                                top = 14.dp,
                                bottom = 16.dp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 正文读不到时的居中提示：说清发生了什么，并给一个能真正抵达正文的替代入口。 */
@Composable
private fun LicenseHint(
    title: String,
    detail: String,
    onOpenRepo: () -> Unit,
) {
    HintSlot {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                fontSize = AppType.Title,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
            )
            Spacer(Modifier.height(AppSpacing.Sm))
            Text(
                text = detail,
                fontSize = AppType.BodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = AppSpacing.Xl),
            )
            Spacer(Modifier.height(AppSpacing.Md))
            SoftPillButton(text = "打开项目仓库", onClick = onOpenRepo)
        }
    }
}
