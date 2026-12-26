package de.metis.mail.db;

import de.metis.mail.model.MailMessage;
import de.metis.mail.protocol.ImapMailClient;
import de.metis.mail.protocol.MailClientConfig;
import de.metis.mail.protocol.Pop3MailClient;
import de.metis.mail.spam.MessageScoring;
import de.metis.mail.spam.SpamHeuristicScorer;
import de.metis.mail.sync.MailSyncService;

import java.util.ArrayList;
import java.util.List;

/**
 * M4-003: Holt die Mails eines angelegten Kontos (IMAP oder POP3) in die lokale
 * SQLite-Ablage. Der Aufrufer führt {@link #syncAccount} in einem Worker-Thread aus
 * (SwingWorker) — diese Klasse macht bewusst blockierendes Netzwerk-IO.
 *
 * <p>Ablauf pro Konto: Login → INBOX abrufen (max. N Mails) → Spam-Score per
 * {@link SpamHeuristicScorer} → {@code upsertMessages} in den lokalen Ordner
 * „Posteingang“ (De-Duplizierung über Message-ID passiert in {@link MailStore}).
 */
public final class SyncService {

    /** Lokaler Zielordner für abgerufene Mails (Name wie im Demo-Bestand). */
    public static final String INBOX_LOCAL = MailStore.FOLDER_INBOX; // R-014 (C6)

    public static final int DEFAULT_MAX = 200;

    /** Ergebnis eines Konto-Syncs; {@code error == null} heißt Erfolg. */
    public record SyncResult(String account, int fetched, int stored, String error) {
        public boolean ok() { return error == null; }
    }

    /** Sync nur für Konten mit echten Zugangsdaten (Demo-Konten überspringen). */
    public static boolean hasCredentials(MailStore.StoredAccount acc) {
        return notBlank(acc.host()) && notBlank(acc.username()) && notBlank(acc.password());
    }

    public SyncResult syncAccount(MailStore store, MailStore.StoredAccount acc) {
        return syncAccount(store, acc, DEFAULT_MAX);
    }

    public SyncResult syncAccount(MailStore store, MailStore.StoredAccount acc, int max) {
        if (!hasCredentials(acc)) {
            return new SyncResult(acc.name(), 0, 0, "Keine Zugangsdaten hinterlegt");
        }
        try {
            MailClientConfig cfg = cfgOf(acc);
            long folderId = store.getOrCreateFolder(acc.id(), INBOX_LOCAL);
            if ("pop3".equalsIgnoreCase(acc.protocol())) {
                List<MailMessage> fetched = fetchPop3(cfg, max);
                int stored = new MailSyncService(store).syncMessages(folderId, fetched);
                return new SyncResult(acc.name(), fetched.size(), stored, null);
            }
            // R-015 (D1): UID-inkrementell — nur neue Mails seit dem letzten Sync,
            // kein 200er-Deckel, der neue Mails dauerhaft verschluckt.
            try (ImapMailClient c = new ImapMailClient(cfg)) {
                c.connect();
                long lastUid = store.getLastUid(folderId);
                ImapMailClient.UidBatch batch = c.fetchMessagesSinceUid("INBOX", lastUid, max);
                // R-013: EINE Pipeline — Scoring + Ablage + Threading ueber MailSyncService.
                int stored = new MailSyncService(store).syncMessages(folderId, batch.messages());
                if (batch.maxUid() > lastUid) store.setLastUid(folderId, batch.maxUid());
                return new SyncResult(acc.name(), batch.messages().size(), stored, null);
            }
        } catch (Exception e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return new SyncResult(acc.name(), 0, 0, msg);
        }
    }

    // ---------- Flags zum Server (M4-008) ----------

    /** Ergebnis eines Flag-Syncs zum IMAP-Server. */
    public record FlagResult(boolean ok, String error) { }

    /**
     * Melde eine lokale Flag-Aenderung an den IMAP-Server (M4-008).
     * Nur IMAP-Konten mit Zugangsdaten; POP3/local-only liefern {@code ok=false}
     * mit Begruendung, damit die UI den Fall offen anzeigen kann statt zu schweigen.
     * R-004: {@code null} = Flag nicht anfassen (Gelesen-Markieren darf DELETED nicht loeschen).
     */
    public FlagResult pushFlag(MailStore.StoredAccount acc, String remoteId, String folderName,
                               Boolean unseen, Boolean flagged, Boolean deleted) {
        return pushFlags(acc, List.of(new RemoteFlagChange(folderName, remoteId, unseen, flagged, deleted)));
    }

    /** R-015 (D2): Eine Flag-Aenderung inkl. Remote-Ordner (je Mail eigener Ordner moeglich). */
    public record RemoteFlagChange(String folder, String messageId, Boolean unseen,
                                   Boolean flagged, Boolean deleted) { }

    /**
     * R-015 (Review D2): Flag-Batch ueber EINE IMAP-Verbindung (frueher: eine
     * Verbindung + kompletter Ordner-Scan PRO Mail).
     */
    public FlagResult pushFlags(MailStore.StoredAccount acc, List<RemoteFlagChange> changes) {
        if (!hasCredentials(acc)) {
            return new FlagResult(false, "Keine Zugangsdaten hinterlegt");
        }
        if ("pop3".equalsIgnoreCase(acc.protocol())) {
            return new FlagResult(false, "POP3 kann keine Flags auf dem Server setzen");
        }
        if (changes == null || changes.isEmpty()) return new FlagResult(true, null);
        for (RemoteFlagChange c : changes) {
            if (c.messageId() == null || c.messageId().isBlank()) {
            return new FlagResult(false, "Keine Message-ID fuer die Server-Zuordnung");
            }
        }
        try (ImapMailClient c = new ImapMailClient(cfgOf(acc))) {
            c.connect();
            java.util.Map<String, List<ImapMailClient.FlagChange>> byFolder = new java.util.LinkedHashMap<>();
            for (RemoteFlagChange ch : changes) {
                byFolder.computeIfAbsent(ch.folder(), k -> new ArrayList<>())
                        .add(new ImapMailClient.FlagChange(ch.messageId(), ch.unseen(), ch.flagged(), ch.deleted()));
            }
            List<String> missing = new ArrayList<>();
            for (var e : byFolder.entrySet()) {
                missing.addAll(c.applyFlagsBatch(e.getKey(), e.getValue()));
            }
            return missing.isEmpty()
                    ? new FlagResult(true, null)
                    : new FlagResult(false, "Mail auf dem Server nicht gefunden: " + missing.get(0));
        } catch (Exception e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return new FlagResult(false, msg);
        }
    }

    private static MailClientConfig cfgOf(MailStore.StoredAccount acc) {
        return new MailClientConfig(acc.host(), acc.port(), acc.username(), acc.password(),
                securityOf(acc.security()));
    }

    // ---------- Empfang ----------

    private static List<MailMessage> fetchPop3(MailClientConfig cfg, int max) throws Exception {
        try (Pop3MailClient c = new Pop3MailClient(cfg)) {
            c.connect();
            return c.fetchMessages(max);
        }
    }

    // ---------- Hilfs ----------

    private static MailClientConfig.Security securityOf(String name) {
        return MailClientConfig.parseSecurity(name); // R-014 (C6): eine Implementierung
    }

    /** R-013: Scoring delegiert an die gemeinsame Pipeline (From aus dem Modell). */
    static int score(MailMessage m) {
        return MessageScoring.score(m, new SpamHeuristicScorer());
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
