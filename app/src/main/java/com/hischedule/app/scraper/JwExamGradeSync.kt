package com.hischedule.app.scraper

import android.content.Context
import com.hischedule.app.domain.EXAM_LOCATION_TBD
import com.hischedule.app.domain.Exam
import com.hischedule.app.domain.Grade
import com.hischedule.app.domain.GradeSubScore
import com.hischedule.app.domain.shortExamType
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime

/**
 * 教务会话失效：必须回导课页重新登录才能继续。
 *
 * 考试 / 成绩页据此给失败轻提示挂「去登录」按钮；普通 IO 错误（网络抖动、接口写错、
 * 解析失败）仍抛 [IOException]，不挂按钮。继承 IOException 是为了不动现有 catch 链。
 */
class JwSessionExpiredException(message: String) : IOException(message)

/**
 * 本机没存过教务账号（未登录），和「登录已过期」分开。
 *
 * 两者都走 [IOException] 的 catch 链，但不能混成一个类型：调用方据此把共享账号状态
 * 分别落成「未登录」和「离线」，不能把没登录说成登录过期。
 */
class JwNotSignedInException(message: String) : IOException(message)

/**
 * 考试安排 / 学生成绩：用**已经登录过的教务会话**直接调正方那两个查询接口。
 *
 * 接口、参数与解析口径都照搬参考实现（`GDOU-haida-schedule` 的 `gdouEndpoints.ts` /
 * `examParser.ts` / `gradeParser.ts`，GPL-3.0，原项目 © aoligei233666）；本文件是对其
 * 行为的 Kotlin 重写，许可同为 GPL-3.0。只做「海大正方」这一套，别的学校没有入口。
 *
 * 会话从哪来：不要求用户在这两页重新输密码。先看进程里的 [JwNativeSessions] 有没有
 * 一套还带着 CAS 票据的会话（从导课页登录过就有了），没有再拿 [JwTicketStore] 里
 * 加密落盘的票据静默换一次教务会话——和导课页的「续期」是同一条路。
 * 两条都没有才报「请先去导入课表登录一次」：登录是导课页的活，这两页只做只读查询。
 */
object JwExamGradeSync {

    /** 单页请求条数与最多翻几页（防御服务端翻页异常导致死循环）。 */
    private const val EXAM_PAGE_SIZE = 100
    private const val MAX_EXAM_PAGES = 20

    /** 成绩一次取全部学期，同样按 totalCount 翻页，避免服务端对 showCount 封顶时悄悄漏课。 */
    private const val GRADE_PAGE_SIZE = 100
    private const val MAX_GRADE_PAGES = 20

    /** 正方不同版本挂在三个路径上（`gnmkdm` 也不一样）：按顺序试，第一个通的就用。 */
    private val EXAM_PATHS = listOf(
        "/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105",
        "/kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358110",
        "/kwgl/kscx_cxXsksxx.html?doType=query&gnmkdm=N358105",
    )

    private val GRADE_PATHS = listOf(
        "/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005",
        "/cjcx/cjcx_cxDgXscj.html?doType=query&gnmkdm=N305005",
    )

    /** 单门课的成绩分项明细：正方两个版本挂在不同路径上，按顺序试。 */
    private val GRADE_DETAIL_PATHS = listOf(
        "/cjcx/cjcx_cxCjxqGjh.html?gnmkdm=N305005",
        "/cjcx/cjcx_cxXsgrcjDetail.html?gnmkdm=N305005",
    )

    // ---------------------------------------------------------------- 会话

