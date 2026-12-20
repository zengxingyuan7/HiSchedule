package com.hischedule.app

import com.hischedule.app.data.RollbackStore
import com.hischedule.app.domain.BackupData
import com.hischedule.app.domain.Semester
import com.hischedule.app.domain.backupToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 恢复前快照的解析：快照就是一份完整备份 JSON，读回时必须保住学期与抓取时刻，
 * 坏内容一律当作「没有可撤销的快照」，不能把异常抛给恢复页。
 */
class RollbackStoreTest {

    @Test
    fun parseRollback_keepsSemestersAndSnapshotTime() {
        val data = BackupData(
            semesters = listOf(
                Semester(
                    id = "2026-2027 第1学期",
                    name = "2026-2027 第1学期",
                    startDate = LocalDate.of(2026, 9, 1),
                    totalWeeks = 20,
                    jwTermKey = "2026-3",
                ),
            ),
            exportedAt = LocalDateTime.of(2026, 12, 20, 14, 32),
        )
        val rollback = RollbackStore.parseRollback(backupToJson(data))
        assertNotNull(rollback)
        assertEquals(1, rollback!!.data.semesters.size)
        assertEquals("2026-3", rollback.data.semesters.first().jwTermKey)
        assertEquals(LocalDateTime.of(2026, 12, 20, 14, 32), rollback.savedAt)
    }

    @Test
    fun parseRollback_rejectsBrokenContent() {
        assertNull(RollbackStore.parseRollback(""))
        assertNull(RollbackStore.parseRollback("not a backup"))
        assertNull(RollbackStore.parseRollback("""{"kind":"other"}"""))
    }
}
