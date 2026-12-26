package de.metis.mail.spam;

import de.metis.mail.model.MailMessage;

/**
 * R-013 (Review C1): EIN Spam-Scoring fuer alle Sync-Pipelines.
 *
 * <p>Der fruehere {@code SyncService.score} las den From-Header aus der
 * Header-Map — {@code MessageConverter.putHeader} kopiert "From" dort aber nie
 * hinein, deshalb feuerte {@code sender_mismatch} im App-Pfad nie. Diese Klasse
 * liest den Absender aus dem Modell ({@link MailMessage#getFrom()}), genau wie
 * es {@code MailSyncService} schon korrekt tat.
 */
public final class MessageScoring {

    private MessageScoring() { }

    /** Spam-Score einer Mail; From aus dem Modell, Return-Path/Auth case-insensitiv. */
    public static int score(MailMessage m, SpamHeuristicScorer scorer) {
        String fromHeader = null;
        if (m.getFrom() != null && !m.getFrom().isEmpty()) {
            var first = m.getFrom().get(0);
            String name = first.getName() == null ? "" : first.getName();
            fromHeader = name + " <" + first.getEmail() + ">";
        }
        String returnPath = firstHeader(m, "Return-Path");
        boolean hasAuth = firstHeader(m, "Authentication-Results") != null;
        String body = m.getPlainTextBody() != null ? m.getPlainTextBody() : m.getHtmlBody();
        try {
            return scorer.score(fromHeader, returnPath, m.getSubject(), body, hasAuth);
        } catch (Exception e) {
            return 0;
        }
    }

    private static String firstHeader(MailMessage m, String name) {
        if (m.getHeaders() == null) return null;
        for (var e : m.getHeaders().entrySet()) {
            if (e.getKey().equalsIgnoreCase(name) && e.getValue() != null && !e.getValue().isEmpty()) {
                return e.getValue().get(0);
            }
        }
        return null;
    }
}
