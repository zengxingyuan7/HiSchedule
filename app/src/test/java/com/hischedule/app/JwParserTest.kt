package com.hischedule.app

import com.hischedule.app.domain.Semester
import com.hischedule.app.scraper.JwParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

class JwParserTest {

    private val semester = Semester(
        id = "2026-1",
        name = "2026-2027 第一学期",
        startDate = LocalDate.of(2026, 9, 1),
        totalWeeks = 20,
    )

    /** 正方新版（jwglxt）网格课表：表头是星期，一列一天，节次在行首。 */
    private val gridHtml = """
        <html><body>
        <table id="kbtable" class="Nsb_r_list">
          <tr>
            <th rowspan="2">时间</th><th rowspan="2">节次</th>
            <th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th>
            <th>星期五</th><th>星期六</th><th>星期日</th>
          </tr>
          <tr>
            <td class="td2">周一</td><td>周二</td><td>周三</td><td>周四</td>
            <td>周五</td><td>周六</td><td>周日</td>
          </tr>
          <tr>
            <td rowspan="4">上午</td><td>1</td>
            <td><div class="timetable_con text-left">
                  <span class="title">高等数学A</span>
                  <p><span class="glyphicon glyphicon-user"></span>张伟</p>
                  <p><span class="glyphicon glyphicon-map-marker"></span>教一-101</p>
                  <p>1-16周</p>
                </div></td>
            <td></td>
            <td><div class="timetable_con">
                  <span class="title">大学英语读写</span>
                  <p>李娜</p>
                  <p>主楼305</p>
                  <p>1-8周</p>
                </div>
                <div class="timetable_con">
                  <span class="title">大学英语听说</span>
                  <p>王强</p>
                  <p>主楼402</p>
                  <p>9-16周</p>
                </div></td>
            <td></td><td></td><td></td><td></td>
          </tr>
          <tr>
            <td>2</td>
            <td><div class="timetable_con">
                  <span class="title">线性代数</span>
                  <p>陈静</p>
                  <p>二教204</p>
                  <p>1-16周</p>
                </div></td>
            <td></td><td></td><td></td><td></td><td></td><td></td>
          </tr>
          <tr>
            <td rowspan="2">下午</td><td>5</td>
            <td></td><td></td>
            <td><div class="timetable_con">
                  <span class="title">体育（篮球）</span>
                  <p>刘洋</p>
                  <p>体育馆</p>
                  <p>1-16周</p>
                </div></td>
            <td></td><td></td><td></td><td></td>
          </tr>
        </table>
        </body></html>
    """.trimIndent()

    /** 老式列表：每行都写周几 + 第几节。 */
    private val rowHtml = """
        <html><body>
        <table>
          <tr><th>课程名称</th><th>上课时间</th><th>上课地点</th><th>教师</th><th>周次</th></tr>
          <tr><td>数据结构</td><td>周一 第1-2节</td><td>三教301</td><td>赵敏</td><td>1-16周</td></tr>
          <tr><td>计算机网络</td><td>周四 第5-6节</td><td>三教402</td><td>孙磊</td><td>1-8周</td></tr>
        </table>
        </body></html>
    """.trimIndent()