    /**
     * 借一个可用的教务会话跑 [block]。
     *
     * 失败一律抛 [IOException]，message 已经是可以直接显示的中文（和导课页同一套写法）。
     */
    fun <T> withSession(context: Context, block: (JwNativeSession) -> T): T {
        // 现在只有广东海洋大学登记了原生通道；别的学校这两页没有入口。
        val school = JwSchools.all.firstOrNull { it.routes.isNotEmpty() }
            ?: throw IOException("当前学校暂不支持考试 / 成绩查询")
        val account = JwAccountStore.load(context)?.user.orEmpty()
        if (account.isBlank()) throw JwNotSignedInException("请先在「导入课表」登录")

        // 本进程已经完整认证过这个人：直接复用活会话。
        // 不能再用 hasTicket()（CASTGC）判断——广海 CAS 不下发这个名字的票，判断恒为 false，
        // 会把刚登录的会话重新推去换票，撞上二次认证就被误判成「登录已过期」。
        // 与 JwProfileSync.activeSession / JwImportFlow.resumeJwSession 同一口径。
        school.routes.firstOrNull { JwNativeSessions.authedUser(it) == account }?.let { authed ->
            return block(JwNativeSessions.of(authed))
        }

        // 票据绑定了认证通道：按它绑定的那条通道续期，不按自动探测结果找票。
        val bound = JwTicketStore.loadBound(context, school, account)
            ?: throw JwSessionExpiredException("登录已过期，请重新登录")
        val channel = bound.channel
        val session = JwNativeSessions.of(channel)
        session.importCookies(bound.cookies)
        // CAS 对「会话票据换 service 票据」偶尔第一次先弹二次认证页（顺带刷新指纹），
        // 紧接着再换一次就 302 回教务，所以最多试两次，别一次放弃。
        var lastOutcome: JwNativeSession.LoginOutcome? = null
        for (attempt in 0 until 2) {
            val outcome = try {
                session.completeService()
            } catch (e: Exception) {
                throw IOException(e.message ?: "教务会话恢复失败", e)
            }
            lastOutcome = outcome
            when (outcome) {
                is JwNativeSession.LoginOutcome.Ok -> {
                    // 换票途中退出登录 / 换人了：不能把票据写回已清空的存储。
                    if (JwAccountStore.currentUser(context) != account) {
                        session.clearCookies()
                        JwNativeSessions.reset(channel)
                        throw JwNotSignedInException("请先在「导入课表」登录")
                    }
                    JwNativeSessions.setAuthedUser(channel, account)
                    // 换票过程会刷新 Cookie，回写一份保持本地票据最新。
                    JwTicketStore.save(context, channel, account, session.exportCookies())
                    return block(session)
                }

                is JwNativeSession.LoginOutcome.NeedReauth,
                is JwNativeSession.LoginOutcome.NeedCaptcha -> {
                    // 第一次被弹二次认证页：再换一次；第二次仍要认证才是真的需要重登。
                    if (attempt == 1) break
                }

                is JwNativeSession.LoginOutcome.Failed -> {
                    // 票被服务端否掉就一起删干净：留着它再去拉登录页只会被 302 回首页。
                    // 网络抖动 / HTTP 5xx 则把票留着，下次还能再试。
                    if (outcome.ticketInvalid) {
                        JwTicketStore.clear(context, channel, account)
                        session.clearCookies()
                        JwNativeSessions.reset(channel)
                        // 只有票据被否才算「需要重新登录」；网络 / HTTP 错误留着票，不挂按钮。
                        throw JwSessionExpiredException(outcome.message)
                    }
                    throw IOException(outcome.message)
                }
            }
        }
        throw when (lastOutcome) {
            is JwNativeSession.LoginOutcome.NeedReauth,
            is JwNativeSession.LoginOutcome.NeedCaptcha ->
                JwSessionExpiredException("请重新登录教务")
            else -> IOException("教务会话恢复失败")
        }
    }

    /** 在线核验的结果：只有教务明确拒绝会话才判离线，网络不通不算。 */
    enum class AccountCheck {
        /** 教务接受了当前会话：真实请求拿到了正常页面。 */
        Online,

        /** 教务明确判定会话不可用（没票可续，或请求被打回登录页 / 票据被拒）。 */
        Offline,

        /** 本机没存过账号：属于「未登录」，由各页登录引导承担，不当作离线。 */
        NotSignedIn,

        /** 网络 / 服务端临时故障，这次判断不了；不改已有状态，页面自己的请求照常报错。 */
        Unreachable,
    }

    /** 探测用页面：只读一个学生信息页，返回非登录页即说明会话可用。 */
    private const val PROBE_PATH = "/xsxxxggl/xsxxwh_cxCkDgxsxx.html?gnmkdm=N100801"

