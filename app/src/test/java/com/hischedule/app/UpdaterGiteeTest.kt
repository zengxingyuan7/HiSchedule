package com.hischedule.app

import com.hischedule.app.domain.DownloadSource
import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterGiteeTest {

    private val pageJson = """
        {
          "releases": [
            {
              "tag": {"name": "v1.5.0-beta1"},
              "release": {
                "path": "/zengxingyuan7/HiSchedule/releases/tag/v1.5.0-beta1",
                "created_at": "2026-12-20T16:44:17+08:00",
                "is_prerelease": true,
                "description": "## 1.5.0-beta1\n\n- 修复下载\n",
                "attach_files": [
                  {
                    "name": "HiSchedule-v1.5.0-beta1.apk",
                    "cli_download_url": "https://gitee.com/zengxingyuan7/HiSchedule/releases/download/v1.5.0-beta1/HiSchedule-v1.5.0-beta1.apk"
                  }
                ]
              }
            },
            {
              "tag": {"name": "v1.4.2"},
              "release": {
                "path": "/zengxingyuan7/HiSchedule/releases/tag/v1.4.2",
                "created_at": "2026-12-19T10:00:00+08:00",
                "is_prerelease": false,
                "description": "修复检查更新",
                "attach_files": [
                  {
                    "name": "HiSchedule-v1.4.2.apk",
                    "cli_download_url": "",
                    "download_url": "/zengxingyuan7/HiSchedule/attach_files/123/download/HiSchedule-v1.4.2.apk"
                  }
                ]
              }
            }
          ],
          "count": 2
        }
    """.trimIndent()

    @Test
    fun `parses gitee releases page json`() {
        val list = Updater.parseGiteeReleasesPage(pageJson)!!
        assertEquals(2, list.size)

        val beta = list[0]
        assertEquals("1.5.0-beta1", beta.versionName)
        assertTrue(beta.preRelease)
        assertEquals("- 修复下载", beta.notes)
        assertEquals("2026-12-20T16:44:17+08:00", beta.publishedAt)
        assertEquals(
            "https://gitee.com/zengxingyuan7/HiSchedule/releases/tag/v1.5.0-beta1",
            beta.releasePageUrl,
        )
        assertEquals(
            "https://gitee.com/zengxingyuan7/HiSchedule/releases/download/v1.5.0-beta1/HiSchedule-v1.5.0-beta1.apk",
            beta.downloadUrl,
        )

        val stable = list[1]
        assertFalse(stable.preRelease)
        assertEquals(
            "https://gitee.com/zengxingyuan7/HiSchedule/attach_files/123/download/HiSchedule-v1.4.2.apk",
            stable.downloadUrl,
        )

        assertEquals("1.4.2", Updater.pickLatest(list, UpdateChannel.STABLE)?.versionName)
        assertEquals("1.5.0-beta1", Updater.pickLatest(list, UpdateChannel.PRE_RELEASE)?.versionName)
    }

    @Test
    fun `gitee page prefers tag commit date over mirrored release created time`() {
        val json = """
            {
              "releases": [
                {
                  "tag": {
                    "name": "v1.4.2",
                    "commit": {"committed_date": "2026-12-19T18:00:13+08:00"}
                  },
                  "release": {
                    "path": "/zengxingyuan7/HiSchedule/releases/tag/v1.4.2",
                    "created_at": "2026-12-20T16:44:10+08:00",
                    "is_prerelease": false,
                    "description": "修复问题"
                  }
                }
              ],
              "count": 1
            }
        """.trimIndent()
        val list = Updater.parseGiteeReleasesPage(json)!!
        assertEquals(1, list.size)
        assertEquals("2026-12-19T18:00:13+08:00", list[0].publishedAt)
    }

    @Test
    fun `merge releases dedupes by version and keeps higher priority source fields`() {
        val api = Updater.ReleaseInfo(
            tagName = "1.4.2",
            versionName = "1.4.2",
            notes = "github 说明",
            downloadUrl = "https://github.com/download/1.4.2.apk",
            apkSha256 = "abc",
            apkSize = 123L,
            releasePageUrl = "https://github.com/releases/tag/v1.4.2",
            publishedAt = "2026-12-19T10:01:32Z",
            preRelease = false,
        )
        val older = Updater.ReleaseInfo(
            tagName = "1.3.0",
            versionName = "1.3.0",
            notes = "旧版本说明",
            downloadUrl = "https://gitee.com/download/1.3.0.apk",
            releasePageUrl = "https://gitee.com/releases/tag/v1.3.0",
            publishedAt = "2026-12-16T19:47:52+08:00",
        )
        val giteeDuplicate = Updater.ReleaseInfo(
            tagName = "1.4.2",
            versionName = "1.4.2",
            notes = "gitee 说明",
            downloadUrl = "https://gitee.com/download/1.4.2.apk",
            releasePageUrl = "https://gitee.com/releases/tag/v1.4.2",
            publishedAt = "2026-12-20T16:44:10+08:00",
            preRelease = true,
        )

        val merged = Updater.mergeReleases(
            listOf(listOf(api), emptyList(), listOf(giteeDuplicate, older)),
        )

        assertEquals(2, merged.size)
        val latest = merged[0]
        assertEquals("1.4.2", latest.versionName)
        // 高优先级源（GitHub API）的说明、日期、摘要都保留，不被镜像源覆盖
        assertEquals("github 说明", latest.notes)
        assertEquals("2026-12-19T10:01:32Z", latest.publishedAt)
        assertEquals("abc", latest.apkSha256)
        assertEquals(123L, latest.apkSize)
        assertTrue(latest.preRelease)
        assertEquals("1.3.0", merged[1].versionName)
        assertEquals("2026-12-16T19:47:52+08:00", merged[1].publishedAt)
    }

    @Test
    fun `download url follows the source chosen in settings`() {
        val list = Updater.parseGiteeReleasesPage(pageJson)!!
        // 选 Gitee：优先用 Gitee 发布信息里的附件地址，不再把多源地址都塞给下载器。
        assertEquals(
            "https://gitee.com/zengxingyuan7/HiSchedule/attach_files/123/download/HiSchedule-v1.4.2.apk",
            Updater.downloadUrl(list[1], DownloadSource.GITEE),
        )
        assertEquals(
            "https://gitee.com/zengxingyuan7/HiSchedule/releases/download/v1.5.0-beta1/HiSchedule-v1.5.0-beta1.apk",
            Updater.downloadUrl(list[0], DownloadSource.GITEE),
        )
        // 选 GitHub：固定拼 GitHub Releases 约定地址，不用 Gitee 的附件 URL。
        assertEquals(
            "https://github.com/zengxingyuan7/HiSchedule/releases/download/v1.4.2/HiSchedule-v1.4.2.apk",
            Updater.downloadUrl(list[1], DownloadSource.GITHUB),
        )
        assertEquals(
            "https://github.com/zengxingyuan7/HiSchedule/releases/download/v1.5.0-beta1/HiSchedule-v1.5.0-beta1.apk",
            Updater.downloadUrl(list[0], DownloadSource.GITHUB),
        )
    }

    @Test
    fun `release without apk has no download url`() {
        val release = Updater.ReleaseInfo(
            tagName = "1.0.0",
            versionName = "1.0.0",
            notes = "",
            downloadUrl = null,
            releasePageUrl = "https://gitee.com/zengxingyuan7/HiSchedule/releases/tag/v1.0.0",
        )
        assertNull(Updater.downloadUrl(release, DownloadSource.GITEE))
        assertNull(Updater.downloadUrl(release, DownloadSource.GITHUB))
    }

    @Test
    fun `parses gitee openapi fallback json`() {
        val apiJson = """
            [
              {
                "tag_name": "v1.4.2",
                "body": "## v1.4.2\n- 修复问题",
                "prerelease": false,
                "created_at": "2026-12-19T10:00:00+08:00"
              }
            ]
        """.trimIndent()
        val list = Updater.parseGiteeApiReleases(apiJson)!!
        assertEquals(1, list.size)
        assertEquals("1.4.2", list[0].versionName)
        assertEquals("- 修复问题", list[0].notes)
        assertEquals(
            "https://gitee.com/zengxingyuan7/HiSchedule/releases/download/v1.4.2/HiSchedule-v1.4.2.apk",
            list[0].downloadUrl,
        )
        assertNull(Updater.parseGiteeReleasesPage("<html></html>"))
    }

    @Test
    fun `three sources combine release wins and no release beats failed`() {
        val release = Updater.ReleaseInfo(
            tagName = "1.5.0-beta1",
            versionName = "1.5.0-beta1",
            notes = "",
            downloadUrl = null,
            releasePageUrl = "https://gitee.com/zengxingyuan7/HiSchedule/releases/tag/v1.5.0-beta1",
        )
        val found = Updater.FetchResult.Found(release)
        assertEquals(found, Updater.combineFetchResults(listOf(Updater.FetchResult.Failed, Updater.FetchResult.Failed, found)))
        assertEquals(
            Updater.FetchResult.NoRelease,
            Updater.combineFetchResults(listOf(Updater.FetchResult.Failed, Updater.FetchResult.NoRelease, null)),
        )
        assertEquals(
            Updater.FetchResult.Failed,
            Updater.combineFetchResults(listOf(Updater.FetchResult.Failed, null, null)),
        )
    }
}
