package com.hischedule.app.scraper

import com.hischedule.app.domain.Semester
import java.time.LocalDate

/**
 * 两个导课页（原生 / 网页）共用的「最多往前扫几个学年」上限。
 *
 * 放在这里而不是各页一份，是因为上限直接决定面板上「继续向前查找更早的学期」出不出现
 * （`canScanMore = 年数 < 上限`）：两份常量一旦不一致，同一个账号走两条登录路径就会
 * 一边有入口、一边没有。五年制也够覆盖，再往前多半是上一学历了。
 */
internal const val MAX_SCAN_YEARS = 5

/**
 * 教务里的一个「学年学期」。
 *
 * 正方用两个纯参数定位一个学期：`xnm` 是学年起始年（2024 表示 2024-2025 学年），
 * `xqm` 是学期代码（3 = 第 1 学期 / 12 = 第 2 学期 / 16 = 第 3 学期，广海只用到前两个）。
 *
 * 关键在于：这两个值**不依赖页面上当前选中的是哪一学期**——同一个接口
 * （`xskbcxMobile_cxXsKb.html`）换两个参数就能取到任意学期的课表。
 * 「一键同步多个学期」就是建立在这上面（见 [JwTermSync]）。
 */
data class JwTerm(val xnm: String, val xqm: String) {

    /** 第几学期（1/2/3）；认不出（如小学期代码）时为 null，不参与导入。 */
    val termIndex: Int? get() = JwParser.mobileTermIndex(xqm)

    /** 缓存用的稳定键，也用于多选面板里的勾选状态。 */
    val key: String get() = "$xnm-$xqm"

    val startYear: Int get() = xnm.toIntOrNull() ?: 0

    /**
     * 排序用：第 1 学期（9 月）比同一学年的第 2 学期（次年 2 月）更早，
     * 所以「学年 × 10 + 第几学期」正好是时间先后，越大越新。
     */
    val sortKey: Int get() = startYear * 10 + (termIndex ?: 0)

    /** 与 [JwParser.mobileSemester] 生成的学期名完全一致，界面直接用这个显示。 */
    val label: String
        get() {
            val y = startYear.takeIf { it > 0 } ?: return key
            val term = termIndex ?: return "$y-${y + 1} 小学期"
            return "$y-${y + 1} 第${term}学期"
        }

    /**
     * 转成 App 内部的学期。开学日这里**留空**（null = 未知）：课表接口不给日期，
     * 真实开学日只由校历提供（见 JwTermSync.Bundle.weekOne）。
     */
    fun toSemester(): Semester? = JwParser.mobileSemester(xnm, xqm)

    companion object {

        /** 一个学年的两个学期。 */
        fun ofYear(startYear: Int): List<JwTerm> =
            listOf(JwTerm(startYear.toString(), "3"), JwTerm(startYear.toString(), "12"))

        /**
         * 从教务的学期展示名反推参数：「2024-2025 第1学期」→ `JwTerm("2024", "3")`。
         *
         * 用来把成绩里出现过的学期变成考试要抓的学期：成绩接口一次返回全部学期，
         * 那份清单正好是这个学生的完整学籍跨度，照着它抓考试比猜「入学是哪一年」准。
         * 认不出（小学期、自定义学期名）返回 null，那些学期本来也没有 `xqm` 可用。
         */
        fun fromKey(termKey: String): JwTerm? {
            val match = TERM_KEY.find(termKey) ?: return null
            val term = match.groupValues[3]
            return JwTerm(match.groupValues[1], if (term == "1") "3" else "12")
        }

        private val TERM_KEY = Regex("""^\s*(\d{4})-(\d{4})\s*第\s*([12])\s*学期\s*$""")

        /**
         * 按日期推断「现在最可能的学期」：8 月及以后算秋季学期（第 1 学期），
         * 其余算春季学期（第 2 学期）。只用于面板默认勾选，不参与任何数据换算。
         */
        fun guess(now: LocalDate = LocalDate.now()): JwTerm =
            if (now.monthValue >= 8) JwTerm(now.year.toString(), "3")
            else JwTerm((now.year - 1).toString(), "12")

        /**
         * 最近 [years] 个学年的全部学期，**外加往后一个学年**，按时间从新到旧。
         *
         * 往后带一个学年是必须的：教务常常在本学期还没结束时就把下一学期（甚至下一学年）
         * 的课排好了，学生想提前把课表导进来看。只看「当前学年及以前」永远导不到那部分，
         * 面板上就永远少一行（2026-12-10 报的「未来课表也想导入」）。
         * 未来学年如果教务还没开放，接口会回空 `kbList`，扫一轮多两个请求，代价可接受。
         *
         * 默认扫两年（4 + 2 个学期）是刻意的：探测要逐学期发一次请求，扫全部（入学至今
         * 可能十几个）会让点击后的等待变得明显。面板上留了「继续向前查找」，
         * 需要更早的学期时用户自己再点一次。
         */
        fun recent(
            now: LocalDate = LocalDate.now(),
            years: Int = 2,
            ahead: Int = 1,
        ): List<JwTerm> {
            val current = guess(now).startYear
            return (-ahead until years)
                .flatMap { ofYear(current - it) }
                .sortedByDescending { it.sortKey }
        }
    }
}
