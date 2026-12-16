package com.hischedule.app.scraper

import com.hischedule.app.domain.Course
import com.hischedule.app.domain.MAX_SEMESTER_WEEKS
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.WeekExpression
import com.hischedule.app.ui.theme.courseColor
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.time.LocalDate

/**
 * 教务课表解析规则集中在这里；教务页面改版时只需改这个文件。
 *
 * 支持两种页面结构：
 * 1. 正方新版（jwglxt）网格课表：表头是「星期一…星期日」，一列一天，
 *    单元格里一个 timetable_con 就是一门课，行首是节次。
 * 2. 老式列表表格：每行都写着「周一 / 第1-2节」。
 */
object JwParser {

    /** 注入页面：取 DOM HTML，并尽量把同源 iframe 的 HTML 一并取回。 */
    const val CAPTURE_JS = """
        (function(){
          var out = document.documentElement.outerHTML;
          var frames = document.querySelectorAll('iframe');
          for (var i=0;i<frames.length;i++) {
            try {
              var d = frames[i].contentDocument;
              if (d && d.documentElement) out += '<!--IFRAME-->' + d.documentElement.outerHTML;
            } catch(e) {}
          }
          return out;
        })()
    """

    private val WEEK_RE = Regex("""\d{1,2}\s*[-~—到至]\s*\d{1,2}\s*周|\d{1,2}\s*周|单周|双周""")
    private val WEEK_PARITY_TAIL = Regex("""^(?:\((?:单|双)\)|单|双)""")
    // 兼容「1-2节」「第1,2节」「1 2」（大节两行写法）
    private val PERIOD_RE =
        Regex("""(?:第)?(\d{1,2})\s*(?:[-~—至,、]|\s)\s*(\d{1,2})\s*节?""")
    private val SINGLE_PERIOD_RE = Regex("""^(?:第)?(\d{1,2})(?:\s*节)?$""")
    private val LOCATION_RE = Regex("""楼|教|室|馆|场|中心|机房|实验|操场|广场""")
    private val NATURE_RE = Regex("""必修|选修|通识|体育课|限选|任选|公选""")

    /**
     * 考核方式（考试 / 考查 / 大作业…）。教务把它和教师放在同一个格子里，
     * 只有两个字、全是汉字，以前会被当成老师名 —— 详情里就出现了「老师：考查」。
     * 它既不是性质（必修/选修），也不是人，只能整段忽略。
     */
    private val ASSESS_RE =
        Regex("""考试|考查|考核|机考|笔试|口试|大作业|论文|报告|答辩|重修|补考|清考|期中|期末""")

    /** 教师之间用逗号、顿号、斜杠分隔：「何凯,李巍」「何凯、李巍」「何凯/李巍」。 */
    private val TEACHER_SPLIT_RE = Regex("""[,，、/;；]""")

    /**
     * 「(1-2节)」这种写法：广海这类教务系统把节次放在课程格子里，还要和周次挤在同一行，
     * 例如「(1-2节)第6周」「(1-2节)5-7周(单),8-13周」。
     * 有了它就能直接读出节次，不必再靠 rowspan + 行号去猜。
     */
    private val PERIOD_ANCHOR =
        Regex("""[（(]\s*(\d{1,2})\s*[-~—至]\s*(\d{1,2})\s*节\s*[)）]""")

    /** 课程代码：(2026-2027-1)-3212160-01。它含数字、又不含楼/室，很容易被当成地点。 */
    private val COURSE_CODE_RE =
        Regex("""[（(]\s*20\d{2}\s*[-—]\s*\d{4}\s*[-—]\s*\d{1,2}\s*[)）]\s*[-—]?\s*[\dA-Za-z]*""")

    /** 地点后面的「(多)」是"多个地点/多个教师"的标记，不属于地点名。 */
    private val MULTI_MARK_RE = Regex("""[（(]\s*多\s*[)）]""")

    /**
     * 课表底部会多出一条「实践课程：…」「其它课程：…」的说明行，列的是这学期要修、
     * 但没排具体时间的课（形如「数据库应用实践&郑苑丹(共2周)/17-18周;」）。
     * 它们没有节次，进了课表只会变成一个莫名其妙的色块，必须整段丢掉。
     */
    private val NO_TIME_SECTION_RE = Regex("""(?:实践|实验|其它|其他|理论)\s*课程\s*[:：]""")

    /** 说明行里单门课的特征：「…(共2周)/17-18周」。有它且没有节次，就是没排时间的课。 */
    private val NO_TIME_COURSE_RE = Regex("""共\s*\d+\s*周""")

    /** 课程名尾部的 * / $ 是教务系统给必修、实验课打的记号。 */
    private val NAME_TAIL_RE = Regex("""[\s*＄$#★☆·•※]+$""")

    /** 移动端 JSON 里的节次片段：「1-2」「3」「1-2,5-6」。 */
    private val PERIOD_SEG_RE = Regex("""(\d{1,2})\s*(?:[-~—至]\s*(\d{1,2}))?""")

    /**
     * 教务给调课、停课打的方括号标记：【调】【停】【补】。
     *
     * 「【调】计算机网络」这种课名在课表格子里会被挤成两行、在周课表里也显得杂乱，
     * 这些标记对用户没有信息量（课表本身就是调课后的结果），导入时直接去掉。
     * 只认这几个固定标记，不把所有【xx】都删掉，免得误伤课名里的正经内容。
     */
    private val NAME_TAG_RE = Regex("""[【\[]\s*(?:调|停|补)\s*[】\]]""")

    /** 单独的周次片段：第6周 / 1-9周 / 5-7周(单)。 */
    private val WEEK_SEGMENT_RE =
        Regex("""(?:第)?\s*\d{1,2}\s*(?:[-~—]\s*\d{1,2})?\s*周\s*(?:[（(]\s*[单双]\s*[)）])?""")

    /**
     * 正方新版「列表视图」把每个字段都写成了带标签的文字：
     * 「周数：1-9周 校区:湖光校区 上课地点：钟海楼02020 教师 ：段兴 …」。
     *
     * 这些标签是教务页面自己给出的，比按「第几行像地点 / 像人名」去猜可靠得多 ——
     * 考核方式「考查」不会再被当成老师，网课的平台名也不会被当成校区丢掉。
     * 解析优先级因此放在最前；旧的表格启发式只作为兜底保留。
     */
    private val FIELD_KEYS = listOf(
        "周数：", "周次：", "校区：", "上课地点：", "教师：", "教学班：", "教学班组成：",
        "考核方式：", "选课备注：", "课程学时组成：", "周学时：", "总学时：",
        "学分：", "授课方式名称：",
    )

