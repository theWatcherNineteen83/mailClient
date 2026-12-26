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
 * R-007 (Review A7): rethread verdrahtet MessageThreader mit der Ablage —
 * eine Antwort-Kette bekommt eine gemeinsame Thread-ID (kleinste DB-ID),
 * unabhaengige Mails ihre eigene.
 */
class MailStoreRethreadTest {

    @TempDir
    Path dir;

    private MailStore store;
    private long inbox;

    @BeforeEach
    void open() throws SQLException {
        store = new MailStore(dir.resolve("mail.db"), null);
        long acc = store.createAccount("thread", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
        inbox = store.getOrCreateFolder(acc, "Posteingang");
    }

    private static MailMessage msg(String id, String inReplyTo, String subject) {
        MailMessage.Builder b = MailMessage.builder()
                .from("Alice", "alice@example.com")
                .to("Bob", "bob@example.com")
                .subject(subject)
                .plainTextBody("body")
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"))
                .addHeader("Message-ID", id);
        if (inReplyTo != null) b.addHeader("In-Reply-To", inReplyTo);
        return b.build();
    }

    @Test
    void replyChainSharesThreadId() throws SQLException {
        store.upsertMessages(inbox, List.of(
                new SyncItem(msg("<root@x>", null, "Wurzel"), 0),
                new SyncItem(msg("<r1@x>", "<root@x>", "Re: Wurzel"), 0),
                new SyncItem(msg("<r2@x>", "<r1@x>", "Re: Wurzel"), 0),
                new SyncItem(msg("<solo@x>", null, "Allein"), 0)));

        int assigned = store.rethread(inbox);
        assertEquals(4, assigned);

        List<StoredMessage> rows = store.listMessages(inbox, 10, 0);
        Long rootId = null;
        Long soloId = null;
        long rootDbId = Long.MAX_VALUE;
        for (StoredMessage m : rows) {
            assertNotNull(m.threadId(), "thread_id muss im App-Pfad gefuellt sein (A7)");
            if ("<root@x>".equals(m.messageId())) { rootId = m.threadId(); rootDbId = m.id(); }
            if ("<solo@x>".equals(m.messageId())) soloId = m.threadId();
            if (m.messageId().startsWith("<r")) {
                // Antworten teilen den Thread der Wurzel
                assertEquals(rootId == null ? m.threadId() : rootId, m.threadId());
            }
        }
        assertNotNull(rootId);
        assertEquals(rootDbId, rootId.longValue(), "Thread-ID = kleinste DB-ID der Konversation");
        assertNotEquals(rootId, soloId, "unabhaengige Mail eigener Thread");
        assertEquals(3, store.getThread(rootId).size());
    }

    @Test
    void rethreadIsIdempotent() throws SQLException {
        store.upsertMessages(inbox, List.of(
                new SyncItem(msg("<a@x>", null, "A"), 0),
                new SyncItem(msg("<b@x>", "<a@x>", "B"), 0)));
        store.rethread(inbox);
        List<StoredMessage> first = store.listMessages(inbox, 10, 0);
        store.rethread(inbox);
        List<StoredMessage> second = store.listMessages(inbox, 10, 0);
        for (int i = 0; i < first.size(); i++) {
            assertEquals(first.get(i).threadId(), second.get(i).threadId());
        }
    }
}
