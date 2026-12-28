package de.metis.mail.desktop;

import de.metis.mail.db.StoredMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-012 (28.12.2026): Lesekopf — Minimalform nur Adressen, Details mit
 * Spam-Begruendung; Umschalter persistiert.
 */
class MailHeaderViewTest {

    private UiSettings settings;

    @BeforeEach
    void setUp() throws SQLException {
        I18n.setLanguage("de");
        Theme.set(Theme.LIGHT);
        settings = new UiSettings("jdbc:sqlite::memory:");
    }

    @AfterEach
    void tearDown() {
        settings.close();
    }

    private static StoredMessage msg(int score, String reasons) {
        return new StoredMessage(1, 1, "<id@example.com>", null, null,
                "alice@example.com", "Alice", "bob@example.com", "carol@example.com",
                "Hallo Welt", Instant.parse("2026-12-28T10:15:00Z"), "Vorschau",
                score, reasons, true, false, false, null);
    }

    @Test
    void minimalShowsOnlyFromAndToAddressesByDefault() {
        MailHeaderView v = new MailHeaderView(settings);
        v.show(msg(45, "missing_auth=20,urgency_words=15"), new String[]{"pass", "fail", null});
        assertFalse(v.isDetailed());
        assertFalse(v.detailsVisible(), "Detailbereich ist in der Minimalform ausgeblendet");
        assertEquals("Von: alice@example.com", v.fromText());
        assertEquals("An: bob@example.com", v.toText());
        // M4-015: Spam-Score ist auch ohne Details sichtbar
        assertTrue(v.compactSpamVisible());
        assertEquals("Spam: 45 % (Verdächtig)", v.compactSpamText());
    }

    @Test
    void toggleShowsDetailedHeaderWithSpamReasonsAndPersists() {
        MailHeaderView v = new MailHeaderView(settings);
        v.show(msg(45, "missing_auth=20,urgency_words=15"), new String[]{"pass", "fail", null});
        v.toggleButton().doClick();

        assertTrue(v.isDetailed());
        assertTrue(v.detailsVisible());
        assertFalse(v.compactSpamVisible(), "in der Detailansicht steht der Score in der Detailzeile");
        String all = String.join("\n", v.detailTexts());
        assertTrue(all.contains("Betreff: Hallo Welt"), all);
        assertTrue(all.contains("Cc: carol@example.com"), all);
        assertTrue(all.contains("Spam-Score: 45 / 100 (Verdächtig)"), all);
        assertTrue(all.contains("Fehlende Authentifizierung +20"), all);
        assertTrue(all.contains("Dringlichkeitswörter +15"), all);
        assertTrue(all.contains("SPF: pass"), all);
        assertTrue(all.contains("DKIM: fail"), all);
        assertEquals("true", settings.get(MailHeaderView.SETTING_DETAILED, "false"));

        MailHeaderView again = new MailHeaderView(settings);
        assertTrue(again.isDetailed(), "Zustand wird aus ui_settings wiederhergestellt");
    }

    @Test
    void legacyMessageWithoutReasonsShowsHint() {
        MailHeaderView v = new MailHeaderView(settings);
        v.setDetailed(true);
        v.show(msg(74, null), new String[]{null, null, null});
        String all = String.join("\n", v.detailTexts());
        assertTrue(all.contains("74 / 100"), all);
        assertTrue(all.contains("Begründung nicht gespeichert"), all);
    }

    @Test
    void cleanMessageWithoutReasonsHasNoHint() {
        MailHeaderView v = new MailHeaderView(settings);
        v.setDetailed(true);
        v.show(msg(0, null), new String[]{null, null, null});
        String all = String.join("\n", v.detailTexts());
        assertTrue(all.contains("0 / 100 (Sauber)"), all);
        assertFalse(all.contains("Begründung nicht gespeichert"), all);
    }

    @Test
    void engineSelectionHonoursSwingOverride() {
        String previous = System.getProperty("mailclient.preview.engine");
        try {
            System.setProperty("mailclient.preview.engine", "swing");
            try (UiSettings s = new UiSettings("jdbc:sqlite::memory:")) {
                PreviewPane pane = HtmlPreviewPanes.create(s);
                assertFalse(pane.isWebEngine());
                assertNotNull(pane.editorPane());
            }
        } catch (SQLException e) {
            fail(e);
        } finally {
            if (previous == null) System.clearProperty("mailclient.preview.engine");
            else System.setProperty("mailclient.preview.engine", previous);
        }
    }
}
