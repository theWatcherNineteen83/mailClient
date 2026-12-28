package de.metis.mail.module;

import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * F-ClamAV (26.12.2026): Verdrahtung des ClamdClient fuer die Anhang-Pruefung.
 * Headless nutzbar (kein Swing) — die UI ruft {@link #scan(byte[])} im
 * Hintergrund-Thread auf und entscheidet anhand des Results.
 *
 * <p>Fail-open-Entscheidung (bewusst, dokumentiert): Ist clamd NICHT erreichbar,
 * wird der Anhang nicht blockiert, sondern als UNAVAILABLE gemeldet — die
 * AttachmentPolicy (Endungs-/Muster-Pruefung) bleibt in jedem Fall aktiv.
 * Ein Virenfund (INFECTED) ist dagegen ein harter Stopp.
 */
public final class ClamAvScanner {

    public enum Status { DISABLED, CLEAN, INFECTED, UNAVAILABLE }

    /** Scan-Urteil; detail = Signatur (INFECTED) bzw. Grund (UNAVAILABLE). */
    public record Result(Status status, String detail) {
        public boolean isInfected() { return status == Status.INFECTED; }
        public boolean isUnavailable() { return status == Status.UNAVAILABLE; }
        public boolean isEnabled() { return status != Status.DISABLED; }
    }

    /** Standard-Port des clamd (TCP). */
    public static final int DEFAULT_PORT = 3310;
    public static final String DEFAULT_HOST = "127.0.0.1";

    private final boolean enabled;
    private final String host;
    private final int port;

    public ClamAvScanner(boolean enabled, String host, int port) {
        this.enabled = enabled;
        this.host = host == null || host.isBlank() ? DEFAULT_HOST : host;
        this.port = port > 0 ? port : DEFAULT_PORT;
    }

    /** Scanner ohne Funktion (Default, solange der Nutzer ClamAV nicht aktiviert). */
    public static ClamAvScanner disabled() {
        return new ClamAvScanner(false, DEFAULT_HOST, DEFAULT_PORT);
    }

    /**
     * Scannt Bytes via clamd INSTREAM. Blockierendes Netzwerk-IO — nur im
     * Worker-Thread aufrufen. Wirft nie: Fehler werden zu UNAVAILABLE.
     */
    public Result scan(byte[] data) {
        if (!enabled) return new Result(Status.DISABLED, null);
        if (data == null) return new Result(Status.UNAVAILABLE, "keine Daten");
        try (ClamdClient client = new ClamdClient(host, port)) {
            String response = client.streamScan(new ByteArrayInputStream(data));
            if (response == null) return new Result(Status.UNAVAILABLE, "leere Antwort");
            if (response.endsWith("FOUND")) {
                return new Result(Status.INFECTED, signatureOf(response));
            }
            if (response.endsWith("OK")) {
                return new Result(Status.CLEAN, response);
            }
            return new Result(Status.UNAVAILABLE, response);
        } catch (IOException e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return new Result(Status.UNAVAILABLE, msg);
        }
    }

    /**
     * M4-017 (28.12.2026): Standard-EICAR-Teststring (68 Bytes, unschaedlich) —
     * dient nur dem Installations-/Anbindungstest des Scanners.
     */
    public static final String EICAR_TEST_STRING =
            "X5O!P%@AP[4\\PZX54(P^)7CC)7}$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";

    /** Ergebnis des ClamAV-Anbindungstests (VERSION + EICAR-Scan). */
    public record SelfTest(boolean ok, String version, String response, String signature) { }

    /**
     * Prueft, ob clamd installiert und korrekt angebunden ist: VERSION muss
     * antworten und der EICAR-Teststream muss "FOUND" liefern. Unschaedlich,
     * wirft nie. Blockierendes Netzwerk-IO — nur im Worker-Thread aufrufen.
     */
    public static SelfTest selfTest(String host, int port) {
        String h = host == null || host.isBlank() ? DEFAULT_HOST : host.trim();
        int p = port > 0 ? port : DEFAULT_PORT;
        String version = null;
        try (ClamdClient client = new ClamdClient(h, p)) {
            version = client.version();
            String response = client.streamScan(
                    new ByteArrayInputStream(EICAR_TEST_STRING.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
            boolean found = response != null && response.endsWith("FOUND");
            return new SelfTest(found, version, response, found ? signatureOf(response) : null);
        } catch (IOException e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return new SelfTest(false, version, msg, null);
        }
    }

    /** "stream: Eicar-Test-Signature FOUND" -> "Eicar-Test-Signature". */
    static String signatureOf(String response) {
        String s = response.substring(0, response.length() - "FOUND".length()).trim();
        if (s.startsWith("stream:")) s = s.substring("stream:".length()).trim();
        return s;
    }
}
