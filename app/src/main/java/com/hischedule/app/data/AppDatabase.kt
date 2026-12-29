package com.hischedule.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "semesters", primaryKeys = ["id"])
data class SemesterEntity(
    val id: String,
    val name: String,
    val startDate: String,
    val totalWeeks: Int,
    /**
     * 教务侧的 `"xnm-xqm"`（如 `"2025-12"`），从教务同步来的学期才有。
     *
     * 有了它，「这个学期是不是同一个」就不必再靠学期名的正则去猜，也不会因为教务
     * 改了学期文案而重复建学期。
     */
    val jwTermKey: String? = null,
)

@Entity(
    tableName = "courses",
    foreignKeys = [ForeignKey(
        entity = SemesterEntity::class,
        parentColumns = ["id"],
        childColumns = ["semesterId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("semesterId"), Index(value = ["semesterId", "dayOfWeek", "startPeriod"])],
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val semesterId: String,
    val name: String,
    val teacher: String,
    val location: String,
    /** 历史列：校区已并入 location，新数据一律写空；删列要升版本，暂留。 */
    val campus: String,
    val nature: String,
    val colorArgb: Int,
    val weeksExpr: String,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val note: String,
    /**
     * 课程来源（`CourseOrigin.code`）。老库升级后一律是 `manual`：
     * 只有之后从教务同步进来的行才标 `jw`，那部分才允许在下次同步时被自动移除。
     */
    val origin: String = "manual",
)

/**
 * 一场考试（教务「考试安排」抓下来的缓存）。
 *
 * 不挂学期外键：考试可能排在一个 App 里还没有课表的学期上，绑外键会让那条记录存不进来。
 * 归属只记教务的学期名 [termKey] 与排序值 [termOrder]——和 [GradeEntity] 同一套写法，
 * 页面按「学年 / 学期」切换，一次刷新就能覆盖历年。
 */
@Entity(tableName = "exams", primaryKeys = ["id"])
data class ExamEntity(
    val id: String,
    val courseName: String,
    val courseCode: String,
    val examType: String,
    /** ISO 日期（`2026-06-18`），解析不出来时是空串。 */
    val date: String,
    val startTime: String,
    val endTime: String,
    val rawTime: String,
    val location: String,
    val seat: String,
    val campus: String,
    val invigilator: String,
    /** 考试方式原文（接口 `ksfs`：闭卷 / 开卷…），原样显示。 */
    val examMode: String = "",
    /** 考试名称原文（接口 `ksmc`，可能是整串学院安排考试名称），原样显示。 */
    val examName: String = "",
    /** 教务的学期展示名：「2026-2027 第1学期」。v14 之前的旧缓存按课表 id 归属，迁移时整表清掉。 */
    val termKey: String = "",
    /** 排序值：学年 × 10 + 第几学期，越大越新。 */
    val termOrder: Int = 0,
)

/**
 * 一条成绩（教务「学生成绩」抓下来的缓存）。
 *
 * 同样不挂学期外键：成绩跨很多个学期，其中大部分在 App 里根本没有课表。
 * 学期只按教务给的展示名 + 排序值存下来（`termKey` / `termOrder`）。
 */
@Entity(tableName = "grades", primaryKeys = ["id"])
data class GradeEntity(
    val id: String,
    val courseName: String,
    val courseCode: String,
    val termKey: String,
    val termOrder: Int,
    val credit: Double,
    val scoreText: String,
    /** 等级制（优秀 / 及格）没有数值分时为 null。 */
    val score: Double?,
    val gpa: Double,
    val category: String,
    val examNature: String,
    val teacher: String,
    val passed: Boolean,
    /** 绩点是本机折算的（教务没给官方 `jd`），界面要标「估算」。 */
    val gpaEstimated: Boolean = false,
    /** 历史字段：旧版等级制折算数值分时的标记，现在恒为 false，保留兼容旧库 / 旧备份。 */
    val scoreEstimated: Boolean = false,
    /** 教务还没出分（缓考 / 待定 / 空文案）：不参与通过、挂科、绩点与分数分布统计。 */
    val pending: Boolean = false,
    /** 教学班 id、学生 hash id、教务原始学年 / 学期码：查分项明细时原样回传，展示用不到。 */
    val jxbId: String = "",
    val xhId: String = "",
    val rawXnm: String = "",
    val rawXqm: String = "",
    /** 分项明细缓存，`GradeSubScore` 列表的 JSON 文本；空串表示还没抓过。 */
    val subScores: String = "",
)

/** 成绩行的分项缓存投影：整表刷新时按 id 找回旧的分项 JSON。 */
data class GradeSubScoreCache(
    val id: String,
    val subScores: String,
)

/** 一套作息时间表：节次序列化为 "节号|开始|结束;..."。 */
@Entity(tableName = "schedule_templates", primaryKeys = ["id"])
data class ScheduleTemplateEntity(
    val id: String,
    val name: String,
    val createdAt: String,
    val classMinutes: Int,
    val breakMinutes: Int,
    val groupSizes: String,
    val periods: String,
)

/** 每个学期下有多少门课，用于删除确认与卡片上的提示。 */
data class SemesterCourseCount(
    val semesterId: String,
    val count: Int,
)

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM semesters ORDER BY id DESC")
    fun semesters(): Flow<List<SemesterEntity>>

    // 一门课在库里是多行（每个上课时段一行），这里按课名去重数「门」。
    // 用 COUNT(*) 数出来的是「时段数」：12 门课排了 28 段，删除确认里就会说成 28 门课。
    @Query("SELECT semesterId, COUNT(DISTINCT name) AS count FROM courses GROUP BY semesterId")
    fun courseCounts(): Flow<List<SemesterCourseCount>>

    @Query("SELECT COUNT(*) FROM courses WHERE semesterId = :semesterId")
    suspend fun courseCount(semesterId: String): Int

    @Query("SELECT * FROM courses WHERE semesterId = :semesterId ORDER BY dayOfWeek, startPeriod")
    fun courses(semesterId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM schedule_templates ORDER BY createdAt DESC")
    fun templates(): Flow<List<ScheduleTemplateEntity>>

    @Query("SELECT * FROM exams")
    fun exams(): Flow<List<ExamEntity>>

    @Query("DELETE FROM exams")
    suspend fun clearExams()

    @Upsert
    suspend fun upsertExams(exams: List<ExamEntity>)

    /**
     * 整表覆盖：刷新一次就把历年的考试一起拿回来，所以「这一届的跟上一次一样」这条
     * 不再按学期判——直接清空重写，改期 / 换考场留下的旧行不会残留。
     *
     * 代价是某次刷新只成功了一部分学期时，没抓到的那些会一起消失；调用方按整体成败决定
     * 要不要落库（见 `ScheduleViewModel.refreshExams`：只要有一条请求抛错就整批不写）。
     */
    @Transaction
    suspend fun replaceExams(exams: List<ExamEntity>) {
        clearExams()
        upsertExams(exams)
    }

    @Query("SELECT * FROM grades")
    fun grades(): Flow<List<GradeEntity>>

    @Query("DELETE FROM grades")
    suspend fun clearGrades()

    @Upsert
    suspend fun upsertGrades(grades: List<GradeEntity>)

    /** 只读分项明细缓存：整表刷新成绩时用来按课程 id 保留旧缓存。 */
    @Query("SELECT id, subScores FROM grades WHERE subScores != ''")
    suspend fun gradeSubScoreCaches(): List<GradeSubScoreCache>

    @Transaction
    suspend fun replaceGrades(grades: List<GradeEntity>) {
        // 刷新成绩整表覆盖时保留已抓到的分项明细：分项不会随成绩刷新变，
        // 清掉会让正展开着的课程瞬间变成「教务没有给出分项明细」。
        val cached = gradeSubScoreCaches().associate { it.id to it.subScores }
        clearGrades()
        upsertGrades(
            grades.map { grade ->
                val kept = cached[grade.id]
                when {
                    grade.subScores.isNotEmpty() -> grade
                    !kept.isNullOrEmpty() -> grade.copy(subScores = kept)
                    else -> grade
                }
            },
        )
    }

    /** 只回写一行的分项明细缓存：点开课程行抓到后写回，不动成绩本身和汇总。 */
    @Query("UPDATE grades SET subScores = :subScores WHERE id = :id")
    suspend fun updateGradeSubScores(id: String, subScores: String)

    @Upsert
    suspend fun upsertTemplate(template: ScheduleTemplateEntity)

    @Query("DELETE FROM schedule_templates WHERE id = :id")
    suspend fun deleteTemplate(id: String)

    @Upsert
    suspend fun upsertSemester(semester: SemesterEntity)

    @Query("UPDATE semesters SET startDate = :date WHERE id = :id")
    suspend fun setSemesterStartDate(id: String, date: String)

    @Query("UPDATE semesters SET totalWeeks = :weeks WHERE id = :id")
    suspend fun setSemesterWeeks(id: String, weeks: Int)

    @Upsert
    suspend fun upsertCourses(courses: List<CourseEntity>)

    @Query("DELETE FROM courses WHERE semesterId = :semesterId")
    suspend fun clearCourses(semesterId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(course: CourseEntity): Long

    @Delete
    suspend fun deleteCourse(course: CourseEntity)

    @Delete
    suspend fun deleteCourses(courses: List<CourseEntity>)

    /** 非 Flow 的一次性读：事务里「先读后写」用（Flow 在事务里拿不到固定快照）。 */
    @Query("SELECT * FROM courses WHERE semesterId = :semesterId")
    suspend fun coursesOnce(semesterId: String): List<CourseEntity>

    /**
     * 课表「一组行」的写入：删 / 改 / 增必须在同一个事务里。
     *
     * 分开调的危险不在于慢，而在于中途失败（进程被杀、OOM、磁盘满）会留下
     * 「旧行删了、新行没插」的半张课表——用户看到的是课程凭空少了一半，
     * 而且没有任何地方能补回。Room 的 `@Transaction` 让这三次要么全成、要么全不成。
     */
    @Transaction
    suspend fun writeCourseChanges(
        deletes: List<CourseEntity>,
        updates: List<CourseEntity>,
        inserts: List<CourseEntity>,
    ) {
        if (deletes.isNotEmpty()) deleteCourses(deletes)
        if (updates.isNotEmpty()) upsertCourses(updates)
        if (inserts.isNotEmpty()) upsertCourses(inserts)
    }

    /** 整学期覆盖（教务导课 / 重建课表）：清空与重写同一事务，不留空表。 */
    @Transaction
    suspend fun replaceCoursesFor(semesterId: String, courses: List<CourseEntity>) {
        clearCourses(semesterId)
        upsertCourses(courses)
    }

    /** 删整门课（同名全部时段）：读 + 删同一事务，避开并发下「读到旧快照又删一遍」。 */
    @Transaction
    suspend fun deleteCourseGroup(semesterId: String, name: String) {
        val rows = coursesOnce(semesterId).filter { it.name == name }
        if (rows.isNotEmpty()) deleteCourses(rows)
    }

    /**
     * 新增一批时段：**先读后写放在同一个事务里**。
     *
     * 去重（同名 + 同星期 + 同节次 + 同周次）和「沿用同名课的颜色 / 性质」都要读现库，
     * 分两次调的话，两个并发保存（连点保存、或保存与教务同步撞车）都会读到插入前那份快照，
     * 于是同一门课被写两遍。事务里读写在 SQLite 上串行执行，第二次进来一定看得见第一次的结果。
     *
     * @return 真正插入的行数（因为重复被跳过的不算）。
     */
    @Transaction
    suspend fun insertCoursesDeduped(semesterId: String, incoming: List<CourseEntity>): Int {
        val existing = coursesOnce(semesterId)
        var inserted = 0
        incoming.forEach { candidate ->
            val same = existing.filter { it.name == candidate.name }
            val origin = same.firstOrNull()
            val row = if (origin != null) {
                candidate.copy(
                    colorArgb = origin.colorArgb,
                    nature = candidate.nature.ifBlank { origin.nature },
                )
            } else {
                candidate
            }
            val duplicate = same.any {
                it.dayOfWeek == row.dayOfWeek &&
                    it.startPeriod == row.startPeriod &&
                    it.endPeriod == row.endPeriod &&
                    it.weeksExpr.trim() == row.weeksExpr.trim()
            }
            if (!duplicate) {
                insertCourse(row)
                inserted++
            }
        }
        return inserted
    }

    /**
     * 「修改课程」整组重写：同名课里没出现在保留集合中的旧行删掉，其余更新 / 新增。
     * 三步同一事务——这是最容易写坏课表的一条路径（改一门课可能同时删两段、加一段）。
     */
    @Transaction
    suspend fun rewriteCourseGroup(
        semesterId: String,
        originalName: String,
        keptIds: List<Long>,
        updates: List<CourseEntity>,
        inserts: List<CourseEntity>,
    ) {
        val deletes = coursesOnce(semesterId)
            .filter { it.name == originalName && it.id !in keptIds }
        writeCourseChanges(deletes, updates, inserts)
    }

    /** 删学期即可：courses 上的外键是 CASCADE，课程跟着一起走。 */
    @Query("DELETE FROM semesters WHERE id = :semesterId")
    suspend fun deleteSemester(semesterId: String)

    // ── 完整备份 / 恢复 ────────────────────────────────────────────────────────
    // 「恢复」是整库覆盖，所以要有「读一次全表」（Flow 在事务里拿不到固定快照）和
    // 「清空 + 重写」。清空与重写必须同一个事务：中途失败（进程被杀、磁盘满）时
    // 用户看到的会是「备份还没写进来、旧数据已经没了」——那比恢复失败严重得多。

    @Query("SELECT * FROM semesters ORDER BY id DESC")
    suspend fun semestersOnce(): List<SemesterEntity>

    @Query("SELECT * FROM courses ORDER BY semesterId, dayOfWeek, startPeriod")
    suspend fun allCoursesOnce(): List<CourseEntity>

    @Query("SELECT * FROM exams")
    suspend fun examsOnce(): List<ExamEntity>

    @Query("SELECT * FROM grades")
    suspend fun gradesOnce(): List<GradeEntity>

    @Query("SELECT * FROM schedule_templates ORDER BY createdAt DESC")
    suspend fun templatesOnce(): List<ScheduleTemplateEntity>

    @Query("DELETE FROM courses")
    suspend fun clearAllCourses()

    @Query("DELETE FROM semesters")
    suspend fun clearAllSemesters()

    @Query("DELETE FROM schedule_templates")
    suspend fun clearAllTemplates()

    @Upsert
    suspend fun upsertSemesters(semesters: List<SemesterEntity>)

    @Upsert
    suspend fun upsertTemplates(templates: List<ScheduleTemplateEntity>)

    /**
     * 用一份备份整库覆盖：先清空五张表，再按备份写回去，全在一个事务里。
     *
     * 课程用 [insertCourse]（自增主键）而不是 Upsert：备份里不带课程 id，
     * 让数据库重新发号，避免和本机残留的 id 撞上。
     */
    @Transaction
    suspend fun restoreAll(
        semesters: List<SemesterEntity>,
        courses: List<CourseEntity>,
        templates: List<ScheduleTemplateEntity>,
        exams: List<ExamEntity>,
        grades: List<GradeEntity>,
    ) {
        // 先删子表再删父表：courses 上有 semesterId 外键（CASCADE），
        // 反过来删在某些 SQLite 编译选项下会直接报约束冲突。
        clearAllCourses()
        clearAllSemesters()
        clearAllTemplates()
        clearExams()
        clearGrades()

        if (semesters.isNotEmpty()) upsertSemesters(semesters)
        courses.forEach { insertCourse(it) }
        if (templates.isNotEmpty()) upsertTemplates(templates)
        if (exams.isNotEmpty()) upsertExams(exams)
        if (grades.isNotEmpty()) upsertGrades(grades)
    }
}

@Database(
    entities = [
        SemesterEntity::class,
        CourseEntity::class,
        ScheduleTemplateEntity::class,
        ExamEntity::class,
        GradeEntity::class,
    ],
    version = 18,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): ScheduleDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /**
         * v1 → v2：把已经导入的课程名里残留的【调】/【停】/【补】标记清掉。
         *
         * 解析器现在导入时就会去掉这些标记，但升级前落库的数据还带着；用户已经导好的
         * 25 门课不该为了这个再重导一遍（要重新登录教务），所以用迁移就地改一次。
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE courses SET name = " +
                        "REPLACE(REPLACE(REPLACE(name, '【调】', ''), '【停】', ''), '【补】', '')"
                )
            }
        }

        /** v2 → v3：新增时间表表，已有的作息时间保持原样（仍读 DataStore）。 */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS schedule_templates (" +
                        "id TEXT NOT NULL, name TEXT NOT NULL, createdAt TEXT NOT NULL, " +
                        "classMinutes INTEGER NOT NULL, breakMinutes INTEGER NOT NULL, " +
                        "periods TEXT NOT NULL, PRIMARY KEY(id))"
                )
            }
        }

        /** v3 → v4：给时间表加分组节数列，默认上午4/下午4/晚上2。 */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE schedule_templates ADD COLUMN groupSizes TEXT NOT NULL DEFAULT '4,4,2'"
                )
            }
        }

        /** v4 → v6：结构与数据都不变，只是把默认周数改回 20（表结构没动，空迁移即可）。 */
        private val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        /**
         * v5 → v6：撤销上一版「默认 20 → 25」的自动放大。
         *
         * 25 周当时是硬塞给所有仍是默认值的学期的，现在默认回到 20，
         * 需要按需在「课表管理 → 管理」里单独上调。这里只回退「正好等于 25」的，
         * 用户自己设成别的周数的学期不动。
         */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE semesters SET totalWeeks = 20 WHERE totalWeeks = 25")
            }
        }

        /**
         * v6 → v7：新增待办两张表。
         *
         * 只有建表，没有任何数据搬运：老库里的课程、学期、作息原样不动。
         * 建表语句必须和 Room 生成的期望结构一致（列类型、NOT NULL、主键），
         * 否则升级后第一次打开会直接抛 schema 不匹配。
         */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tasks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `tag` TEXT NOT NULL, `date` TEXT, " +
                        "`startTime` TEXT, `endTime` TEXT, `repeat` TEXT NOT NULL, " +
                        "`weekdays` TEXT NOT NULL, `repeatUntil` TEXT, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_date` ON `tasks` (`date`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_completions` (" +
                        "`taskId` INTEGER NOT NULL, `date` TEXT NOT NULL, PRIMARY KEY(`taskId`, `date`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_task_completions_date` " +
                        "ON `task_completions` (`date`)"
                )
            }
        }

        /**
         * v7 → v8：待办加「地点 / 备注」两个选填文本列。
         *
         * 用非空 + 空串默认值，老数据读出来就是「没填」，编辑页显示「选填」；
         * 不需要回填、也不会让旧待办在列表里多出空行。
         */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN location TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v8 → v9：移除「今日页 + 待办」模块使用的两张表；学期、课程、作息不动。 */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `task_completions`")
                db.execSQL("DROP TABLE IF EXISTS `tasks`")
            }
        }

        /**
         * v9 → v10：给学期加教务侧的 `"xnm-xqm"` 标识（可空）。
         *
         * 只是加一列，老数据留 NULL —— 「没从教务同步过」就是 NULL，此时仍旧按学期名
         * 里的「学年 + 第几学期」比对（见 `ScheduleViewModel.sameTerm`）。下次从教务同步到
         * 同名学期时把它补上，之后匹配就走这个键，不再受教务改文案影响。
         */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE semesters ADD COLUMN jwTermKey TEXT")
            }
        }

        /**
         * v10 → v11：给课程加「来源」列，导课从「清空重写」改成「对账」。
         *
         * 老数据一律记 `manual`：升级后第一次同步时它们既不会被当成教务课程删掉，
         * 也不会因为匹配不上而重复插入（同身份的旧行会被就地更新）。
         */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE courses ADD COLUMN origin TEXT NOT NULL DEFAULT 'manual'")
            }
        }

        /**
         * v11 → v12：新增考试、成绩两张缓存表。
         *
         * 只有建表，不动已有数据：两份数据都是「刷新时整表覆盖」的派生缓存，
         * 升级后第一屏是空态，用户点一次刷新就回来了。
         */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exams` (" +
                        "`id` TEXT NOT NULL, `courseName` TEXT NOT NULL, " +
                        "`courseCode` TEXT NOT NULL, `examType` TEXT NOT NULL, " +
                        "`date` TEXT NOT NULL, `startTime` TEXT NOT NULL, " +
                        "`endTime` TEXT NOT NULL, `rawTime` TEXT NOT NULL, " +
                        "`location` TEXT NOT NULL, `seat` TEXT NOT NULL, " +
                        "`campus` TEXT NOT NULL, `invigilator` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `grades` (" +
                        "`id` TEXT NOT NULL, `courseName` TEXT NOT NULL, " +
                        "`courseCode` TEXT NOT NULL, `termKey` TEXT NOT NULL, " +
                        "`termOrder` INTEGER NOT NULL, `credit` REAL NOT NULL, " +
                        "`scoreText` TEXT NOT NULL, `score` REAL, `gpa` REAL NOT NULL, " +
                        "`category` TEXT NOT NULL, `examNature` TEXT NOT NULL, " +
                        "`teacher` TEXT NOT NULL, `passed` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        /**
         * v12 → v13：考试挂学期、成绩标「估算」。
         *
         * 考试：加 `semesterId`。旧缓存是「每次整表覆盖」的，只存着最近一次抓的那批，
         * 没人知道它属于哪个学期——留着会被当成任何学期的考试显示出来，所以整表清掉，
         * 下次刷新按学期重新写（这两张表本来就是派生缓存，不是用户数据）。
         *
         * 成绩：加两个布尔列。旧行里等级制（`scoreText` 不含数字：优秀 / 合格 / 缺考…）
         * 的分数与绩点本来就是本机折算的，就地补上标记，不必等用户重新刷新一次。
         */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exams ADD COLUMN semesterId TEXT NOT NULL DEFAULT ''")
                db.execSQL("DELETE FROM exams")
                db.execSQL("ALTER TABLE grades ADD COLUMN gpaEstimated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE grades ADD COLUMN scoreEstimated INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE grades SET gpaEstimated = 1, scoreEstimated = 1 " +
                        "WHERE scoreText NOT GLOB '*[0-9]*'"
                )
            }
        }

        /**
         * 考试：归属从「课表 id」改成教务的学期名 + 排序值。
         *
         * 旧行只知道自己挂在哪张课表上，换算不出是教务的哪个学期（手建课表更是没有对应关系），
         * 所以整表清掉，下次刷新重新写——这张表本来就是派生缓存，不是用户数据。
         * 用一个 nullable 列的补丁走不通：SQLite 不能把 NOT NULL 列改成另一种含义，
         * 干脆 DROP + CREATE，表结构以当前 [ExamEntity] 为准。
         */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `exams`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exams` (" +
                        "`id` TEXT NOT NULL, `courseName` TEXT NOT NULL, `courseCode` TEXT NOT NULL, " +
                        "`examType` TEXT NOT NULL, `date` TEXT NOT NULL, `startTime` TEXT NOT NULL, " +
                        "`endTime` TEXT NOT NULL, `rawTime` TEXT NOT NULL, `location` TEXT NOT NULL, " +
                        "`seat` TEXT NOT NULL, `campus` TEXT NOT NULL, `invigilator` TEXT NOT NULL, " +
                        "`termKey` TEXT NOT NULL DEFAULT '', `termOrder` INTEGER NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(`id`))"
                )
            }
        }

        /**
         * v14 → v15：成绩表加分项明细相关四列。
         *
         * 只加列、不搬数据：明细是点开课程行才抓的派生缓存，老成绩没有就是没有，
         * 用户点开时现抓即可；教学班 id / 原始学期码同理，下次刷新成绩会重新解析写入。
         * 四列都给非空空串默认值，老行读出来就是「未缓存」。
         */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE grades ADD COLUMN jxbId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE grades ADD COLUMN rawXnm TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE grades ADD COLUMN rawXqm TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE grades ADD COLUMN subScores TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * v15 → v16：把库里已有的学期名统一成「2026-2027 第1学期」。
         *
         * 只改名字、不动 id 与课程外键；认不出的自定义名字保持原样。
         * 之后所有写入也会在仓储层走同一个 `normalizeSemesterName`。
         */
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val updates = mutableListOf<Pair<String, String>>()
                db.query("SELECT id, name FROM semesters").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        val old = cursor.getString(1)
                        val normalized = com.hischedule.app.domain.normalizeSemesterName(old)
                        if (normalized != old) updates += id to normalized
                    }
                }
                updates.forEach { (id, name) ->
                    db.execSQL("UPDATE semesters SET name = ? WHERE id = ?", arrayOf(name, id))
                }
            }
        }

        /**
         * v16 → v17：考试表补存接口原文的两列（`ksfs` 考试方式、`ksmc` 考试名称）。
         *
         * 只加列、不搬数据：旧行留空，下次刷新考试时重新写入。
         */
        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exams ADD COLUMN examMode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exams ADD COLUMN examName TEXT NOT NULL DEFAULT ''")
            }
        }


        /**
         * v17 → v18：成绩表补两列——`pending`（缓考 / 未出分，不参与统计）与
         * `xhId`（查分项明细时与 `jxb_id` 一起回传）。
         *
         * 只加列、不搬数据：旧行 `pending=0`、`xhId=''`，下次刷新成绩时重新解析写入。
         */
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE grades ADD COLUMN pending INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE grades ADD COLUMN xhId TEXT NOT NULL DEFAULT ''")
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "hischedule.db")
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_6,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                    MIGRATION_16_17,
                    MIGRATION_17_18,
                )
                .build()
                .also { instance = it }
        }
    }
}
