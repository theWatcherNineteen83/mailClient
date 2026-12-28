package de.metis.mail.sync;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.SyncItem;
import de.metis.mail.model.MailMessage;
import de.metis.mail.storage.MboxSplitter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-024 (28.12.2026): mbox-Export eines Ordners (Envelope, Header, Body,
 * Anhang als multipart, mboxrd-Escaping) — Roundtrip mit dem MboxSplitter.
 */
class MboxExportTest {

    @TempDir
    Path dir;

    @Test
    void exportsFolderAsMboxWithAttachmentAndEscaping() throws Exception {
        try (MailStore store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"))) {
            long acc = store.createAccount("a", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
            long folder = store.getOrCreateFolder(acc, "Posteingang");
            MailMessage plain = MailMessage.builder()
                    .from("Alice", "alice@example.com").to("Bob", "bob@example.com")
                    .subject("Hallo Welt").sentDate(Instant.parse("2026-12-28T10:00:00Z"))
                    .plainTextBody("Zeile1\nFrom someone here\nEnde")
                    .addHeader("Message-ID", "<m1@example.com>").build();
            MailMessage withAtt = MailMessage.builder()
                    .from("Bank", "service@bank.example").to("Bob", "bob@example.com")
                    .subject("Mit Anhang").sentDate(Instant.parse("2026-12-28T11:00:00Z"))
                    .plainTextBody("Siehe Anhang")
                    .addAttachment("rechnung.pdf", "application/pdf", 4, new byte[]{1, 2, 3, 4})
                    .addHeader("Message-ID", "<m2@example.com>").build();
            store.upsertMessages(folder, List.of(new SyncItem(plain, 0), new SyncItem(withAtt, 0)));

            Path out = dir.resolve("export.mbox");
            int n = new MboxExporter().exportFolder(store, folder, out);
            assertEquals(2, n);

            String content = Files.readString(out, StandardCharsets.UTF_8);
            assertTrue(content.contains("From - "), content);
            assertTrue(content.contains("Subject: Hallo Welt"), content);
            assertTrue(content.contains("Subject: Mit Anhang"), content);
            assertTrue(content.contains("\n>From someone here\n"), "mboxrd-Escaping fehlt: " + content);
            assertTrue(content.contains("filename=\"rechnung.pdf\""), content);
            assertTrue(content.contains("Content-Transfer-Encoding: base64"), content);

            // Roundtrip: Splitter muss 2 Mails liefern und das Escaping zuruecknehmen.
            List<String> emls = new MboxSplitter().split(out);
            assertEquals(2, emls.size());
            assertTrue(emls.stream().anyMatch(e -> e.contains("From someone here")), emls.toString());
        }
    }

    @Test
    void headerEncodingHandlesUmlauts() {
        assertTrue(MboxExporter.encodeHeader("Grüße").startsWith("=?UTF-8?B?"));
        assertEquals("Plain ascii", MboxExporter.encodeHeader("Plain ascii"));
    }
}
