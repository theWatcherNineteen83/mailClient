package de.metis.mail.protocol;

import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Date;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-015 (Review D1/D2): UID-inkrementeller Abruf (kein 200er-Deckel, der neue
 * Mails verschluckt) und Flag-Batch ueber einen Ordner-Open — echte
 * Protokolltests gegen GreenMail.
 */
class ImapUidBatchTest {

    private static final String USER = "uid@example.com";
    private static final String PASS = "uidpass";

    static final ServerSetup IMAP = new ServerSetup(3245, "127.0.0.1", ServerSetup.PROTOCOL_IMAP);
    static final ServerSetup SMTP = new ServerSetup(3327, "127.0.0.1", ServerSetup.PROTOCOL_SMTP);

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(new ServerSetup[]{IMAP, SMTP});

    @BeforeEach
    void user() {
        greenMail.setUser(USER, USER, PASS);
    }

    private MailClientConfig config() {
        return new MailClientConfig("127.0.0.1", IMAP.getPort(), USER, PASS, MailClientConfig.Security.NONE);
    }

    /** Mail zustellen und die serverseitige Message-ID (ohne spitze Klammern) zurueckgeben. */
    private String deliver(String subject) throws Exception {
        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties()));
        msg.setFrom(new InternetAddress("sender@example.com"));
        msg.setRecipients(Message.RecipientType.TO, USER);
        msg.setSubject(subject);
        msg.setSentDate(new Date());
        msg.setText("body " + subject);
        try (Transport transport = Session.getInstance(new Properties()).getTransport("smtp")) {
            transport.connect("127.0.0.1", SMTP.getPort(), USER, PASS);
            transport.sendMessage(msg, msg.getAllRecipients());
        }
        greenMail.waitForIncomingEmail(5000, 1);
        Properties props = new Properties();
        props.setProperty("mail.store.protocol", "imap");
        Store store = Session.getInstance(props).getStore("imap");
        store.connect("127.0.0.1", IMAP.getPort(), USER, PASS);
        Folder inbox = store.getFolder("INBOX");
        inbox.open(Folder.READ_ONLY);
        try {
            Message last = inbox.getMessage(inbox.getMessageCount());
            return last.getHeader("Message-ID")[0].trim().replaceAll("^<|>$", "");
        } finally {
            inbox.close(false);
            store.close();
        }
    }

    private Message messageById(String id) throws Exception {
        Properties props = new Properties();
        props.setProperty("mail.store.protocol", "imap");
        Store store = Session.getInstance(props).getStore("imap");
        store.connect("127.0.0.1", IMAP.getPort(), USER, PASS);
        Folder inbox = store.getFolder("INBOX");
        inbox.open(Folder.READ_WRITE);
        for (Message m : inbox.getMessages()) {
            String[] h = m.getHeader("Message-ID");
            if (h != null && h[0].trim().replaceAll("^<|>$", "").equals(id)) return m;
        }
        throw new IllegalStateException("Mail nicht gefunden: " + id);
    }

    @Test
    void incrementalFetchReturnsOnlyNewMessages() throws Exception {
        deliver("alt-1");
        deliver("alt-2");
        long lastUid;
        try (ImapMailClient c = new ImapMailClient(config())) {
            c.connect();
            ImapMailClient.UidBatch first = c.fetchMessagesSinceUid("INBOX", 0, 200);
            assertEquals(2, first.messages().size());
            assertTrue(first.maxUid() > 0, "UID-Fortschritt muss ermittelt werden");
            lastUid = first.maxUid();
        }
        deliver("neu-1");
        try (ImapMailClient c = new ImapMailClient(config())) {
            c.connect();
            ImapMailClient.UidBatch second = c.fetchMessagesSinceUid("INBOX", lastUid, 200);
            assertEquals(1, second.messages().size(), "nur die neue Mail, nicht der ganze Ordner");
            assertEquals("neu-1", second.messages().get(0).getSubject());
            assertTrue(second.maxUid() > lastUid);
            ImapMailClient.UidBatch third = c.fetchMessagesSinceUid("INBOX", second.maxUid(), 200);
            assertEquals(0, third.messages().size(), "nichts Neues = leerer Batch");
        }
    }

    @Test
    void incrementalFetchIsNotCappedByFallbackMax() throws Exception {
        deliver("basis");
        long lastUid;
        try (ImapMailClient c = new ImapMailClient(config())) {
            c.connect();
            lastUid = c.fetchMessagesSinceUid("INBOX", 0, 200).maxUid();
        }
        deliver("n1");
        deliver("n2");
        deliver("n3");
        try (ImapMailClient c = new ImapMailClient(config())) {
            c.connect();
            // maxFallback=2 — der alte Deckel haette eine der drei Mails verloren.
            ImapMailClient.UidBatch batch = c.fetchMessagesSinceUid("INBOX", lastUid, 2);
            assertEquals(3, batch.messages().size(), "alle neuen Mails, auch ueber dem Fallback-Limit");
        }
    }

    @Test
    void flagBatchAppliesAllChangesAndReportsMissing() throws Exception {
        String id1 = deliver("batch-1");
        String id2 = deliver("batch-2");
        try (ImapMailClient c = new ImapMailClient(config())) {
            c.connect();
            List<String> missing = c.applyFlagsBatch("INBOX", List.of(
                    new ImapMailClient.FlagChange(id1, false, null, null),
                    new ImapMailClient.FlagChange("<" + id2 + ">", null, Boolean.TRUE, null),
                    new ImapMailClient.FlagChange("gibt-es-nicht@example.com", false, null, null)));
            assertEquals(List.of("gibt-es-nicht@example.com"), missing);
        }
        assertTrue(messageById(id1).isSet(Flags.Flag.SEEN), "Mail 1 gelesen");
        assertFalse(messageById(id1).isSet(Flags.Flag.FLAGGED), "Mail 1 nicht flagged (null)");
        assertTrue(messageById(id2).isSet(Flags.Flag.FLAGGED), "Mail 2 flagged");
        assertFalse(messageById(id2).isSet(Flags.Flag.SEEN), "Mail 2 ungelesen gelassen (null)");
    }
}
