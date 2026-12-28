package de.metis.mail.db;

import de.metis.mail.model.MailMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-012 (28.12.2026): Schema v6 — Spam-Begruendung (spam_reasons) und Cc
 * werden gespeichert und fuer den Lesekopf ausgelesen.
 */
class SpamReasonsStorageTest {

    @TempDir
    Path dir;

    private static MailMessage msg(String id, String subject) {
        return MailMessage.builder()
                .from("Alice", "alice@example.com")
                .to("Bob", "bob@example.com")
                .cc("Carol", "carol@example.com")
                .subject(subject)
                .plainTextBody("body")
                .sentDate(Instant.parse("2026-12-28T10:00:00Z"))
                .addHeader("Message-ID", id)
                .build();
    }

    @Test
    void spamReasonsAndCcAreStoredAndReadBack() throws SQLException {
        try (MailStore store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"))) {
            long acc = store.createAccount("a", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
            long folder = store.getOrCreateFolder(acc, "Posteingang");
            store.upsertMessages(folder, List.of(
                    new SyncItem(msg("<r1@x>", "Mit Grund"), 35, "missing_auth=20,urgency_words=15"),
                    new SyncItem(msg("<r2@x>", "Alt"), 10)));

            StoredMessage withReasons = null;
            StoredMessage legacy = null;
            for (StoredMessage m : store.listMessages(folder, 10, 0)) {
                if ("Mit Grund".equals(m.subject())) withReasons = m;
                if ("Alt".equals(m.subject())) legacy = m;
            }
            assertNotNull(withReasons);
            assertEquals("missing_auth=20,urgency_words=15", withReasons.spamReasons());
            assertEquals("carol@example.com", withReasons.ccAddrs());
            assertEquals(35, withReasons.spamScore());
            assertNotNull(legacy);
            assertNull(legacy.spamReasons(), "Altaufrufer ohne Begruendung speichern NULL");
        }
    }

    @Test
    void authSpamPolicyBackfillsExistingRowsOnUpgradeToV7() throws SQLException {
        Path db = dir.resolve("alt6.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
             Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " name TEXT NOT NULL UNIQUE, protocol TEXT NOT NULL DEFAULT 'imap', host TEXT, port INTEGER,"
                    + " smtp_host TEXT, smtp_port INTEGER, username TEXT, email TEXT, password TEXT,"
                    + " security TEXT NOT NULL DEFAULT 'ssl', smtp_security TEXT NOT NULL DEFAULT 'ssl',"
                    + " created_at TEXT NOT NULL DEFAULT (datetime('now')))");
            s.executeUpdate("CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,"
                    + " name TEXT NOT NULL, last_uid INTEGER NOT NULL DEFAULT 0, UNIQUE(account_id, name))");
            s.executeUpdate("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " folder_id INTEGER NOT NULL REFERENCES folders(id) ON DELETE CASCADE,"
                    + " message_id TEXT NOT NULL, in_reply_to TEXT, refs TEXT, from_addr TEXT, from_name TEXT,"
                    + " to_addrs TEXT, cc_addrs TEXT, subject TEXT NOT NULL, sent_date INTEGER, preview TEXT,"
                    + " body_text TEXT, body_html TEXT, spam_score INTEGER NOT NULL DEFAULT 0,"
                    + " auth_spf TEXT, auth_dkim TEXT, auth_dmarc TEXT, spam_reasons TEXT,"
                    + " unseen INTEGER NOT NULL DEFAULT 1, flagged INTEGER NOT NULL DEFAULT 0,"
                    + " deleted INTEGER NOT NULL DEFAULT 0, thread_id INTEGER,"
                    + " UNIQUE(folder_id, message_id))");
            s.executeUpdate("CREATE TABLE schema_version (version INTEGER NOT NULL)");
            s.executeUpdate("INSERT INTO schema_version(version) VALUES (6)");
            s.executeUpdate("INSERT INTO accounts(name, protocol, host) VALUES('legacy','imap','imap.x.de')");
            s.executeUpdate("INSERT INTO folders(account_id, name) VALUES(1,'Posteingang')");
            s.executeUpdate("INSERT INTO messages(folder_id, message_id, subject, spam_score,"
                    + " auth_spf, auth_dkim, auth_dmarc, spam_reasons) VALUES"
                    + " (1,'<b1@x>','Zwei Fehler',0,'fail','fail','pass',NULL),"
                    + " (1,'<b2@x>','Ein Fehler',0,'pass','pass','none',NULL),"
                    + " (1,'<b3@x>','Alles gut',0,'pass','pass','pass',NULL),"
                    + " (1,'<b4@x>','Schon Spam',80,'fail','fail','pass',NULL),"
                    + " (1,'<b5@x>','Mit Grund',5,'fail','pass','pass','missing_auth=5')");
        }
        try (MailStore store = new MailStore(db, dir.resolve("attachments"))) {
            java.util.Map<String, StoredMessage> bySubject = new java.util.HashMap<>();
            for (StoredMessage m : store.listMessages(1, 20, 0)) bySubject.put(m.subject(), m);

            assertEquals(65, bySubject.get("Zwei Fehler").spamScore());
            assertEquals("auth_checks_2=65", bySubject.get("Zwei Fehler").spamReasons());
            assertEquals(30, bySubject.get("Ein Fehler").spamScore());
            assertEquals("auth_checks_1=30", bySubject.get("Ein Fehler").spamReasons());
            assertEquals(0, bySubject.get("Alles gut").spamScore());
            assertNull(bySubject.get("Alles gut").spamReasons());
            assertEquals(80, bySubject.get("Schon Spam").spamScore(),
                    "bereits hoeher bewertete Mail bleibt unveraendert");
            assertEquals(30, bySubject.get("Mit Grund").spamScore());
            assertEquals("missing_auth=5,auth_checks_1=25", bySubject.get("Mit Grund").spamReasons(),
                    "vorhandene Begruendung wird ergaenzt, nicht ueberschrieben");
        }
    }

