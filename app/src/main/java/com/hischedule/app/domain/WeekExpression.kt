package com.hischedule.app.domain

/**
 * 教学周表达式解析。
 * 支持：1-16周 / 单周 / 双周 / 1-8,10-16周 / 1-4周单周、5-8周双周。
 * 解析不出任何周次时按「全部教学周」处理，避免课程凭空消失。
 */
object WeekExpression {
    /**
     * 正则提到常量：`Regex(...)` 构造时就编译 Pattern，原来每解析一门课都要重编两次，
     * 一屏课表几十门课就是上百次编译，滑动切周时全压在 UI 线程上。
     */
    private val SEGMENT_SEPARATOR = Regex("[，,、;；\\s]+")
    private val RANGE_SEPARATOR = Regex("[-~—]")

    fun parse(expr: String?, totalWeeks: Int): Set<Int> =
        parseExplicit(expr, totalWeeks) ?: (1..totalWeeks.coerceAtLeast(0)).toSet()

    /**
     * 严格版：只有真的解析出至少一周才返回集合。
     *
     * 空表达式、乱码、只有「周次待定」这类说明文字都返回 null，调用方可以据此
     * 在导课时给用户一条警告并跳过，而不是悄悄当成「全周都有课」。
     */
    fun parseExplicit(expr: String?, totalWeeks: Int): Set<Int>? {
        if (expr.isNullOrBlank() || totalWeeks <= 0) return null

        val cleaned = expr
            .replace("第", "")
            .replace("周", "")
            .replace("（", "(")
            .replace("）", ")")
            .trim()

        val result = mutableSetOf<Int>()
        cleaned.split(SEGMENT_SEPARATOR).filter { it.isNotBlank() }.forEach { raw ->
            var parity: Int? = null
            var segment = raw
            when {
                // "(单)" 是 3 个字符（前面已经把「周」去掉了），dropLast(4) 会把最后一位数字吃掉，
                // 导致「1-16周(单)」被解析成只有第 1 周。
                //
                // 奇偶用「周次 % 2」比较，所以双周必须记成 0：记成 2 的话 `4 % 2 == 2` 永远不成立，
                // 「2-16周(双)」会一门课都匹配不到、最后整体回退成全部周次（双周课每周都显示）。
                segment.endsWith("(单)") -> { parity = 1; segment = segment.dropLast(3) }
                segment.endsWith("(双)") -> { parity = 0; segment = segment.dropLast(3) }
                segment.endsWith("单") -> { parity = 1; segment = segment.dropLast(1) }
                segment.endsWith("双") -> { parity = 0; segment = segment.dropLast(1) }
            }
            segment = segment.trim('(', ')', ' ', '至')

            if (segment.isBlank()) {
                (1..totalWeeks).filter { parity == null || it % 2 == parity }.forEach(result::add)
                return@forEach
            }

            val parts = segment.split(RANGE_SEPARATOR)
            val start = parts.firstOrNull()?.toIntOrNull()
            val end = if (parts.size >= 2) parts[1].toIntOrNull() else start
            if (start != null) {
                val from = start.coerceIn(1, totalWeeks)
                val to = (end ?: start).coerceIn(from, totalWeeks)
                (from..to).filter { parity == null || it % 2 == parity }.forEach(result::add)
            }
        }
        return if (result.isEmpty()) null else result
    }

    /**
     * 人类可读的周次。
     *
     * 不能只取 min-max：单周课的集合是 {1,3,5…}，取 min/max 会显示成「1-15周」，
     * 让人以为每周都有课。这里按实际集合还原：0 间隔 → 单/双周，1 间隔 → 连续区间。
     */
    fun display(expr: String?, totalWeeks: Int): String =
        format(parse(expr, totalWeeks), totalWeeks)

    /**
     * 逐段可读显示：每段各自带「第」「周」，段间用空格分隔。
     *
     * 切段规则：连续周（间隔 1）并为一段；相邻的单周段若间隔 2，再并成
     * 「第A-B周（单周 / 双周）」。例：{1,8,10} → 第1周 第8-10周（双周）。
     */
    fun displayEach(expr: String?, totalWeeks: Int): String {
        val sorted = parse(expr, totalWeeks).sorted()
        if (sorted.isEmpty()) return ""

        // 先按连续周切段：Third 是单 / 双周标记，连续段留空。
        val runs = mutableListOf<Triple<Int, Int, String?>>()
        var start = sorted.first()
        var prev = start
        sorted.drop(1).forEach { week ->
            if (week == prev + 1) {
                prev = week
            } else {
                runs += Triple(start, prev, null)
                start = week
                prev = week
            }
        }
        runs += Triple(start, prev, null)

        // 相邻的单周段若同奇偶且间隔 2，合并成「单周 / 双周」段。
        // 连续段（间隔 1）优先，不会被这里误并。
        val merged = mutableListOf<Triple<Int, Int, String?>>()
        var i = 0
        while (i < runs.size) {
            val cur = runs[i]
            val next = runs.getOrNull(i + 1)
            if (cur.first == cur.second && next != null &&
                next.first == next.second && next.first == cur.second + 2
            ) {
                val label = if (cur.first % 2 == 1) "单周" else "双周"
                var end = next.first
                var j = i + 2
                while (j < runs.size && runs[j].first == runs[j].second && runs[j].first == end + 2) {
                    end = runs[j].first
                    j++
                }
                merged += Triple(cur.first, end, label)
                i = j
            } else {
                merged += cur
                i++
            }
        }

        return merged.joinToString(" ") { (from, to, label) ->
            when {
                from == to -> "第${from}周"
                label != null -> "第${from}-${to}周（$label）"
                else -> "第${from}-${to}周"
            }
        }
    }

    /**
     * 把一组周次写成表达式，供周次多选面板保存。
     *
     * 规则和 [display] 一致：整段等间隔 → `1-16周(单)`；连续段压成区间 → `1-8,10-16周`。
     * 这样面板选出来的集合写成字符串后，再 [display] 一次还是同一句话。
     */
    fun format(weeks: Set<Int>, totalWeeks: Int): String {
        val sorted = weeks.filter { totalWeeks <= 0 || it in 1..totalWeeks }.sorted()
        if (sorted.isEmpty()) return ""
        val min = sorted.first()
        val max = sorted.last()
        if (min == max) return "${min}周"

        // 整段只隔一周（且至少 3 个）→ 单周 / 双周
        val sameParity = sorted.size >= 3 &&
            (1 until sorted.size).all { sorted[it] - sorted[it - 1] == 2 }
        if (sameParity) return "${min}-${max}周(${if (min % 2 == 1) "单" else "双"})"

        val ranges = mutableListOf<String>()
        var start = sorted.first()
        var prev = start
        sorted.drop(1).forEach { week ->
            if (week == prev + 1) {
                prev = week
            } else {
                ranges += if (start == prev) "$start" else "$start-$prev"
                start = week
                prev = week
            }
        }
        ranges += if (start == prev) "$start" else "$start-$prev"
        return ranges.joinToString(",") + "周"
    }
}
