package com.hischedule.app

import com.hischedule.app.update.ApkDownloader
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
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
 * 多源测速择优、Range 4 分片、忽略 Range 的源回退单线程、失败重试与断点续传。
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
    fun `rankCandidates puts usable faster and drops unusable to the end`() {
        val probes = listOf(
            ApkDownloader.Probe("slow", 1_000, true, 100),
            ApkDownloader.Probe("down-a", 0, false, -1),
            ApkDownloader.Probe("fast", 9_000, true, 100),
            ApkDownloader.Probe("down-b", 0, false, -1),
        )
        assertEquals(
            listOf("fast", "slow", "down-a", "down-b"),
            ApkDownloader.rankCandidates(probes).map { it.url },
        )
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
    fun `picks the faster source and downloads it in four ranged parts`() = runBlocking {
        val slow = serve("/slow.apk", supportsRange = true, delayEvery = 16 * 1024, delayMs = 40)
        val fast = serve("/fast.apk", supportsRange = true)
        val progress = Collections.synchronizedList(mutableListOf<Int>())

        val file = ApkDownloader.download(
            dir = dir,
            urls = listOf("$base/slow.apk", "$base/fast.apk"),
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            onProgress = { progress.add(it) },
        )

        assertArrayEquals(payload, file.readBytes())
        assertTrue("快源应被选中，hits=${fast.hits.get()}", fast.hits.get() >= 1 + 4)
        assertEquals("慢源只该收到探测请求，hits=${slow.hits.get()}", 1, slow.hits.get())
        val partRanges = fast.ranges.filter { it != probeRange }
            .sortedBy { it.substringAfter("=").substringBefore("-").toLong() }
        assertEquals(
            ApkDownloader.planChunks(payload.size.toLong()).map { "bytes=${it.first}-${it.last}" },
            partRanges,
        )
        assertEquals(100, progress.last())
        assertFalse(File(dir, ApkDownloader.partsDirName("1.0.0", payload.size.toLong())).exists())
    }

    @Test
    fun `falls back to single thread for source ignoring range`() = runBlocking {
        val plain = serve("/plain.apk", supportsRange = false)
        val progress = Collections.synchronizedList(mutableListOf<Int>())

        val file = ApkDownloader.download(
            dir = dir,
            urls = listOf("$base/plain.apk"),
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            onProgress = { progress.add(it) },
        )

        assertArrayEquals(payload, file.readBytes())
        // 1 次探测（200 全量，读够 128KB 主动断开）+ 1 次单线程整包，不再多发分片请求。
        assertEquals(2, plain.hits.get())
        assertTrue(plain.ranges.all { it == probeRange })
        assertEquals(100, progress.last())
        assertTrue(dir.listFiles().orEmpty().none { it.name.startsWith("parts-") })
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
            urls = listOf("$base/fast.apk"),
            versionName = "1.0.0",
            expectedSize = total,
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
            urls = listOf("$base/flaky.apk"),
            versionName = "1.0.0",
            expectedSize = payload.size.toLong(),
            onProgress = {},
        )

        assertArrayEquals(payload, file.readBytes())
        // 1 次探测 + 4 个成功分片 + 1 次 500 重试。
        assertTrue("hits=${flaky.hits.get()}", flaky.hits.get() >= 6)
    }

    // ---- 本地测试服务器 ----

    /** 探测请求固定带的 Range 头（见 ApkDownloader.PROBE_BYTES = 128KB）。 */
    private val probeRange = "bytes=0-${128 * 1024 - 1}"

    private inner class Source {
        val hits = AtomicInteger()
        val ranges: MutableList<String> = Collections.synchronizedList(mutableListOf())
        val nonProbeFailures = AtomicInteger()
    }

    /**
     * 注册一个源：[supportsRange] 时按请求的 Range 回 206（缺省返回整包），否则一律回 200 全量。
     * [delayEvery] / [delayMs] 模拟慢源；[failOnce] 让第一个非探测的分片请求回一次 500。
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
                    } else if (failOnce && rangeHeader != probeRange &&
                        src.nonProbeFailures.getAndIncrement() == 0
                    ) {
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
                // 探测读够 128KB 就断开，服务端写不完是正常的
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
