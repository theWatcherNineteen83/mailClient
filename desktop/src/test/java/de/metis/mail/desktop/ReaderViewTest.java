package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import de.metis.mail.db.SyncItem;
import de.metis.mail.model.MailMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-017 (Review C8): Der Lesebereich liegt in ReaderView — Verhalten unveraendert.
 * M4-010-Regression: Remote-Bilder bleiben standardmaessig gesperrt.
 */
class ReaderViewTest {

    @TempDir
    Path dir;

    private MailStore store;
    private UiSettings settings;
    private long folderId;
    private final List<String> statusRight = new ArrayList<>();
    private final List<String> statusLeft = new ArrayList<>();

    @BeforeEach
    void open() throws SQLException {
        I18n.setLanguage("de");
        store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"));
        settings = new UiSettings("jdbc:sqlite::memory:");
        long accountId = store.createAccount("test", "imap", "imap.example.com", 143,
                "smtp.example.com", 587, "user@example.com");
        folderId = store.getOrCreateFolder(accountId, "INBOX");
    }

    @AfterEach
    void close() {
        settings.close();
        store.close();
    }

    private ReaderView view() {
        return new ReaderView(store, settings, () -> false, () -> null,
                statusLeft::add, statusRight::add, () -> { });
    }

    private StoredMessage insert(MailMessage.Builder b) throws SQLException {
        store.upsertMessages(folderId, List.of(new SyncItem(b.build(), 0)));
        return store.listMessages(folderId, 10, 0).get(0);
    }

    private static MailMessage.Builder msg(String subject) {
        return MailMessage.builder()
                .from("Alice", "alice@example.com")
                .to("Bob", "bob@example.com")
                .subject(subject)
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"));
    }

    @Test
    void plainTextMailShowsBodyAndSelectionStatus() throws SQLException {
        StoredMessage m = insert(msg("Nur Text").plainTextBody("Hallo Welt"));
        ReaderView rv = view();
        rv.show(m);
        assertTrue(rv.pane().getText().contains("Hallo Welt"));
        assertTrue(statusRight.contains(I18n.tr("status.selected", "Nur Text")));
    }

    @Test
    void remoteImagesAreBlockedByDefault() throws SQLException {
        StoredMessage m = insert(msg("Tracking")
                .htmlBody("<p>Hi</p><img src=\"https://tracker.example/pixel.png\">"));
        ReaderView rv = view();
        rv.show(m);
        assertFalse(rv.pane().getText().contains("tracker.example"),
                "Remote-Bild darf ohne Opt-in nicht geladen werden (M4-010)");
        assertTrue(statusRight.contains(I18n.tr("preview.remote.blocked", 1)),
                "Statuszeile muss die blockierten Bilder melden");
    }

    @Test
    void optInPerSenderLoadsRemoteImages() throws SQLException {
        StoredMessage m = insert(msg("Tracking")
                .htmlBody("<p>Hi</p><img src=\"https://tracker.example/pixel.png\">"));
        settings.put("preview.images.alice@example.com", "true");
        ReaderView rv = view();
        rv.show(m);
        assertTrue(rv.pane().getText().contains("tracker.example"),
                "Nach Opt-in darf das Bild des Absenders geladen werden (M4-010)");
        assertFalse(statusRight.contains(I18n.tr("preview.remote.blocked", 1)));
    }

    @Test
    void readerShowsMinimalHeaderWithAddresses() throws SQLException {
        StoredMessage m = insert(msg("Header").plainTextBody("Hallo"));
        ReaderView rv = view();
        rv.show(m);
        assertEquals("Von: alice@example.com", rv.headerView().fromText());
        assertEquals("An: bob@example.com", rv.headerView().toText());
        assertFalse(rv.headerView().isDetailed());
    }

    @Test
    void clearEmptiesTheReader() throws SQLException {
        StoredMessage m = insert(msg("Nur Text").plainTextBody("Hallo Welt"));
        ReaderView rv = view();
        rv.show(m);
        rv.clear();
        assertFalse(rv.pane().getText().contains("Hallo Welt"));
    }
}
