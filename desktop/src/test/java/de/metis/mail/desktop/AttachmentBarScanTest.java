package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.SyncItem;
import de.metis.mail.model.MailMessage;
import de.metis.mail.module.ClamAvScanner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JPanel;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * F-ClamAV: Verdrahtung der Anhang-Leiste mit dem Virenscanner.
 * readAndCheck laeuft im Hintergrund (kein EDT, keine Dialoge) und liefert
 * Policy- UND Scan-Urteil — hier headless gegen einen Mock-clamd geprueft.
 */
class AttachmentBarScanTest {

    private static final String EICAR =
            "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";

    @TempDir
    Path dir;

    private MailStore store;
    private ServerSocket server;
    private Thread thread;
    private volatile boolean running = true;
    private volatile String instreamResponse = "stream: OK\n";

    @BeforeEach
    void setup() throws IOException, SQLException {
        server = new ServerSocket(0);
        thread = new Thread(this::loop);
        thread.setDaemon(true);
        thread.start();
        store = new MailStore(dir.resolve("mail.db"), dir.resolve("attachments"));
        long accountId = store.createAccount("test", "imap", "imap.example.com", 143,
                "smtp.example.com", 587, "user@example.com");
        long folderId = store.getOrCreateFolder(accountId, "Posteingang");
        MailMessage m = MailMessage.builder()
                .from("Alice", "alice@example.com").to("Bob", "bob@example.com")
                .subject("Mit Anhang").plainTextBody("body")
                .sentDate(Instant.parse("2026-12-20T10:00:00Z"))
                .addHeader("Message-ID", "<scan1@example.com>")
                .addAttachment("datei.txt", "text/plain", EICAR.length(),
                        EICAR.getBytes(StandardCharsets.US_ASCII), null)
                .addAttachment("boese.bat", "application/octet-stream", 4,
                        "cmd!".getBytes(StandardCharsets.US_ASCII), null)
                .build();
        store.upsertMessages(folderId, List.of(new SyncItem(m, 0)));
    }

    @AfterEach
    void teardown() throws IOException {
        running = false;
        server.close();
        store.close();
    }

    private void loop() {
        while (running) {
            try (Socket client = server.accept();
                 DataInputStream in = new DataInputStream(client.getInputStream());
                 OutputStream out = client.getOutputStream()) {
                String line = readLine(in);
                if (line == null) continue;
                if (line.trim().equals("INSTREAM") || line.trim().equals("nINSTREAM")) {
                    while (true) {
                        int len = in.readInt();
                        if (len == 0) break;
                        byte[] chunk = new byte[len];
                        in.readFully(chunk);
                    }
                    out.write(instreamResponse.getBytes(StandardCharsets.US_ASCII));
                } else {
                    out.write("ERROR\n".getBytes(StandardCharsets.US_ASCII));
                }
                out.flush();
            } catch (IOException e) {
                if (!running) return;
            }
        }
    }

    private static String readLine(DataInputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') return buf.toString(StandardCharsets.US_ASCII);
            buf.write(b);
        }
        return buf.size() > 0 ? buf.toString(StandardCharsets.US_ASCII) : null;
    }

    private MailStore.StoredAttachment attachment(String name) throws SQLException {
        long msgId = store.listMessages(
                store.getOrCreateFolder(store.accountIdByName("test"), "Posteingang"), 10, 0).get(0).id();
        return store.listAttachments(msgId).stream()
                .filter(a -> name.equals(a.fileName())).findFirst().orElseThrow();
    }

    private AttachmentBar bar(boolean enabled) {
        int port = server.getLocalPort();
        return new AttachmentBar(store, new JPanel(), s -> { },
                () -> new ClamAvScanner(enabled, "127.0.0.1", port));
    }

    @Test
    void infectedAttachmentIsDetectedInBackground() throws Exception {
        instreamResponse = "stream: Eicar-Test-Signature FOUND\n";
        AttachmentBar.AttachmentData d = bar(true).readAndCheck(attachment("datei.txt"));
        assertNotNull(d);
        assertTrue(d.scan().isInfected());
        assertEquals("Eicar-Test-Signature", d.scan().detail());
    }

    @Test
    void cleanAttachmentPassesScan() throws Exception {
        AttachmentBar.AttachmentData d = bar(true).readAndCheck(attachment("datei.txt"));
        assertNotNull(d);
        assertEquals(ClamAvScanner.Status.CLEAN, d.scan().status());
    }

    @Test
    void unreachableClamdIsUnavailableNotBlocked() throws Exception {
        // Port ohne Listener (Probe ohne Accept-Thread) — server.close() weckt einen
        // blockierten accept()-Thread nicht auf allen JDKs zuverlaessig (CI-Falle).
        int deadPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            deadPort = probe.getLocalPort();
        }
        AttachmentBar b = new AttachmentBar(store, new JPanel(), s -> { },
                () -> new ClamAvScanner(true, "127.0.0.1", deadPort));
        AttachmentBar.AttachmentData d = b.readAndCheck(attachment("datei.txt"));
        assertNotNull(d);
        assertTrue(d.scan().isUnavailable());
        assertFalse(d.scan().isInfected(), "Fail-open: Policy entscheidet, nicht der tote Daemon");
        assertFalse(d.result().isBlocked());
    }

    @Test
    void defaultConstructorKeepsScanDisabled() throws Exception {
        AttachmentBar.AttachmentData d = new AttachmentBar(store, new JPanel(), s -> { })
                .readAndCheck(attachment("datei.txt"));
        assertNotNull(d);
        assertFalse(d.scan().isEnabled());
    }

    @Test
    void policyBlockedAttachmentIsNotScanned() throws Exception {
        instreamResponse = "stream: Eicar-Test-Signature FOUND\n";
        AttachmentBar.AttachmentData d = bar(true).readAndCheck(attachment("boese.bat"));
        assertNotNull(d);
        assertTrue(d.result().isBlocked(), ".bat muss die Policy hart blockieren");
        assertFalse(d.scan().isEnabled(), "policy-blockierte Anhaenge werden nicht zum Scan gesendet");
    }
}
