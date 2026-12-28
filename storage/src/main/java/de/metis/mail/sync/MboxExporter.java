package de.metis.mail.sync;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * M4-024 (28.12.2026): mbox-Export eines Ordners (RFC 4155/mboxrd).
 *
 * <p>Schreibt je Nachricht eine Envelope-Zeile `From - <Datum>` gefolgt von
 * einem EML (Kopfzeilen aus der DB, Text/HTML-Body, Anhänge als multipart).
 * Zeilen, die mit `From ` beginnen, werden mboxrd-konform mit `>` gestuft
 * (MboxSplitter entstufft beim Import wieder).
 */
public final class MboxExporter {

    private static final int PAGE = 500;
    private static final DateTimeFormatter ENVELOPE_DATE = DateTimeFormatter
            .ofPattern("EEE MMM dd HH:mm:ss yyyy", Locale.US).withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter MAIL_DATE = DateTimeFormatter
            .ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).withZone(ZoneId.systemDefault());

    /** Exportiert alle Nachrichten (deleted=0) eines Ordners; liefert die Anzahl. */
    public int exportFolder(MailStore store, long folderId, Path out) throws Exception {
        int count = 0;
        try (BufferedWriter w = Files.newBufferedWriter(out, StandardCharsets.UTF_8)) {
            int offset = 0;
            while (true) {
                List<StoredMessage> page = store.listMessages(folderId, PAGE, offset);
                if (page.isEmpty()) break;
                for (StoredMessage m : page) {
                    w.write(buildMessage(store, m));
                    count++;
                }
                if (page.size() < PAGE) break;
                offset += page.size();
            }
        }
        return count;
    }

    private String buildMessage(MailStore store, StoredMessage m) throws Exception {
        Instant date = m.sentDate() == null ? Instant.now() : m.sentDate();
        StringBuilder sb = new StringBuilder();
        sb.append("From - ").append(ENVELOPE_DATE.format(date)).append("\n");
        line(sb, "From", address(m.fromName(), m.fromAddr()));
        if (notBlank(m.toAddrs())) line(sb, "To", m.toAddrs());
        if (notBlank(m.ccAddrs())) line(sb, "Cc", m.ccAddrs());
        line(sb, "Subject", encodeHeader(m.subject() == null ? "" : m.subject()));
        line(sb, "Date", MAIL_DATE.format(date));
        if (notBlank(m.messageId())) line(sb, "Message-ID", m.messageId());
        line(sb, "MIME-Version", "1.0");

        String[] bodies = store.getBodies(m.id());
        String text = bodies != null ? bodies[0] : null;
        String html = bodies != null && bodies.length > 1 ? bodies[1] : null;
        boolean useHtml = html != null && !html.isBlank();
        String mainBody = useHtml ? html : (text == null ? "" : text);
        String mainType = useHtml ? "text/html; charset=UTF-8" : "text/plain; charset=UTF-8";

        List<MailStore.StoredAttachment> atts = new ArrayList<>();
        for (MailStore.StoredAttachment a : store.listAttachments(m.id())) {
            if (a.onDisk()) atts.add(a);
        }

        if (atts.isEmpty()) {
            line(sb, "Content-Type", mainType);
            line(sb, "Content-Transfer-Encoding", "8bit");
            sb.append("\n");
            sb.append(escapeFromLines(mainBody)).append("\n");
        } else {
            String boundary = "=MailClient-" + m.id() + "-" + Math.abs(m.messageId() == null ? 0 : m.messageId().hashCode());
            line(sb, "Content-Type", "multipart/mixed; boundary=\"" + boundary + "\"");
            sb.append("\n");
            sb.append("--").append(boundary).append("\n");
            line(sb, "Content-Type", mainType);
            line(sb, "Content-Transfer-Encoding", "8bit");
            sb.append("\n").append(escapeFromLines(mainBody)).append("\n");
            for (MailStore.StoredAttachment a : atts) {
                byte[] data = store.readAttachment(a);
                if (data == null) continue;
                String name = (a.fileName() == null ? "anhang" : a.fileName()).replaceAll("[\r\n\"/\\\\]", "_");
                sb.append("--").append(boundary).append("\n");
                String mime = a.mimeType() == null || a.mimeType().isBlank() ? "application/octet-stream" : a.mimeType();
                line(sb, "Content-Type", mime + "; name=\"" + name + "\"");
                line(sb, "Content-Disposition", "attachment; filename=\"" + name + "\"");
                line(sb, "Content-Transfer-Encoding", "base64");
                sb.append("\n");
                sb.append(Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(data));
                sb.append("\n");
            }
            sb.append("--").append(boundary).append("--\n");
        }
        sb.append("\n");
        return sb.toString();
    }

    private static void line(StringBuilder sb, String name, String value) {
        sb.append(name).append(": ").append(value == null ? "" : value).append("\n");
    }

    private static String address(String name, String addr) {
        if (name == null || name.isBlank()) return addr == null ? "" : addr;
        return name + " <" + (addr == null ? "" : addr) + ">";
    }

    /** Nicht-ASCII-Betreff als RFC-2047-Encoded-Word. */
    static String encodeHeader(String value) {
        boolean ascii = value.chars().allMatch(c -> c >= 32 && c < 127);
        if (ascii) return value;
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)) + "?=";
    }

    /** mboxrd: jede Zeile, die mit optionalen '>' + "From " beginnt, bekommt ein '>' davor. */
    static String escapeFromLines(String body) {
        if (body == null || body.isEmpty()) return "";
        String[] lines = body.split("\r?\n", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String ln = lines[i];
            String stripped = ln;
            while (stripped.startsWith(">")) stripped = stripped.substring(1);
            if (stripped.startsWith("From ")) out.append('>');
            out.append(ln);
            if (i < lines.length - 1) out.append("\n");
        }
        return out.toString();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
