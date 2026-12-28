package de.metis.mail.db;

import de.metis.mail.model.MailMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-020/021 (28.12.2026): hasAttachment in der Uebersicht + listAllAttachments
 * fuer den Komplett-Virenscan.
 */
class AttachmentOverviewTest {

    @TempDir
    Path dir;

    @Test
    void hasAttachmentFlagAndAllAttachmentsList() throws Exception {
        try (MailStore store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"))) {
            long acc = store.createAccount("a", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
            long folder = store.getOrCreateFolder(acc, "Posteingang");
            MailMessage withAtt = MailMessage.builder()
                    .from("Alice", "alice@example.com").to("Bob", "bob@example.com")
                    .subject("Mit Anhang").sentDate(Instant.parse("2026-12-28T10:00:00Z"))
                    .plainTextBody("siehe Anhang")
                    .addAttachment("rechnung.pdf", "application/pdf", 4, new byte[]{1, 2, 3, 4})
                    .build();
            MailMessage without = MailMessage.builder()
                    .from("Alice", "alice@example.com").to("Bob", "bob@example.com")
                    .subject("Ohne Anhang").sentDate(Instant.parse("2026-12-28T11:00:00Z"))
                    .plainTextBody("nur Text").build();
            store.upsertMessages(folder, List.of(new SyncItem(withAtt, 0), new SyncItem(without, 0)));

            boolean seenWith = false;
            boolean seenWithout = false;
            for (StoredMessage m : store.listMessages(folder, 10, 0)) {
                if ("Mit Anhang".equals(m.subject())) {
                    assertTrue(m.hasAttachment());
                    seenWith = true;
                } else if ("Ohne Anhang".equals(m.subject())) {
                    assertFalse(m.hasAttachment());
                    seenWithout = true;
                }
            }
            assertTrue(seenWith);
            assertTrue(seenWithout);

            List<MailStore.AttachmentRef> all = store.listAllAttachments();
            assertEquals(1, all.size());
            assertEquals("Mit Anhang", all.get(0).subject());
            assertEquals("rechnung.pdf", all.get(0).attachment().fileName());
            assertTrue(all.get(0).attachment().onDisk());
        }
    }
}
