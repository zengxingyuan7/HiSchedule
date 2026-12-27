package com.hischedule.app

import com.hischedule.app.update.ApkDownloader
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * [ApkDownloader] 的传输行为测试：本地 HttpServer 跑真实 HTTP，覆盖
 * 选定单一源直下（无测速探测）、Range 4 分片、未知总长时一次 Content-Range 询问、
 * 忽略 Range 的源回退单线程、失败重试与断点续传。
 */
class ApkDownloaderTest {

    private lateinit var server: HttpServer
    private lateinit var pool: ExecutorService
    private lateinit var dir: File
    private lateinit var base: String

    /** 1.6MB 伪随机内容：超过 1MB 才会走分片（见 ApkDownloader 的 MIN_RANGED_BYTES）。 */
    private val payload = ByteArray(1_600_000) { ((it * 31 + 7) and 0xFF).toByte() }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("apk-downloader-test").toFile()
        pool = Executors.newFixedThreadPool(8)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = pool
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
        pool.shutdownNow()
        dir.deleteRecursively()
    }

    @Test
    fun `planChunks splits total into contiguous closed ranges`() {
        assertEquals(listOf(0L..2L, 3L..5L, 6L..7L, 8L..9L), ApkDownloader.planChunks(10, 4))
        assertEquals(listOf(0L..0L, 1L..1L, 2L..2L), ApkDownloader.planChunks(3, 4))
        assertEquals(emptyList<LongRange>(), ApkDownloader.planChunks(0, 4))

        val chunks = ApkDownloader.planChunks(1_600_000)
        assertEquals(4, chunks.size)
        assertEquals(0L, chunks.first().first)
        assertEquals(1_599_999L, chunks.last().last)
        assertEquals(1_600_000L, chunks.sumOf { it.last - it.first + 1 })
        for (i in 1 until chunks.size) {
            assertEquals(chunks[i - 1].last + 1, chunks[i].first)
        }
    }

    @Test
    fun `parseContentRange extracts bounds and tolerates unknown total`() {
        assertEquals(
            ApkDownloader.ContentRange(0, 131_071, 5_971_906),
            ApkDownloader.parseContentRange("bytes 0-131071/5971906"),
        )
        assertEquals(
            ApkDownloader.ContentRange(100, 199, -1),
            ApkDownloader.parseContentRange("bytes 100-199/*"),
        )
        assertEquals(null, ApkDownloader.parseContentRange("bytes */5971906"))
        assertEquals(null, ApkDownloader.parseContentRange("bytes 5-3/10"))
        assertEquals(null, ApkDownloader.parseContentRange(null))
    }

    @Test
    fun `downloads directly in four ranged parts without any speed probe`() = runBlocking {
        val fast = serve("/fast.apk", supportsRange = true)
        val progress = Collections.synchronizedList(mutableListOf<Int>())

        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/fast.apk",
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            allowRanged = true,
            onProgress = { progress.add(it) },
        )

        assertArrayEquals(payload, file.readBytes())
        // 已知总长时不再有任何探测请求：第一次请求就是正式分片，4 片正好 4 次。
        assertEquals(4, fast.hits.get())
        val partRanges = fast.ranges.filter { it != probeRange }
            .sortedBy { it.substringAfter("=").substringBefore("-").toLong() }
        assertEquals(
            ApkDownloader.planChunks(payload.size.toLong()).map { "bytes=${it.first}-${it.last}" },
            partRanges,
        )
        assertFalse(fast.ranges.contains(probeRange))
        assertEquals(100, progress.last())
        assertFalse(File(dir, ApkDownloader.partsDirName("1.0.0", payload.size.toLong())).exists())
    }

    @Test
    fun `unknown size asks one Content-Range header then downloads in four parts`() = runBlocking {
        val fast = serve("/fast.apk", supportsRange = true)
        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/fast.apk",
            versionName = "1.0.0",
            expectedSize = null,
            allowRanged = true,
            onProgress = {},
        )

        assertArrayEquals(payload, file.readBytes())
        // 1 次 `bytes=0-0` 只拿总长（不是测速、不读正文）+ 4 个正式分片。
        assertTrue(fast.ranges.contains(probeRange))
        assertEquals(5, fast.hits.get())
        val partRanges = fast.ranges.filter { it != probeRange }
            .sortedBy { it.substringAfter("=").substringBefore("-").toLong() }
        assertEquals(
            ApkDownloader.planChunks(payload.size.toLong()).map { "bytes=${it.first}-${it.last}" },
            partRanges,
        )
    }

    @Test
    fun `single-thread source starts downloading with one request`() = runBlocking {
        val plain = serve("/plain.apk", supportsRange = false)
        val progress = Collections.synchronizedList(mutableListOf<Int>())

        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/plain.apk",
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            allowRanged = false,
            onProgress = { progress.add(it) },
        )

        assertArrayEquals(payload, file.readBytes())
        // Gitee 这类单线程源：没有探测，第一下就是整包下载。
        assertEquals(1, plain.hits.get())
        assertTrue(plain.ranges.isEmpty())
        assertEquals(100, progress.last())
        assertTrue(dir.listFiles().orEmpty().none { it.name.startsWith("parts-") })
    }

    @Test
    fun `falls back to single thread when ranged source ignores range`() = runBlocking {
        val plain = serve("/plain.apk", supportsRange = false)

        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/plain.apk",
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            allowRanged = true,
            onProgress = {},
        )

        assertArrayEquals(payload, file.readBytes())
        assertTrue(plain.hits.get() >= 1)
        assertTrue(dir.listFiles().orEmpty().none { it.name.startsWith("parts-") })
    }

    @Test
    fun `cancel discards partial parts so the next download starts over`() = runBlocking {
        val slow = serve("/slow.apk", supportsRange = true, delayEvery = 4096, delayMs = 15)
        val total = payload.size.toLong()
        val progress = Collections.synchronizedList(mutableListOf<Int>())
        val job = launch(Dispatchers.IO) {
            runCatching {
                ApkDownloader.download(
                    dir = dir,
                    url = "$base/slow.apk",
                    versionName = "1.0.0",
                    expectedSize = total,
                    allowRanged = true,
                    onProgress = { progress.add(it) },
                )
            }
        }
        withTimeout(10_000) {
            while (!progress.any { it > 0 }) delay(10)
        }
        job.cancel()
        ApkDownloader.cancelAll()
        job.cancelAndJoin()

        // 取消后分片目录立刻清空，不留下一次接着下的半截数据。
        assertFalse(File(dir, ApkDownloader.partsDirName("1.0.0", total)).exists())

        // 再点下载：4 片都从各自起点完整重下，不是从上一次的进度续传。
        val fast = serve("/fast.apk", supportsRange = true)
        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/fast.apk",
            versionName = "1.0.0",
            expectedSize = total,
            allowRanged = true,
            onProgress = {},
        )
        assertArrayEquals(payload, file.readBytes())
        val partRanges = fast.ranges
            .sortedBy { it.substringAfter("=").substringBefore("-").toLong() }
        assertEquals(
            ApkDownloader.planChunks(total).map { "bytes=${it.first}-${it.last}" },
            partRanges,
        )
        assertTrue(slow.hits.get() >= 1)
    }

    @Test
    fun `resumes partial parts from a previous run with ranged requests`() = runBlocking {
        val fast = serve("/fast.apk", supportsRange = true)
        val total = payload.size.toLong()
        val chunks = ApkDownloader.planChunks(total)
        val partsDir = File(dir, ApkDownloader.partsDirName("1.0.0", total)).apply { mkdirs() }
        val already = 5_000
        File(partsDir, "part0").writeBytes(payload.copyOfRange(0, already))

        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/fast.apk",
            versionName = "1.0.0",
            expectedSize = total,
            allowRanged = true,
            onProgress = {},
        )

        assertArrayEquals(payload, file.readBytes())
        val resumeRange = "bytes=${chunks[0].first + already}-${chunks[0].last}"
        assertTrue("part0 应从 $resumeRange 续下：${fast.ranges}", fast.ranges.contains(resumeRange))
        assertFalse(
            "part0 不该从头重下",
            fast.ranges.contains("bytes=${chunks[0].first}-${chunks[0].last}"),
        )
        assertFalse(partsDir.exists())
    }

    @Test
    fun `retries a failed part once and still completes`() = runBlocking {
        val flaky = serve("/flaky.apk", supportsRange = true, failOnce = true)

        val file = ApkDownloader.download(
            dir = dir,
            url = "$base/flaky.apk",
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            allowRanged = true,
            onProgress = {},
        )

        assertArrayEquals(payload, file.readBytes())
        // 4 个分片请求 + 其中 1 次 500 后的重试（没有探测请求）。
        assertTrue("hits=${flaky.hits.get()}", flaky.hits.get() >= 5)
    }

    // ---- 本地测试服务器 ----

    /** 未知总长时只问一次总长的 Range 头（`bytes=0-0`），不是测速探测。 */
    private val probeRange = "bytes=0-0"

    private inner class Source {
        val hits = AtomicInteger()
        val ranges: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val nonProbeFailures = AtomicInteger()
    }

    /**
     * 注册一个源：[supportsRange] 时按请求的 Range 回 206（缺省返回整包），否则一律回 200 全量。
     * [delayEvery] / [delayMs] 模拟慢速；[failOnce] 让第一个分片请求回一次 500。
     */
    private fun serve(
        path: String,
        supportsRange: Boolean,
        delayEvery: Int = 0,
        delayMs: Long = 0,
        failOnce: Boolean = false,
    ): Source {
        val src = Source()
        server.createContext(path) { ex ->
            src.hits.incrementAndGet()
            val rangeHeader = ex.requestHeaders.getFirst("Range")?.trim()
            if (rangeHeader != null) src.ranges.add(rangeHeader)
            try {
                if (supportsRange && rangeHeader != null) {
                    val start = rangeHeader.removePrefix("bytes=").substringBefore('-').toLongOrNull()
                    val endRequested = rangeHeader.removePrefix("bytes=").substringAfter('-').toLongOrNull()
                    if (start == null || endRequested == null || start > endRequested || start >= payload.size) {
                        ex.sendResponseHeaders(416, -1)
                    } else if (failOnce && src.nonProbeFailures.getAndIncrement() == 0) {
                        ex.sendResponseHeaders(500, -1)
                    } else {
                        val end = minOf(endRequested, payload.size.toLong() - 1)
                        ex.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
                        ex.responseHeaders.add("Accept-Ranges", "bytes")
                        ex.sendResponseHeaders(206, end - start + 1)
                        writeBody(ex, start.toInt(), end.toInt(), delayEvery, delayMs)
                    }
                } else {
                    ex.sendResponseHeaders(200, payload.size.toLong())
                    writeBody(ex, 0, payload.size - 1, delayEvery, delayMs)
                }
            } catch (_: IOException) {
                // 客户端断开（取消 / 只拿 Content-Range 后关闭），服务端写不完是正常的
            } finally {
                // 关闭失败（客户端已断开）不影响断言，忽略即可。
                try {
                    ex.close()
                } catch (_: IOException) {
                }
            }
        }
        return src
    }

    private fun writeBody(ex: HttpExchange, from: Int, to: Int, delayEvery: Int, delayMs: Long) {
        ex.responseBody.use { out ->
            var i = from
            while (i <= to) {
                val next = if (delayEvery > 0) minOf(to + 1, i + delayEvery) else to + 1
                out.write(payload, i, next - i)
                i = next
                if (delayEvery > 0 && delayMs > 0) {
                    try {
                        Thread.sleep(delayMs)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }
}