    @Test
    void legacyDatabaseGetsSpamReasonsColumn() throws SQLException {
        Path db = dir.resolve("alt5.db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
             Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " name TEXT NOT NULL UNIQUE, protocol TEXT NOT NULL DEFAULT 'imap', host TEXT, port INTEGER,"
                    + " smtp_host TEXT, smtp_port INTEGER, username TEXT, email TEXT, password TEXT,"
                    + " security TEXT NOT NULL DEFAULT 'ssl', smtp_security TEXT NOT NULL DEFAULT 'ssl',"
                    + " created_at TEXT NOT NULL DEFAULT (datetime('now')))");
            s.executeUpdate("CREATE TABLE folders (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " account_id INTEGER NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,"
                    + " name TEXT NOT NULL, last_uid INTEGER NOT NULL DEFAULT 0, UNIQUE(account_id, name))");
            s.executeUpdate("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " folder_id INTEGER NOT NULL REFERENCES folders(id) ON DELETE CASCADE,"
                    + " message_id TEXT NOT NULL, in_reply_to TEXT, refs TEXT, from_addr TEXT, from_name TEXT,"
                    + " to_addrs TEXT, cc_addrs TEXT, subject TEXT NOT NULL, sent_date INTEGER, preview TEXT,"
                    + " body_text TEXT, body_html TEXT, spam_score INTEGER NOT NULL DEFAULT 0,"
                    + " auth_spf TEXT, auth_dkim TEXT, auth_dmarc TEXT,"
                    + " unseen INTEGER NOT NULL DEFAULT 1, flagged INTEGER NOT NULL DEFAULT 0,"
                    + " deleted INTEGER NOT NULL DEFAULT 0, thread_id INTEGER,"
                    + " UNIQUE(folder_id, message_id))");
            s.executeUpdate("CREATE TABLE schema_version (version INTEGER NOT NULL)");
            s.executeUpdate("INSERT INTO schema_version(version) VALUES (5)");
        }
        try (MailStore store = new MailStore(db, dir.resolve("attachments"))) {
            long acc = store.createAccount("legacy", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
            long folder = store.getOrCreateFolder(acc, "Posteingang");
            store.upsertMessages(folder, List.of(new SyncItem(msg("<m1@x>", "Migriert"),
                    20, "missing_auth=20")));
            List<StoredMessage> rows = store.listMessages(folder, 10, 0);
            assertEquals(1, rows.size());
            assertEquals("missing_auth=20", rows.get(0).spamReasons());
        }
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
             Statement s = c.createStatement();
             var rs = s.executeQuery("SELECT version FROM schema_version")) {
            assertTrue(rs.next());
            assertEquals(MailStore.SCHEMA_VERSION, rs.getInt(1));
        }
    }
}
