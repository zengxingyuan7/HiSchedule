package com.hischedule.app.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hischedule.app.update.Updater
import com.hischedule.app.update.openUrl
import com.hischedule.app.ui.components.PageTopBar
import com.hischedule.app.ui.components.ScrollPage
import com.hischedule.app.ui.components.settings.SettingsCard
import com.hischedule.app.ui.components.settings.SettingsDivider
import com.hischedule.app.ui.components.settings.SettingsRow
import com.hischedule.app.ui.components.settings.SettingsStyle
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.design.PageFooterNote
import com.hischedule.app.ui.design.PageNote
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
    LUCIDE_ISC("lucide-isc", "Lucide Icons 许可证（ISC）", "licenses/lucide-isc.txt"),
    NOTO_OFL("noto-ofl", "Noto Color Emoji 许可证（OFL 1.1）", "licenses/noto-color-emoji-ofl.txt");

    companion object {
        /** 路由参数反查。参数被系统回收后可能为空，退回 GPL —— 那是本应用自己的许可，最不会出错。 */
        fun fromKey(key: String?): LicenseDoc = entries.firstOrNull { it.key == key } ?: GPL_3_0
    }
}

/**
 * 开源许可：把「本应用以什么许可给你用」「用了谁的代码」一次说清。
 *
 * 这不是审美决定，是 GPL-3.0 的几条硬要求落地：
 * - §1/§4 复制分发：许可证正文随程序交付 —— 三份全文都在 `assets/licenses/`。
 * - §6 对应源码：必须指明源码从哪取 —— 「对应源码」一行直达本版本的 tag，
 *   而不是丢一个仓库首页让用户自己翻历史。
 * - §5 修改版：必须沿用同一许可 —— 用一句白话写在许可证行下面，
 *   全文六百行放在那里，没人会读完再去找义务条款。
 * - 第三方组件（Apache-2.0 §4、MIT）：必须随附其许可证副本并保留声明。
 *
 * 版式沿用关于页：圆角卡片分组 + 组内缩进细线，没有新造控件。
 */
@Composable
fun LicenseScreen(
    onBack: () -> Unit,
    onOpenText: (LicenseDoc) -> Unit,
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
                onClick = { onOpenText(LicenseDoc.GPL_3_0) },
            )
            SettingsDivider()
            // 带版本号的源码地址：GPL 要求的是「对应源码」（这一版编译出来的那份），
            // 仓库首页只能看到最新代码，对不上手里这个安装包。
            SettingsRow(
                title = "对应源码",
                subtitle = "v$version 的完整源码",
                value = "GitHub",
                onClick = { openUrl(context, sourceUrl) },
            )
        }

        // 白话义务说明：全文六百行放在下一页，这里只留「谁的东西 + 再分发要做什么」，
        // 让不想读法条的人也知道边界在哪。版权声明也落在这一句里 —— GPL-3.0 §4 要求
        // 分发的每份副本都带恰当的版权声明，和许可条款写在一起最不容易漏。
        // 放在卡外、跟卡片标题同一层缩进，读起来是这一组的注解，而不是卡片里多出来的一行。
        PageNote(
            text = "Hi 课表 © 2026 zengxingyuan7，以 GPL-3.0 发布。你可以自由运行、研究、" +
                "修改本应用，也可以再分发；再分发（尤其是修改过的版本）必须沿用 GPL-3.0、" +
                "附上许可证正文并提供完整源码。本程序不提供任何担保。",
        )

        SettingsCard(title = "第三方组件", dividerStart = SettingsStyle.DividerStartNoIcon) {
            SettingsRow(
                title = "AndroidX · Jetpack Compose",
                subtitle = "界面、导航、Room 数据库、本地存储",
                value = "Apache-2.0",
                onClick = { onOpenText(LicenseDoc.APACHE_2_0) },
            )
            SettingsDivider()
            SettingsRow(
                title = "Kotlin · 协程",
                subtitle = "语言运行时与协程库",
                value = "Apache-2.0",
                onClick = { onOpenText(LicenseDoc.APACHE_2_0) },
            )
            SettingsDivider()
            SettingsRow(
                title = "Kyant0 Backdrop · Shapes",
                subtitle = "液态玻璃与形状库",
                value = "Apache-2.0",
                onClick = { onOpenText(LicenseDoc.APACHE_2_0) },
            )
            SettingsDivider()
            SettingsRow(
                title = "jsoup",
                subtitle = "教务页面解析",
                value = "MIT",
                onClick = { onOpenText(LicenseDoc.MIT) },
            )
            SettingsDivider()
            SettingsRow(
                title = "Lucide Icons",
                subtitle = "界面图标（ISC，部分源自 Feather MIT）",
                value = "ISC",
                onClick = { onOpenText(LicenseDoc.LUCIDE_ISC) },
            )
            SettingsDivider()
            SettingsRow(
                title = "Noto Color Emoji",
                subtitle = "空态彩色庆祝表情（Google）",
                value = "OFL-1.1",
                onClick = { onOpenText(LicenseDoc.NOTO_OFL) },
            )
        }

        // 参考实现不是依赖包，但它也是别人的作品：GPL-3.0 §5 要求保留来源与改动说明，
        // 而导课的 CAS / 微门户流程确实是照着它重写的，所以单独写一句，不塞进组件表里冒充依赖。
        PageNote(
            text = "教务系统登录（CAS / 微门户）流程参考了开源项目 GDOU-haida-schedule（GPL-3.0）。" +
                "本项目同样以 GPL-3.0 发布，对应源码可在上方「源码」一行取得。",
        )

        // 页脚沿关于页的收尾：只在最后回答「这些字从哪来」，不再重复许可名。
        PageFooterNote(text = "许可证正文随应用一同分发，断网也可查看")
    }
}

/**
 * 许可证正文：一份纯文本，整页可读、可长按选择复制。
 *
 * 用 `SelectionContainer` 是有意的 —— GPL 允许、也鼓励用户把许可证随自己的分发带走，
 * 能直接选中复制，比「请去网页复制」省一步。正文按原样排版（含缩进与空行），
 * 所以不做 Markdown 处理，`Text` 里连行首空格都保留。
 *
 * 读取放在 IO 线程：GPL 全文 35KB，主线程解压 + 解码会掉帧；读失败就如实说读不到，
 * 不静默退回空页。
 */
@Composable
fun LicenseTextScreen(doc: LicenseDoc, onBack: () -> Unit) {
    val context = LocalContext.current
    var body by remember(doc) { mutableStateOf<String?>(null) }
    var failed by remember(doc) { mutableStateOf(false) }

    LaunchedEffect(doc) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(doc.asset).use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
        }
        body = loaded
        failed = loaded == null
    }

    ScrollPage(
        topBar = { PageTopBar(title = doc.title, onBack = onBack) },
        contentPadding = PaddingValues(top = SettingsStyle.FirstCardGap, bottom = 28.dp),
    ) {
        Text(
            text = "可长按选择并复制",
            fontSize = AppType.Footnote,
            color = TextSecondary,
            modifier = Modifier.padding(
                start = SettingsStyle.ScreenPadding + 4.dp,
                bottom = AppSpacing.Sm,
            ),
        )
        SettingsCard {
            SelectionContainer {
                Text(
                    text = when {
                        failed -> "许可证正文读取失败，可到项目仓库查看 LICENSE 文件。"
                        body != null -> body.orEmpty()
                        else -> "正在读取…"
                    },
                    fontSize = 13.sp,
                    lineHeight = 21.sp,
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
