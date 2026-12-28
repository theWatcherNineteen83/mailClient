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
 * M4-017 (28.12.2026, Georg): ClamAV-Installations-/Anbindungstest —
 * VERSION muss antworten und der EICAR-Teststream muss FOUND liefern.
 */
class ClamAvSelfTestTest {

    private static final String EICAR =
            "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";

    private ServerSocket server;
    private Thread thread;
    private volatile boolean running = true;
    private volatile String instreamResponse = "stream: Eicar-Test-Signature FOUND\n";
    private volatile String versionResponse = "ClamAV 1.4.2/27000/Mon Dec 28 08:00:00 2026\n";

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
                String cmd = line.trim();
                if (cmd.equals("INSTREAM") || cmd.equals("nINSTREAM")) {
                    while (true) {
                        int len = in.readInt();
                        if (len == 0) break;
                        byte[] chunk = new byte[len];
                        in.readFully(chunk);
                    }
                    out.write(instreamResponse.getBytes(StandardCharsets.US_ASCII));
                } else if (cmd.equals("VERSION")) {
                    out.write(versionResponse.getBytes(StandardCharsets.US_ASCII));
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

    @Test
    void eicarTestStringIsTheStandard68Bytes() {
        assertEquals(68, ClamAvScanner.EICAR_TEST_STRING.getBytes(StandardCharsets.US_ASCII).length);
        assertEquals(EICAR, ClamAvScanner.EICAR_TEST_STRING);
    }

    @Test
    void selfTestSucceedsWhenDaemonReportsEicarFound() {
        ClamAvScanner.SelfTest r = ClamAvScanner.selfTest("127.0.0.1", server.getLocalPort());
        assertTrue(r.ok());
        assertTrue(r.version().startsWith("ClamAV "));
        assertEquals("Eicar-Test-Signature", r.signature());
    }

    @Test
    void selfTestFailsWhenEicarIsNotDetected() {
        instreamResponse = "stream: OK\n";
        ClamAvScanner.SelfTest r = ClamAvScanner.selfTest("127.0.0.1", server.getLocalPort());
        assertFalse(r.ok(), "ohne FOUND ist der Test nicht bestanden");
        assertEquals("stream: OK", r.response());
        assertNull(r.signature());
    }

    @Test
    void selfTestFailsForUnreachableDaemonWithoutThrowing() throws IOException {
        int deadPort;
        try (ServerSocket probe = new ServerSocket(0)) {
            deadPort = probe.getLocalPort();
        }
        ClamAvScanner.SelfTest r = ClamAvScanner.selfTest("127.0.0.1", deadPort);
        assertFalse(r.ok());
        assertNotNull(r.response());
    }
}
