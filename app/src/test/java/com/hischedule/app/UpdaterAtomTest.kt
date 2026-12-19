package com.hischedule.app

import com.hischedule.app.domain.UpdateChannel
import com.hischedule.app.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 更新源改走 `releases.atom` 订阅源后的解析与挑选回归：
 * 订阅源不提供资产大小 / 摘要 / pre-release 标记，版本号、下载地址、正文 HTML 转换
 * 和渠道过滤都得自己保证正确。
 */
class UpdaterAtomTest {

    private val feed = """<?xml version="1.0" encoding="UTF-8"?>
<feed xmlns="http://www.w3.org/2005/Atom" xml:lang="en-US">
  <id>tag:github.com,2008:https://github.com/zengxingyuan7/HiSchedule/releases</id>
  <title>Release notes from HiSchedule</title>
  <updated>2026-12-19T09:47:00Z</updated>
  <entry>
    <id>tag:github.com,2008:Repository/1/v1.4.1</id>
    <updated>2026-12-19T09:45:18Z</updated>
    <link rel="alternate" type="text/html" href="https://github.com/zengxingyuan7/HiSchedule/releases/tag/v1.4.1"/>
    <title>1.4.1 · 修复更新弹窗失败重试闪退</title>
    <content type="html">&lt;h2&gt;修复&lt;/h2&gt;
&lt;ul&gt;
&lt;li&gt;&lt;strong&gt;更新弹窗闪退&lt;/strong&gt;：下载失败后点重试不再退出 &amp;amp; 标红&lt;/li&gt;
&lt;/ul&gt;
&lt;p&gt;说明段落 &lt;code&gt;1.4.1&lt;/code&gt;&lt;br&gt;第二行&lt;/p&gt;</content>
  </entry>
  <entry>
    <id>tag:github.com,2008:Repository/1/v1.4.0-beta3</id>
    <updated>2026-12-18T17:48:13Z</updated>
    <link rel="alternate" type="text/html" href="https://github.com/zengxingyuan7/HiSchedule/releases/tag/v1.4.0-beta3"/>
    <title>Hi 课表 1.4.0 Beta3</title>
    <content type="html">&lt;p&gt;预发布说明&lt;/p&gt;</content>
  </entry>
</feed>"""

    @Test
    fun `解析 atom 订阅源得到版本 说明 日期 与下载地址`() {
        val releases = Updater.parseAtomFeed(feed)
        assertEquals(2, releases.size)
        val latest = releases[0]
        assertEquals("1.4.1", latest.versionName)
        assertEquals("2026-12-19T09:45:18Z", latest.publishedAt)
        assertEquals(
            "https://github.com/zengxingyuan7/HiSchedule/releases/download/v1.4.1/HiSchedule-v1.4.1.apk",
            latest.downloadUrl,
        )
        assertEquals(
            "https://github.com/zengxingyuan7/HiSchedule/releases/tag/v1.4.1",
            latest.releasePageUrl,
        )
        assertEquals(
            "## 修复\n- **更新弹窗闪退**：下载失败后点重试不再退出 & 标红\n说明段落 `1.4.1`\n第二行",
            latest.notes,
        )
    }

    @Test
    fun `正式通道跳过预发布 预发布通道两者都看并选最新`() {
        val releases = Updater.parseAtomFeed(feed)
        assertEquals("1.4.1", Updater.pickLatest(releases, UpdateChannel.STABLE)?.versionName)
        assertEquals("1.4.1", Updater.pickLatest(releases, UpdateChannel.PRE_RELEASE)?.versionName)

        val onlyBeta = releases.filter { !Updater.isStableVersion(it.versionName) }
        assertNull(Updater.pickLatest(onlyBeta, UpdateChannel.STABLE))
        assertNotNull(Updater.pickLatest(onlyBeta, UpdateChannel.PRE_RELEASE))
    }

    @Test
    fun `html 转行格式处理标题 列表 行内样式与实体`() {
        val html = "<h3>标题</h3><ol><li>第一条</li><li>第二条 &amp; 补充</li></ol>" +
            "<p><a href=\"https://example.com\">链接</a> &lt;code&gt; 与 <em>斜体</em></p>"
        assertEquals(
            "## 标题\n- 第一条\n- 第二条 & 补充\n链接 <code> 与 斜体",
            Updater.htmlToNotes(html),
        )
    }

    @Test
    fun `首行只写版本号的标题会被去掉`() {
        val xml = feed.replace(
            "&lt;h2&gt;修复&lt;/h2&gt;",
            "&lt;h2&gt;1.4.1&lt;/h2&gt;",
        )
        val latest = Updater.parseAtomFeed(xml)[0]
        assertFalse(latest.notes.contains("## 1.4.1"))
        assertEquals(
            "- **更新弹窗闪退**：下载失败后点重试不再退出 & 标红\n说明段落 `1.4.1`\n第二行",
            latest.notes,
        )
    }
}
