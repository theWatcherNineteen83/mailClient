package de.metis.mail.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-010 (Review B2/B3): Regressionstests gegen kaputte Tags und
 * Backtracking/StackOverflow bei langen Attributen. Der fruehere Regex-Tag-Scan
 * warf bei langen unquotierten Attributen mit Quote einen StackOverflowError.
 */
class HtmlSanitizerRobustnessTest {

    private final HtmlSanitizer sanitizer = new HtmlSanitizer();

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void longUnquotedAttributeWithQuoteDoesNotOverflow() {
        // Exakt der Probe-Fall aus dem Review: langes unquotiertes Attribut, dann eine Quote.
        String evil = "<a href=" + "x".repeat(60_000) + "\"rest>";
        String out = assertDoesNotThrow(() -> sanitizer.sanitize(evil));
        assertNotNull(out);
        assertFalse(out.contains("<a href=\"xxx"), "unsicheres/ueberlanges Attribut nicht unveraendert durchreichen");
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void manySpacesInTagDoNotHang() {
        String evil = "<div" + " ".repeat(200_000) + "title=\"ok\">hallo</div>";
        String out = assertDoesNotThrow(() -> sanitizer.sanitize(evil));
        assertTrue(out.contains("hallo"));
        assertTrue(out.contains("</div>"));
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void longQuotedValueIsHandledLinearly() {
        String evil = "<img src=\"cid:" + "a".repeat(500_000) + "\">";
        assertDoesNotThrow(() -> sanitizer.sanitize(evil));
    }

    @Test
    void unterminatedTagStaysLiteralTextAndHidesNothing() {
        String out = sanitizer.sanitize("<div title=\"unterminated > <script>alert(1)</script>");
        assertFalse(out.toLowerCase().contains("<script"), "Script darf nie ausgeben werden");
    }

    @Test
    void brokenNestedTagIsStripped() {
        String out = sanitizer.sanitize("<scr<script>ipt>alert(1)</scr</script>ipt>");
        assertFalse(out.toLowerCase().contains("<script"));
        assertFalse(out.toLowerCase().contains("<scr"));
    }

    @Test
    void normalHtmlStillWorksAfterScannerRewrite() {
        String html = "<p>Hallo <b>Welt</b> <a href=\"https://example.com\" onclick=\"evil()\">Link</a>"
                + "<img src='https://tracker.example/pixel.gif' alt='x'/></p>";
        String out = sanitizer.sanitize(html);
        assertTrue(out.contains("<b>Welt</b>"));
        assertTrue(out.contains("href=\"https://example.com\""));
        assertFalse(out.contains("onclick"));
        assertTrue(out.contains("<img"));
        assertTrue(out.contains("/>"), "self-closing bleibt erhalten");
        String stripped = sanitizer.sanitize(html, true);
        assertFalse(stripped.contains("tracker.example"), "Tracking-Pixel im Vorschau-Modus entfernt");
    }

    @Test
    void quotedGreaterThanInsideAttributeDoesNotEndTag() {
        String out = sanitizer.sanitize("<a title=\"a > b\" href=\"https://x.de\">t</a>");
        assertTrue(out.contains("title=\"a &gt; b\""));
        assertTrue(out.contains("href=\"https://x.de\""));
    }
}