    /** 列表视图的节次单元格 id：jc_<周几>-<起始节>-<结束节>。 */
    private val SLOT_ID_RE = Regex("""jc_(\d{1,2})-(\d{1,2})-(\d{1,2})""")

    /** 表格视图的单元格 id：「1-1」= 周一第1节，「7-5」= 周日第5节。 */
    private val CELL_ID_RE = Regex("""(\d{1,2})-(\d{1,2})""")

    // ---------------------------------------------------------------- 学年学期

    /** 「2026-2027学年 第1学期」「2026-2027学年第1学期」这类页面表头/下拉项。 */
    private val YEAR_TERM_TEXT_RE =
        Regex("""(20\d{2})\s*[-–—/至]\s*(20\d{2})\s*学年?\s*(?:第)?\s*([一二两12])\s*学期""")
    /** 课程代码里的「(2026-2027-1)-32141107x0-01」，做兜底。 */
    private val YEAR_TERM_CODE_RE =
        Regex("""(20\d{2})\s*[-–—]\s*(20\d{2})\s*[-–—]\s*([12])(?!\d)""")
    /** 学年和第几学期拆成两个控件时的两段文本。 */
    private val YEAR_RE = Regex("""(20\d{2})\s*[-–—/至]\s*(20\d{2})\s*学年?""")
    private val TERM_RE = Regex("""(?:第)?\s*([一二两12])\s*学期""")

    /**
     * 从课表页识别「学年 + 第几学期」，自动生成 App 里的学期。
     *
     * 优先读页面上的下拉框/表单控件（当前选中的那一项），再读页面正文，
     * 最后才用课程代码兜底。学期名统一成「2026-2027 第1学期」，不允许自定义。
     */
    fun parseSemester(html: String): Semester? {
        val doc = Jsoup.parse(html)
        doc.select("script, style").forEach { it.remove() }

        val candidates = mutableListOf<String>()
        doc.select("select").forEach { select ->
            val selected = select.select("option[selected]").firstOrNull()
            listOfNotNull(
                selected?.text(), selected?.attr("value"), select.attr("value"),
            ).filter { it.isNotBlank() }.forEach(candidates::add)
        }
        doc.select("input, [id], [name]").forEach { el ->
            val key = listOf(el.id(), el.attr("id"), el.attr("name"), el.attr("class"))
                .joinToString(" ")
            if (key.contains("xnxq", true) || key.contains("xn", true) || key.contains("xq", true)) {
                listOf(el.attr("value"), el.text()).filter { it.isNotBlank() }
                    .forEach(candidates::add)
            }
        }
        candidates += doc.body().text().take(5000)
        candidates += doc.text().take(5000)

        for (text in candidates) {
            buildSemester(YEAR_TERM_TEXT_RE.find(text))?.let { return it }
            buildSemester(YEAR_TERM_CODE_RE.find(text))?.let { return it }
            val year = YEAR_RE.find(text)
            val term = TERM_RE.find(text)
            if (year != null && term != null) {
                buildSemester(year.groupValues[1], year.groupValues[2], term.groupValues[1])
                    ?.let { return it }
            }
        }
        return null
    }

    private fun buildSemester(match: MatchResult?): Semester? =
        match?.let { buildSemester(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }

    private fun buildSemester(startYearRaw: String, endYearRaw: String, termRaw: String): Semester? {
        val startYear = startYearRaw.toIntOrNull() ?: return null
        val endYear = endYearRaw.toIntOrNull() ?: return null
        val term = when (termRaw.trim()) {
            "一", "1" -> 1
            "二", "两", "2" -> 2
            else -> return null
        }
        if (endYear != startYear + 1 || startYear !in 2000..2100) return null
        // 开学日这里**不猜**：课表页和课表接口都不给日期。以前按 9 月 1 日 / 2 月 1 日
        // 塞了个占位值，同一个学期走不同导课入口能差出几周。真正的开学日只来自校历
        // （JwTermSync / JwNativeSync 的 weekOne）；拿不到就留 null，界面不显示「第 X 周」。
        val name = "$startYear-$endYear 第${term}学期"
        // id 不再拼开学日（还没有日期可拼）：学期名本身就唯一。
        return Semester(id = name, name = name, startDate = null)
    }

    // ---------------------------------------------------------------- 移动端 JSON 接口

    /**
     * WebVPN 版移动端课表（xskbcxMobile_cxXskbcxIndex）的课程不在页面 DOM 里，
     * 而是页面自己 POST xskbcxMobile_cxXsKb.html（学期课表，数据最全）拿 JSON 后再渲染出来。
     * kbList 单条记录的字段：kcmc=课程名、xqj=星期几(1-7)、jc=节次(如 1-2)、
     * zcd=周次串(如 5-7周(单),8-13周)、xm=教师、cdmc=地点；
     * 学年学期在页面隐藏域 xnm_hide / xqm_hide 里。
     */

    /** 正方移动端 xqm 学期代码：3=第1学期、12=第2学期、16=第3学期；其它部署直接用数字。 */
    fun mobileTermIndex(xqm: String): Int? = when (xqm.trim()) {
        "3" -> 1
        "12" -> 2
        "16" -> 3
        else -> xqm.trim().toIntOrNull()?.takeIf { it in 1..3 }
    }

    /** 由 xnm（学年起始年）与 xqm（移动端学期代码）构造学期，命名与桌面版解析完全一致。 */
    fun mobileSemester(xnm: String, xqm: String): Semester? {
        val startYear = xnm.trim().toIntOrNull() ?: return null
        val term = mobileTermIndex(xqm) ?: return null
        // 顺手记下教务侧的学期标识：之后无论是同一次同步里的多个学期，还是隔几个月
        // 再同步一遍，都能靠它认出「这是同一个学期」，不用比学期名。
        return buildSemester(startYear.toString(), (startYear + 1).toString(), term.toString())
            ?.copy(jwTermKey = "${xnm.trim()}-${xqm.trim()}")
    }

    /**
     * 解析移动端课表接口返回的 JSON（body 含 kbList 数组），失败或为空时返回空列表。
     *
     * 星期 / 节次 / 周次任一项解析不出来的记录会跳过，并往 [warnings] 里写一条
     * 可以直接展示给用户的中文说明。不能像以前那样把坏周次原样留下——那会在
     * 读取时回退成「全部教学周」，一门坏数据变成整学期每周都有课。
     */
    fun parseMobileKbList(
        json: String,
        semester: Semester,
        warnings: MutableList<String> = mutableListOf(),
    ): List<Course> {
        val root = runCatching { JSONTokener(json).nextValue() as? JSONObject }.getOrNull()
            ?: return emptyList()
        val arr = root.optJSONArray("kbList") ?: return emptyList()
        val out = mutableListOf<Course>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = cleanName(item.optString("kcmc").trim())
            if (name.isBlank() || isNoTimeBrief(name)) continue

            val rawDay = item.optString("xqj").trim()
            val day = rawDay.toIntOrNull()?.takeIf { it in 1..7 }
            if (day == null) {
                warnings += "《$name》星期无法解析（${rawDay.ifBlank { "空" }}），已跳过"
                continue
            }

            // 同一条记录可能带多段节次（连堂跨大节），逐段成课。
            val periods = item.optString("jc").ifBlank { item.optString("jcs") }
            val segments = periodSegments(periods)
            if (segments.isEmpty()) {
                warnings += "《$name》节次无法解析（${periods.ifBlank { "空" }}），已跳过"
                continue
            }

            val rawWeeks = item.optString("zcd").trim()
            val weeksExpr = extractWeeks(rawWeeks).ifBlank {
                rawWeeks.replace('（', '(').replace('）', ')')
            }
            if (WeekExpression.parseExplicit(weeksExpr, MAX_SEMESTER_WEEKS) == null) {
                warnings += "《$name》周次无法解析（${rawWeeks.ifBlank { "空" }}），已跳过"
                continue
            }

            val teacher = normalizeTeachers(item.optString("xm").trim())
            // cdmc 已是完整地点（如「湖光校区 明德楼A1201」），tidyLocation 只负责统一「(多)」标记
            val location = tidyLocation(item.optString("cdmc").trim())
            segments.forEach { (start, end) ->
                out += buildCourse(name, weeksExpr, location, teacher, day, start, end, semester)
            }
        }
        return mergeSameSlots(
            out.distinctBy {
                listOf(it.name, it.dayOfWeek, it.startPeriod, it.endPeriod, it.weeksExpr)
            },
        )
    }

