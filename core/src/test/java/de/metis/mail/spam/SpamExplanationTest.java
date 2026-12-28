package de.metis.mail.spam;

import de.metis.mail.model.MailMessage;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-012 (28.12.2026): Spam-Score mit Begruendung (ausgeloeste Regeln + Punkte)
 * fuer den Lesekopf; Legacy-score() bleibt identisch.
 */
class SpamExplanationTest {

    private final SpamHeuristicScorer scorer = new SpamHeuristicScorer();

    @Test
    void explainListsTriggeredRulesAndMatchesLegacyScore() {
        String from = "Alice <alice@example.com>";
        SpamHeuristicScorer.Explanation ex = scorer.explain(from, "<alice@example.com>",
                "Hallo", "normaler Text", false);
        assertEquals(ex.score(), scorer.score(from, "<alice@example.com>", "Hallo", "normaler Text", false));
        assertEquals(20, ex.score());
        assertEquals(20, ex.reasons().get("missing_auth"));
        assertEquals(1, ex.reasons().size());
    }

    @Test
    void missingAuthAloneIs20Points() {
        SpamHeuristicScorer.Explanation ex = scorer.explain(
                "a@example.com", "<a@example.com>", "Hallo", "Text", false);
        assertEquals(20, ex.score());
        assertTrue(ex.reasons().containsKey("missing_auth"));
    }

    @Test
    void urgencyWordsAndUppercaseSubjectAreNamed() {
        SpamHeuristicScorer.Explanation ex = scorer.explain(
                "news@example.com", "<news@example.com>", "JETZT PASSWORT BESTAETIGEN",
                "Bitte sofort handeln", true);
        assertTrue(ex.reasons().containsKey("uppercase_subject"));
        assertTrue(ex.reasons().containsKey("urgency_words"));
        assertEquals(15, ex.reasons().get("uppercase_subject"));
        assertEquals(15, ex.reasons().get("urgency_words"));
        assertFalse(ex.reasons().containsKey("missing_auth"));
        assertEquals(30, ex.score());
    }

    @Test
    void messageScoringExplainUsesModelFromField() {
        MailMessage m = MailMessage.builder()
                .from("Spam", "spam@example.com")
                .to("Bob", "bob@example.com")
                .subject("Dringend: Passwort gesperrt")
                .plainTextBody("Bitte sofort bestaetigen")
                .build();
        MessageScoring.Scored sc = MessageScoring.explain(m, scorer);
        assertTrue(sc.score() > 0);
        assertTrue(sc.reasons().containsKey("missing_auth"));
        assertTrue(sc.reasons().containsKey("urgency_words"));
    }

    @Test
    void encodeAndParseReasonsRoundTrip() {
        MessageScoring.Scored sc = MessageScoring.explain(
                MailMessage.builder().from("A", "a@example.com").subject("Hi")
                        .plainTextBody("Text").build(), scorer);
        String encoded = MessageScoring.encodeReasons(sc.reasons());
        assertNotNull(encoded);
        Map<String, Integer> back = MessageScoring.parseReasons(encoded);
        assertEquals(sc.reasons(), back);
        assertTrue(MessageScoring.parseReasons(null).isEmpty());
        assertTrue(MessageScoring.parseReasons("kaputt,ohne=zahl,x=10").isEmpty()
                || MessageScoring.parseReasons("a=b,ok=10").size() == 1);
        assertNull(MessageScoring.encodeReasons(Map.of()));
    }
}
