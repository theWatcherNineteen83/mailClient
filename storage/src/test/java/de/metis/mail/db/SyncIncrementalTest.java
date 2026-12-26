package de.metis.mail.db;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;
import de.metis.mail.model.MailMessage;
import de.metis.mail.protocol.MailClientConfig;
import de.metis.mail.protocol.SmtpMailClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-015 (D1) im App-Pfad: SyncService.syncAccount holt beim zweiten Sync nur
 * die neuen Mails (UID-inkrementell) und persistiert last_uid.
 */
class SyncIncrementalTest {

    private static final String USER = "incr@example.com";
    private static final String PASS = "incrpass";

    static final ServerSetup IMAP = new ServerSetup(3246, "127.0.0.1", ServerSetup.PROTOCOL_IMAP);
    static final ServerSetup SMTP = new ServerSetup(3328, "127.0.0.1", ServerSetup.PROTOCOL_SMTP);

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(new ServerSetup[]{IMAP, SMTP});

    @TempDir
    Path dir;

    private MailStore store;
    private MailStore.StoredAccount account;

    @BeforeEach
    void setup() throws SQLException {
        greenMail.setUser(USER, USER, PASS);
        store = new MailStore(dir.resolve("incr.db"), dir.resolve("att"));
        long id = store.createAccount("incr", USER, "imap", "127.0.0.1", IMAP.getPort(),
                "none", "127.0.0.1", SMTP.getPort(), "none", USER, PASS);
        account = store.listAccounts().stream().filter(a -> a.id() == id).findFirst().orElseThrow();
    }

    private void sendMail(String subject) throws Exception {
        MailMessage msg = MailMessage.builder()
                .from("Sender", "sender@example.com")
                .to("Incr", USER)
                .subject(subject)
                .plainTextBody("body " + subject)
                .build();
        try (SmtpMailClient smtp = new SmtpMailClient(new MailClientConfig(
                "127.0.0.1", SMTP.getPort(), USER, PASS, MailClientConfig.Security.NONE))) {
            smtp.send(msg);
        }
        greenMail.waitForIncomingEmail(5000, 1);
    }

    @Test
    void secondSyncFetchesOnlyNewMail() throws Exception {
        sendMail("erste");
        sendMail("zweite");
        SyncService sync = new SyncService();

        SyncService.SyncResult first = sync.syncAccount(store, account);
        assertNull(first.error(), "Erst-Sync fehlgeschlagen: " + first.error());
        assertEquals(2, first.fetched());

        long folderId = store.getOrCreateFolder(account.id(), SyncService.INBOX_LOCAL);
        long lastUid = store.getLastUid(folderId);
        assertTrue(lastUid > 0, "last_uid muss nach dem Sync persistiert sein");

        sendMail("dritte");
        SyncService.SyncResult second = sync.syncAccount(store, account);
        assertNull(second.error());
        assertEquals(1, second.fetched(), "nur die neue Mail abrufen (UID-inkrementell)");
        assertEquals(3, store.countMessages(folderId));
        assertTrue(store.getLastUid(folderId) > lastUid);

        SyncService.SyncResult third = sync.syncAccount(store, account);
        assertEquals(0, third.fetched(), "nichts Neues = leerer Sync");
        assertEquals(3, store.countMessages(folderId));
    }
}