    /** 「1-2」「3」「1-2,5-6」→ 起止节次列表。 */
    private fun periodSegments(raw: String): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        PERIOD_SEG_RE.findAll(raw.replace("节", "")).forEach { m ->
            val start = m.groupValues[1].toIntOrNull()?.coerceIn(1, 12) ?: return@forEach
            val end = (m.groupValues[2].toIntOrNull() ?: start).coerceIn(start, 12)
            out += start to end
        }
        return out
    }

    /** 竖排/压缩后的地点：湖光校区 + 明德楼B2502。 */
    private val CAMPUS_RE = Regex("""[\u4e00-\u9fa5]{1,8}校区""")
    /**
     * 地点里的「楼栋 + 房间号」，以及线上课的授课平台。
     *
     * 网络课的教务写法不是楼名：「湖光校区 网络教学平台3」「线上 超星学习通」。
     * 以前只认「楼/馆/场/中心/机房/基地/教室」，这类课就只剩一个校区名 ——
     * 课表里看不出是网课，详情里的教室也变成「湖光校区」。所以把平台类关键词一并收进来。
     */
    private val BUILDING_RE = Regex(
        """[\u4e00-\u9fa5A-Za-z]{0,12}(?:楼|馆|场|中心|机房|基地|教室|平台|课堂|会议|学习通|雨课堂|智慧树|慕课|MOOC)[A-Za-z]?[-—]?\d*(?:[-—]\d+)*""",
    )

    fun parse(html: String, semester: Semester): List<Course> {
        val doc = Jsoup.parse(html)
        // 三条路径都跑：网格课表、列表视图（字段带标签）、老式逐行表格。
        val list = runCatching { parseList(doc, semester) }.getOrDefault(emptyList())
        val grid = runCatching { parseGrid(doc, semester) }.getOrDefault(emptyList())
        val flat = runCatching { parseRows(doc, semester) }.getOrDefault(emptyList())
        val candidates = listOf(grid, list, flat)
            .map { it.filterNot { course -> isNoTimeBrief(course.name) } }
            .filter { it.isNotEmpty() }
        // 谁解析出的课多用谁；一样多时按上面列表的顺序取第一个 —— 也就是表格视图优先，
        // 因为那是用户眼前看到的那张表。列表视图只在表格解析不全（改版、缺行）时补位。
        val best = candidates.maxByOrNull { it.size }.orEmpty()
        return mergeSameSlots(
            best
                // 双保险：不管从哪条路径进来的，没排时间的课一律不进课表。
                .filterNot { isNoTimeBrief(it.name) }
                .distinctBy { listOf(it.name, it.dayOfWeek, it.startPeriod, it.weeksExpr) }
        )
    }

    /** 解析失败时给用户/开发者看的结构摘要。 */
    fun describe(html: String): String {
        val doc = Jsoup.parse(html)
        val tables = doc.select("table")
        val rows = tables.sumOf { it.select("tr").size }
        val gridTables = tables.count { table -> headerDays(table).isNotEmpty() }
        val hasTimetableCon = doc.select("[class*=timetable_con]").size
        // periodAnchor：格子里写「(1-2节)」的课程块数，广海这类系统靠它定位课程。
        val periodAnchor = doc.select("td").sumOf { cell ->
            PERIOD_ANCHOR.findAll(cell.text()).count()
        }
        // 列表视图的节次格（jc_周几-起-止），有它就说明字段带标签的那套结构在。
        val listSlots = doc.select("td[id^=jc_]").size
        return "tables=${tables.size}, rows=$rows, gridTables=$gridTables, " +
            "timetableCon=$hasTimetableCon, periodAnchor=$periodAnchor, " +
            "listSlots=$listSlots, html=${html.length}"
    }

    // ---------------------------------------------------------------- 网格课表

    /** 表头里的「星期X」列：返回 (相对列序号, 周几)。 */
    private fun headerDays(table: Element): List<Pair<Int, Int>> {
        for (tr in table.select("tr")) {
            val cells = rowCells(tr)
            val found = cells.mapIndexedNotNull { index, cell ->
                parseDayName(cell.text())?.let { index to it }
            }
            if (found.size >= 3) return found
        }
        return emptyList()
    }

    private fun parseGrid(doc: Document, semester: Semester): List<Course> {        val result = mutableListOf<Course>()

        doc.select("table").forEach { table ->
            // 表头本身的 tr 索引拿不到，重复扫一遍同时拿到位置。
            val rows = table.select("tr")
            var headerIndex = -1
            var days: List<Int> = emptyList()
            rows.forEachIndexed { index, tr ->
                if (headerIndex >= 0) return@forEachIndexed
                val found = rowCells(tr).mapIndexedNotNull { i, cell ->
                    parseDayName(cell.text())?.let { i to it }
                }
                if (found.size >= 3) {
                    headerIndex = index
                    days = found.map { it.second }
                }
            }
            if (headerIndex < 0 || days.isEmpty()) return@forEach

            var dataRow = 0
            for (index in headerIndex + 1 until rows.size) {
                val cells = rowCells(rows[index])
                if (cells.size <= days.size) continue
                dataRow++

                // 行首是「上午/下午」「节次」，行尾正好是每天一格。
                val lead = cells.dropLast(days.size)
                val dayCells = cells.takeLast(days.size)

                // 节次取不到时按行号兜底，宁可节次偏一点也不要整行丢掉。
                val start = lead.firstNotNullOfOrNull { parsePeriods(it.text()) }
                    ?: dataRow.coerceIn(1, 12)

                dayCells.forEachIndexed { column, cell ->
                    val day = days.getOrNull(column) ?: return@forEachIndexed
                    // 单元格 id 写死了「周几-第几节」（1-1 是周一第1节），
                    // 比表头列序 + 行号推算可靠；认不出时才用它兜底。
                    val cellStart = cellIdAnchor(cell.id(), day) ?: start
                    val rowspan = cell.attr("rowspan").toIntOrNull() ?: 1
                    val end = (cellStart + rowspan - 1).coerceIn(cellStart, 12)
                    cellCourses(cell, day, cellStart, end, semester).forEach(result::add)
                }
            }
        }
        return result
    }

    /**
     * 从单元格 id 里读出起始节次。
     *
     * 正方把「周几-节次」写进了 id（1-1 = 周一第1节）；个别系统反过来写「节次-周几」，
     * 所以用当前列对应的星期做一次校验，两种顺序都认。
     */
    private fun cellIdAnchor(id: String, columnDay: Int): Int? {
        val match = CELL_ID_RE.matchEntire(id.trim()) ?: return null
        val first = match.groupValues[1].toIntOrNull() ?: return null
        val second = match.groupValues[2].toIntOrNull() ?: return null
        return when {
            first == columnDay && second in 1..12 -> second
            second == columnDay && first in 1..12 -> first
            else -> null
        }
    }

    // ---------------------------------------------------------------- 列表视图

    /**
     * 正方新版的「列表视图」（星期 / 节次 / 课表信息）。
     *
     * 这一版的 DOM 比表格视图规整得多：
     * ```
     * <td id="xq_rowspan_2" rowspan="5">星期二</td>      ← 周几，一行一段
     * <td id="jc_2-3-4" rowspan="2">3-4</td>            ← 节次，id 里带着 周几-起-止
     *   <div class="timetable_con">
     *     <span class="title">计算机网络*</span>
     *     <p> 周数：1-2周,4周 校区:湖光校区 上课地点：钟海楼05030 教师 ：郑苑丹 …</p>
     * ```
     * 周几和节次都在 id 里，字段都带标签，所以这条路不需要任何猜测：
     * 一个格子里有几门课就拆几门，哪怕同一天同一节挤了三门、周次还各不相同。
     */
    private fun parseList(doc: Document, semester: Semester): List<Course> {
        val result = mutableListOf<Course>()
        doc.select("table").forEach { table ->
            // 没有 jc_ 单元格的表不是列表视图（表格视图里也没有这个 id）。
            if (table.select("td[id^=jc_]").isEmpty()) return@forEach

            var day = 0
            var start = 0
            var end = 0
            table.select("tr").forEach { tr ->
                val cells = rowCells(tr)
                // 先更新「当前在星期几、第几节」，本行后面的课程格都挂在这个位置上。
                cells.forEach { cell ->
                    val id = cell.id()
                    when {
                        id.startsWith("xq_rowspan") ->
                            parseDayName(cell.text())?.let { day = it }
                        id.startsWith("jc_") -> {
                            val slot = SLOT_ID_RE.find(id)
                            val slotDay = slot?.groupValues?.getOrNull(1)?.toIntOrNull()
                            val slotStart = slot?.groupValues?.getOrNull(2)?.toIntOrNull()
                            val slotEnd = slot?.groupValues?.getOrNull(3)?.toIntOrNull()
                            if (slotDay != null && slotDay in 1..7) day = slotDay
                            if (slotStart != null && slotStart in 1..12) {
                                start = slotStart
                                end = (slotEnd ?: slotStart).coerceIn(slotStart, 12)
                            } else {
                                // id 认不出来时退回节次文字「3-4」
                                parsePeriods(cell.text())?.let {
                                    start = it
                                    end = it
                                }
                            }
                        }
                    }
                }
                if (day !in 1..7 || start !in 1..12) return@forEach
                cells.forEach { cell ->
                    cell.select(".timetable_con").forEach { block ->
                        courseFromBlock(block, day, start, end, semester)?.let(result::add)
                    }
                }
            }
        }
        return result
    }

    // ---------------------------------------------------------------- 字段取值

    /** 一个课程块的原始字段；列表视图与表格视图都归一到这套结构。 */
    private data class BlockFields(
        val name: String,
        val weeks: String,
        val campus: String,
        val place: String,
        val teacher: String,
    )

    /**
     * 按页面给出的标签拆「周数：… 校区:… 上课地点：… 教师 ：…」。
     *
     * 冒号全角半角都认、空格一律去掉（教务在「教师 ：」里塞了个空格），
     * 每个标签的值取到下一个标签出现为止 —— 这样「教学班：」不会被「教学班组成：」吃掉。
     */
    private fun labeledValues(raw: String): Map<String, String> {
        val text = raw.replace(Regex("""\s+"""), "").replace(':', '：')
        val hits = FIELD_KEYS
            .mapNotNull { key ->
                val at = text.indexOf(key)
                if (at >= 0) at to key else null
            }
            .sortedBy { it.first }
        if (hits.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        hits.forEachIndexed { index, hit ->
            val stop = hits.getOrNull(index + 1)?.first ?: text.length
            out[hit.second] = text.substring(hit.first + hit.second.length, stop)
        }
        return out
    }

    /**
     * 一个课程块的字段。
     *
     * 两条来源叠着走：
     * - 标签文字（列表视图）：整块文本里带「周数：」「上课地点：」等；
     * - 字段 title（表格视图的新版 DOM）：每个 <p> 上标着「节/周」「上课地点」「教师」。
     * 老页面两者都没有，就返回 null，交给原来的行序启发式处理。
     */
    private fun blockFields(block: Element): BlockFields? {
        if (block.selectFirst("span.title") == null && block.select("p").isEmpty()) return null
        val labeled = labeledValues(block.text())
        var weeks = labeled["周数："].orEmpty().ifBlank { labeled["周次："].orEmpty() }
        var campus = labeled["校区："].orEmpty()
        var place = labeled["上课地点："].orEmpty()
        var teacher = labeled["教师："].orEmpty()
        var hasLabel = labeled.isNotEmpty()

        block.select("p").forEach { p ->
            val label = p.selectFirst("[title]")?.attr("title")?.trim().orEmpty()
            if (label.isEmpty()) return@forEach
            val value = p.text().trim()
            if (value.isBlank()) return@forEach
            hasLabel = true
            when {
                label.startsWith("节/周") || label.startsWith("周数") ->
                    if (weeks.isBlank()) weeks = value
                label.startsWith("上课地点") || label.startsWith("地点") ->
                    if (place.isBlank()) place = value
                label.startsWith("校区") -> if (campus.isBlank()) campus = value
                label.startsWith("教师") -> if (teacher.isBlank()) teacher = value
            }
        }
        if (!hasLabel) return null

        val name = listOfNotNull(
            block.selectFirst("span.title")?.text(),
            block.selectFirst("[class*=title]")?.text(),
            block.selectFirst("a")?.text(),
        ).map { it.trim() }.firstOrNull { it.isNotBlank() && !WEEK_RE.containsMatchIn(it) }
            ?: return null

        return BlockFields(name = name, weeks = weeks, campus = campus, place = place, teacher = teacher)
    }

    private fun courseFromBlock(
        block: Element,
        day: Int,
        start: Int,
        end: Int,
        semester: Semester,
    ): Course? {
        val fields = runCatching { blockFields(block) }.getOrNull()
        if (fields != null) {
            val name = cleanName(fields.name)
            if (name.isNotBlank() && !isNoTimeBrief(name)) {
                return buildCourse(
                    name = name,
                    weeksExpr = extractWeeks(fields.weeks),
                    location = combineLocation(fields.campus, fields.place),
                    teacher = normalizeTeachers(fields.teacher),
                    day = day,
                    start = start,
                    end = end,
                    semester = semester,
                )
            }
        }
        return buildAnchoredCourse(block, day, start, end, semester)
            ?: buildCourse(block, day, start, end, semester)
    }

    /** 校区 + 地点：「湖光校区」+「明德楼A1201」；地点本身已含校区就不再拼一遍。地点带的「(多)」标记统一贴回末尾。 */
    private fun combineLocation(campus: String, place: String): String {
        val multi = MULTI_MARK_RE.containsMatchIn(place)
        val c = campus.trim()
        val p = MULTI_MARK_RE.replace(place, " ").replace(Regex("""\s+"""), " ").trim()
        val base = when {
            p.isBlank() -> c
            c.isBlank() || p.startsWith(c) -> p
            else -> "$c $p"
        }
        return if (multi && base.isNotBlank()) "$base（多）" else base
    }

    private fun buildCourse(
        name: String,
        weeksExpr: String,
        location: String,
        teacher: String,
        day: Int,
        start: Int,
        end: Int,
        semester: Semester,
    ): Course = Course(
        semesterId = semester.id,
        name = name,
        teacher = teacher,
        location = location,
        nature = "",
        colorArgb = courseColor(name),
        weeksExpr = weeksExpr,
        dayOfWeek = day,
        startPeriod = start,
        endPeriod = end,
        note = "",
    )

    /**
     * 解析一个格子。
     *
     * 广海这类教务系统的格子是这样：
     * ```
     * 软件项目管理*                 ← 课程名（尾部 * 是必修标记）
     * 🕐(1-2节)1-9周,11-12周        ← 节次与周次连写
     * 📍湖光校区 钟海楼02020 (多)   ← 校区 + 教学楼，末尾 (多) 是"多个地点"标记
     * 👤郑苑丹                     ← 教师
     * 🏠(2026-2027-1)-32141107x0-01 ← 课程代码，不能当地点
     * ```
     * 它不用 rowspan，节次只能从「(x-y节)」里读；一格还可能挤两门课。
     * 所以先按「有几个 (x-y节)」把格子拆成单门课，再用行序解析字段。
     */
    private fun cellCourses(
        cell: Element,
        day: Int,
        rowStart: Int,
        rowEnd: Int,
        semester: Semester,
    ): List<Course> {
        if (cell.text().isBlank()) return emptyList()
        // 表尾那条说明整段都在一个格子里，先整格拦掉，别按 (x-y节) 去拆。
        // 只有格子里确实没有节次锚点时才整格丢，避免连带丢掉同格里的正常课。
        if (!PERIOD_ANCHOR.containsMatchIn(cell.text()) && isNoTimeBrief(cell.text())) return emptyList()
        val anchored = periodAnchorBlocks(cell)
        if (anchored.isEmpty()) {
            return courseBlocks(cell).mapNotNull {
                courseFromBlock(it, day, rowStart, rowEnd, semester)
            }
        }
        return anchored.mapNotNull { block ->
            val match = PERIOD_ANCHOR.find(block.text())
            val start = match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12) ?: rowStart
            val end = match?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(start, 12) ?: rowEnd
            courseFromBlock(block, day, start, end, semester)
        }
    }

    /**
     * 找出「恰好一门课」的元素：按格子里 (x-y节) 的个数递归下拆，
     * 直到每块只剩一个节次。这样既不会把整格当一门课，也不会把课程名和字段拆散。
     */
    private fun periodAnchorBlocks(cell: Element): List<Element> {
        if (!PERIOD_ANCHOR.containsMatchIn(cell.text())) return emptyList()
        val out = mutableListOf<Element>()
        fun walk(el: Element) {
            val kids = el.children().filter { PERIOD_ANCHOR.containsMatchIn(it.text()) }
            // 只套了一层容器的格子（td > div.kb）要下探，否则整格会连成一行文本，
            // 课程名、地点、教师全挤在同一个字符串里。
            val onlyChild = el.children().singleOrNull { it.text().isNotBlank() }
            if (anchorCount(el) <= 1 && onlyChild != null &&
                onlyChild.text().length >= el.text().length * 0.9
            ) {
                walk(onlyChild)
                return
            }
            if (anchorCount(el) <= 1 || kids.isEmpty()) {
                out.add(el)
                return
            }
            if (kids.size == 1) {
                // 节次全在同一个子分支里，继续往下找更细的分块。
                walk(kids[0])
                return
            }
            kids.forEach(::walk)
        }
        walk(cell)
        return out.distinct()
    }

    private fun anchorCount(el: Element): Int = PERIOD_ANCHOR.findAll(el.text()).count()

    /** 带 (x-y节) 的块：节次从锚点读，其余字段按行序识别。 */
    private fun buildAnchoredCourse(
        block: Element,
        day: Int,
        start: Int,
        end: Int,
        semester: Semester,
    ): Course? {
        val lines = blockLines(block).ifEmpty { return null }
        val anchorIndex = lines.indexOfFirst { PERIOD_ANCHOR.containsMatchIn(it) }
        val weekIndex = lines.indexOfFirst { WEEK_RE.containsMatchIn(PERIOD_ANCHOR.replace(it, "")) }

        // 课程名：节次行上一行；若格子里挤成一整串，就取「(x-y节)」之前的文字。
        val rawName = when {
            anchorIndex > 0 -> lines[anchorIndex - 1]
            else -> {
                val text = block.text()
                val at = PERIOD_ANCHOR.find(text)?.range?.first ?: return null
                text.substring(0, at)
            }
        }
        val name = cleanName(rawName).takeIf { it.isNotBlank() && !isNoTimeBrief(it) } ?: return null
        val weeksExpr = extractWeeks(lines.getOrElse(weekIndex) { "" })

        var location = ""
        var teacher = ""
        var nature = ""
        lines.forEachIndexed { index, line ->
            if (index == anchorIndex || index == anchorIndex - 1) return@forEachIndexed
            if (COURSE_CODE_RE.containsMatchIn(line) && line.length <= 40 && !LOCATION_RE.containsMatchIn(line)) {
                return@forEachIndexed
            }
            val text = MULTI_MARK_RE.replace(line, " ").trim()
            if (text.isBlank()) return@forEachIndexed
            when {
                nature.isBlank() && text.length <= 8 && NATURE_RE.containsMatchIn(text) -> nature = text
                // 传原始行而不是剥掉「(多)」后的 text：tidyLocation 会自己摘标记再统一贴回。
                location.isBlank() && looksLikePlace(text) -> location = tidyLocation(line)
                teacher.isBlank() && looksLikePerson(text) -> teacher = normalizeTeachers(text)
            }
        }
        // 整格挤成一串文本时，地点和教师还粘在周次后面，只能从整串里捞。
        if (lines.size == 1 || location.isBlank()) {
            val (looseLocation, looseTeacher) =
                looseLocationTeacher(block.text().substringAfter(PERIOD_ANCHOR.find(block.text())?.value.orEmpty()))
            if (location.isBlank()) location = looseLocation
            if (teacher.isBlank()) teacher = looseTeacher
        }

        return Course(
            semesterId = semester.id,
            name = name,
            teacher = teacher,
            location = location,
            nature = nature,
            colorArgb = courseColor(name),
            weeksExpr = weeksExpr,
            dayOfWeek = day,
            startPeriod = start,
            endPeriod = end,
            note = "",
        )
    }

    private fun looksLikePlace(text: String): Boolean =
        CAMPUS_RE.containsMatchIn(text) || BUILDING_RE.containsMatchIn(text) ||
            (LOCATION_RE.containsMatchIn(text) && text.length <= 30)

    /**
     * 整格文本没有分隔时，从「(x-y节)」之后的那一串里捞地点和教师。
     * 输入类似「第6周湖光校区 明德楼B2502 (多)段兴(2026-2027-1)-3212160-01」。
     */
    private fun looseLocationTeacher(raw: String): Pair<String, String> {
        // base 留着逗号，教师名之间的分隔靠它；text 把分隔符换成空格，只为认地点。
        // 「(多)」不在这里剥：括号会隔断汉字连续匹配，不影响认老师，tidyLocation 会统一收走。
        val base = COURSE_CODE_RE.replace(raw, " ")
            .replace(PERIOD_ANCHOR, " ")
            .replace(WEEK_SEGMENT_RE, " ")
            .trim()
        if (base.isBlank()) return "" to ""
        val text = base.replace(Regex("""[，,、]"""), " ").trim()
        val location = tidyLocation(text)
        // 连着逗号一起匹配，才能把「何凯,李巍」抓成一段，不至于只剩最后一个人。
        val teacher = Regex("""[\u4e00-\u9fa5]{2,4}(?:\s*[,，、/]\s*[\u4e00-\u9fa5]{2,4})*""")
            .findAll(base)
            .map { it.value }
            .lastOrNull { teacherTokens(it) != null && !location.contains(it.trim()) }
            ?.let(::normalizeTeachers)
            .orEmpty()
        return location to teacher
    }

    /**
     * 「湖光校区 明德楼B2502(多)」→「湖光校区 明德楼B2502（多）」。
     * 末尾的「(多)」是教务标给"多个地点"的记号：解析楼栋/校区时先摘下来避免干扰，
     * 出结果时再按全角统一贴回地点末尾，不丢信息。
     */
    private fun tidyLocation(raw: String): String {
        val multi = MULTI_MARK_RE.containsMatchIn(raw)
        val text = MULTI_MARK_RE.replace(raw, " ").trim()
        if (text.isEmpty()) return ""
        val campus = CAMPUS_RE.find(text)?.value.orEmpty()
        val building = BUILDING_RE.findAll(text)
            .map { it.value.trim() }
            .firstOrNull { it.isNotBlank() && it != campus }
            .orEmpty()
        // 校区后面紧跟的那一段。线上课写的是「湖光校区 网络教学平台3」这种平台名，
        // 万一没被上面的楼栋正则认出来，也不能只留一个校区名。
        val afterCampus = if (campus.isNotBlank()) {
            text.substringAfter(campus, "").trim()
        } else {
            ""
        }
        val core = when {
            campus.isNotBlank() && building.isNotBlank() ->
                if (building.startsWith(campus)) building else "$campus $building"
            // 兜底：校区后还有一小段、且不像人名，就当作地点本体一起留下。
            campus.isNotBlank() && afterCampus.isNotBlank() &&
                afterCampus.length <= 20 && !looksLikePerson(afterCampus) ->
                "$campus $afterCampus"
            campus.isNotBlank() -> campus
            building.isNotBlank() -> building
            // 兜底：截取含楼/室的一段，避免把后面的教师名也带进来
            else -> text.take(24)
        }
        return if (multi && core.isNotBlank()) "$core（多）" else core
    }

    private fun looksLikePerson(text: String): Boolean = teacherTokens(text) != null

    /**
     * 把「 (多)」统一成全角、紧贴地点末尾：「湖光校区 明德楼B2502 (多)」→「湖光校区 明德楼B2502（多）」。
     * 用于不经过 tidyLocation、直接取原文当地点的两条路径。
     */
    private fun normalizeMultiMark(raw: String): String =
        MULTI_MARK_RE.replace(raw, "（多）")
            .replace(Regex("""\s*（多）"""), "（多）")
            .trim()

    /**
     * 把一段文字拆成老师名列表；有任何一段不像人名就整体判否（返回 null）。
     *
     * 支持「何凯,李巍」这种多老师写法 —— 以前要求整串 2~4 个汉字，多老师一律判否，
     * 结果这一格只剩后面的「考查」符合条件，老师就成了「考查」。
     */
    private fun teacherTokens(text: String): List<String>? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 30) return null
        val tokens = TEACHER_SPLIT_RE.split(trimmed).map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty() || tokens.size > 8) return null
        if (!tokens.all(::looksLikeSinglePerson)) return null
        return tokens
    }

    private fun looksLikeSinglePerson(token: String): Boolean =
        token.length in 2..4 &&
            token.all { it.code in 0x4E00..0x9FFF } &&
            !NATURE_RE.containsMatchIn(token) &&
            !ASSESS_RE.containsMatchIn(token) &&
            !CAMPUS_RE.containsMatchIn(token) &&
            !LOCATION_RE.containsMatchIn(token)

    /** 多位老师统一成「何凯、李巍」，别让半角逗号在卡片里显得像两个字段。 */
    private fun normalizeTeachers(text: String): String =
        teacherTokens(text)?.joinToString("、").orEmpty()

    /**
     * 同一个格子里的同一门课被拆成多段周次时（例如「【调】计算机网络」在周三第1-2节
     * 既有 1-9 周又有 11-12 周），合并成一条，周次用逗号拼起来。
     * 不合并的话课表里会上下叠两个色块，看起来像重复导入。
     */
    private fun mergeSameSlots(courses: List<Course>): List<Course> {
        val merged = LinkedHashMap<String, Course>()
        courses.forEach { course ->
            val key = listOf(
                course.name, course.dayOfWeek, course.startPeriod, course.endPeriod,
                course.location, course.teacher,
            ).joinToString("|")
            val old = merged[key]
            merged[key] = if (old == null) course else old.copy(
                weeksExpr = mergeWeeks(old.weeksExpr, course.weeksExpr),
            )
        }
        return merged.values.toList()
    }

    private fun mergeWeeks(a: String, b: String): String {
        if (a.isBlank()) return b
        if (b.isBlank()) return a
        val parts = (a.split(",", "，") + b.split(",", "，"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        return parts.distinct().joinToString(",")
    }

    /**
     * 是否是「没排具体时间」的说明文字，例如：
     * 「实践课程：数据库应用实践&郑苑丹(共2周)/17-18周;其它课程：劳动教育3$许光润(共3周)/8-10周/无;」
     * 「实践课程：」这种只有标签、后面被拆到下一行的也算。
     */
    private fun isNoTimeBrief(raw: String): Boolean {
        val text = raw.replace(Regex("""\s+"""), "")
        if (text.isEmpty()) return true
        if (NO_TIME_SECTION_RE.containsMatchIn(text)) return true
        // 只有「实践课程：」这样的标签、内容被拆到别的行去了
        if (text.endsWith("：") || text.endsWith(":")) return true
        // 「(共2周)/17-18周」：说明行的固定写法，正常课程块不会这么写
        return NO_TIME_COURSE_RE.containsMatchIn(text) && !PERIOD_ANCHOR.containsMatchIn(text)
    }

    /** 课程名去掉教务系统打的 【调】/【停】/【补】 标记、* / $ 记号和「进入课表页」这类悬浮文字。 */
    private fun cleanName(raw: String): String =
        raw.replace(Regex("""进入课表[页]?"""), "")
            .replace(NAME_TAG_RE, "")
            .let { NAME_TAIL_RE.replace(it, "") }
            .trim()

    /** 一个单元格里可能塞了多门课（不同周次），拆成多个块。 */
    private fun courseBlocks(cell: Element): List<Element> {
        if (cell.text().isBlank()) return emptyList()
        val selected = cell.select(
            "div.timetable_con, div[class*=timetable_con], div[class*=kbcontent], " +
                "div[class*=kb_content], div[class*=course], li"
        ).filter { it.text().isNotBlank() }
        if (selected.isNotEmpty()) return selected

        val divs = cell.children().filter { it.tagName() == "div" && it.text().isNotBlank() }
        if (divs.isNotEmpty()) return divs
        return listOf(cell)
    }

    private fun buildCourse(
        block: Element,
        day: Int,
        start: Int,
        end: Int,
        semester: Semester,
    ): Course? {
        val lines = blockLines(block)
        val name = cleanName(pickName(block, lines) ?: return null)
            .takeIf { it.isNotBlank() && !isNoTimeBrief(it) } ?: return null
        val weeksLine = lines.firstOrNull { WEEK_RE.containsMatchIn(it) }.orEmpty()
        val weeksExpr = extractWeeks(weeksLine)
        val location = lines.firstOrNull {
            it != name && it != weeksLine &&
                (LOCATION_RE.containsMatchIn(it) || (it.any(Char::isDigit) && it.length <= 20))
        }.orEmpty().let(::normalizeMultiMark)
        // 走同一条「像不像人名」的判定，多老师与考核方式（考查/考试）在这里也一并处理。
        val teacher = lines.firstOrNull {
            it != name && it != location && it != weeksLine &&
                !WEEK_RE.containsMatchIn(it) && !it.any(Char::isDigit) && looksLikePerson(it)
        }?.let(::normalizeTeachers).orEmpty()
        val nature = lines.firstOrNull { NATURE_RE.containsMatchIn(it) }.orEmpty()

        return Course(
            semesterId = semester.id,
            name = name,
            teacher = teacher,
            location = location,
            nature = nature,
            colorArgb = courseColor(name),
            weeksExpr = weeksExpr,
            dayOfWeek = day,
            startPeriod = start,
            endPeriod = end,
            note = "",
        )
    }

    /** 取块内每一行文本：优先按子元素分行，其次按 <br> 分行。 */
    private fun blockLines(block: Element): List<String> {
        val byChild = block.children()
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        if (byChild.size >= 2) return byChild

        val clone = block.clone()
        clone.select("br").forEach { it.replaceWith(org.jsoup.nodes.TextNode("\u0001")) }
        val split = clone.text().split('\u0001').map { it.trim() }.filter { it.isNotEmpty() }
        if (split.size >= 2) return split
        return listOfNotNull(block.text().trim().takeIf { it.isNotEmpty() })
    }

    private fun pickName(block: Element, lines: List<String>): String? {
        val titled = block.select("[class*=title], [class*=name], [class*=kcmc]")
            .map { it.text().trim() }
            .firstOrNull { it.isNotEmpty() && !WEEK_RE.containsMatchIn(it) }
        if (!titled.isNullOrBlank()) return titled

        return lines.firstOrNull {
            it.length in 2..40 && !WEEK_RE.containsMatchIn(it) && !LOCATION_RE.containsMatchIn(it)
        }
    }

    // ---------------------------------------------------------------- 老式表格

    private fun parseRows(doc: Document, semester: Semester): List<Course> {
        val result = mutableListOf<Course>()
        doc.select("table").forEach { table ->
            table.select("tr").forEach { row ->
                val cells = row.select("td, th").map { it.text().trim() }.filter { it.isNotEmpty() }
                if (cells.size < 5) return@forEach

                val day = cells.firstNotNullOfOrNull(::parseDayName) ?: return@forEach
                val periodCell = cells.firstOrNull { parsePeriods(it) != null } ?: return@forEach
                val start = parsePeriods(periodCell) ?: return@forEach
                val end = PERIOD_RE.find(periodCell)
                    ?.groupValues?.getOrNull(2)?.toIntOrNull()
                    ?.coerceIn(start, 10) ?: start
                val weeks = cells.firstNotNullOfOrNull { cell ->
                    extractWeeks(cell).takeIf { it.isNotBlank() }
                } ?: "1-${semester.totalWeeks}周"
                val name = cells.firstOrNull { it.length in 2..30 && it.any { c -> c.code > 127 } }
                    ?: return@forEach
                val location = cells.firstOrNull { LOCATION_RE.containsMatchIn(it) }.orEmpty()
                    .let(::normalizeMultiMark)
                val teacher = cells.firstOrNull {
                    it != name && it != location && !it.contains(Regex("\\d")) && looksLikePerson(it)
                }?.let(::normalizeTeachers).orEmpty()
                val nature = cells.firstOrNull { NATURE_RE.containsMatchIn(it) }.orEmpty()

                result += Course(
                    semesterId = semester.id,
                    name = name,
                    teacher = teacher,
                    location = location,
                            nature = nature,
                    colorArgb = courseColor(name),
                    weeksExpr = weeks,
                    dayOfWeek = day,
                    startPeriod = start,
                    endPeriod = end,
                    note = "",
                )
            }
        }
        return result
    }

    // ---------------------------------------------------------------- 公共

    /**
     * 从一行文字里取出完整的周次表达式。
     * 不能只用正则找一段「x-y周」：像「1-4,6-8周(单)」这种多段 + 单双周会被截成半截，
     * 结果就是所有课都变成同一段周次、切周看不出差别。
     */
    private fun extractWeeks(line: String): String {
        // 先把「(1-2节)」「第3-4节」剥掉：不清掉的话 indexOfFirst(isDigit) 会落在节次上，
        // 「(1-2节)第6周」会被截成「1-2节)第6周」。
        val text = PERIOD_ANCHOR.replace(line, "")
            .replace(Regex("""第?\s*\d{1,2}\s*[-~—]\s*\d{1,2}\s*节"""), "")
            .replace(" ", "")
            .replace("（", "(")
            .replace("）", ")")
        if (text.isBlank()) return ""
        // 必须有周次标志，避免把「三教301」「第1-2节」当成周次
        if (!text.contains("周") && !text.contains("单") && !text.contains("双")) return ""

        val start = text.indexOfFirst { it.isDigit() }
        if (start < 0) return ""
        var end = text.lastIndexOf('周')
        if (end < start) end = text.indexOfLast { it.isDigit() }
        if (end < start) return ""

        var expr = text.substring(start, end + 1)
        // 周次后面常跟「(单)」「(双)」
        WEEK_PARITY_TAIL.find(text.substring(end + 1))?.let { expr += it.value }
        return expr.trim(',', '，', '、', ';', '；')
    }

    fun conflicts(courses: List<Course>, totalWeeks: Int): Set<Long> {
        val conflicts = mutableSetOf<Long>()
        for (i in courses.indices) {
            for (j in i + 1 until courses.size) {
                val a = courses[i]; val b = courses[j]
                if (a.dayOfWeek != b.dayOfWeek) continue
                if (a.startPeriod > b.endPeriod || b.startPeriod > a.endPeriod) continue
                val wa = com.hischedule.app.domain.WeekExpression.parse(a.weeksExpr, totalWeeks)
                val wb = com.hischedule.app.domain.WeekExpression.parse(b.weeksExpr, totalWeeks)
                if ((wa intersect wb).isEmpty()) continue
                conflicts += a.id; conflicts += b.id
            }
        }
        return conflicts
    }

    private fun rowCells(tr: Element): List<Element> =
        tr.children().filter { it.tagName() == "td" || it.tagName() == "th" }

    /** 宽松识别「星期X」：星期一/周一/礼拜一/一（表头单元格常见纯数字或汉字）。 */
    private fun parseDayName(raw: String): Int? {
        val text = raw.replace("\\s".toRegex(), "")
        if (text.isEmpty() || text.length > 12) return null
        when {
            text.contains("星期一") || text.contains("周一") || text.contains("礼拜一") -> return 1
            text.contains("星期二") || text.contains("周二") || text.contains("礼拜二") -> return 2
            text.contains("星期三") || text.contains("周三") || text.contains("礼拜三") -> return 3
            text.contains("星期四") || text.contains("周四") || text.contains("礼拜四") -> return 4
            text.contains("星期五") || text.contains("周五") || text.contains("礼拜五") -> return 5
            text.contains("星期六") || text.contains("周六") || text.contains("礼拜六") -> return 6
            text.contains("星期日") || text.contains("星期天") ||
                text.contains("周日") || text.contains("周天") -> return 7
        }
        // 表头可能只写「一」「二」……「日」
        return when (text) {
            "一", "1" -> 1
            "二", "2" -> 2
            "三", "3" -> 3
            "四", "4" -> 4
            "五", "5" -> 5
            "六", "6" -> 6
            "日", "天", "七", "7" -> 7
            else -> null
        }
    }

    private fun parsePeriods(text: String): Int? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        PERIOD_RE.find(clean)?.let { return it.groupValues[1].toIntOrNull()?.coerceIn(1, 12) }
        SINGLE_PERIOD_RE.find(clean)?.let { return it.groupValues[1].toIntOrNull()?.coerceIn(1, 12) }
        // 「上午第一节」「第3大节」这类
        Regex("""第\s*([一二三四五六七八九十\d]{1,2})\s*[大]?节""").find(clean)?.let {
            return chineseNumber(it.groupValues[1])
        }
        return null
    }

    private fun chineseNumber(raw: String): Int? {
        raw.toIntOrNull()?.let { return it }
        val map = mapOf(
            '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5,
            '六' to 6, '七' to 7, '八' to 8, '九' to 9, '十' to 10,
        )
        return map[raw.firstOrNull()]
    }
}
