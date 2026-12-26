package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import de.metis.mail.db.SyncItem;
import de.metis.mail.model.MailMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.*;
import java.awt.*;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-017 (Review C8): Die Anhang-Leiste liegt in AttachmentBar.
 * R-016/D5-Regression: wrap() darf bei Layoutwechseln keine Komponenten stapeln.
 */
class AttachmentBarTest {

    @TempDir
    Path dir;

    private MailStore store;
    private long folderId;

    @BeforeEach
    void open() throws SQLException {
        store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"));
        long accountId = store.createAccount("test", "imap", "imap.example.com", 143,
                "smtp.example.com", 587, "user@example.com");
        folderId = store.getOrCreateFolder(accountId, "INBOX");
    }

    @AfterEach
    void close() {
        store.close();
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
                .plainTextBody("body")
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"));
    }

    private static int countButtons(Container root) {
        int n = 0;
        for (Component c : root.getComponents()) {
            // Nur die Aktions-Buttons zaehlen — Scrollbar-Pfeile (MetalScrollButton)
            // sind technisch auch JButtons und gehoeren nicht zur Anhang-Leiste.
            if (c instanceof JButton b
                    && (I18n.tr("attach.open").equals(b.getText()) || I18n.tr("attach.save").equals(b.getText()))) {
                n++;
            }
            if (c instanceof Container child) n += countButtons(child);
        }
        return n;
    }

    @Test
    void wrapDoesNotStackComponentsAcrossLayoutChanges() {
        AttachmentBar bar = new AttachmentBar(store, new JPanel(), s -> { });
        bar.wrap(new JScrollPane(new JEditorPane()));
        bar.wrap(new JScrollPane(new JEditorPane()));
        bar.wrap(new JScrollPane(new JEditorPane()));
        // Genau Oeffnen + Speichern, egal wie oft das Layout neu aufgebaut wird (R-016/D5).
        assertEquals(2, countButtons(bar.panel()));
        assertEquals(3, bar.panel().getComponentCount());
    }

    @Test
    void loadShowsAttachmentsAndMakesPanelVisible() throws SQLException {
        StoredMessage m = insert(msg("Mit Anhang")
                .addAttachment("note.txt", "text/plain", 5, new byte[]{1, 2, 3, 4, 5}));
        AttachmentBar bar = new AttachmentBar(store, new JPanel(), s -> { });
        bar.wrap(new JScrollPane(new JEditorPane()));
        bar.load(m);
        assertEquals(1, bar.count());
        assertTrue(bar.panel().isVisible());
    }

    @Test
    void loadWithoutAttachmentsHidesPanel() throws SQLException {
        StoredMessage m = insert(msg("Ohne Anhang"));
        AttachmentBar bar = new AttachmentBar(store, new JPanel(), s -> { });
        bar.wrap(new JScrollPane(new JEditorPane()));
        bar.load(m);
        assertEquals(0, bar.count());
        assertFalse(bar.panel().isVisible());
    }
}
