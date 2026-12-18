package com.hischedule.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hischedule.app.ui.design.AppSpacing
import com.hischedule.app.ui.design.AppTabular
import com.hischedule.app.ui.design.AppType
import com.hischedule.app.ui.theme.TextPrimary
import com.hischedule.app.ui.theme.TextSecondary

/** [HeroMetricCard] 里的一枚指标：上面一行小字标签，下面一个数字。 */
data class HeroMetric(
    val label: String,
    val value: String,
    /** 需要标红的指标（如「挂科」大于 0）才传；普通指标留空走主色。 */
    val valueColor: Color? = null,
)

/**
 * 「一个主数字 + 几枚并排指标」的汇总卡。
 *
 * 什么时候用：一张卡里同时有好几个数字、但其中**只有一个**是用户进页面要看的那个
 * （成绩页的加权绩点）。主数字用 `AppType.Display` 单独立住，其余退成一行并排的小指标。
 * 什么时候别用：数字之间没有主次（那就 [SettingsCard] + 若干 [SettingsRow] 一行一个），
 * 或者只有一个数字（一行 [SettingsRow] 就够，套这张卡是空的）。
 *
 * 为什么不是四行等高：等高 = 四个数字一样重 = 视线落在哪都行 = 没有落点。
 * 成绩页原来「加权绩点 3.10」和「挂科 0 门」字号、颜色、字重完全一样，
 * 最重要的那个数被自己的一堆注脚埋掉了（用户反馈「没有层次」）。
 *
 * 版式与 [SettingsCard] 共用同一套：同一个圆角、同一侧留白。
 * 主数字和指标行之间不再画分隔线：两段内容靠留白分组，卡片里少一条线更安静。
 *
 * @param heroLabel 主数字上面那行小字（「加权绩点」）。
 * @param heroValue 主数字本身，传格式化好的字符串。
 * @param heroCaption 主数字右边的一句注脚（「共 65 门」），可省略；
 *   和主数字按基线对齐，所以字号差再大也不会飘。
 * @param metrics 主数字下面那一行并排指标，**最多三个**：再多每格不到 90dp，
 *   标签会折行。四格以上请用两行或者改回一行一个的列表。
 */
@Composable
fun HeroMetricCard(
    heroLabel: String,
    heroValue: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    heroCaption: String? = null,
    metrics: List<HeroMetric> = emptyList(),
) {
    SettingsCard(modifier = modifier, title = title) {
        HeroMetricContent(
            heroLabel = heroLabel,
            heroValue = heroValue,
            heroCaption = heroCaption,
            metrics = metrics,
        )
    }
}

/**
 * [HeroMetricCard] 的卡片内容（不带卡片外壳与标题）。
 *
 * 拆出来给需要把这块内容放进自己容器的地方用（成绩页把「汇总」与「成绩分布」
 * 合并成一张卡左右滑，汇总这一页要用同一套版式，不能再套一层 [SettingsCard]）。
 * 单独调用方仍用 [HeroMetricCard]；这里的参数含义与它完全一致。
 */
@Composable
fun HeroMetricContent(
    heroLabel: String,
    heroValue: String,
    modifier: Modifier = Modifier,
    heroCaption: String? = null,
    metrics: List<HeroMetric> = emptyList(),
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.Lg)
            .padding(top = AppSpacing.Lg, bottom = AppSpacing.Lg),
    ) {
        Text(
            text = heroLabel,
            fontSize = AppType.Footnote,
            color = TextSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        // 主数字和注脚按**基线**对齐：22sp 和 12sp 的中心线差得太远，
        // 按中心对齐会看着注脚悬在半空。
        Row {
            Text(
                text = heroValue,
                style = AppTabular,
                fontSize = AppType.Display,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.alignByBaseline(),
            )
            if (heroCaption != null) {
                Spacer(Modifier.width(AppSpacing.Sm))
                Text(
                    text = heroCaption,
                    fontSize = AppType.Footnote,
                    color = TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        if (metrics.isNotEmpty()) {
            Spacer(Modifier.height(AppSpacing.Lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
            ) {
                metrics.forEach { metric -> HeroMetricCell(metric = metric) }
            }
        }
    }
}

/**
 * 指标行里的一格：小字标签在上、数字在下，等分铺满。
 *
 * 数字与标签都左对齐（不居中）：三格的左缘对齐成两条竖线，扫读时眼睛只需要走一列；
 * 居中会让「0 门」「112.0」这种长短不一的数字各自居中，反而对不齐。
 */
@Composable
private fun RowScope.HeroMetricCell(metric: HeroMetric) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = metric.label,
            fontSize = AppType.Footnote,
            color = TextSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = metric.value,
            style = AppTabular,
            fontSize = AppType.RowTitle,
            fontWeight = FontWeight.SemiBold,
            color = metric.valueColor ?: TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}
