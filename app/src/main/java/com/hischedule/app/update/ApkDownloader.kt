package com.hischedule.app.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max
import kotlin.math.min

/**
 * 更新包传输层：多源测速择优 + 支持 Range 的源走 4 连接分片并可断点续传。
 *
 * 2026-12-27 实测 v1.5.5 的下载链路：
 * - GitHub 的 release 附件最终落在 `objects.githubusercontent.com` 一类的 CDN 上，支持 `Range`，
 *   可 4 连接并行、可断点续传；
 * - Gitee 的附件地址会两次 302 跳到 `foruda.gitee.com/attach_file/...?token=...&ts=...`，
 *   **没有 `Accept-Ranges`，带 `Range` 请求也回 200 全量**，且最终地址带时效签名——只能单线程
 *   从头下，也不能续传。
 *
 * 各源快慢取决于网络环境（有代理时 GitHub 快、直连时 Gitee 才通），写死「Gitee 优先」既不保证
 * 快，也会让「能连上但被限速」的源拖住整个下载。所以每次下载前先并行探测所有候选源：各读前
 * [PROBE_BYTES] 字节（端口不支持 Range 时读够就主动断开），按耗时折算速度排序，选最快且可用的
 * 源正式下载；失败再按速度顺序换下一个。
 *
 * 续传只对支持 Range 的源生效：分片落在 `cacheDir/update/parts-<版本>-<总字节>/partN`，每片按
 * 已写字节数发 `Range: bytes=<起点>-<终点>` 接着下，跨任务 / 进程被杀都能续上；不支持 Range 的
 * 源每次从头流式写临时文件，取消 / 失败即删。
 *
 * 这个 object 不调用任何 Android API（校验与安装仍由 [ApkInstaller] 负责），JVM 单测可以直接
 * 起本地 HTTP 服务跑真实传输。
 */
internal object ApkDownloader {

    /** 探测时每个源最多读这么多字节用来折算速度（够跨过 TLS 握手和 TCP 慢启动）。 */
    private const val PROBE_BYTES = 128 * 1024

    /** 探测读取的时间预算：到点就按已读字节折算速度并断开，不陪慢源耗下去。 */
    private const val PROBE_BUDGET_MS = 2_500L
    private const val PROBE_CONNECT_TIMEOUT_MS = 4_000
    private const val PROBE_READ_TIMEOUT_MS = 2_500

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
     * 当前在途的连接（探测 / 单线程 / 各分片）。用户取消时 [cancelAll] 主动断开它们：
     * 光取消协程打断不了阻塞在 `input.read` 上的旧任务，它要等满 15 秒 readTimeout 才退出，
     * 而新任务还在等 [transferMutex]——用户点「取消」再点「下载」会被卡十几秒。
     */
    private val activeConnections = HashSet<HttpURLConnection>()

    /**
     * 一个候选源的探测结果。[bytesPerSecond] 为 0 表示不可用
     * （连不上 / HTTP 不是 200·206 / 一个字节都没读到）。
     */
    data class Probe(
        val url: String,
        val bytesPerSecond: Long,
        val supportsRange: Boolean,
        /** 文件总字节数；源没给（chunked）时为 -1。 */
        val totalBytes: Long,
    ) {
        val usable: Boolean get() = bytesPerSecond > 0
    }

    /** 解析出来的 `Content-Range` 片段：`bytes 0-131071/5971906`。 */
    data class ContentRange(val start: Long, val end: Long, val total: Long)

    /** 源在分片请求里回了 200：它根本不支持 Range（或中途换了行为），本片不能用，退回单线程整包。 */
    private class RangeUnsupported : IOException("源不支持 Range")

    /** `Content-Range` 缺字段 / 起点对不上 / 416：分片与远端文件对不上，清掉续传分片后重来。 */
    private class RangeRejected(message: String) : IOException(message)

