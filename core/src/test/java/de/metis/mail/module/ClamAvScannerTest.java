package de.metis.mail.module;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * F-ClamAV: Verdrahtungstests gegen einen Mock-clamd (Loopback, unprivilegierter
 * Port). Der Mock verhaelt sich wie echter clamd im Zeilen-Modus: eine Verbindung
 * = ein Kommando, danach Close.
 */
class ClamAvScannerTest {

    private static final String EICAR =
            "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";

    private ServerSocket server;
    private Thread thread;
    private volatile boolean running = true;
    /** Antwort, die der Mock auf INSTREAM liefert (pro Test setzbar). */
    private volatile String instreamResponse = "stream: OK\n";

    @BeforeEach
    void start() throws IOException {
        server = new ServerSocket(0);
        thread = new Thread(this::loop);
        thread.setDaemon(true);
        thread.start();
    }

    @AfterEach
    void stop() throws IOException {
        running = false;
        server.close();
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

    private ClamAvScanner scanner() {
        return new ClamAvScanner(true, "127.0.0.1", server.getLocalPort());
    }

    @Test
    void disabledScannerNeverConnects() throws IOException {
        server.close(); // unerreichbar — darf fuer DISABLED keine Rolle spielen
        ClamAvScanner.Result r = ClamAvScanner.disabled().scan(EICAR.getBytes(StandardCharsets.US_ASCII));
        assertEquals(ClamAvScanner.Status.DISABLED, r.status());
        assertFalse(r.isInfected());
        assertFalse(r.isEnabled());
    }

    @Test
    void cleanDataIsClean() {
        ClamAvScanner.Result r = scanner().scan("harmlos".getBytes(StandardCharsets.UTF_8));
        assertEquals(ClamAvScanner.Status.CLEAN, r.status());
        assertFalse(r.isInfected());
    }

    @Test
    void infectedDataIsHardStopWithSignature() {
        instreamResponse = "stream: Eicar-Test-Signature FOUND\n";
        ClamAvScanner.Result r = scanner().scan(EICAR.getBytes(StandardCharsets.US_ASCII));
        assertTrue(r.isInfected());
        assertEquals("Eicar-Test-Signature", r.detail());
    }

    @Test
    void unreachableDaemonIsUnavailableNotInfected() throws IOException {
        // Port OHNE Listener: Probe-Socket ohne Accept-Thread binden und schliessen.
        // Falle: ServerSocket.close() weckt einen blockierten accept()-Thread nicht
        // auf allen JDKs zuverlaessig — der Mock koennte weiter "stream: OK" liefern
        // (CI Temurin 21 vs. lokal JDK 25). Ein nie benutzter Port ist deterministisch.
        int deadPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            deadPort = probe.getLocalPort();
        }
        ClamAvScanner.Result r = new ClamAvScanner(true, "127.0.0.1", deadPort)
                .scan("daten".getBytes(StandardCharsets.UTF_8));
        assertTrue(r.isUnavailable());
        assertFalse(r.isInfected(), "Fail-open: unerreichbarer clamd blockiert nicht (Policy bleibt aktiv)");
    }

    @Test
    void garbageResponseIsUnavailable() {
        instreamResponse = "ERROR: something broke\n";
        ClamAvScanner.Result r = scanner().scan("daten".getBytes(StandardCharsets.UTF_8));
        assertTrue(r.isUnavailable());
        assertFalse(r.isInfected());
    }

    @Test
    void signatureEndingInOkIsStillInfected() {
        // FOUND wird VOR OK geprueft — eine Signatur namens "*.OK" darf nicht als CLEAN durchgehen.
        instreamResponse = "stream: Trojan.Fake.OK FOUND\n";
        ClamAvScanner.Result r = scanner().scan("daten".getBytes(StandardCharsets.UTF_8));
        assertTrue(r.isInfected());
        assertEquals("Trojan.Fake.OK", r.detail());
    }

    @Test
    void nullDataIsUnavailable() {
        ClamAvScanner.Result r = scanner().scan(null);
        assertTrue(r.isUnavailable());
    }
}
