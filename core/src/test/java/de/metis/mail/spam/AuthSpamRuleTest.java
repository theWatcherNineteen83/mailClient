package de.metis.mail.spam;

import de.metis.mail.model.MailMessage;
import de.metis.mail.security.AuthenticationResultsParser;
import de.metis.mail.security.SecurityBadge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-014 (28.12.2026, Georg): Sicherheitsprüfungen steuern die Spam-Einstufung.
 * 2 von 3 SPF/DKIM/DMARC nicht erfüllt -> mindestens Spam (>=65, >60-Schwelle);
 * 1 von 3 nicht erfüllt -> mindestens Spamverdacht (>=30).
 */
class AuthSpamRuleTest {

    private final SpamHeuristicScorer scorer = new SpamHeuristicScorer();

    private static MailMessage mail(String authHeader) {
        MailMessage.Builder b = MailMessage.builder()
                .from("Alice", "alice@example.com")
                .to("Bob", "bob@example.com")
                .subject("Hallo")
                .plainTextBody("Text");
        if (authHeader != null) b.addHeader("Authentication-Results", authHeader);
        return b.build();
    }

    @Test
    void twoOfThreeFailuresForceSpamFloor() {
        MessageScoring.Scored sc = MessageScoring.explain(mail(
                "mx.example.com; spf=fail smtp.mailfrom=bad.example; dkim=fail header.d=bad.example; dmarc=pass header.from=example.com"),
                scorer);
        assertEquals(MessageScoring.AUTH_SPAM_SCORE, sc.score());
        assertTrue(sc.score() > 60, ">=65 muss über der Spam-Schwelle 60 liegen");
        assertEquals(65, sc.reasons().get("auth_checks_2"));
    }

    @Test
    void oneOfThreeFailureIsOnlySuspicion() {
        MessageScoring.Scored sc = MessageScoring.explain(mail(
                "mx.example.com; spf=pass smtp.mailfrom=example.com; dkim=pass header.d=example.com; dmarc=none"),
                scorer);
        assertEquals(MessageScoring.AUTH_SUSPECT_SCORE, sc.score());
        assertTrue(sc.score() >= 30 && sc.score() < MessageScoring.AUTH_SPAM_SCORE,
                "Spamverdacht: mindestens 30, unter der Spam-Schwelle");
        assertEquals(30, sc.reasons().get("auth_checks_1"));
    }

    @Test
    void threeFailuresAlsoHitSpamFloor() {
        MessageScoring.Scored sc = MessageScoring.explain(mail(
                "mx.example.com; spf=none; dkim=none; dmarc=none"), scorer);
        assertEquals(MessageScoring.AUTH_SPAM_SCORE, sc.score());
        assertEquals(65, sc.reasons().get("auth_checks_3"));
    }

    @Test
    void allPassStaysClean() {
        MessageScoring.Scored sc = MessageScoring.explain(mail(
                "mx.example.com; spf=pass smtp.mailfrom=example.com; dkim=pass header.d=example.com; dmarc=pass header.from=example.com"),
                scorer);
        assertEquals(0, sc.score());
        assertEquals(0, sc.reasons().size());
    }

    @Test
    void noAuthHeaderDoesNotEscalate() {
        MessageScoring.Scored sc = MessageScoring.explain(mail(null), scorer);
        assertEquals(20, sc.score(), "nur die bestehende missing_auth-Heuristik");
        assertTrue(sc.reasons().containsKey("missing_auth"));
        assertFalse(sc.reasons().keySet().stream().anyMatch(k -> k.startsWith("auth_checks_")));
    }

    @Test
    void heuristicAboveFloorIsNotLowered() {
        MailMessage m = MailMessage.builder()
                .from("News", "news@example.com").to("Bob", "bob@example.com")
                .subject("JETZT PASSWORT BESTAETIGEN")
                .plainTextBody("Bitte sofort bestaetigen")
                .addHeader("Authentication-Results", "mx.example.com; spf=fail; dkim=pass; dmarc=none")
                .build();
        MessageScoring.Scored sc = MessageScoring.explain(m, scorer);
        // Heuristik 30 (uppercase 15 + urgency 15) erreicht den Floor bereits; Floor darf nicht senken.
        assertTrue(sc.score() >= 30);
        assertFalse(sc.reasons().containsKey("auth_checks_1"),
                "bei bereits hohem Score keine zusätzliche Punkte");
    }

    @Test
    void failedChecksCountsOnlyReportedNonPassValues() {
        assertEquals(0, SecurityBadge.failedChecks("pass", "pass", "pass"));
        assertEquals(1, SecurityBadge.failedChecks("pass", "pass", "none"));
        assertEquals(1, SecurityBadge.failedChecks("fail", "pass", null),
                "nicht gemeldetes DMARC zählt nicht als Fehlschlag");
        assertEquals(3, SecurityBadge.failedChecks("none", "fail", "softfail"));
        assertEquals(0, SecurityBadge.failedChecks("pass", null, null),
                "nur SPF gemeldet und bestanden");
        assertNull(SecurityBadge.failedChecks(null, null, null));
        assertNull(SecurityBadge.failedChecks("", null, " "));
    }

    @Test
    void parserSummarizesProtocols() {
        String[] a = AuthenticationResultsParser.summarizeHeader(
                "mx.example.com; spf=pass smtp.mailfrom=ok.example; dkim=fail header.d=ok.example; dmarc=none");
        assertArrayEquals(new String[]{"pass", "fail", "none"}, a);
    }
}