    /**
     * 把更新包下到 [dir] 并返回完整文件。
     *
     * [urls] 是同一版本的候选地址（Gitee / GitHub，去重），顺序不代表优先级——先并行测速再决定。
     * [expectedSize] 有值时用于核对各源返回的总长，对不上说明发布信息过期或这个源给了别的文件，
     * 直接换下一个源。
     *
     * 目录约定：[dir] 下的 `*.apk` 每次开始前清掉（旧包 / 上次取消的半截包）；只有支持 Range 的源
     * 留下的 `parts-*` 目录跨越任务保留，续传靠它。
     */
    suspend fun download(
        dir: File,
        urls: List<String>,
        versionName: String,
        expectedSize: Long?,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        require(urls.isNotEmpty()) { "没有可用的下载地址" }
        transferMutex.withLock {
            dir.mkdirs()
            dir.listFiles()?.filter { it.isFile && it.name.endsWith(".apk") }?.forEach { it.delete() }

            // 并行探测：谁快用谁，不再写死「Gitee 优先」。probe 自己吞掉所有网络异常并返回不可用。
            val probes = urls.map { url -> async { probe(url) } }.awaitAll()
            val ranked = rankCandidates(probes)
            val usable = ranked.filter { it.usable }
            if (usable.isEmpty()) {
                // 所有源都探不通时别再逐个等 8 秒连接超时：直接按网络失败上报，上层提示检查网络。
                throw IOException("所有下载源都不可用")
            }

            var lastError: Throwable? = null
            for (probe in usable) {
                ensureActive()
                try {
                    return@withLock fetchFrom(dir, probe, versionName, expectedSize, onProgress)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                }
            }
            throw lastError ?: IOException("下载失败")
        }
    }

    /**
     * 立刻断开所有在途连接（用户取消下载时由 [UpdateDownloadManager.cancel] 调用）。
     * 只 disconnect 不 remove：连接自己的 finally 会调 [close] 移除集合项。
     */
    fun cancelAll() {
        val snapshot = synchronized(activeConnections) { activeConnections.toList() }
        snapshot.forEach { it.disconnectQuietly() }
    }

    /**
     * 排序规则：可用的在前、按速度从快到慢；不可用的原样垫底。Kotlin 的 `sortedWith` 是稳定排序，
     * 同速时保留候选原始顺序。
     */
    fun rankCandidates(probes: List<Probe>): List<Probe> =
        probes.sortedWith(
            compareByDescending<Probe> { it.usable }.thenByDescending { it.bytesPerSecond },
        )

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
     * 探测单个源：发带 `Range: bytes=0-<PROBE_BYTES-1>` 的 GET，读满前 [PROBE_BYTES] 字节或
     * 到 [PROBE_BUDGET_MS] 截止，用「已读字节 / 总耗时（含连接、重定向与首字节）」折算速度。
     * 读够直接 disconnect——Gitee 忽略 Range 会回 200 全量，不主动断开就要陪它下完 5.7MB。
     *
     * 返回 206 → 支持 Range，且从 `Content-Range` 拿总长；返回 200 → 不支持 Range（Gitee），
     * 总长取 `Content-Length`；其它状态码 / 异常 → 不可用。
     */
    private fun probe(url: String): Probe {
        val t0 = System.nanoTime()
        val conn = open(url, PROBE_CONNECT_TIMEOUT_MS, PROBE_READ_TIMEOUT_MS)
        try {
            conn.setRequestProperty("Range", "bytes=0-${PROBE_BYTES - 1}")
            val code = conn.responseCode
            val supportsRange: Boolean
            val total: Long
            when (code) {
                206 -> {
                    val range = parseContentRange(conn.getHeaderField("Content-Range"))
                    supportsRange = true
                    total = range?.total?.takeIf { it > 0 }
                        ?: conn.contentLengthLong.takeIf { it > 0 }
                        ?: -1L
                }
                200 -> {
                    supportsRange = false
                    total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                }
                else -> return Probe(url, 0, false, -1)
            }
            var read = 0L
            val deadline = t0 + PROBE_BUDGET_MS * 1_000_000
            val buffer = ByteArray(16 * 1024)
            // 不 close 输入流、直接靠 finally 的 disconnect 断：Gitee 回的是 200 全量，走 close
            // 可能在部分实现里先把剩余 5MB 读空才返回，探测就成了「先下完再决定」。
            val input = conn.inputStream
            while (read < PROBE_BYTES && System.nanoTime() < deadline) {
                val n = input.read(buffer, 0, min(buffer.size.toLong(), PROBE_BYTES - read).toInt())
                if (n < 0) break
                read += n
            }
            if (read <= 0) return Probe(url, 0, false, -1)
            val elapsedMs = max(1L, (System.nanoTime() - t0) / 1_000_000)
            // 慢源到预算截止时只读了一小段：除以「从发起到现在」的总耗时，不会因为读得少显得快。
            return Probe(url, read * 1000L / elapsedMs, supportsRange, total)
        } catch (e: Exception) {
            return Probe(url, 0, false, -1)
        } finally {
            close(conn)
        }
    }

