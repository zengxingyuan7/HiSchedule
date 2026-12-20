package com.hischedule.app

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
    fun `download candidates prefer gitee then github`() {
        val list = Updater.parseGiteeReleasesPage(pageJson)!!
        assertEquals(
            listOf(
                "https://gitee.com/zengxingyuan7/HiSchedule/releases/download/v1.4.2/HiSchedule-v1.4.2.apk",
                "https://gitee.com/zengxingyuan7/HiSchedule/attach_files/123/download/HiSchedule-v1.4.2.apk",
                "https://github.com/zengxingyuan7/HiSchedule/releases/download/v1.4.2/HiSchedule-v1.4.2.apk",
            ),
            Updater.downloadCandidates(list[1]),
        )
        assertTrue(Updater.downloadCandidates(list[0]).first().startsWith("https://gitee.com/"))
        assertTrue(Updater.downloadCandidates(list[0]).contains("https://github.com/zengxingyuan7/HiSchedule/releases/download/v1.5.0-beta1/HiSchedule-v1.5.0-beta1.apk"))
    }

    @Test
    fun `release without apk has no download candidates`() {
        val release = Updater.ReleaseInfo(
            tagName = "1.0.0",
            versionName = "1.0.0",
            notes = "",
            downloadUrl = null,
            releasePageUrl = "https://gitee.com/zengxingyuan7/HiSchedule/releases/tag/v1.0.0",
        )
        assertTrue(Updater.downloadCandidates(release).isEmpty())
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
