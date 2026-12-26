package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-012 (Review E/F1): Demo-Daten sind fiktiv (oeffentliches Repo!), und der
 * Seed laeuft nur einmalig — ein geloeschtes Demo-Konto kommt nicht zurueck.
 */
class DemoDataTest {

    @TempDir
    Path dir;

    private MailStore store;
    private UiSettings settings;

    private void open() throws SQLException {
        String jdbc = "jdbc:sqlite:" + dir.resolve("mail.db");
        store = new MailStore(jdbc, dir.resolve("attachments"));
        settings = new UiSettings(jdbc);
    }

    @Test
    void seedOnceDoesNotReseedAfterDelete() throws SQLException {
        open();
        assertTrue(DemoData.seedOnce(store, settings), "erster Start saet");
        assertEquals(1, store.listAccounts().size());
        assertFalse(DemoData.seedOnce(store, settings), "zweiter Start saet nicht erneut");
        assertEquals(1, store.listAccounts().size());

        long acc = store.listAccounts().get(0).id();
        store.deleteAccount(acc);
        assertFalse(DemoData.seedOnce(store, settings), "geloeschtes Demo-Konto bleibt geloescht");
        assertEquals(0, store.listAccounts().size());
    }

    @Test
    void demoDataContainsOnlyFictionalAddresses() throws SQLException {
        open();
        DemoData.seedOnce(store, settings);
        MailStore.StoredAccount acc = store.listAccounts().get(0);
        assertEquals("Demo-Konto", acc.name());
        assertTrue(acc.email().endsWith("@example.com"), "RFC-2606-Adresse erwartet: " + acc.email());
        assertTrue(acc.host().endsWith(".example.com"));

        for (long folderId : store.foldersOf(acc.id()).values()) {
            List<StoredMessage> rows = store.listMessages(folderId, 100, 0);
            for (StoredMessage m : rows) {
                String from = m.fromAddr() == null ? "" : m.fromAddr();
                assertTrue(from.endsWith(".example") || from.endsWith("@example.com"),
                        "nicht-fiktive Absenderadresse im Demo-Bestand: " + from);
                String haystack = (m.subject() + " " + m.preview() + " " + m.fromName()).toLowerCase();
                assertFalse(haystack.contains("georg"), "personenbezogener Name im Demo-Bestand");
                assertFalse(haystack.contains("sumone"), "echte Domain im Demo-Bestand");
            }
        }
    }
}
