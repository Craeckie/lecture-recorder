package org.Craeckie.lecturerecorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionShortLinksTest {
    @Test
    fun `accepts a full shorten URL`() {
        assertEquals(
            "abc123",
            SessionShortLinks.nameFrom("https://lt2srv.iar.kit.edu/webapi/shorten/abc123"),
        )
    }

    @Test
    fun `accepts a bare name`() {
        assertEquals("abc123", SessionShortLinks.nameFrom("abc123"))
    }

    @Test
    fun `accepts a trailing slash and a query string`() {
        assertEquals(
            "abc123",
            SessionShortLinks.nameFrom("https://lt2srv.iar.kit.edu/webapi/shorten/abc123/"),
        )
        assertEquals(
            "abc123",
            SessionShortLinks.nameFrom("https://lt2srv.iar.kit.edu/webapi/shorten/abc123?x=1"),
        )
    }

    @Test
    fun `rejects a presenter page`() {
        // /present/<id> is deliberately not collected -- see SessionShortLinks' comment.
        assertNull(SessionShortLinks.nameFrom("https://lt2srv.iar.kit.edu/present/abc123"))
    }

    @Test
    fun `rejects other hosts`() {
        assertNull(SessionShortLinks.nameFrom("https://example.com/webapi/shorten/abc123"))
    }

    @Test
    fun `rejects empty input`() {
        assertNull(SessionShortLinks.nameFrom(""))
        assertNull(SessionShortLinks.nameFrom("   "))
    }

    @Test
    fun `rejects a bare name containing a slash`() {
        assertNull(SessionShortLinks.nameFrom("foo/bar"))
    }

    @Test
    fun `remember inserts a new name at the front`() {
        val result = SessionShortLinks.remember(emptyList(), "a", now = 1L)
        assertEquals(listOf(SessionShortLink("a", 1L)), result)
    }

    @Test
    fun `remember moves an existing name to the front and dedups`() {
        val entries = listOf(SessionShortLink("a", 1L), SessionShortLink("b", 2L))
        val result = SessionShortLinks.remember(entries, "a", now = 3L)
        assertEquals(listOf(SessionShortLink("a", 3L), SessionShortLink("b", 2L)), result)
    }

    @Test
    fun `urlFor round-trips through nameFrom`() {
        val url = "https://lt2srv.iar.kit.edu/webapi/shorten/xyz"
        assertEquals(url, SessionShortLinks.urlFor(SessionShortLinks.nameFrom(url)!!))
    }

    private val tenant = "example.lecture-translator.carnegie-ai.com"

    @Test
    fun `tenant host gets a host-qualified id that round-trips`() {
        val url = "https://$tenant/webapi/shorten/xyz"
        val id = SessionShortLinks.nameFrom(url)
        assertEquals("$tenant/xyz", id)
        assertEquals(url, SessionShortLinks.urlFor(id!!))
    }

    @Test
    fun `legacy bare name still maps to the default host`() {
        assertEquals(
            "https://lt2srv.iar.kit.edu/webapi/shorten/abc",
            SessionShortLinks.urlFor("abc"),
        )
    }

    @Test
    fun `mobile session page is opened but not collected`() {
        val url = "https://$tenant/mobile/session/42"
        assertNull(SessionShortLinks.nameFrom(url))
        assertEquals(url, SessionShortLinks.resolve(url))
    }

    @Test
    fun `app link is unwrapped, encoded or plain`() {
        val want = "https://$tenant/mobile/session/42"
        assertEquals(
            want,
            SessionShortLinks.resolve(
                "https://lectureviewer.app.link/abc?link_record=$tenant/mobile/session/42",
            ),
        )
        assertEquals(
            want,
            SessionShortLinks.resolve(
                "https://lectureviewer.app.link/abc?x=1&link_record=https%3A%2F%2F$tenant%2Fmobile%2Fsession%2F42",
            ),
        )
    }

    @Test
    fun `app link to a foreign host or without record is rejected`() {
        assertNull(SessionShortLinks.resolve("https://lectureviewer.app.link/abc?link_record=evil.com/x"))
        assertNull(SessionShortLinks.resolve("https://lectureviewer.app.link/abc"))
        assertNull(SessionShortLinks.resolve("https://evil.com/webapi/shorten/abc"))
        assertNull(SessionShortLinks.resolve("https://evil.com/?link_record=$tenant/x"))
    }

    @Test
    fun `lookalike tenant hosts are rejected`() {
        val domain = "lecture-translator.carnegie-ai.com"
        listOf(
            "evil-$domain",
            "a.$domain.evil.com",
            "evil.com\\.$domain",
            "evil.com@a.$domain",
            "a.b.$domain",
            domain,
        ).forEach { host ->
            assertNull(host, SessionShortLinks.resolve("https://$host/webapi/shorten/abc"))
            assertNull(host, SessionShortLinks.nameFrom("https://$host/webapi/shorten/abc"))
            assertNull(
                host,
                SessionShortLinks.resolve("https://lectureviewer.app.link/x?link_record=$host/y"),
            )
        }
    }

    @Test
    fun `firstUrl finds a link in shared text`() {
        assertEquals(
            "https://$tenant/webapi/shorten/n",
            SessionShortLinks.firstUrl("Join: https://$tenant/webapi/shorten/n now"),
        )
        assertNull(SessionShortLinks.firstUrl("no link"))
    }
}