    /**
     * 设备当前有没有可用的默认网络（系统层面）：没有就直接判 Unreachable，
     * 不去等一次注定超时的 HTTP 请求，避免断网时账号状态长时间停在旧的「在线」。
     */
    internal fun hasNetwork(context: Context): Boolean {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * 真实核验账号是否在线：拿当前票据**实际请求一次教务**，而不是看本地票据猜。
     *
     * 只有教务明确把请求打回登录页 / 票据被拒（[JwSessionExpiredException]）才判 [AccountCheck.Offline]；
     * 断网、超时、5xx 判 [AccountCheck.Unreachable]——登录并不能修网络，不能因此把刷新按钮锁死。
     * 本机根本没存过账号是 [AccountCheck.NotSignedIn]，由各页空态引导去登录，不算离线。
     * 本机存过账号但已经没有任何票据时，没有凭据可试，直接判 [AccountCheck.Offline]。
     */
    fun verifyAccount(context: Context): AccountCheck {
        val account = JwAccountStore.load(context)?.user?.takeIf { it.isNotBlank() }
            ?: return AccountCheck.NotSignedIn
        if (!hasNetwork(context)) return AccountCheck.Unreachable
        return try {
            withSession(context) { session ->
                val html = session.getPage(PROBE_PATH)
                if (session.isCasLoginPage(html) || html.contains("统一身份认证")) {
                    throw JwSessionExpiredException("登录已过期，请重新登录")
                }
                AccountCheck.Online
            }
        } catch (e: JwSessionExpiredException) {
            AccountCheck.Offline
        } catch (e: IOException) {
            AccountCheck.Unreachable
        }
    }

    // ---------------------------------------------------------------- 考试

    /**
     * 取一个学期的考试安排。[term] 同时决定 `xnm` / `xqm` 两个参数和落库时的学期归属。
     *
     * 归属直接用 [JwTerm.label]（「2026-2027 第1学期」）与 [JwTerm.sortKey]，
     * 和成绩的 `termKey` / `termOrder` 同一套写法——两页的「学年 / 学期」才能对上同一个值。
     */
    fun fetchExams(session: JwNativeSession, term: JwTerm): List<Exam> {
        // 一页一页翻到 totalCount 为止：不同学校/部署对 queryModel.showCount 的上限不一致
        // （实测广海默认 15 条一页），只取第一页会在考试多的学期悄悄漏场。
        val seen = LinkedHashSet<String>()
        val all = mutableListOf<Exam>()
        var page = 1
        while (page <= MAX_EXAM_PAGES) {
            val body = form(
                "xnm" to term.xnm,
                "xqm" to term.xqm,
                "ksmcdmb_id" to "",
                "kch" to "",
                "kc" to "",
                "ksrq" to "",
                "kkbm_id" to "",
                "_search" to "false",
                "nd" to System.currentTimeMillis().toString(),
                "queryModel.showCount" to EXAM_PAGE_SIZE.toString(),
                "queryModel.currentPage" to page.toString(),
                // 与页面实测请求原样对齐：jqGrid 发的是一个空格，URL 编码后就是 `sortName=+`。
                "queryModel.sortName" to " ",
                "queryModel.sortOrder" to "asc",
                "time" to "0",
            )
            val text = postAny(session, EXAM_PATHS, body, ::looksLikeJson)
            if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
                throw JwSessionExpiredException("登录已过期，请重新登录")
            }
            val before = all.size
            parseExams(text, term).forEach { exam ->
                if (seen.add(exam.id)) all += exam
            }
            val total = totalCountOf(text) ?: break
            if (all.size >= total) break
            // 这一页没带来任何新考试（服务端忽略翻页 / 已到末页）：停下，免得死循环。
            if (all.size == before) break
            page++
        }
        return all
    }

    /** 响应里的总条数（`totalCount`，个别版本叫 `totalResult` / `total`）；读不到返回 null。 */
    private fun totalCountOf(json: String): Int? {
        val root = runCatching { JSONTokener(json).nextValue() }.getOrNull() as? JSONObject
            ?: return null
        for (key in listOf("totalCount", "totalResult", "total")) {
            if (!root.has(key)) continue
            val n = when (val raw = root.opt(key)) {
                is Number -> raw.toInt()
                is String -> raw.trim().toIntOrNull()
                else -> null
            }
            if (n != null && n >= 0) return n
        }
        return null
    }

