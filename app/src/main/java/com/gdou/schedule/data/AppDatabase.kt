package com.gdou.schedule.data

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

    @Query("SELECT semesterId, COUNT(*) AS count FROM courses GROUP BY semesterId")
    fun courseCounts(): Flow<List<SemesterCourseCount>>

    @Query("SELECT COUNT(*) FROM courses WHERE semesterId = :semesterId")
    suspend fun courseCount(semesterId: String): Int

    @Query("SELECT * FROM courses WHERE semesterId = :semesterId ORDER BY dayOfWeek, startPeriod")
    fun courses(semesterId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM schedule_templates ORDER BY createdAt DESC")
    fun templates(): Flow<List<ScheduleTemplateEntity>>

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

    /** 删学期即可：courses 上的外键是 CASCADE，课程跟着一起走。 */
    @Query("DELETE FROM semesters WHERE id = :semesterId")
    suspend fun deleteSemester(semesterId: String)
}

@Database(
    entities = [SemesterEntity::class, CourseEntity::class, ScheduleTemplateEntity::class],
    version = 6,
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

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "gdou-schedule.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_6, MIGRATION_5_6)
                .build()
                .also { instance = it }
        }
    }
}
