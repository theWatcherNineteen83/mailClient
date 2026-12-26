package de.metis.mail.protocol;

import java.util.Properties;

/**
 * R-011 (Review B5/D3): Gemeinsame Verbindungs-Haertung fuer IMAP/POP3/SMTP.
 *
 * <ul>
 *   <li>Timeouts (15 s Verbindungsaufbau, 30 s Lesen/Schreiben) — ohne sie haengt
 *       ein Sync bei einem toten Server unbegrenzt.</li>
 *   <li>{@code starttls.required=true} bei STARTTLS — verhindert stille
 *       Klartext-Downgrades, wenn der Server (oder ein MITM) STARTTLS nicht anbietet.</li>
 *   <li>{@code ssl.checkserveridentity=true} bei SSL/STARTTLS — prueft den Hostnamen
 *       gegen das Zertifikat (Schutz gegen MITM mit gueltigem, aber fremdem Zertifikat).</li>
 * </ul>
 *
 * Bei {@code Security.NONE} (nur Tests/Loopback) wird keine TLS-Pruefung erzwungen.
 */
public final class ConnectionHardening {

    public static final int CONNECT_TIMEOUT_MS = 15_000;
    public static final int READ_TIMEOUT_MS = 30_000;
    public static final int WRITE_TIMEOUT_MS = 30_000;

    private ConnectionHardening() { }

    /**
     * R-014 (C4): Security-Switch (SSL/STARTTLS/NONE) einmalig fuer alle drei
     * Protokolle. Setzt ssl.enable/starttls.enable und das Store- bzw.
     * Transport-Protokoll und liefert den effektiven Property-Prefix
     * (z. B. "mail.imaps" bei SSL).
     *
     * @param basePrefix "mail.imap" / "mail.pop3" / "mail.smtp"
     * @param storeProtocol true = mail.store.protocol, false = mail.transport.protocol
     */
    public static String applySecurity(Properties props, String basePrefix,
                                       MailClientConfig.Security security, boolean storeProtocol) {
        String protoKey = storeProtocol ? "mail.store.protocol" : "mail.transport.protocol";
        String proto = basePrefix.substring("mail.".length());
        String prefix = basePrefix;
        switch (security) {
            case SSL -> {
                prefix = basePrefix + "s";
                props.setProperty(prefix + ".ssl.enable", "true");
                props.setProperty(protoKey, proto + "s");
            }
            case STARTTLS -> {
                props.setProperty(basePrefix + ".starttls.enable", "true");
                props.setProperty(protoKey, proto);
            }
            case NONE -> props.setProperty(protoKey, proto);
        }
        return prefix;
    }

    /** Ergaenzt Timeouts und TLS-Haertung fuer das Protokoll mit dem gegebenen Prefix. */
    public static void apply(Properties props, String prefix, MailClientConfig.Security security) {
        props.setProperty(prefix + ".connectiontimeout", String.valueOf(CONNECT_TIMEOUT_MS));
        props.setProperty(prefix + ".timeout", String.valueOf(READ_TIMEOUT_MS));
        props.setProperty(prefix + ".writetimeout", String.valueOf(WRITE_TIMEOUT_MS));
        if (security == MailClientConfig.Security.STARTTLS) {
            props.setProperty(prefix + ".starttls.required", "true");
        }
        if (security != MailClientConfig.Security.NONE) {
            props.setProperty(prefix + ".ssl.checkserveridentity", "true");
        }
    }
}