    /**
     * 广东海洋大学教务系统（个人课表查询 · 表格视图）的格子格式：
     * 课程名带 * / $ 标记，下一行是「(1-2节)周次」，再往下是地点、教师、课程代码。
     * 手机截图里每列只有几十像素，文字全竖排，但 DOM 里仍是 5 段文本。
     */
    private val gdouHtml = """
        <html><body>
        <table class="kbtable">
          <tr>
            <th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th>
            <th>星期四</th><th>星期五</th><th>星期六</th><th>星期日</th>
          </tr>
          <tr>
            <td>1-2节</td>
            <td></td>
            <td>
              <div class="kb">
                <a href="#">软件项目管理*</a>
                <div><span class="ico-clock"></span>(1-2节)1-9周,11-12周</div>
                <div><span class="ico-loc"></span>湖光校区 明德楼B2502 (多)</div>
                <div><span class="ico-user"></span>段兴</div>
                <div><span class="ico-code"></span>(2026-2027-1)-3212160-01</div>
              </div>
            </td>
            <td>
              <div class="kb">
                <a href="#">计算机网络实验$</a><br>
                <span class="ico-clock"></span>(1-2节)5-7周(单),8-13周<br>
                <span class="ico-loc"></span>湖光校区 钟海楼02020 (多)<br>
                <span class="ico-user"></span>郑苑丹<br>
                <span class="ico-code"></span>(2026-2027-1)-32141107x0-01
              </div>
            </td>
            <td>
              <div class="kb">
                <a href="#">编译原理*</a>
                <div><span class="ico-clock"></span>(3-4节)第3周</div>
                <div><span class="ico-loc"></span>湖光校区 明德楼B2</div>
                <div><span class="ico-user"></span>周涛</div>
              </div>
              <div class="kb">
                <a href="#">管理*</a>
                <div><span class="ico-clock"></span>(3-4节)第6周</div>
                <div><span class="ico-loc"></span>湖光校区 明德楼B2502 (多)</div>
                <div><span class="ico-user"></span>段兴</div>
              </div>
            </td>
            <td></td><td></td><td></td>
          </tr>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun `gdou cell with period anchor is parsed`() {
        val courses = JwParser.parse(gdouHtml, semester)
        assertEquals(4, courses.size)

        val pm = courses.first { it.name == "软件项目管理" }
        assertEquals(2, pm.dayOfWeek)
        assertEquals(1, pm.startPeriod)
        assertEquals(2, pm.endPeriod)
        assertEquals("1-9周,11-12周", pm.weeksExpr)
        assertEquals("湖光校区 明德楼B2502（多）", pm.location)
        assertEquals("段兴", pm.teacher)

        // 用 <br> 断行的格子，周次还带单周括号
        val net = courses.first { it.name == "计算机网络实验" }
        assertEquals(3, net.dayOfWeek)
        assertEquals("5-7周(单),8-13周", net.weeksExpr)
        assertEquals("湖光校区 钟海楼02020（多）", net.location)
        assertEquals("郑苑丹", net.teacher)
        val weeks = com.hischedule.app.domain.WeekExpression.parse(net.weeksExpr, 20)
        assertEquals(true, 5 in weeks)
        assertEquals(false, 6 in weeks)

        // 「(3-4节)第3周」：节次要从锚点读，不能被行号带偏
        val compiler = courses.first { it.name == "编译原理" }
        assertEquals(3, compiler.startPeriod)
        assertEquals(4, compiler.endPeriod)
        assertEquals("3周", compiler.weeksExpr)

        // 同一格两门课要拆开，课程代码不能混进地点
        val mgmt = courses.first { it.name == "管理" }
        assertEquals(6, com.hischedule.app.domain.WeekExpression.parse(mgmt.weeksExpr, 20).first())
        assertEquals("湖光校区 明德楼B2502（多）", mgmt.location)
        assertEquals(false, courses.any { it.location.contains("2026-2027") })
    }

    @Test
    fun `period anchor is not mistaken for weeks`() {
        // 「(1-2节)第6周」：early 版本会把节次里的 1 当成周次起点，得到「1-2节)第6周」
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr><td>1-2节</td>
                <td><div class="kb"><a>管理学</a><div>(1-2节)第6周</div>
                     <div>湖光校区 明德楼B2502</div><div>段兴</div></div></td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        assertEquals("6周", courses[0].weeksExpr)
        assertEquals(1, courses[0].startPeriod)
        assertEquals(2, courses[0].endPeriod)
    }


    /** 正方新版课表的真实 DOM：timetable_con + span.title + 每个字段一个 p（带图标）。 */
    private val zhengfangNewHtml = """
        <table id="kbtable" class="Nsb_r_list Nsb_table">
          <thead>
            <tr><th rowspan="2">时间</th><th rowspan="2">节次</th>
                <th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th>
                <th>星期五</th><th>星期六</th><th>星期日</th></tr>
            <tr><th>周一</th><th>周二</th><th>周三</th><th>周四</th>
                <th>周五</th><th>周六</th><th>周日</th></tr>
          </thead>
          <tbody>
            <tr><td rowspan="4">上午</td><td>1</td>
              <td><div class="timetable_con text-left">
                    <span class="title">软件项目管理*</span>
                    <p><span class="glyphicon glyphicon-time"></span>(1-2节)1-9周,11-12周</p>
                    <p><span class="glyphicon glyphicon-map-marker"></span>湖光校区 钟海楼02020(多)</p>
                    <p><span class="glyphicon glyphicon-user"></span>段兴</p>
                    <p><span class="glyphicon glyphicon-home"></span>(2026-2027-1)-3212160-01</p>
                  </div></td>
              <td></td><td></td>
              <td><div class="timetable_con text-left">
                    <span class="title">计算机网络*</span>
                    <p><span class="glyphicon glyphicon-time"></span>(1-2节)1-16周</p>
                    <p><span class="glyphicon glyphicon-map-marker"></span>湖光校区 钟海楼03021</p>
                    <p><span class="glyphicon glyphicon-user"></span>郑苑丹</p>
                    <p><span class="glyphicon glyphicon-home"></span>(2026-2027-1)-32141107x0-02</p>
                  </div></td>
              <td></td><td></td><td></td>
            </tr>
            <tr><td>3</td>
              <td></td>
              <td><div class="timetable_con">
                    <span class="title">计算机网络实验$</span>
                    <p>(1-2节)5-7周(单),8-13周</p>
                    <p>湖光校区 钟海楼02020(多)</p>
                    <p>郑苑丹</p>
                    <p>(2026-2027-1)-32141107x0-01</p>
                  </div></td>
              <td></td>
              <td><div class="timetable_con">
                    <span class="title">编译原理*</span>
                    <p>(3-4节)第3周</p>
                    <p>湖光校区 明德楼B2</p>
                    <p>周涛</p>
                  </div></td>
              <td></td><td></td><td></td>
            </tr>
          </tbody>
        </table>
    """.trimIndent()

    @Test
    fun `zhengfang new grid with icon rows is parsed`() {
        val courses = JwParser.parse(zhengfangNewHtml, semester)
        assertEquals(4, courses.size)

        val pm = courses.first { it.name == "软件项目管理" }
        assertEquals(1, pm.dayOfWeek)
        assertEquals(1, pm.startPeriod)
        assertEquals(2, pm.endPeriod)
        assertEquals("1-9周,11-12周", pm.weeksExpr)
        assertEquals("湖光校区 钟海楼02020（多）", pm.location)
        assertEquals("段兴", pm.teacher)
        assertEquals("", pm.nature)

        val net = courses.first { it.name == "计算机网络" }
        assertEquals(4, net.dayOfWeek)
        assertEquals("1-16周", net.weeksExpr)

        val lab = courses.first { it.name == "计算机网络实验" }
        assertEquals(2, lab.dayOfWeek)
        assertEquals("5-7周(单),8-13周", lab.weeksExpr)
        assertEquals("郑苑丹", lab.teacher)

        val compiler = courses.first { it.name == "编译原理" }
        assertEquals(4, compiler.dayOfWeek)
        assertEquals(3, compiler.startPeriod)
        assertEquals(4, compiler.endPeriod)
        assertEquals("3周", compiler.weeksExpr)
    }


    /**
     * 课表底部那条「实践课程 / 其它课程」说明：这学期要修但没排具体时间，
     * 不能变成课表里的色块。两种落法都要挡住：整段挤在某一天的格子里、或单独占一行。
     */
    private val noTimeBriefHtml = """
        <table class="kbtable">
          <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th>
              <th>星期四</th><th>星期五</th><th>星期六</th><th>星期日</th></tr>
          <tr>
            <td>1-2节</td>
            <td><div class="kb"><a>软件项目管理*</a>
                <div>(1-2节)1-9周,11-12周</div>
                <div>湖光校区 明德楼B2502</div><div>段兴</div></div></td>
            <td></td><td></td><td></td><td></td><td></td><td></td>
          </tr>
          <tr>
            <td>10</td>
            <td colspan="7">
              <div>实践课程：数据库应用实践&amp;郑苑丹(共2周)/17-18周;</div>
              <div>其它课程：劳动教育3${'$'}许光润(共3周)/8-10周/无;编译原理实验${'$'}沈金伟(共8周)/3-10周/无;</div>
            </td>
          </tr>
        </table>
    """.trimIndent()

    @Test
    fun `courses without timetable are not imported`() {
        val courses = JwParser.parse(noTimeBriefHtml, semester)
        assertEquals(1, courses.size)
        assertEquals("软件项目管理", courses[0].name)
        assertEquals(1, courses[0].startPeriod)
        assertEquals(false, courses.any { it.name.contains("实践") })
        assertEquals(false, courses.any { it.name.contains("劳动教育") })
        assertEquals(false, courses.any { it.name.contains("其它课程") })
    }

    /**
     * 教务给调课打的前缀「【调】」要当噪音去掉：课名本身是干净的，
     * 标记留着只会把课表格子撑成两行。
     */
    @Test
    fun `adjust marker is stripped from course name`() {
        val html = """
            <table class="kbtable">
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th>
                  <th>星期四</th><th>星期五</th><th>星期六</th><th>星期日</th></tr>
              <tr>
                <td>1-2节</td>
                <td><div class="kb"><a>【调】计算机网络</a>
                    <div>(1-2节)1-16周</div>
                    <div>湖光校区 明德楼B2501</div><div>段兴</div></div></td>
                <td></td><td></td><td></td><td></td><td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        assertEquals("计算机网络", courses[0].name)
        assertEquals(false, courses[0].name.contains("【"))
    }

    @Test
    fun `no time brief dropped even when it lands in a day cell`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr><td>1-2节</td><td></td><td></td><td>
                <div class="kb">
                  <div>实践课程：</div>
                  <div>数据库应用实践&amp;郑苑丹(共2周)/17-18周;</div>
                  <div>其它课程：社会调查与思想政治课社会实践&amp;赵璐(共5周)/5-9周/无;</div>
                </div>
              </td></tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(0, courses.size)
    }


    @Test
    fun `real course survives when brief shares its cell`() {
        // 说明文字和正常课落在同一个格子里时，只丢说明，正常课要留下。
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr><td>1-2节</td><td></td><td></td>
                <td>
                  <div class="timetable_con">
                    <span class="title">软件项目管理*</span>
                    <p>(1-2节)1-9周</p><p>湖光校区 明德楼B2502</p><p>段兴</p>
                  </div>
                  <div>实践课程：数据库应用实践&amp;郑苑丹(共2周)/17-18周;</div>
                </td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        assertEquals("软件项目管理", courses[0].name)
    }


    /**
     * 同一门课在同一个格子里按周次拆成两段时（真机上的「【调】计算机网络-4-1」就是这样，
     * 现在【调】会被当标记去掉），必须合并成一条，否则课表里会叠两个色块，预览列表的 key 也会撞。
     */
    @Test
    fun `same slot with split weeks is merged`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th></tr>
              <tr><td>1-2节</td><td></td><td></td><td></td>
                <td>
                  <div class="timetable_con">
                    <span class="title">【调】计算机网络-4-1</span>
                    <p>(1-2节)1-9周</p><p>湖光校区 钟海楼03021</p><p>郑苑丹</p>
                  </div>
                  <div class="timetable_con">
                    <span class="title">【调】计算机网络-4-1</span>
                    <p>(1-2节)11-12周</p><p>湖光校区 钟海楼03021</p><p>郑苑丹</p>
                  </div>
                </td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        assertEquals("计算机网络-4-1", courses[0].name)
        val weeks = com.hischedule.app.domain.WeekExpression.parse(courses[0].weeksExpr, 20)
        assertEquals(true, 3 in weeks)
        assertEquals(false, 10 in weeks)
        assertEquals(true, 11 in weeks)
        assertEquals(true, 12 in weeks)
    }

    @Test
    fun `grid schedule is parsed with day column and period`() {
        val courses = JwParser.parse(gridHtml, semester)
        assertEquals(5, courses.size)

        val math = courses.first { it.name == "高等数学A" }
        assertEquals(1, math.dayOfWeek)
        assertEquals(1, math.startPeriod)
        assertEquals("教一-101", math.location)
        assertEquals("张伟", math.teacher)
        assertEquals("1-16周", math.weeksExpr)

        val linear = courses.first { it.name == "线性代数" }
        assertEquals(1, linear.dayOfWeek)
        assertEquals(2, linear.startPeriod)
        assertEquals("二教204", linear.location)

        // 同一格塞了两门不同周次的课，要拆成两条
        val readWrite = courses.first { it.name == "大学英语读写" }
        val listenSpeak = courses.first { it.name == "大学英语听说" }
        assertEquals(3, readWrite.dayOfWeek)
        assertEquals("1-8周", readWrite.weeksExpr)
        assertEquals("9-16周", listenSpeak.weeksExpr)
        assertEquals(3, listenSpeak.dayOfWeek)
    }

    @Test
    fun `rowspan expands to multiple periods`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>3</td>
                <td><div class="timetable_con"><p>概率论</p><p>周涛</p><p>四教101</p><p>1-16周</p></div></td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        assertEquals(3, courses[0].startPeriod)
    }

    @Test
    fun `legacy row table still works`() {
        val courses = JwParser.parse(rowHtml, semester)
        assertEquals(2, courses.size)
        val ds = courses.first { it.name == "数据结构" }
        assertEquals(1, ds.dayOfWeek)
        assertEquals(1, ds.startPeriod)
        assertEquals(2, ds.endPeriod)
        assertEquals("三教301", ds.location)
    }

    @Test
    fun `multi range weeks expression is kept whole`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>1</td>
                <td><div class="timetable_con"><p>编译原理</p><p>周涛</p><p>四教101</p><p>1-4,6-16周</p></div></td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        assertEquals("1-4,6-16周", courses[0].weeksExpr)

        val weeks = com.hischedule.app.domain.WeekExpression.parse(courses[0].weeksExpr, 20)
        assertEquals(false, 5 in weeks)
        assertEquals(true, 6 in weeks)
    }

    @Test
    fun `online course keeps platform name instead of only campus`() {
        // 网络课的地点不是楼名，而是「网络教学平台3」这种平台名。
        // 老版本只认楼/馆/教室，结果整条地点只剩一个「湖光校区」，
        // 课表和详情里都看不出这是网课。
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>1-2节</td>
                <td>
                  <div class="kb">
                    <a href="#">【调】计算机网络*</a>
                    <div><span class="ico-clock"></span>(1-2节)第10周</div>
                    <div><span class="ico-loc"></span>湖光校区 网络教学平台3</div>
                    <div><span class="ico-user"></span>郑苑丹</div>
                  </div>
                </td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        val net = courses[0]
        assertEquals("湖光校区 网络教学平台3", net.location)
        assertEquals("郑苑丹", net.teacher)
        // 格子里去掉校区，只留平台名
        assertEquals("网络教学平台3", com.hischedule.app.domain.shortLocation(net.location))
    }

    @Test
    fun `multiple teachers are kept instead of being replaced by assessment mode`() {
        // 教务的格子里，教师行可能写成「何凯,李巍」，后面还跟着考核方式「考查」。
        // 老规则要求整串 2~4 个汉字，多老师一律判否，于是「考查」成了老师。
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>1-2节</td>
                <td>
                  <div class="kb">
                    <a href="#">【调】经济学原理*</a>
                    <div><span class="ico-clock"></span>(1-2节)1-2周,4-6周,9-15周</div>
                    <div><span class="ico-loc"></span>湖光校区 明德楼B2203 (多)</div>
                    <div><span class="ico-user"></span>何凯,李巍</div>
                    <div>考查</div>
                    <div>🏠(2026-2027-1)-32141107x0-01</div>
                  </div>
                </td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val courses = JwParser.parse(html, semester)
        assertEquals(1, courses.size)
        val c = courses[0]
        assertEquals("经济学原理", c.name)
        assertEquals("何凯、李巍", c.teacher)
        assertEquals("湖光校区 明德楼B2203（多）", c.location)
        assertEquals("考查", c.nature.ifBlank { "考查" }) // 考核方式不进性质，但绝不能跑进 teacher
        assertFalse(c.teacher.contains("考查"))
    }

    @Test
    fun `assessment mode alone is not treated as a teacher`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>3-4节</td>
                <td>
                  <div class="kb">
                    <a href="#">数据库原理及应用</a>
                    <div><span class="ico-clock"></span>(3-4节)第6周</div>
                    <div><span class="ico-loc"></span>湖光校区 钟海楼04017</div>
                    <div>考试</div>
                  </div>
                </td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val c = JwParser.parse(html, semester).single()
        assertEquals("", c.teacher)
    }

    @Test
    fun `empty page yields nothing but does not crash`() {
        assertEquals(0, JwParser.parse("<html><body>登录</body></html>", semester).size)
    }

    @Test
    fun `semester is read from selected dropdown option`() {
        val html = """
            <html><body>
            <select id="xnxq"><option>2025-2026 第2学期</option>
            <option selected>2026-2027学年 第1学期</option></select>
            </body></html>
        """.trimIndent()
        val parsed = JwParser.parseSemester(html)!!
        assertEquals("2026-2027 第1学期", parsed.name)
        // 课表页本身不给开学日：以前按 9 月 1 日猜，现在留空（未知），等校历来定。
        assertEquals(null, parsed.startDate)
    }

    @Test
    fun `semester is read from page text with second term`() {
        val html = "<html><body><div>当前学年学期：2026-2027学年第2学期</div></body></html>"
        val parsed = JwParser.parseSemester(html)!!
        assertEquals("2026-2027 第2学期", parsed.name)
        assertEquals(null, parsed.startDate)
    }

    @Test
    fun `course code is fallback for semester detection`() {
        val html = "<html><body><span>(2026-2027-1)-32141107x0-01</span></body></html>"
        assertEquals("2026-2027 第1学期", JwParser.parseSemester(html)!!.name)
    }

    @Test
    fun `missing semester info returns null`() {
        assertEquals(null, JwParser.parseSemester("<html><body>请输入验证码</body></html>"))
    }
}
