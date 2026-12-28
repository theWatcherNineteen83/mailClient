package de.metis.mail.spam;

import de.metis.mail.model.MailMessage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * R-013 (Review C1): EIN Spam-Scoring fuer alle Sync-Pipelines.
 *
 * <p>Der fruehere {@code SyncService.score} las den From-Header aus der
 * Header-Map — {@code MessageConverter.putHeader} kopiert "From" dort aber nie
 * hinein, deshalb feuerte {@code sender_mismatch} im App-Pfad nie. Diese Klasse
 * liest den Absender aus dem Modell ({@link MailMessage#getFrom()}), genau wie
 * es {@code MailSyncService} schon korrekt tat.
 *
 * <p>M4-012 (28.12.2026): {@link #explain} liefert zusaetzlich die ausgeloesten
 * Regeln mit Punkten, damit der Lesekopf die Spam-Entscheidung nachvollziehbar
 * anzeigen kann. Sie werden beim Sync in {@code messages.spam_reasons} abgelegt.
 */
public final class MessageScoring {

    private MessageScoring() { }

    /** Ergebnis: Score 0-100 + Begruendung (Regel-Key -> Punkte). */
    public record Scored(int score, Map<String, Integer> reasons) { }

    /** Spam-Score einer Mail; From aus dem Modell, Return-Path/Auth case-insensitiv. */
    public static int score(MailMessage m, SpamHeuristicScorer scorer) {
        return explain(m, scorer).score();
    }

    /** Wie {@link #score}, zusaetzlich die ausgeloesten Regeln (stabile Reihenfolge). */
    public static Scored explain(MailMessage m, SpamHeuristicScorer scorer) {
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
            SpamHeuristicScorer.Explanation ex =
                    scorer.explain(fromHeader, returnPath, m.getSubject(), body, hasAuth);
            return new Scored(ex.score(), ex.reasons());
        } catch (Exception e) {
            return new Scored(0, Collections.emptyMap());
        }
    }

    /** Kodiert die Begruendung fuer SQLite: {@code key=points,key=points}; null wenn leer. */
    public static String encodeReasons(Map<String, Integer> reasons) {
        if (reasons == null || reasons.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : reasons.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** Umkehrung von {@link #encodeReasons}; kaputte Teile werden uebersprungen. */
    public static Map<String, Integer> parseReasons(String encoded) {
        if (encoded == null || encoded.isBlank()) return Collections.emptyMap();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (String part : encoded.split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            try {
                out.put(part.substring(0, eq).trim(), Integer.parseInt(part.substring(eq + 1).trim()));
            } catch (NumberFormatException ignored) {
                // unlesbarer Eintrag: auslassen
            }
        }
        return Collections.unmodifiableMap(out);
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
