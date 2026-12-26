package de.metis.mail.sync;

import de.metis.mail.db.MailStore;
import de.metis.mail.model.MailMessage;
import de.metis.mail.protocol.MessageConverter;
import de.metis.mail.storage.MboxSplitter;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * F-mbox (26.12.2026): Importiert eine mbox-Datei in den lokalen Ordner
 * {@link MailStore#FOLDER_IMPORT} eines Kontos. Headless (kein Swing) — die UI
 * ruft {@link #importMbox} im SwingWorker auf.
 *
 * <p>Pipeline wie beim Sync: MboxSplitter (RFC 4155, mboxrd) → Jakarta-MIME-Parse
 * → MessageConverter → MailSyncService (Scoring + Upsert + Threading).
 * De-Duplizierung ueber Message-ID: erneuter Import derselben Datei erzeugt
 * keine Doppelten. Kaputte Einzelmails zaehlen als failed, der Rest wird
 * trotzdem importiert.
 */
public final class MboxImporter {

    private static final Logger LOG = Logger.getLogger(MboxImporter.class.getName());

    /** Ergebnis eines Imports; {@code error == null} heisst Erfolg. */
    public record ImportResult(int total, int imported, int failed, String error) {
        public boolean ok() { return error == null; }
    }

    public ImportResult importMbox(MailStore store, long accountId, Path file) {
        List<String> emls;
        try {
            emls = new MboxSplitter().split(file);
        } catch (IOException e) {
            return new ImportResult(0, 0, 0, messageOf(e));
        }
        if (emls.isEmpty()) return new ImportResult(0, 0, 0, null);

        Session session = Session.getInstance(new Properties());
        List<MailMessage> parsed = new ArrayList<>(emls.size());
        int failed = 0;
        for (String eml : emls) {
            try {
                MimeMessage mime = new MimeMessage(session,
                        new ByteArrayInputStream(stripEnvelope(eml).getBytes(StandardCharsets.UTF_8)));
                parsed.add(MessageConverter.toMailMessage(mime));
            } catch (Exception e) {
                failed++;
                LOG.warning("mbox-Import: Mail nicht parsebar: " + messageOf(e));
            }
        }
        try {
            long folderId = store.getOrCreateFolder(accountId, MailStore.FOLDER_IMPORT);
            int imported = parsed.isEmpty() ? 0 : new MailSyncService(store).syncMessages(folderId, parsed);
            return new ImportResult(emls.size(), imported, failed, null);
        } catch (SQLException e) {
            return new ImportResult(emls.size(), 0, failed, messageOf(e));
        }
    }

    /**
     * Die mbox-Envelope-Zeile ("From sender date") ist kein RFC-5322-Header und
     * gehoert nicht in den MIME-Parser. MboxSplitter behaelt sie bewusst am
     * Blockanfang (RFC 4155) — hier wird genau diese erste Zeile entfernt.
     */
    static String stripEnvelope(String eml) {
        if (eml.startsWith("From ")) {
            int nl = eml.indexOf('\n');
            return nl < 0 ? "" : eml.substring(nl + 1);
        }
        return eml;
    }

    private static String messageOf(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
