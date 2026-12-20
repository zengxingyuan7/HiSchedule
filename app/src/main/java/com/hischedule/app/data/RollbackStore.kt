package com.hischedule.app.data

import android.content.Context
import com.hischedule.app.domain.BACKUP_MAX_BYTES
import com.hischedule.app.domain.BackupData
import com.hischedule.app.domain.parseBackup
import java.io.File
import java.time.LocalDateTime

/**
 * 恢复前留下的本机快照：点「撤销上次恢复」时写回的那份数据。
 *
 * [savedAt] 就是抓快照那一刻（复用备份 JSON 里的 `exportedAt`），页面右侧显示
 * 「12月20日 14:32」，内容区显示其中的学期 / 课程门数。
 */
data class RestoreRollback(
    val data: BackupData,
    val savedAt: LocalDateTime?,
)

/**
 * 恢复前快照的本地存储。
 *
 * 只留最近一份，放在应用私有目录 `filesDir/rollback/last-restore.json`：不随导出、
 * 不进备份文件，内容与备份同构（不含密码 / 票据，含真实成绩，本身就在本机库里）。
 *
 * **不设过期**：快照只有几十 KB，过期只会让用户几天后真想撤销时发现入口已经没了；
 * 它只会在三种情况下变化——再次恢复时被新快照覆盖、点撤销成功后被删除、
 * 恢复失败时还原回恢复前的旧快照。
 */
object RollbackStore {
    private const val DIR = "rollback"
    private const val FILE = "last-restore.json"

    private fun file(context: Context): File = File(File(context.filesDir, DIR), FILE)

    /**
     * 写入快照（整份备份 JSON 文本）。
     *
     * 先写临时文件再改名：写到一半进程被杀也不会留下半截 JSON 冒充可用快照。
     * 超过备份读取上限直接放弃。失败返回 false 而不抛——留档失败不该卡住恢复本身。
     */
    fun save(context: Context, json: String): Boolean = runCatching {
        if (json.toByteArray(Charsets.UTF_8).size > BACKUP_MAX_BYTES) return@runCatching false
        val target = file(context)
        val dir = target.parentFile ?: return@runCatching false
        if (!dir.exists() && !dir.mkdirs()) return@runCatching false
        val tmp = File(dir, "$FILE.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return@runCatching false
            }
        }
        true
    }.getOrDefault(false)

    /** 快照的原始 JSON；文件不存在、读不出或超过上限时返回 null。 */
    fun readText(context: Context): String? = runCatching {
        val target = file(context)
        if (!target.isFile || target.length() > BACKUP_MAX_BYTES) return@runCatching null
        target.readText(Charsets.UTF_8)
    }.getOrNull()

    /** 读出可直接展示与写回的快照；没有或内容坏了返回 null。 */
    fun read(context: Context): RestoreRollback? = readText(context)?.let(::parseRollback)

    /**
     * 把快照还原成 [text]：用于恢复失败时把被覆盖的旧快照放回去。
     * [text] 为 null 表示本来就没有旧快照，清掉文件即可。
     */
    fun restoreText(context: Context, text: String?) {
        if (text == null) clear(context) else save(context, text)
    }

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    /**
     * 解析快照 JSON。纯函数，供 JVM 单测直接调用。
     * 坏数据一律当作「没有可撤销的快照」，不抛给界面。
     */
    internal fun parseRollback(json: String): RestoreRollback? = runCatching {
        val data = parseBackup(json)
        RestoreRollback(data = data, savedAt = data.exportedAt)
    }.getOrNull()
}
