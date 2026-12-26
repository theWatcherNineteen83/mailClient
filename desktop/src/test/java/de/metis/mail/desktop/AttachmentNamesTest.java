package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-009 (Review B1): Dateinamen aus Mails duerfen beim Schreiben auf die Platte
 * keine Pfade, Traversierung oder Steuerzeichen enthalten.
 */
class AttachmentNamesTest {

    @Test
    void pathTraversalIsFlattened() {
        assertEquals("evil.txt", AttachmentNames.sanitize("../../evil.txt"));
        assertEquals("evil.txt", AttachmentNames.sanitize("..\\..\\windows\\evil.txt"));
        assertEquals("passwd", AttachmentNames.sanitize("/etc/passwd"));
        assertEquals("boot.ini", AttachmentNames.sanitize("C:\\windows\\boot.ini"));
    }

    @Test
    void controlCharactersAndNulAreRemoved() {
        String out = AttachmentNames.sanitize("rechnung\u0000.pdf");
        assertEquals("rechnung.pdf", out);
        assertEquals("report.pdf", AttachmentNames.sanitize("report.pdf"));
        assertFalse(AttachmentNames.sanitize("a\u202Egpj.exe").contains("\u202E"), "RTL-Override entfernt");
    }

    @Test
    void leadingDotsAndEmptyNamesGetSafeFallback() {
        assertEquals("htaccess", AttachmentNames.sanitize(".htaccess"));
        assertEquals("anhang", AttachmentNames.sanitize("..."));
        assertEquals("anhang", AttachmentNames.sanitize(null));
        assertEquals("anhang", AttachmentNames.sanitize("   "));
        assertEquals("anhang", AttachmentNames.sanitize("/"));
    }

    @Test
    void normalNamesSurviveUnchanged() {
        assertEquals("rechnung.pdf", AttachmentNames.sanitize("rechnung.pdf"));
        assertEquals("Foto 2026.png", AttachmentNames.sanitize("Foto 2026.png"));
        assertEquals("bericht.docx", AttachmentNames.sanitize("bericht.docx"));
    }

    @Test
    void overlongNamesAreCappedKeepingExtension() {
        String longName = "a".repeat(500) + ".pdf";
        String out = AttachmentNames.sanitize(longName);
        assertTrue(out.length() <= 120);
        assertTrue(out.endsWith(".pdf"));
    }

    @Test
    void sanitizedNamesAreAlwaysFlatAndSafe() {
        String[] hostile = {"../../x", "..\\y", "/etc/passwd", "C:\\a\\b.txt", "\u0000", ".", "..",
                "a\u0000b.exe", "  ", "con:aux.txt", "x".repeat(1000)};
        for (String h : hostile) {
            String s = AttachmentNames.sanitize(h);
            assertTrue(AttachmentNames.isFlatSafeName(s), "unsicher nach Sanitize: " + s);
        }
    }
}