    /** 解析正方 `/kwgl/kscx_cxXsksxxIndex.html?doType=query` 的 JSON。 */
    fun parseExams(json: String, term: JwTerm): List<Exam> {
        val list = rows(json)
        val termKey = term.label
        val termOrder = term.sortKey
        val seen = LinkedHashSet<String>()
        val exams = mutableListOf<Exam>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val courseName = first(item, "kcmc")
            if (courseName.isBlank()) continue

            val kssj = first(item, "kssj")
            val ksrq = first(item, "ksrq")
            val qzsj = first(item, "qzsj")
            val time = parseExamTime(kssj, ksrq, qzsj)
            val fallback = listOf(ksrq, qzsj).filter { it.isNotBlank() }.joinToString(" ")
            val rawTime = kssj.ifBlank { fallback }.ifBlank {
                time.date?.let { date ->
                    if (time.start != null && time.end != null) {
                        "$date(${time.start}-${time.end})"
                    } else {
                        date.toString()
                    }
                }.orEmpty()
            }
            val location = first(item, "cdmc", "jsmc", "ksdd").ifBlank { EXAM_LOCATION_TBD }
            // 广海页面配置 xskszh=0，官方列表不显示座位列、接口也不返回 zwh；保留读取是为
            // 将来学校开启后能直接用。`jsz` 是旧版本猜测的字段，实测不存在，不再读。
            val seat = first(item, "zwh")
            // 考试性质优先从考试名称/考核方式里找（补考、重修、期末…），找不到才退回
            // 答卷形式 ksfs（闭卷/开卷/机考）；只剩 ksmc 长串时交给 shortExamType 压短。
            val examType = examBadgeOf(item)
            val examMode = first(item, "ksfs")
            val examName = first(item, "ksmc")

            val dedup = "$courseName|$rawTime|$location|$seat"
            if (!seen.add(dedup)) continue

            exams += Exam(
                // 稳定 id：同一场考试每次刷新都落到同一行（只有改期 / 换考场才换行），
                // 键里带学期名，不同学期的同名考试也不会撞主键。
                id = "exam-" + Integer.toHexString("$termKey|$dedup".hashCode()),
                termKey = termKey,
                termOrder = termOrder,
                courseName = courseName,
                courseCode = first(item, "kch", "kch_id"),
                examType = examType,
                examMode = examMode,
                examName = examName,
                date = time.date,
                start = time.start,
                end = time.end,
                rawTime = rawTime.ifBlank { "时间待公布" },
                location = location,
                seat = seat,
                campus = first(item, "cdxqmc", "xqmc"),
                // 实测响应里没有监考人字段：`xm` 是考生姓名（当前登录学生本人），
                // `jsxx` 是任课教师，都不能当监考人。没有就留空。
                invigilator = "",
            )
        }
        return exams
    }

    private class ExamTime(val date: LocalDate?, val start: LocalTime?, val end: LocalTime?)

    /** 能从考试名称 / 考核方式里认出考试性质的关键词（与 [shortExamType] 同一套口径）。 */
    private val EXAM_NATURE_KEYWORDS = listOf(
        "期末", "期中", "补考", "缓考", "重修", "测验", "小测", "机考", "上机", "答辩",
    )

    /**
     * 考试徽章文案：先认性质（考试名称、考核方式 `khfs` 里的补考/重修/期末…），
     * 认不出再退回答卷形式 `ksfs`（闭卷/开卷/机考），最后才拿 `ksmc` 压短。
     *
     * 实测数据：`ksfs="闭卷"`、`khfs="考试"`、`ksmc="2026-2027-1学院安排考试（湖光、海滨校区）"`。
     * 只拼 `ksfs` 会让补考/重修场次也一律显示成「闭卷」，所以性质优先。
     */
    private fun examBadgeOf(item: JSONObject): String {
        val ksfs = first(item, "ksfs")
        val khfs = first(item, "khfs")
        val ksmc = first(item, "ksmc")
        val nature = listOf(ksmc, khfs).filter { it.isNotBlank() }.joinToString(" ")
        if (EXAM_NATURE_KEYWORDS.any { nature.contains(it) }) return shortExamType(nature)
        return when {
            ksfs.isNotBlank() -> shortExamType(ksfs)
            khfs.isNotBlank() -> shortExamType(khfs)
            ksmc.isNotBlank() -> shortExamType(ksmc)
            else -> "期末考试"
        }
    }

    /**
     * 从「2026-06-18(09:00-11:00)」「2026年06月18日 14:30~16:30」这类自由文本里抠日期与时段。
     *
     * 解析不出来就留 null（界面显示原文）——**不拿当前时间补**：补出来的倒计时全是错的。
     */
    private fun parseExamTime(kssj: String, ksrq: String, qzsj: String): ExamTime {
        val combined = "$kssj $ksrq $qzsj"
            .replace('（', '(')
            .replace('）', ')')
            .replace('：', ':')
            .replace('–', '-')
            .replace('—', '-')
            .replace("年", "-")
            .replace("月", "-")
            .replace("日", " ")
            .trim()

        val date = DATE_RE.find(combined)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let null
            val month = match.groupValues[3].toIntOrNull() ?: return@let null
            val day = match.groupValues[4].toIntOrNull() ?: return@let null
            runCatching { LocalDate.of(year, month, day) }.getOrNull()
        }
        val times = TIME_RE.find(combined)
        val start = times?.let { toLocalTime(it.groupValues[1], it.groupValues[2]) }
        val end = times?.let { toLocalTime(it.groupValues[3], it.groupValues[4]) }
        return ExamTime(date, start, end)
    }

    private fun toLocalTime(hour: String, minute: String): LocalTime? =
        runCatching { LocalTime.of(hour.toInt(), minute.toInt()) }.getOrNull()

    // ---------------------------------------------------------------- 成绩

    /**
     * 一次拿全部学期：`xnm` / `xqm` 留空，正方会把这个学生的成绩都返回。
     *
     * 按响应 `totalCount` 翻页：实测默认一页 15 条，服务端对 `queryModel.showCount`
     * 可能有上限，只取第一页会悄悄截断，而刷新的结果是整表覆盖本地缓存。
     * 参数与页面实测请求对齐（`sfzgcj/cxbkjgcj/kcbj/pkey` 留空、`sortName` 为空格）。
     */
    fun fetchGrades(session: JwNativeSession): List<Grade> {
        val all = LinkedHashMap<String, Grade>()
        var page = 1
        while (page <= MAX_GRADE_PAGES) {
            val body = form(
                "xnm" to "",
                "xqm" to "",
                "sfzgcj" to "",
                "cxbkjgcj" to "",
                "kcbj" to "",
                "pkey" to "",
                "_search" to "false",
                "nd" to System.currentTimeMillis().toString(),
                "queryModel.showCount" to GRADE_PAGE_SIZE.toString(),
                "queryModel.currentPage" to page.toString(),
                // jqGrid 页面实测发的是一个空格，表单编码后就是 `sortName=+`。
                "queryModel.sortName" to " ",
                "queryModel.sortOrder" to "asc",
                "time" to "0",
            )
            val text = postAny(session, GRADE_PATHS, body, ::looksLikeJson)
            if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
                throw JwSessionExpiredException("登录已过期，请重新登录")
            }
            val before = all.size
            parseGrades(text).forEach { grade -> all.putIfAbsent(grade.id, grade) }
            val total = totalCountOf(text) ?: break
            if (all.size >= total) break
            // 这一页没带来任何新成绩（服务端忽略翻页 / 已到末页）：停下，免得死循环。
            if (all.size == before) break
            page++
        }
        return all.values.sortedWith(
            compareByDescending<Grade> { it.termOrder }.thenByDescending { it.credit },
        )
    }

    /** 解析正方 `/cjcx/cjcx_cxXsgrcj.html?doType=query` 的 JSON。 */
    fun parseGrades(json: String): List<Grade> {
        val list = rows(json)
        val seen = LinkedHashSet<String>()
        val grades = mutableListOf<Grade>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val courseName = first(item, "kcmc")
            if (courseName.isBlank()) continue

            val courseCode = first(item, "kch", "kch_id")
            val credit = first(item, "xf").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

            val scoreText = first(item, "cj", "bfzcj")
            val scoreRaw = first(item, "bfzcj", "cj").toDoubleOrNull()
            val mapped = TEXT_SCORES[scoreText]
            // 数值分只取教务原文：等级制（优秀 / 及格）保持 null，交给对照表只算 gpa/passed，
            // 不再折成 95 / 65 这种假数字混进平均分和分数分布。
            val score = scoreRaw
            // 缓考 / 待定 / 空文案：教务还没出分，既不算通过也不算挂科（pending）。
            val pending = scoreRaw == null && mapped == null

            // 负数 / 缺失都当「教务没给官方绩点」。
            val officialGpa = first(item, "jd").toDoubleOrNull()?.takeIf { it >= 0 }
            // 教务没给绩点时本机按分数折算（60 分起每 10 分 1 个绩点），等级制用对照表。
            // 这两种都算「估算」，要逐条标出来：汇总卡上的加权绩点会用到它们。
            val gpa = when {
                pending -> 0.0
                officialGpa != null -> officialGpa
                mapped != null -> mapped.gpa
                score != null -> scoreToGpa(score)
                else -> 0.0
            }
            val passed = when {
                pending -> false
                officialGpa != null -> officialGpa > 0 || (score ?: 0.0) >= 60
                mapped != null -> mapped.passed
                else -> (score ?: 0.0) >= 60
            }

            val academicYear = academicYearOf(item)
            val semester = semesterOf(item)
            val termKey = "$academicYear 第${semester}学期"
            val examNature = first(item, "ksxz", "ksxzmc").ifBlank { "正常考试" }

            // 课程号为空时必须回退课名：否则同一学期、同考试性质、同分数文字
            // （比如很多门「通过 / 优秀」）的课会被去重成一条。
            val dedup = "${courseCode.ifBlank { courseName }}|$termKey|$examNature|$scoreText"
            if (!seen.add(dedup)) continue

            val jxbId = first(item, "jxb_id")
            // id 不绑行号：同一条成绩在列表里换位置（排序变化）时，已缓存的分项明细仍能按 id 对上；
            // 缺 jxb_id 的老格式才退回行号。后缀带上性质与分数文字，避免同教学班多行相撞。
            val idKey = jxbId.ifBlank { "row-$i-${courseCode.ifBlank { courseName }}" }
            grades += Grade(
                id = "grade-$idKey-$termKey-$examNature-$scoreText",
                courseName = courseName,
                courseCode = courseCode,
                termKey = termKey,
                termOrder = termOrderOf(academicYear, semester),
                credit = credit,
                scoreText = scoreText.ifBlank { "-" },
                score = score,
                gpa = gpa,
                category = first(item, "kcxzmc", "kclbmc").ifBlank { "普通课程" },
                examNature = examNature,
                teacher = first(item, "jsxm"),
                passed = passed,
                gpaEstimated = !pending && officialGpa == null && (mapped != null || score != null),
                scoreEstimated = false,
                pending = pending,
                jxbId = jxbId,
                xhId = first(item, "xh_id"),
                rawXnm = first(item, "xnm"),
                rawXqm = first(item, "xqm"),
            )
        }
        return grades.sortedWith(
            compareByDescending<Grade> { it.termOrder }.thenByDescending { it.credit },
        )
    }

    /**
     * 抓一门课的成绩分项（平时 / 期末 …）。
     *
     * [Grade.jxbId] 是正方认课的唯一键，为空就别发请求——拿课名去查同名课或查不到，
     * 结果不可信。参数照页面 `ckCjxqLink` 原样带 `jxb_id/xnm/xqm/xh_id/kcmc`。
     *
     * 两个明细路径只取第一份能解析出内容的。区分两种「空」：
     * - 教务真的返回了页面 / JSON 但没有分项行 → 返回空列表（页面显示「教务没有给出分项明细」）；
     * - 两个路径都抛异常（断网 / 超时 / 5xx）→ 抛出最后一个异常，
     *   不能让页面把「这次没拿到」说成「教务没给」，并允许用户重试。
     */
    fun fetchGradeSubScores(session: JwNativeSession, grade: Grade): List<GradeSubScore> {
        if (grade.jxbId.isBlank()) return emptyList()
        val body = form(
            "jxb_id" to grade.jxbId,
            "xnm" to grade.rawXnm,
            "xqm" to grade.rawXqm,
            "xh_id" to grade.xhId,
            "kcmc" to grade.courseName,
        )
        var lastError: Exception? = null
        var gotResponse = false
        GRADE_DETAIL_PATHS.forEach { path ->
            val text = try {
                session.postApi(path, body)
            } catch (e: JwSessionExpiredException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                return@forEach
            }
            if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
                throw JwSessionExpiredException("登录已过期，请重新登录")
            }
            gotResponse = true
            val parsed = parseGradeSubScores(text)
            if (parsed.isNotEmpty()) return parsed
        }
        val last = lastError
        if (!gotResponse && last != null) {
            throw IOException(last.message ?: "获取分项成绩失败", last)
        }
        return emptyList()
    }

    /**
     * 解析成绩分项：正方有的版本回 JSON，有的回一张 `<table id="subtab">` 表格。
     *
     * 权重与分数都留教务原文，缺的那项写 `-`——不替教务猜占比，猜出来的数对不上
     * 教务处那份。口径照参考实现 `gradeParser.ts` 的 `parseZfGradeSubScoresResponse`。
     */
    fun parseGradeSubScores(raw: String): List<GradeSubScore> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val fromJson = runCatching {
                parseGradeSubScoresJson(JSONTokener(trimmed).nextValue())
            }.getOrNull()
            if (!fromJson.isNullOrEmpty()) return fromJson
        }
        return parseGradeSubScoresHtml(trimmed)
    }

    private fun parseGradeSubScoresJson(root: Any?): List<GradeSubScore> {
        val list = when (root) {
            is JSONArray -> root
            is JSONObject -> when {
                root.has("items") -> root.optJSONArray("items") ?: JSONArray()
                root.has("rows") -> root.optJSONArray("rows") ?: JSONArray()
                root.has("data") -> root.optJSONArray("data") ?: JSONArray()
                else -> JSONArray()
            }
            else -> return emptyList()
        }
        val out = mutableListOf<GradeSubScore>()
        val seen = HashSet<String>()
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val rawName = first(item, "xmblmc", "cjfx", "xmbmc", "fxmc", "name")
            if (rawName.isBlank()) continue
            var weight = first(item, "xmbl", "bl", "qz", "weight")
            val inline = SUBSCORE_INLINE_RE.find(rawName)
            val name = inline?.groupValues?.get(1)?.trim()?.ifBlank { rawName } ?: rawName
            if (weight.isBlank() && inline != null) weight = inline.groupValues[2]
            if (weight.isNotBlank() && !weight.contains('%')) weight = "$weight%"
            if (SKIP_SUBSCORE_RE.containsMatchIn(name)) continue
            val score = first(item, "xmcj", "cj", "score", "fxcj")
            if (!seen.add("$name|$weight|$score")) continue
            out += GradeSubScore(name, weight.ifBlank { "-" }, score.ifBlank { "-" })
        }
        return out
    }

    private fun parseGradeSubScoresHtml(html: String): List<GradeSubScore> {
        val out = mutableListOf<GradeSubScore>()
        val seen = HashSet<String>()
        SUBSCORE_ROW_RE.findAll(html).forEach { row ->
            val cells = SUBSCORE_CELL_RE.findAll(row.value)
                .map { stripHtmlTags(it.groupValues[1]) }
                .toList()
            if (cells.size < 2) return@forEach
            val name: String
            var weight: String
            val score: String
            if (cells.size == 2) {
                val left = cells[0].replace(SUBSCORE_BRACKET_RE, "").trim()
                val inline = SUBSCORE_INLINE_RE.find(left)
                if (inline != null) {
                    name = inline.groupValues[1].trim()
                    weight = inline.groupValues[2]
                } else {
                    name = left
                    weight = ""
                }
                score = cells[1]
            } else {
                val last = cells.lastIndex
                score = cells[last]
                val secondLast = cells[last - 1]
                val thirdLast = cells[last - 2]
                if (SUBSCORE_WEIGHT_RE.matches(secondLast)) {
                    name = thirdLast
                    weight = secondLast
                } else {
                    val inline = SUBSCORE_INLINE_RE.find(secondLast)
                    if (inline != null) {
                        name = inline.groupValues[1].trim()
                        weight = inline.groupValues[2]
                    } else {
                        name = secondLast
                        weight = ""
                    }
                }
            }
            if (name.isBlank() || SKIP_SUBSCORE_RE.containsMatchIn(name)) return@forEach
            if (weight.isNotBlank() && !weight.contains('%')) weight = "$weight%"
            if (!seen.add("$name|$weight|$score")) return@forEach
            out += GradeSubScore(name, weight.ifBlank { "-" }, score.ifBlank { "-" })
        }
        return out
    }

    private fun stripHtmlTags(raw: String): String = raw
        .replace(HTML_TAG_RE, " ")
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace(WHITESPACE_RE, " ")
        .trim()

    /** 「2024-2025 第1学期」这种展示名里的学年；教务给 `xnmmc` 时直接用它。 */
    private fun academicYearOf(item: JSONObject): String {
        val name = first(item, "xnmmc")
        if (name.contains('-')) return name
        val year = first(item, "xnm").toIntOrNull()
        return if (year != null && year > 2000) "$year-${year + 1}" else name.ifBlank { "当前学年" }
    }

    /** 学期序号 1/2/3：`xqmmc` 是「第几学期」，`xqm` 是正方内部码（3/12/16）。 */
    private fun semesterOf(item: JSONObject): String {
        val name = first(item, "xqmmc")
        if (name == "1" || name == "2" || name == "3") return name
        return when (first(item, "xqm")) {
            "3" -> "1"
            "12" -> "2"
            "16" -> "3"
            else -> name.ifBlank { "1" }
        }
    }

    /** 排序值：学年起始年 × 10 + 第几学期，越大越新。 */
    private fun termOrderOf(academicYear: String, semester: String): Int {
        val start = academicYear.take(4).toIntOrNull() ?: 0
        val term = semester.toIntOrNull() ?: 0
        return start * 10 + term
    }

    /** 60 分以下 0 绩点，100 分满绩 5.0，中间线性。 */
    private fun scoreToGpa(score: Double): Double {
        if (score < 60) return 0.0
        if (score >= 100) return 5.0
        return Math.round((score - 50) / 10 * 100) / 100.0
    }

    private class TextScore(val gpa: Double, val passed: Boolean)

    /**
     * 等级制成绩的折算表：只用来补 `passed` 与估算 `gpa`，**不再折算数值分**。
     * 「缓考」不在表里——它属于未出分（pending），既不算通过也不算挂科。
     */
    private val TEXT_SCORES: Map<String, TextScore> = mapOf(
        "优秀" to TextScore(4.5, true),
        "优" to TextScore(4.5, true),
        "良好" to TextScore(3.5, true),
        "良" to TextScore(3.5, true),
        "中等" to TextScore(2.5, true),
        "中" to TextScore(2.5, true),
        "及格" to TextScore(1.5, true),
        "合格" to TextScore(3.0, true),
        "通过" to TextScore(3.0, true),
        "免修" to TextScore(3.5, true),
        "不及格" to TextScore(0.0, false),
        "不合格" to TextScore(0.0, false),
        "未通过" to TextScore(0.0, false),
        "缺考" to TextScore(0.0, false),
    )

    // ---------------------------------------------------------------- 工具

    private val DATE_RE = Regex("""(\d{4})([-/.])(\d{1,2})\2(\d{1,2})""")

    private val TIME_RE = Regex(
        """(\d{1,2}):(\d{2})(?::\d{2})?\s*[-~至]\s*(\d{1,2}):(\d{2})(?::\d{2})?""",
    )

    // 成绩分项：正方表格里常见「【平时(30%)】 / 92」或「平时成绩 / 30% / 92」两种排布。
    private val SUBSCORE_ROW_RE = Regex("""<tr[\s\S]*?</tr>""", RegexOption.IGNORE_CASE)
    private val SUBSCORE_CELL_RE = Regex("""<t[dh][^>]*>([\s\S]*?)</t[dh]>""", RegexOption.IGNORE_CASE)
    private val SUBSCORE_INLINE_RE = Regex("""^(.+?)\s*[（(]\s*([0-9.]+%?)\s*[）)]$""")
    private val SUBSCORE_WEIGHT_RE = Regex("""^\d+(?:\.\d+)?%?$""")
    private val SUBSCORE_BRACKET_RE = Regex("""[【】\[\]]""")
    private val SKIP_SUBSCORE_RE = Regex("""成绩分项|分项名称|课程名称|学号|姓名""")
    private val HTML_TAG_RE = Regex("""<[^>]+>""")
    private val WHITESPACE_RE = Regex("""\s+""")

    /**
     * 正方这两个接口在 `items` / `rows` 里返回列表，个别版本直接给数组。
     *
     * 解析不出来时必须抛错，不能返回空列表：调用方是「整表覆盖」落库，
     * 空列表会被当成「教务说没有考试 / 成绩」，把本地缓存清光。
     */
    private fun rows(json: String): JSONArray {
        val root = runCatching { JSONTokener(json).nextValue() }.getOrNull()
            ?: throw IOException("教务返回的数据解析失败")
        return when (root) {
            is JSONArray -> root
            is JSONObject -> when {
                root.has("items") -> root.optJSONArray("items") ?: JSONArray()
                root.has("rows") -> root.optJSONArray("rows") ?: JSONArray()
                else -> throw IOException("教务返回的数据缺少 items/rows")
            }
            else -> throw IOException("教务返回的数据格式异常")
        }
    }

    private fun first(item: JSONObject, vararg keys: String): String {
        keys.forEach { key ->
            if (!item.has(key)) return@forEach
            val text = item.optString(key).trim()
            if (text.isNotEmpty() && text != "null") return text
        }
        return ""
    }

    private fun form(vararg fields: Pair<String, String>): String =
        fields.joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }

    /**
     * 只认「带 items/rows 的 JSON 对象」或「JSON 数组」。
     *
     * 单纯一个 JSON 对象不够：正方出错时也会回 `{"code":"1","msg":"系统繁忙"}`，
     * 把它当成成功会让后面的 `rows()` 抛错、却不继续试下一个候选路径。
     */
    private fun looksLikeJson(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val root = runCatching { JSONTokener(trimmed).nextValue() }.getOrNull() ?: return false
        return when (root) {
            is JSONArray -> true
            is JSONObject -> root.has("items") || root.has("rows")
            else -> false
        }
    }

    /**
     * 同一份表单依次打 [paths]，第一个**返回合法 JSON** 的才用。
     *
     * 只有「路径不对」（404 / 405）这类异常才换下一个；会话失效立即向上抛，
     * 不浪费后面的候选路径。这样某个版本路径返回 200 HTML 时不会把
     * 「页面不是 JSON」误当成「这个学期没有考试 / 成绩」。
     */
    private fun postAny(
        session: JwNativeSession,
        paths: List<String>,
        body: String,
        accepts: (String) -> Boolean,
    ): String {
        var last: Throwable? = null
        paths.forEach { path ->
            val text = try {
                session.postApi(path, body)
            } catch (e: JwSessionExpiredException) {
                // 会话失效要原样带上去，不能重新包装成普通 IOException——
                // 考试 / 成绩页靠这个类型决定要不要在提示上挂「去登录」按钮。
                throw e
            } catch (e: Exception) {
                last = e
                null
            }
            if (text == null) return@forEach
            if (session.isCasLoginPage(text) || text.contains("统一身份认证")) {
                throw JwSessionExpiredException("登录已过期，请重新登录")
            }
            if (accepts(text)) return text
            last = IOException("教务接口返回的数据格式不认识")
        }
        throw IOException(last?.message ?: "教务接口没有返回数据")
    }
}
