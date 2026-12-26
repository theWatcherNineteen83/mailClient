package de.metis.mail.sync;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * F-mbox (26.12.2026): Import einer mbox-Datei in den lokalen Import-Ordner.
 * Deckt Envelope-Stripping, De-Duplizierung, Teilfehler und Anhaenge ab.
 */
class MboxImporterTest {

    @TempDir
    Path dir;

    private MailStore store;
    private long accountId;

    private static final String MBOX = """
            From alice@example.com Sat Dec 20 10:00:00 2026
            From: Alice <alice@example.com>
            To: Bob <bob@example.com>
            Subject: Erste Mail
            Message-ID: <mb1@example.com>
            Date: Sat, 20 Dec 2026 10:00:00 +0100

            Hallo Bob, erste Nachricht.
            From alice@example.com Sat Dec 21 11:00:00 2026
            From: Alice <alice@example.com>
            To: Bob <bob@example.com>
            Subject: Zweite Mail
            Message-ID: <mb2@example.com>
            Date: Sun, 21 Dec 2026 11:00:00 +0100

            Zweite Nachricht mit Zitat:
            >From hier sieht es wie ein Separator aus
            """;

    @BeforeEach
    void open() throws SQLException {
        store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"));
        accountId = store.createAccount("test", "imap", "imap.example.com", 143,
                "smtp.example.com", 587, "user@example.com");
    }

    private Path mboxFile(String content) throws IOException {
        Path file = dir.resolve("import.mbox");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    @Test
    void importsAllMessagesIntoImportFolder() throws IOException, SQLException {
        MboxImporter.ImportResult r = new MboxImporter().importMbox(store, accountId, mboxFile(MBOX));
        assertTrue(r.ok(), String.valueOf(r.error()));
        assertEquals(2, r.total());
        assertEquals(2, r.imported());
        assertEquals(0, r.failed());
        long folderId = store.getOrCreateFolder(accountId, MailStore.FOLDER_IMPORT);
        assertEquals(2, store.countMessages(folderId));
        List<StoredMessage> rows = store.listMessages(folderId, 10, 0);
        assertTrue(rows.stream().anyMatch(m -> "Erste Mail".equals(m.subject())));
        assertTrue(rows.stream().anyMatch(m -> "Zweite Mail".equals(m.subject())));
    }

    @Test
    void reimportDoesNotDuplicate() throws IOException, SQLException {
        Path file = mboxFile(MBOX);
        new MboxImporter().importMbox(store, accountId, file);
        MboxImporter.ImportResult again = new MboxImporter().importMbox(store, accountId, file);
        assertTrue(again.ok());
        long folderId = store.getOrCreateFolder(accountId, MailStore.FOLDER_IMPORT);
        assertEquals(2, store.countMessages(folderId), "Message-ID-Dedup muss greifen");
    }

    @Test
    void envelopeLineIsStrippedBeforeMimeParse() {
        String eml = "From alice@example.com Sat Dec 20 10:00:00 2026\nSubject: X\n\nBody";
        assertEquals("Subject: X\n\nBody", MboxImporter.stripEnvelope(eml));
        assertEquals("Subject: X", MboxImporter.stripEnvelope("Subject: X"));
        assertEquals("", MboxImporter.stripEnvelope("From nur eine Zeile"));
    }

    @Test
    void quotedFromLineStaysInBody() throws IOException, SQLException {
        MboxImporter.ImportResult r = new MboxImporter().importMbox(store, accountId, mboxFile(MBOX));
        assertTrue(r.ok());
        long folderId = store.getOrCreateFolder(accountId, MailStore.FOLDER_IMPORT);
        StoredMessage second = store.listMessages(folderId, 10, 0).stream()
                .filter(m -> "Zweite Mail".equals(m.subject())).findFirst().orElseThrow();
        String[] bodies = store.getBodies(second.id());
        assertNotNull(bodies);
        assertTrue(bodies[0].contains("From hier sieht es wie ein Separator aus"),
                "mboxrd-Unstuffing muss das zitierte From im Body erhalten: " + bodies[0]);
    }

    @Test
    void brokenMessageCountsAsFailedButRestImports() throws IOException, SQLException {
        // Block 3 hat eine unbekannte Content-Transfer-Encoding — der MIME-Parser
        // wirft beim Lesen des Bodys (Deterministischer Teilfehler).
        String mbox = MBOX + """
                From broken@example.com Sat Dec 22 12:00:00 2026
                From: Broken <broken@example.com>
                Subject: Kaputt
                Message-ID: <mb3@example.com>
                MIME-Version: 1.0
                Content-Type: text/plain; charset=UTF-8
                Content-Transfer-Encoding: x-gibtsnicht

                inhalt
                """;
        MboxImporter.ImportResult r = new MboxImporter().importMbox(store, accountId, mboxFile(mbox));
        assertTrue(r.ok());
        assertEquals(3, r.total());
        assertEquals(2, r.imported(), "kaputte Mail zaehlt nicht als importiert");
        assertEquals(1, r.failed());
        long folderId = store.getOrCreateFolder(accountId, MailStore.FOLDER_IMPORT);
        assertEquals(2, store.countMessages(folderId));
    }

    @Test
    void missingFileIsErrorNotCrash() {
        MboxImporter.ImportResult r = new MboxImporter().importMbox(store, accountId,
                dir.resolve("gibtsnicht.mbox"));
        assertFalse(r.ok());
        assertNotNull(r.error());
    }

    @Test
    void emptyFileImportsNothing() throws IOException {
        MboxImporter.ImportResult r = new MboxImporter().importMbox(store, accountId, mboxFile(""));
        assertTrue(r.ok());
        assertEquals(0, r.total());
        assertEquals(0, r.imported());
    }

    @Test
    void attachmentSurvivesImport() throws IOException, SQLException {
        String mbox = """
                From alice@example.com Sat Dec 20 10:00:00 2026
                From: Alice <alice@example.com>
                To: Bob <bob@example.com>
                Subject: Mit Anhang
                Message-ID: <mbatt@example.com>
                MIME-Version: 1.0
                Content-Type: multipart/mixed; boundary="BOUND"

                --BOUND
                Content-Type: text/plain; charset=UTF-8

                Textteil
                --BOUND
                Content-Type: text/plain; name="notiz.txt"
                Content-Disposition: attachment; filename="notiz.txt"
                Content-Transfer-Encoding: base64

                SGFsbG8gQW5oYW5n
                --BOUND--
                """;
        MboxImporter.ImportResult r = new MboxImporter().importMbox(store, accountId, mboxFile(mbox));
        assertTrue(r.ok(), String.valueOf(r.error()));
        assertEquals(1, r.imported());
        long folderId = store.getOrCreateFolder(accountId, MailStore.FOLDER_IMPORT);
        StoredMessage m = store.listMessages(folderId, 10, 0).get(0);
        List<MailStore.StoredAttachment> atts = store.listAttachments(m.id());
        assertEquals(1, atts.size());
        assertEquals("notiz.txt", atts.get(0).fileName());
        assertArrayEquals("Hallo Anhang".getBytes(StandardCharsets.UTF_8), store.readAttachment(atts.get(0)));
    }
}
