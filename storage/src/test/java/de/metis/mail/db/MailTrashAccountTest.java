package de.metis.mail.db;

import de.metis.mail.model.MailMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-003 (Review A3): Der Papierkorb muss die soft-geloeschten Mails ALLER Ordner
 * eines Kontos zeigen — setDeleted verschiebt folder_id nicht, die alte
 * folder-scoped Suche im Papierkorb-Ordner fand deshalb nichts.
 */
class MailTrashAccountTest {

    @TempDir
    Path dir;

    private MailStore store;
    private long acc;
    private long inbox;
    private long sent;

    @BeforeEach
    void open() throws SQLException {
        store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"));
        acc = store.createAccount("trashacc", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
        inbox = store.getOrCreateFolder(acc, "Posteingang");
        sent = store.getOrCreateFolder(acc, "Gesendet");
        store.getOrCreateFolder(acc, "Papierkorb");
        store.upsertMessages(inbox, List.of(new SyncItem(msg("<a1@x>", "Eins"), 0)));
        store.upsertMessages(sent, List.of(new SyncItem(msg("<a2@x>", "Zwei"), 0)));
    }

    private static MailMessage msg(String id, String subject) {
        return MailMessage.builder()
                .from("Alice", "alice@example.com")
                .to("Bob", "bob@example.com")
                .subject(subject)
                .plainTextBody("body")
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"))
                .addHeader("Message-ID", id)
                .build();
    }

    private long idOf(String subject) throws SQLException {
        for (StoredMessage m : store.listMessages(inbox, 10, 0)) {
            if (subject.equals(m.subject())) return m.id();
        }
        for (StoredMessage m : store.listMessages(sent, 10, 0)) {
            if (subject.equals(m.subject())) return m.id();
        }
        throw new IllegalStateException("nicht gefunden: " + subject);
    }

    @Test
    void deletedMailFromInboxShowsInAccountTrash() throws SQLException {
        store.setDeleted(idOf("Eins"), true);
        assertEquals(1, store.countDeletedInAccount(acc));
        assertEquals(1, store.listDeletedInAccount(acc, 10, 0).size());
        assertEquals("Eins", store.listDeletedInAccount(acc, 10, 0).get(0).subject());
        // Der Papierkorb-ORDNER selbst ist leer — die alte Suche fand genau deshalb nichts.
        long trashFolder = store.getOrCreateFolder(acc, "Papierkorb");
        assertEquals(0, store.countDeleted(trashFolder));
    }

    @Test
    void deletedMailsFromAllFoldersAreCollected() throws SQLException {
        store.setDeleted(idOf("Eins"), true);
        store.setDeleted(idOf("Zwei"), true);
        assertEquals(2, store.countDeletedInAccount(acc));
        assertEquals(2, store.listDeletedInAccount(acc, 10, 0).size());
    }

    @Test
    void restoreReturnsMailToOriginalFolder() throws SQLException {
        long id = idOf("Zwei");
        store.setDeleted(id, true);
        store.restore(id);
        assertEquals(0, store.countDeletedInAccount(acc));
        assertEquals(1, store.listMessages(sent, 10, 0).size(), "Mail ist wieder im Gesendet-Ordner");
    }

    @Test
    void emptyAccountTrashPurgesAllDeleted() throws SQLException {
        store.setDeleted(idOf("Eins"), true);
        store.setDeleted(idOf("Zwei"), true);
        assertEquals(2, store.purgeDeletedInAccount(acc));
        assertEquals(0, store.countDeletedInAccount(acc));
        assertEquals(0, store.countAll());
    }

    @Test
    void otherAccountTrashIsNotAffected() throws SQLException {
        long acc2 = store.createAccount("other", "imap", "imap.y.de", 993, "smtp.y.de", 465, "v@y.de");
        long inbox2 = store.getOrCreateFolder(acc2, "Posteingang");
        store.upsertMessages(inbox2, List.of(new SyncItem(msg("<b1@y>", "Fremd"), 0)));
        store.setDeleted(idOf("Eins"), true);
        assertEquals(1, store.countDeletedInAccount(acc));
        assertEquals(0, store.countDeletedInAccount(acc2));
        assertEquals(0, store.purgeDeletedInAccount(acc2));
        assertEquals(1, store.countDeletedInAccount(acc));
    }
}
