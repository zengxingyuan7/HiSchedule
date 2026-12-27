package com.hischedule.app.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.min

/**
 * 更新包传输层：按用户选定的单一来源直接下载，不再在下载前测速。
 *
 * 2026-12-27 改：原实现每下载前并行探测所有候选源（各读 128KB 折算速度再排序选最快），
 * 点「下载更新」后要等探测结束才真正开始。现在只从「设置 → 下载源」给出的一个地址
 * 直接取包：
 * - GitHub：附件 CDN 支持 Range，直接 4 连接分片、可断点续传；总长未知时只发一次
 *   `Range: bytes=0-0` 读 `Content-Range` 拿总长（不读正文、不比速度），该源实际不支持
 *   Range 时回退单线程整包。
 * - Gitee：附件不支持 Range，单线程整包从头下。
 *
 * 续传只对支持 Range 的 GitHub 生效：分片落在 `cacheDir/update/parts-<版本>-<总字节>/partN`，每片按
 * 已写字节数发 `Range: bytes=<起点>-<终点>` 接着下：同一任务内失败重试、进程被系统杀掉后再开可续上。
 * 但用户主动取消是「放弃这次下载」——取消会清掉全部半截分片，下一次点下载从 0 开始，不接着上次的进度。
 * Gitee 每次从头流式写临时文件，取消 / 失败即删。
 *
 * 这个 object 不调用任何 Android API（校验与安装仍由 [ApkInstaller] 负责），JVM 单测可以直接
 * 起本地 HTTP 服务跑真实传输。
 */
internal object ApkDownloader {

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val BUFFER_BYTES = 64 * 1024

    /** 分片数：GitHub 的附件 CDN 对单连接有限速，4 连接足够跑满校园网 / 家宽，又不至于像 8 连接那么招眼。 */
    private const val PART_COUNT = 4

    /** 每个分片单次下载内最多试几次（每次都从 part 文件已有长度续起）。 */
    private const val PART_ATTEMPTS = 2

    /** 小于这个大小的包不值得切成 4 片：分 4 片每片都不到 256KB，多出来的握手开销比省下的时间多。 */
    private const val MIN_RANGED_BYTES = 1L * 1024 * 1024

    /** 续传目录 / 分片文件前缀，清理和恢复都靠它认。 */
    private const val PARTS_PREFIX = "parts-"
    private const val PART_FILE_PREFIX = "part"