    /**
     * 从选中的源取包：探测确认支持 Range 且总长达到 [MIN_RANGED_BYTES] 走分片（可续传），
     * 否则（Gitee / 小包 / 总长未知）清掉续传分片、单线程整包下。
     *
     * 分片阶段若发现源其实不支持 Range（[RangeUnsupported]）或范围对不上（[RangeRejected]），
     * 清掉本版本分片、按单线程从头下——同一源仍然能下成功，只是不能分片。
     */
    private suspend fun fetchFrom(
        dir: File,
        probe: Probe,
        versionName: String,
        expectedSize: Long?,
        onProgress: (Int) -> Unit,
    ): File {
        val total = probe.totalBytes.takeIf { it > 0 }
            ?: expectedSize?.takeIf { it > 0 }
            ?: -1L
        if (expectedSize != null && expectedSize > 0 && total > 0 && total != expectedSize) {
            throw IOException("源返回的包大小（$total）与发布信息（$expectedSize）不一致")
        }
        val target = File(dir, "HiSchedule-$versionName-${System.nanoTime()}.apk")
        if (probe.supportsRange && total >= MIN_RANGED_BYTES) {
            try {
                return downloadRanged(dir, target, probe.url, total, versionName, onProgress)
            } catch (e: RangeUnsupported) {
                clearParts(dir)
            } catch (e: RangeRejected) {
                clearParts(dir)
            }
        } else {
            clearParts(dir)
        }
        return downloadSingle(dir, target, probe.url, onProgress)
    }

    /**
     * 分片下载：4 个协程并行各写一个 `partN`，进度按「各 part 已写长度之和 / 总长」算。
     * 每个 part 的长度天然就是该片的进度，所以取消 / 进程被杀 / 单次失败后重来都能从断点续上，
     * 不需要另存进度文件。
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
        // 先报一次当前进度：续传时不是从 0 开始，也让上层在「探测 + 连接」之后立刻切到「下载中」。
        reporter.emit()

        try {
            coroutineScope {
                chunks.mapIndexed { i, range ->
                    async(Dispatchers.IO) {
                        try {
                            fetchPart(url, parts[i], range, reporter)
                        } catch (e: Throwable) {
                            // 自己失败（或已被取消）就断开其余分片的阻塞 read：coroutineScope 要等所有
                            // 兄弟协程收尾才会把异常抛出，不主动断的话得陪它们等满 15 秒 readTimeout。
                            // 已写入的 part 字节原样留在磁盘上，下次续传。
                            if (e !is CancellationException) cancelAll()
                            throw e
                        }
                    }
                }.awaitAll()
            }
        } catch (e: Throwable) {
            // 某片彻底失败（重试完仍不行）或被取消：立刻断开兄弟分片的阻塞 read，别让 coroutineScope
            // 等满 readTimeout 才把异常交回上层。part 文件保留在磁盘上，下次续传。
            cancelAll()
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
                    requestPart(url, part, range.first + have, range.last, len - have, reporter)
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

    /** 发一次分片请求（追加写入 part），必须返回 206 且 `Content-Range` 起点吻合。 */
    private suspend fun requestPart(
        url: String,
        part: File,
        start: Long,
        end: Long,
        count: Long,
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
                }
                // 请求了 Range 却回整包：源不支持 Range（探测结论可能过时），本片用不了。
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
        dir: File,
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
