package de.metis.mail.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-013 (28.12.2026): Inline-Styles und Struktur-Tags fuer eine brauchbare
 * HTML-Vorschau — ohne die Sicherheitsgrenzen des Sanitizers aufzuweichen.
 */
class HtmlSanitizerStyleTest {

    private final HtmlSanitizer sanitizer = new HtmlSanitizer();

    @Test
    void keepsSafeInlineStylesButDropsUnknownProperties() {
        String out = sanitizer.sanitize("<p style=\"color:#c00;font-weight:bold;position:fixed\">Hallo</p>");
        assertTrue(out.contains("color:#c00"), out);
        assertTrue(out.contains("font-weight:bold"), out);
        assertFalse(out.contains("position"), out);
    }

    @Test
    void dropsDangerousCssDeclarationsIndividually() {
        String out = sanitizer.sanitize(
                "<div style=\"background:url(javascript:alert(1));color:red\">x</div>");
        assertFalse(out.toLowerCase().contains("javascript"), out);
        assertTrue(out.contains("color:red"), out);

        String out2 = sanitizer.sanitize("<div style=\"width:expression(alert(1));color:blue\">x</div>");
        assertFalse(out2.toLowerCase().contains("expression"), out2);
        assertTrue(out2.contains("color:blue"), out2);
    }

    @Test
    void remoteCssBackgroundDoesNotSurvive() {
        String out = sanitizer.sanitize("<div style=\"background:url(http://tracker.example/x.png)\">x</div>");
        assertFalse(out.contains("tracker.example"), out);
    }

    @Test
    void keepsStructuralTagsAndSafeTableAttributes() {
        String out = sanitizer.sanitize("<h2 align=\"center\">Titel</h2>"
                + "<table cellpadding=\"4\"><tr><td colspan=\"2\" bgcolor=\"#eeeeee\">x</td></tr></table>");
        assertTrue(out.contains("<h2 align=\"center\">"), out);
        assertTrue(out.contains("cellpadding=\"4\""), out);
        assertTrue(out.contains("colspan=\"2\""), out);
        assertTrue(out.contains("bgcolor=\"#eeeeee\""), out);
    }

    @Test
    void styleBlocksAndScriptsRemainRemoved() {
        String out = sanitizer.sanitize("<style>body{color:red}</style><script>alert(1)</script><p>ok</p>");
        assertFalse(out.toLowerCase().contains("<style"), out);
        assertFalse(out.toLowerCase().contains("script"), out);
        assertTrue(out.contains("<p>ok</p>"), out);
    }

    @Test
    void eventHandlersAndJavascriptUrlsStillDropped() {
        String out = sanitizer.sanitize("<img src=\"x\" onerror=\"alert(1)\">"
                + "<a href=\"javascript:alert(1)\">klick</a>");
        assertFalse(out.toLowerCase().contains("onerror"), out);
        assertFalse(out.toLowerCase().contains("javascript"), out);
        assertTrue(out.contains("<a>klick</a>"), out);
    }

    @Test
    void numericTableAttributesAreValidated() {
        String out = sanitizer.sanitize("<table border=\"1px;color:red\"><tr><td colspan=\"2\">x</td></tr></table>");
        assertFalse(out.contains("border="), out);
        assertTrue(out.contains("colspan=\"2\""), out);
    }
}
