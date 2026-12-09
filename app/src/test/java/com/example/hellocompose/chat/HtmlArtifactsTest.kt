package com.example.hellocompose.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlArtifactsTest {

    @Test
    fun markerRoundTripRemovesPayloadFromText() {
        val artifact = HtmlArtifact("html/abc.html", "Сводка | день")
        val result = "${HtmlArtifacts.marker(artifact)}\nHTML показан в чате."
        val (parsed, clean) = HtmlArtifacts.parseMarker(result)

        assertEquals("html/abc.html", parsed?.path)
        assertEquals("Сводка | день", parsed?.title)
        assertEquals("HTML показан в чате.", clean)
    }

    @Test
    fun markerCarriesExpandFlag() {
        val artifact = HtmlArtifact("html/abc.html", "Виджет", expand = true)
        val (parsed, _) = HtmlArtifacts.parseMarker(HtmlArtifacts.marker(artifact))

        assertEquals("html/abc.html", parsed?.path)
        assertEquals("Виджет", parsed?.title)
        assertTrue(parsed?.expand == true)
    }

    @Test
    fun parsesLegacyMarkerWithoutExpand() {
        val (parsed, _) = HtmlArtifacts.parseMarker("[[html:html/old.html|Старое]]")

        assertEquals("html/old.html", parsed?.path)
        assertEquals(false, parsed?.expand)
    }

    @Test
    fun rejectsUnsafeMarkerPath() {
        val (parsed, clean) = HtmlArtifacts.parseMarker("[[html:../secret.html|bad]]")
        assertNull(parsed)
        assertTrue(clean.contains("[[html:"))
    }

    @Test
    fun sanitizeKeepsInlineJsButRemovesFramesAndAutoNavigation() {
        val html = """
            <div onclick="go()">ok</div>
            <script>interactive()</script>
            <iframe src="https://example.com"></iframe>
            <meta http-equiv="refresh" content="0;url=https://example.com">
            <base href="https://example.com/">
        """.trimIndent()
        val clean = HtmlArtifacts.sanitize(html)

        // JS нужен для интерактивности; безопасность обеспечивает CSP + WebView.
        assertTrue(clean.contains("<script", ignoreCase = true))
        assertTrue(clean.contains("onclick", ignoreCase = true))
        assertFalse(clean.contains("<iframe", ignoreCase = true))
        assertFalse(clean.contains("http-equiv=\"refresh\"", ignoreCase = true))
        assertFalse(clean.contains("<base", ignoreCase = true))
        assertTrue(clean.contains("ok"))
    }

    @Test
    fun addsContentSecurityPolicy() {
        val html = HtmlArtifacts.withBaseStyle("<b>x</b>", dark = true, accentHex = "#FFA000")
        assertTrue(html.contains("Content-Security-Policy"))
        assertTrue(html.contains("connect-src 'none'"))
        assertTrue(html.contains("script-src 'unsafe-inline'"))
    }

    @Test
    fun cspBlocksRemoteAssetsByDefault() {
        val csp = HtmlArtifacts.csp(allowNetwork = false)
        assertTrue(csp.contains("connect-src 'none'"))
        assertFalse(csp.contains("http:"))
        assertFalse(csp.contains("https:"))
    }

    @Test
    fun cspAllowsOnlyRemoteAssetsWhenNetworkEnabled() {
        val csp = HtmlArtifacts.csp(allowNetwork = true)
        assertTrue(csp.contains("img-src data: https: http:"))
        assertTrue(csp.contains("style-src 'unsafe-inline' https: http:"))
        // Внешние скрипты и канал connect остаются закрыты.
        assertTrue(csp.contains("script-src 'unsafe-inline';"))
        assertTrue(csp.contains("connect-src 'none'"))
    }

    @Test
    fun wrapsFragmentWithThemeStyle() {
        val html = HtmlArtifacts.withBaseStyle("<h1>Привет</h1>", dark = true, accentHex = "#FFA000")
        assertTrue(html.contains("<!DOCTYPE html>"))
        assertTrue(html.contains("background:transparent"))
        assertTrue(html.contains("#EDEDED"))
        assertTrue(html.contains("<h1>Привет</h1>"))
    }

    @Test
    fun injectsStyleIntoFullDocumentBeforeModelCss() {
        val source = "<html><head><style>h1{color:red}</style></head><body>x</body></html>"
        val html = HtmlArtifacts.withBaseStyle(source, dark = false, accentHex = "#E07000")
        val base = html.indexOf("font-family:-apple-system")
        val model = html.indexOf("h1{color:red}")
        assertTrue(base >= 0)
        assertTrue(model > base)
        assertEquals(1, Regex("(?i)</head>").findAll(html).count())
    }
}
