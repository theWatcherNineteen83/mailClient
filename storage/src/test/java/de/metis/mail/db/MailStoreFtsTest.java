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
 * F-FTS5 (26.12.2026): Volltextsuche ueber den FTS5-Index.
 * Kerngewinn: Treffer im kompletten Textkoerper (auch jenseits der
 * 200-Zeichen-Vorschau). LIKE-Treffer (Teilwoerter) bleiben erhalten.
 */
class MailStoreFtsTest {

    @TempDir
    Path dir;

    private MailStore store;
    private long accountId;
    private long folderId;

    @BeforeEach
    void open() throws SQLException {
        store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"));
        accountId = store.createAccount("test", "imap", "imap.example.com", 143,
                "smtp.example.com", 587, "user@example.com");
        folderId = store.getOrCreateFolder(accountId, "Posteingang");
    }

    private static MailMessage msg(String id, String subject, String body) {
        return MailMessage.builder()
                .from("Alice", "alice@example.com")
                .to("Bob", "bob@example.com")
                .subject(subject)
                .plainTextBody(body)
                .sentDate(Instant.parse("2026-12-20T10:00:00Z"))
                .addHeader("Message-ID", id)
                .build();
    }

    /** Body, dessen entscheidendes Wort weit hinter der 200-Zeichen-Vorschau liegt. */
    private static String longBody(String keyword) {
        return "v ".repeat(300) + keyword + " ende";
    }

    @Test
    void findsWordDeepInBodyBeyondPreview() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<f1@x>", "Betreff A", longBody("geheimwort")), 0),
                new SyncItem(msg("<f2@x>", "Betreff B", "ganz anderer Text"), 0)));
        List<StoredMessage> hits = store.search(folderId, "geheimwort", 10);
        assertEquals(1, hits.size());
        assertEquals("Betreff A", hits.get(0).subject());
    }

    @Test
    void prefixSearchMatchesWordStart() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<p1@x>", "Urlaubsplanung", "body"), 0)));
        assertEquals(1, store.search(folderId, "urlaub", 10).size());
    }

    @Test
    void multipleWordsAreAndCombined() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<a1@x>", "Bericht", "alpha beta gamma"), 0),
                new SyncItem(msg("<a2@x>", "Notiz", "alpha ohne das zweite"), 0)));
        List<StoredMessage> hits = store.search(folderId, "alpha gamma", 10);
        assertEquals(1, hits.size());
        assertEquals("Bericht", hits.get(0).subject());
    }

    @Test
    void midWordLikeHitsSurviveFtsUnion() throws SQLException {
        // "echnung" ist kein Token-Anfang — FTS findet nichts, LIKE schon (Bestandsschutz).
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<m1@x>", "Rechnung Oktober", "body"), 0)));
        assertEquals(1, store.search(folderId, "echnung", 10).size());
    }

    @Test
    void injectionAndQuoteInputAreSafe() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<i1@x>", "Normal", "body"), 0)));
        assertEquals(0, store.search(folderId, "x%' OR 1=1 --", 10).size());
        assertEquals(0, store.search(folderId, "\" OR \"1=1", 10).size());
        assertEquals(0, store.search(folderId, "\"\"", 10).size());
        assertEquals(1, store.search(folderId, "normal", 10).size(), "Tabelle lebt noch");
    }

    @Test
    void deletedMessagesAreExcludedAndPurgeRemovesIndex() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<d1@x>", "Löschkandidat", "wortimtext"), 0)));
        long id = store.search(folderId, "wortimtext", 10).get(0).id();
        store.setDeleted(id, true);
        assertEquals(0, store.search(folderId, "wortimtext", 10).size(), "soft-deleted unsichtbar");
        store.purge(id);
        store.restore(id); // no-op nach purge; Index darf keine Karteileiche haben
        assertEquals(0, store.search(folderId, "wortimtext", 10).size());
    }

    @Test
    void subjectUpdateReindexes() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<u1@x>", "Alter Betreff", "body"), 0)));
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<u1@x>", "Neuer Wunderbetreff", "body"), 0)));
        assertEquals(1, store.search(folderId, "wunderbetreff", 10).size());
        assertEquals(0, store.search(folderId, "\"Alter Betreff\"", 10).size(),
                "alter Betreff darf nach Update nicht mehr treffen");
    }

    @Test
    void indexSurvivesReopenAndMigratesExistingRows() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<r1@x>", "Bestand", longBody("altbestandwort")), 0)));
        Path db = dir.resolve("mail.db");
        store.close();
        // Wiedereroeffnen: Index existiert bereits, Daten muessen findbar bleiben.
        store = new MailStore(db, dir.resolve("attachments"));
        assertEquals(1, store.search(folderId, "altbestandwort", 10).size());
    }

    @Test
    void htmlOnlyMailIsFindableViaPreview() throws SQLException {
        MailMessage html = MailMessage.builder()
                .from("Alice", "alice@example.com").to("Bob", "bob@example.com")
                .subject("Newsletter").htmlBody("<p> Sonderangebot fuer dich </p>")
                .sentDate(Instant.parse("2026-12-20T10:00:00Z"))
                .addHeader("Message-ID", "<h1@x>").build();
        store.upsertMessages(folderId, List.of(new SyncItem(html, 0)));
        assertEquals(1, store.search(folderId, "sonderangebot", 10).size());
    }

    @Test
    void fieldPrefixQueriesStillWorkWithFtsPresent() throws SQLException {
        store.upsertMessages(folderId, List.of(
                new SyncItem(msg("<c1@x>", "Rechnung", "body"), 0)));
        assertEquals(1, store.search(folderId, "subject:rechnung", 10).size());
        assertEquals(1, store.search(folderId, "from:alice", 10).size());
        assertEquals(1, store.search(folderId, "has:attachment:no", 10).size());
    }
}