    private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)

    /** 同一版本只允许一个下载任务在写缓存目录（取消后马上重下时，新任务等旧任务让出锁）。 */
    private val transferMutex = Mutex()

    /**
     * 当前在途的连接（分片 / 单线程）。用户取消时 [cancelAll] 主动断开它们：
     * 光取消协程打断不了阻塞在 `input.read` 上的旧任务，它要等满 15 秒 readTimeout 才退出，
     * 而新任务还在等 [transferMutex]——用户点「取消」再点「下载」会被卡十几秒。
     */
    private val activeConnections = HashSet<HttpURLConnection>()

    /**
     * 上一次取消需要丢弃半截分片：用户取消后留着的部分文件不能拿到下一次用
     * （下次点下载要从 0% 重新下）。由 [cancelAll] 置位，下一次 [download] 持锁清掉分片后复位。
     * 取消时旧任务可能还没进锁（还没拿到下载目录），所以不能只在取消瞬间那一次清理里做。
     */
    @Volatile
    private var discardPartial = false

    /** 解析出来的 `Content-Range` 片段：`bytes 0-131071/5971906`。 */
    data class ContentRange(val start: Long, val end: Long, val total: Long)

    /** 源在分片请求里回了 200：它根本不支持 Range（或中途换了行为），本片不能用，退回单线程整包。 */
    private class RangeUnsupported : IOException("源不支持 Range")

    /** `Content-Range` 缺字段 / 起点对不上 / 416：分片与远端文件对不上，清掉续传分片后重来。 */
    private class RangeRejected(message: String) : IOException(message)

    /**
     * 把更新包下到 [dir] 并返回完整文件。
     *
     * [url] 是用户选定下载源给出的唯一地址，不再做多源测速；[allowRanged] 为 true（GitHub）时
     * 直接走分片（总长未知时只发一次 `Range: bytes=0-0` 读总长，不读正文），否则（Gitee）
     * 单线程整包。[expectedSize] 有值时用于分片切块与核对远端总长，对不上说明发布信息过期 /
     * 源给的不是同一个包。
     *
     * 目录约定：[dir] 下的 `*.apk` 每次开始前清掉（旧包 / 上次取消的半截包）；只有支持 Range 的源
     * 留下的 `parts-*` 目录跨越任务保留，进程被杀后可续传；用户主动取消时会把它们全清掉，
     * 下一次开下重新从 0 开始。
     */
    suspend fun download(
        dir: File,
        url: String,
        versionName: String,
        expectedSize: Long?,
        allowRanged: Boolean,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        require(url.isNotBlank()) { "没有可用的下载地址" }
        transferMutex.withLock {
            try {
                dir.mkdirs()
                if (discardPartial) {
                    clearParts(dir)
                    discardPartial = false
                }
                dir.listFiles()?.filter { it.isFile && it.name.endsWith(".apk") }?.forEach { it.delete() }

                val target = File(dir, "HiSchedule-$versionName-${System.nanoTime()}.apk")
                if (allowRanged) {
                    // 发布信息带了大小时直接开分片（零额外请求）；没带就只问一次 Content-Range。
                    val total = expectedSize?.takeIf { it > 0 } ?: queryTotalBytes(url)
                    if (total != null && total >= MIN_RANGED_BYTES) {
                        try {
                            return@withLock downloadRanged(dir, target, url, total, versionName, onProgress)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: RangeUnsupported) {
                            clearParts(dir)
                        } catch (e: RangeRejected) {
                            clearParts(dir)
                        }
                    }
                }
                clearParts(dir)
                downloadSingle(target, url, onProgress)
            } catch (e: Throwable) {
                // 取消（包括取消引发的断连 IO 异常）：半截分片立刻丢掉，下一次从 0 重下。
                // 清完仍留 discardPartial 标志：取消若发生在进锁之前，下一次开下会再兜底清一次。
                if (e is CancellationException || !currentCoroutineContext().isActive) {
                    clearParts(dir)
                }
                throw e
            }
        }
    }

    /**
     * 立刻断开所有在途连接并标记丢弃半截分片（用户取消下载时由 [UpdateDownloadManager.cancel] 调用）。
     * 只 disconnect 不 remove：连接自己的 finally 会调 [close] 移除集合项。
     */
    fun cancelAll() {
        discardPartial = true
        disconnectActive()
    }

    /** 只断开在途连接，不影响下次能否续传（内部某片失败时用来叫醒兄弟分片，不是用户取消）。 */
    private fun disconnectActive() {
        val snapshot = synchronized(activeConnections) { activeConnections.toList() }
        snapshot.forEach { it.disconnectQuietly() }
    }

    /**
     * 把 [total] 字节切成最多 [parts] 个闭区间；字节数不够每片 1 字节时自动减少片数。
     * 例：10 字节 4 片 → `0..2, 3..5, 6..7, 8..9`。同理 `total` 的每个任务都切出同样的边界，
     * 续传时靠它把 `partN` 的已有长度换算回字节偏移。
     */
    fun planChunks(total: Long, parts: Int = PART_COUNT): List<LongRange> {
        if (total <= 0L || parts <= 0) return emptyList()
        val n = min(parts.toLong(), total).toInt()
        val base = total / n
        val extra = total % n
        val out = ArrayList<LongRange>(n)
        var start = 0L
        for (i in 0 until n) {
            val size = base + if (i.toLong() < extra) 1L else 0L
            out += start..(start + size - 1)
            start += size
        }
        return out
    }

    /** 续传目录名：同版本、同总长才复用，版本或包大小变了就是另一份分片。 */
    fun partsDirName(versionName: String, total: Long): String = "$PARTS_PREFIX$versionName-$total"

    /** 解析 `Content-Range`；格式不对、起点大于终点、终点越界一律 null。总长为 `*` 时记 -1。 */
    fun parseContentRange(header: String?): ContentRange? {
        val m = CONTENT_RANGE.matchEntire(header?.trim().orEmpty()) ?: return null
        val start = m.groupValues[1].toLongOrNull() ?: return null
        val end = m.groupValues[2].toLongOrNull() ?: return null
        val total = m.groupValues[3].let { raw ->
            if (raw == "*") -1L else raw.toLongOrNull() ?: return null
        }
        if (start < 0 || end < start || (total >= 0 && end >= total)) return null
        return ContentRange(start, end, total)
    }

    /**
     * 只问一次远端总长：发 `Range: bytes=0-0`，206 从 `Content-Range` 读总长后立刻断开，
     * 不读正文、不算速度；200 表示源不支持 Range，返回 null 让调用方走单线程整包。
     * 其它状态码抛 IO 异常（如 404 直接失败，不白等一次整包请求）。
     */
    private fun queryTotalBytes(url: String): Long? {
        val conn = open(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
        try {
            conn.setRequestProperty("Range", "bytes=0-0")
            return when (val code = conn.responseCode) {
                206 -> parseContentRange(conn.getHeaderField("Content-Range"))?.total?.takeIf { it > 0 }
                200 -> null
                else -> throw IOException("下载失败：HTTP $code")
            }
        } finally {
            close(conn)
        }
    }

    /**
     * 分片下载：4 个协程并行各写一个 `partN`，进度按「各 part 已写长度之和 / 总长」算。
     * 每个 part 的长度天然就是该片的进度，所以单次失败重试 / 进程被杀后重开都能从断点续上，
     * 不需要另存进度文件；用户主动取消时由外层 [download] 把分片全清掉，下次从头重下。
     *
     * 分片全部下完后按顺序合并成 [target] 并删除续传目录；校验（大小 / 摘要 / 签名）在合并之后由
     * [ApkInstaller] 做——校验不过说明数据坏了，那时分片已删，重下从头开始。
     */
    private suspend fun downloadRanged(
        dir: File,
        target: File,
        url: String,
        total: Long,
        versionName: String,
        onProgress: (Int) -> Unit,
    ): File {
        val dirName = partsDirName(versionName, total)
        // 只留本次版本的续传目录：别的版本留下的分片不会再被任何任务用到，留着白占缓存。
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory && f.name.startsWith(PARTS_PREFIX) && f.name != dirName) {
                f.deleteRecursively()
            }
        }
        val partsDir = File(dir, dirName).apply { mkdirs() }
        val chunks = planChunks(total)
        val parts = chunks.mapIndexed { i, _ -> File(partsDir, "$PART_FILE_PREFIX$i") }
        val lengths = chunks.map { it.last - it.first + 1 }

        // 清掉多余 / 长度异常的 part：分片数变少（total 变了）或 part 比它该有的长度还长，都不能拿来做续传。
        partsDir.listFiles()?.forEach { f ->
            val idx = f.name.removePrefix(PART_FILE_PREFIX).toIntOrNull()
            if (idx == null || idx !in chunks.indices || f.length() > lengths[idx]) f.delete()
        }

        val reporter = ProgressReporter(total, parts, lengths, onProgress)
        // 先报一次当前进度：续传时不是从 0 开始，也让上层在连上源 / 续传起点处立刻切到「下载中」。
        reporter.emit()

        try {
            coroutineScope {
                chunks.mapIndexed { i, range ->
                    async(Dispatchers.IO) {
                        try {
                            fetchPart(url, parts[i], range, total, reporter)
                        } catch (e: Throwable) {
                            // 自己失败（或已被取消）就断开其余分片的阻塞 read：coroutineScope 要等所有
                            // 兄弟协程收尾才会把异常抛出，不主动断的话得陪它们等满 15 秒 readTimeout。
                            // 已写入的 part 字节原样留在磁盘上，下次续传。
                            if (e !is CancellationException) disconnectActive()
                            throw e
                        }
                    }
                }.awaitAll()
            }
        } catch (e: Throwable) {
            // 某片彻底失败（重试完仍不行）：立刻断开兄弟分片的阻塞 read，别让 coroutineScope
            // 等满 readTimeout 才把异常交回上层。part 文件保留在磁盘上，下次可续传；
            // 如果是用户取消，外层 catch 会把分片全清掉，下一次从头重下。
            disconnectActive()
            throw e
        }

        mergeParts(partsDir, parts, chunks, target)
        return target
    }

    /**
     * 取一个分片：每轮从 `part.length()` 续起，最多试 [PART_ATTEMPTS] 次。失败时已写入的字节
     * 留在 part 文件里，下一次（本任务重试或下次启动续传）自动接着下，不重头来。
     * [RangeUnsupported] / [RangeRejected] 是确定性错误，不重试，直接交给上层退回单线程。
     */
    private suspend fun fetchPart(
        url: String,
        part: File,
        range: LongRange,
        total: Long,
        reporter: ProgressReporter,
    ) {
        val len = range.last - range.first + 1
        var lastError: Throwable? = null
        repeat(PART_ATTEMPTS) {
            // 兄弟分片失败会取消本协程并断开连接：这里先检查，别再开新连接重试。
            currentCoroutineContext().ensureActive()
            val have = part.length()
            if (have == len) return
            if (have > len) {
                // 进入前已清掉超长 part，走到这里说明磁盘状态被外部改过：删了重来。
                part.delete()
                reporter.emit()
            } else {
                try {
                    requestPart(url, part, range.first + have, range.last, len - have, total, reporter)
                    if (part.length() == len) return
                    lastError = IOException("分片未写完")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RangeUnsupported) {
                    throw e
                } catch (e: RangeRejected) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                }
            }
        }
        throw lastError ?: IOException("分片下载失败")
    }

    /** 发一次分片请求（追加写入 part），必须返回 206 且 `Content-Range` 起点与总长都吻合。 */
    private suspend fun requestPart(
        url: String,
        part: File,
        start: Long,
        end: Long,
        count: Long,
        expectedTotal: Long,
        reporter: ProgressReporter,
    ) {
        val conn = open(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
        try {
            conn.setRequestProperty("Range", "bytes=$start-$end")
            when (val code = conn.responseCode) {
                206 -> {
                    val range = parseContentRange(conn.getHeaderField("Content-Range"))
                        ?: throw RangeRejected("分片响应缺少 Content-Range")
                    if (range.start != start) {
                        throw RangeRejected("分片起点不符：期望 $start，实际 ${range.start}")
                    }
                    // 远端总长与预期不符（发布信息过期 / 源给了别的文件）：直接失败，别再退回整包白下一遍。
                    if (range.total >= 0 && range.total != expectedTotal) {
                        throw IOException("源返回的包大小（${range.total}）与发布信息（$expectedTotal）不一致")
                    }
                }
                // 请求了 Range 却回整包：该源实际不支持 Range，本片用不了，回退单线程整包。
                200 -> throw RangeUnsupported()
                416 -> throw RangeRejected("请求范围无效（HTTP 416）")
                else -> throw IOException("下载失败：HTTP $code")
            }
            conn.inputStream.use { input ->
                FileOutputStream(part, true).use { out ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var remaining = count
                    while (remaining > 0) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer, 0, min(buffer.size.toLong(), remaining).toInt())
                        if (n < 0) throw IOException("连接提前断开")
                        out.write(buffer, 0, n)
                        remaining -= n
                        reporter.emit()
                    }
                }
            }
        } finally {
            close(conn)
        }
    }

    /** 把各分片按顺序拼成 [target]；失败时删掉 target 与分片（数据已不可信，不能留作续传）。 */
    private fun mergeParts(partsDir: File, parts: List<File>, chunks: List<LongRange>, target: File) {
        try {
            target.outputStream().use { out ->
                for (i in chunks.indices) {
                    if (parts[i].length() != chunks[i].last - chunks[i].first + 1) {
                        throw IOException("分片 $i 不完整")
                    }
                    parts[i].inputStream().use { it.copyTo(out, BUFFER_BYTES) }
                }
            }
        } catch (e: Throwable) {
            target.delete()
            partsDir.deleteRecursively()
            throw e
        }
        partsDir.deleteRecursively()
    }

    /**
     * 单线程整包下载：给不支持 Range 的源（Gitee）和过小的包用。
     * 临时文件带本次任务唯一后缀（新旧任务即使短暂并存也各写各的）；这类源本身不能续传，
     * 取消 / 失败即删半截文件。
     */
    private suspend fun downloadSingle(
        target: File,
        url: String,
        onProgress: (Int) -> Unit,
    ): File {
        val conn = open(url, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
        try {
            val code = conn.responseCode
            if (code != 200) throw IOException("下载失败：HTTP $code")
            // 连上了、HTTP 200 才报首帧进度（0）：上层据此才切到「下载中」显示进度条。
            // 连不上在这里之前就抛异常，界面不会先闪一下进度条再消失。
            onProgress(0)
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var read = 0L
                    var lastPct = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (total > 0) {
                            val pct = (read * 100 / total).toInt()
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct.coerceIn(0, 100))
                            }
                        }
                    }
                }
            }
            return target
        } catch (e: Throwable) {
            target.delete()
            throw e
        } finally {
            close(conn)
        }
    }

    /** 清掉 [dir] 下所有续传分片目录（走单线程或分片结论被推翻时调用）。 */
    private fun clearParts(dir: File) {
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory && f.name.startsWith(PARTS_PREFIX)) f.deleteRecursively()
        }
    }

    /**
     * 进度上报：直接读各 part 文件的当前长度求和，不另外维护计数器——重试 / 续传 / 清分片时
     * 计数器和磁盘对不上的坑就不存在了。`synchronized` 保证多分片并发回调时百分比只增不乱序。
     */
    private class ProgressReporter(
        private val total: Long,
        private val parts: List<File>,
        private val lengths: List<Long>,
        private val onProgress: (Int) -> Unit,
    ) {
        private var lastPct = -1
        private val lock = Any()

        fun emit() {
            synchronized(lock) {
                var done = 0L
                for (i in parts.indices) done += parts[i].length().coerceAtMost(lengths[i])
                val pct = (done.toDouble() * 100.0 / total).toInt().coerceIn(0, 100)
                if (pct != lastPct) {
                    lastPct = pct
                    onProgress(pct)
                }
            }
        }
    }

    /** 建连接并登记到 [activeConnections]，供 [cancelAll] 在用户取消时主动断开。 */
    private fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "HiSchedule-App")
        // 显式拒绝压缩：带 Range 的请求若被 gzip 透明解压，字节偏移与 Content-Length 全对不上。
        conn.setRequestProperty("Accept-Encoding", "identity")
        synchronized(activeConnections) { activeConnections.add(conn) }
        return conn
    }

    private fun close(conn: HttpURLConnection) {
        synchronized(activeConnections) { activeConnections.remove(conn) }
        conn.disconnectQuietly()
    }

    /** disconnect 在不同实现上可能因 socket 已由取消路径断开而抛异常；关闭失败不影响收尾。 */
    private fun HttpURLConnection.disconnectQuietly() {
        try {
            disconnect()
        } catch (_: Exception) {
        }
    }
}
