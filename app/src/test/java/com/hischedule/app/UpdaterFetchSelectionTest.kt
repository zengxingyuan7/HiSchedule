package com.hischedule.app

import com.hischedule.app.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双源更新检测的结果合并。
 *
 * 背景：API 源在代理环境下常 403 秒回，Atom 源随后成功。`select` 取的是「第一个完成」，
 * 旧写法把先到的 `Failed` 直接返回，Atom 被取消，双源并行等于没生效。
 * 这里锁住合并规则：只有两边都失败才算失败，任一源拿到发布就用它。
 */
class UpdaterFetchSelectionTest {

    private val release = Updater.ReleaseInfo(
        tagName = "v1.4.3",
        versionName = "1.4.3",
        notes = "",
        downloadUrl = null,
        releasePageUrl = "https://example.com/releases",
    )

    private val found = Updater.FetchResult.Found(release)

    @Test
    fun `failed first does not hide the other source's release`() {
        assertTrue(Updater.combineFetchResults(Updater.FetchResult.Failed, found) is Updater.FetchResult.Found)
        assertTrue(Updater.combineFetchResults(null, found) is Updater.FetchResult.Found)
    }

    @Test
    fun `no release first does not hide the other source's release`() {
        assertTrue(Updater.combineFetchResults(Updater.FetchResult.NoRelease, found) is Updater.FetchResult.Found)
    }

    @Test
    fun `no release wins over a failed source`() {
        assertEquals(
            Updater.FetchResult.NoRelease,
            Updater.combineFetchResults(Updater.FetchResult.Failed, Updater.FetchResult.NoRelease),
        )
        assertEquals(
            Updater.FetchResult.NoRelease,
            Updater.combineFetchResults(Updater.FetchResult.NoRelease, null),
        )
    }

    @Test
    fun `only both failing is a failure`() {
        assertEquals(
            Updater.FetchResult.Failed,
            Updater.combineFetchResults(Updater.FetchResult.Failed, null),
        )
        assertEquals(
            Updater.FetchResult.Failed,
            Updater.combineFetchResults(null, null),
        )
    }

    @Test
    fun `both no release stays no release`() {
        assertEquals(
            Updater.FetchResult.NoRelease,
            Updater.combineFetchResults(Updater.FetchResult.NoRelease, Updater.FetchResult.NoRelease),
        )
    }

    @Test
    fun `first found is preferred when both found`() {
        val other = Updater.ReleaseInfo(
            tagName = "v1.4.4",
            versionName = "1.4.4",
            notes = "",
            downloadUrl = null,
            releasePageUrl = "https://example.com/other",
        )
        val result = Updater.combineFetchResults(found, Updater.FetchResult.Found(other))
        assertEquals(found, result)
    }
}
