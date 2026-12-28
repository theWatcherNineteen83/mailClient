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

    @Test
    void folderStatsCountTotalAndUnreadExcludingDeleted() throws Exception {
        try (MailStore store = new MailStore(dir.resolve("stats.db"), dir.resolve("att2"))) {
            long acc = store.createAccount("a", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
            long folder = store.getOrCreateFolder(acc, "Posteingang");
            MailMessage unread = MailMessage.builder()
                    .from("A", "a@example.com").to("B", "b@example.com").subject("Ungelesen")
                    .sentDate(Instant.parse("2026-12-28T10:00:00Z")).setUnseen(true)
                    .plainTextBody("x").build();
            MailMessage read = MailMessage.builder()
                    .from("A", "a@example.com").to("B", "b@example.com").subject("Gelesen")
                    .sentDate(Instant.parse("2026-12-28T11:00:00Z")).setUnseen(false)
                    .plainTextBody("y").build();
            store.upsertMessages(folder, List.of(new SyncItem(unread, 0), new SyncItem(read, 0)));

            int[] stats = store.folderStats(acc).get(folder);
            assertArrayEquals(new int[]{2, 1}, stats);

            List<StoredMessage> rows = store.listMessages(folder, 10, 0);
            StoredMessage unreadRow = rows.stream().filter(m -> "Ungelesen".equals(m.subject())).findFirst().orElseThrow();
            store.setDeleted(unreadRow.id(), true);
            stats = store.folderStats(acc).get(folder);
            assertArrayEquals(new int[]{1, 0}, stats, "soft-geloeschte Mails zaehlen nicht mit");

            int[] del = store.deletedStats(acc);
            assertArrayEquals(new int[]{1, 1}, del);
        }
    }
}
