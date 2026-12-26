package de.metis.mail.protocol;

import de.metis.mail.model.MailMessage;
import jakarta.mail.FetchProfile;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.UIDFolder;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * IMAP client (M1-001). Connects to an IMAP server via Jakarta Mail,
 * lists folders, fetches messages and converts them to the core
 * {@link MailMessage} model.
 *
 * <p>Usage:
 * <pre>{@code
 * try (ImapMailClient client = new ImapMailClient(config)) {
 *     client.connect();
 *     List<MailMessage> mails = client.fetchInbox(50);
 * }
 * }</pre>
 */
public class ImapMailClient implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ImapMailClient.class.getName());

    private final MailClientConfig config;
    private final Session session;
    private Store store;

    public ImapMailClient(MailClientConfig config) {
        this.config = config;
        this.session = Session.getInstance(buildProperties(config));
    }

    static Properties buildProperties(MailClientConfig config) {
        Properties props = new Properties();
        // R-014 (C4): Security-Switch aus ConnectionHardening (eine Implementierung).
        String prefix = ConnectionHardening.applySecurity(props, "mail.imap", config.security(), true);
        props.setProperty(prefix + ".host", config.host());
        props.setProperty(prefix + ".port", String.valueOf(config.port()));
        props.setProperty(prefix + ".partialfetch", "false");
        ConnectionHardening.apply(props, prefix, config.security()); // R-011
        return props;
    }

    /**
     * Authenticate against the server (M1-003: basic username/password auth).
     */
    public void connect() throws MessagingException {
        String protocol = config.security() == MailClientConfig.Security.SSL ? "imaps" : "imap";
        store = session.getStore(protocol);
        store.connect(config.host(), config.port(), config.username(), config.password());
        LOG.info("IMAP connected to " + config.host() + ":" + config.port() + " as " + config.username());
    }

    public boolean isConnected() {
        return store != null && store.isConnected();
    }

    /**
     * List all folder names visible to the user.
     */
    public List<String> listFolders() throws MessagingException {
        requireConnection();
        List<String> names = new ArrayList<>();
        for (Folder f : store.getDefaultFolder().list("*")) {
            names.add(f.getFullName());
        }
        return names;
    }

    /**
     * Fetch up to {@code maxMessages} most recent messages from the given folder,
     * converted to the core model.
     */
    public List<MailMessage> fetchMessages(String folderName, int maxMessages)
            throws MessagingException, IOException {
        requireConnection();
        Folder folder = store.getFolder(folderName);
        folder.open(Folder.READ_ONLY);
        try {
            int total = folder.getMessageCount();
            int start = Math.max(1, total - maxMessages + 1);
            List<MailMessage> result = new ArrayList<>();
            if (total > 0) {
                Message[] msgs = folder.getMessages(start, total);
                prefetchHeaders(folder, msgs); // R-015: Header gebuendelt statt je Mail
                for (Message m : msgs) {
                    try {
                        result.add(MessageConverter.toMailMessage(m));
                    } catch (MessagingException | IOException e) {
                        LOG.log(Level.WARNING, "Skipping unparsable message #" + m.getMessageNumber(), e);
                    }
                }
            }
            return result;
        } finally {
            folder.close(false);
        }
    }

    /** R-015 (D1): Ergebnis eines UID-inkrementellen Abrufs. */
    public record UidBatch(List<MailMessage> messages, long maxUid) { }

    /**
     * R-015 (Review D1): Inkrementeller Abruf per IMAP-UID.
     * {@code sinceUid <= 0} = Erst-Sync: die letzten {@code maxFallback} Mails.
     * Sonst nur Mails mit UID &gt; sinceUid — auch wenn mehr als {@code maxFallback}
     * neue Mails auflaufen (der alte 200er-Deckel verlor sie dauerhaft).
     */
    public UidBatch fetchMessagesSinceUid(String folderName, long sinceUid, int maxFallback)
            throws MessagingException, IOException {
        requireConnection();
        Folder folder = store.getFolder(folderName);
        folder.open(Folder.READ_ONLY);
        try {
            Message[] msgs;
            if (sinceUid > 0 && folder instanceof UIDFolder uidFolder) {
                msgs = uidFolder.getMessagesByUID(sinceUid + 1, UIDFolder.LASTUID);
                // RFC 3501: Gibt es keine neue Mail, wird "sinceUid+1:*" zur
                // umgekehrten Range und liefert die LETZTE Mail erneut.
                // Deshalb alles mit UID <= sinceUid herausfiltern.
                List<Message> fresh = new ArrayList<>();
                for (Message m : msgs) {
                    if (uidFolder.getUID(m) > sinceUid) fresh.add(m);
                }
                msgs = fresh.toArray(new Message[0]);
            } else {
                int total = folder.getMessageCount();
                int start = Math.max(1, total - maxFallback + 1);
                msgs = total > 0 ? folder.getMessages(start, total) : new Message[0];
            }
            prefetchHeaders(folder, msgs);
            List<MailMessage> result = new ArrayList<>();
            long maxUid = sinceUid;
            for (Message m : msgs) {
                try {
                    result.add(MessageConverter.toMailMessage(m));
                    if (folder instanceof UIDFolder uidFolder) {
                        maxUid = Math.max(maxUid, uidFolder.getUID(m));
                    }
                } catch (MessagingException | IOException e) {
                    LOG.log(Level.WARNING, "Skipping unparsable message #" + m.getMessageNumber(), e);
                }
            }
            return new UidBatch(result, maxUid);
        } finally {
            folder.close(false);
        }
    }

    /** R-015: Header/Flags gebuendelt vorab holen (ein Roundtrip statt N). */
    private static void prefetchHeaders(Folder folder, Message[] msgs) throws MessagingException {
        if (msgs.length == 0) return;
        FetchProfile fp = new FetchProfile();
        fp.add(FetchProfile.Item.ENVELOPE);
        fp.add(FetchProfile.Item.CONTENT_INFO);
        fp.add(FetchProfile.Item.FLAGS);
        fp.add("Message-ID");
        fp.add("In-Reply-To");
        fp.add("References");
        fp.add("Authentication-Results");
        fp.add("Return-Path");
        folder.fetch(msgs, fp);
    }

    /**
     * Convenience: fetch from INBOX.
     */
    public List<MailMessage> fetchInbox(int maxMessages) throws MessagingException, IOException {
        return fetchMessages("INBOX", maxMessages);
    }

    /**
     * Mark a message as seen/unseen or flagged by index (1-based within folder).
     */
    public void setFlag(String folderName, int messageNumber, Flags.Flag flag, boolean value)
            throws MessagingException {
        requireConnection();
        Folder folder = store.getFolder(folderName);
        folder.open(Folder.READ_WRITE);
        try {
            Message m = folder.getMessage(messageNumber);
            m.setFlag(flag, value);
        } finally {
            folder.close(true);
        }
    }

    /**
     * M4-008: Setzt Flags einer Mail auf dem Server, adressiert ueber die Message-ID
     * (spitze Klammern optional). UTF-7-kodierte Ordner
     * funktionieren nicht ueber diesen Weg und liefern {@code false}.
     *
     * <p>R-004: {@code null} bedeutet "dieses Flag NICHT anfassen" — frueher hat
     * ein Gelesen-Markieren zusaetzlich DELETED geloescht bzw. den alten
     * unseen-Zustand invertiert zurueckgespielt.
     */
    public boolean applyFlags(String folderName, String messageId, Boolean unseen,
                              Boolean flagged, Boolean deleted) throws MessagingException {
        List<String> missing = applyFlagsBatch(folderName,
                List.of(new FlagChange(messageId, unseen, flagged, deleted)));
        return missing.isEmpty();
    }

    /** R-015 (D2): Eine Flag-Aenderung fuer die Batch-API. null = Flag nicht anfassen. */
    public record FlagChange(String messageId, Boolean unseen, Boolean flagged, Boolean deleted) { }

    /**
     * R-015 (Review D2): Viele Flag-Aenderungen in EINEM Ordner-Open.
     * Message-ID-Header werden gebuendelt geholt (FetchProfile), der Abgleich
     * laeuft einmal ueber den Ordner statt pro Mail.
     *
     * @return normalisierte Message-IDs, die auf dem Server nicht gefunden wurden
     */
    public List<String> applyFlagsBatch(String folderName, List<FlagChange> changes)
            throws MessagingException {
        requireConnection();
        List<String> missing = new ArrayList<>();
        if (changes == null || changes.isEmpty()) return missing;
        Folder folder = store.getFolder(folderName);
        folder.open(Folder.READ_WRITE);
        try {
            Message[] all = folder.getMessages();
            prefetchHeaders(folder, all);
            java.util.Map<String, Message> byId = new java.util.HashMap<>();
            for (Message m : all) {
                String[] values = m.getHeader("Message-ID");
                if (values == null) continue;
                for (String v : values) {
                    if (v != null) byId.putIfAbsent(normalizeId(v), m);
                }
            }
            for (FlagChange c : changes) {
                if (c.messageId() == null || c.messageId().isBlank()) {
                    missing.add("");
                    continue;
                }
                String needle = normalizeId(c.messageId());
                Message m = byId.get(needle);
                if (m == null) {
                    missing.add(needle);
                    continue;
                }
                if (c.unseen() != null) m.setFlag(Flags.Flag.SEEN, !c.unseen());
                if (c.flagged() != null) m.setFlag(Flags.Flag.FLAGGED, c.flagged());
                if (c.deleted() != null) m.setFlag(Flags.Flag.DELETED, c.deleted());
            }
            return missing;
        } finally {
            // Kein expunge: DELETED bleibt als Flag bestehen, damit sich Aenderungen
            // rueckgaengig machen lassen (restore = setFlag DELETED false).
            folder.close(false);
        }
    }

    private static String normalizeId(String id) {
        String norm = id.trim();
        if (norm.startsWith("<") && norm.endsWith(">")) {
            norm = norm.substring(1, norm.length() - 1);
        }
        return norm;
    }

    private void requireConnection() throws MessagingException {
        if (!isConnected()) {
            throw new IllegalStateException("IMAP client is not connected; call connect() first");
        }
    }

    @Override
    public void close() {
        if (store != null) {
            try {
                store.close();
                LOG.info("IMAP connection closed");
            } catch (MessagingException e) {
                LOG.log(Level.WARNING, "Error closing IMAP store", e);
            }
        }
    }
}
