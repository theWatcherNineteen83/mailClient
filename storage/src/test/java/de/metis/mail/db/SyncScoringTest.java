package de.metis.mail.db;

import de.metis.mail.model.MailMessage;
import de.metis.mail.spam.MessageScoring;
import de.metis.mail.spam.SpamHeuristicScorer;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-013 (Review C1): sender_mismatch muss im App-Pfad feuern. Der alte
 * SyncService.score las "From" aus der Header-Map, die MessageConverter nie
 * befuellt — gefaelschte Absender blieben unentdeckt. Jetzt liest die gemeinsame
 * Pipeline den Absender aus dem Modell.
 */
class SyncScoringTest {

    private static MailMessage mismatchedSender() {
        return MailMessage.builder()
                .from("Bank Service", "service@bank.example")
                .to("Opfer", "opfer@example.com")
                .subject("Ihre Rechnung")
                .plainTextBody("Bitte zahlen Sie die Rechnung.")
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"))
                .addHeader("Return-Path", "<bounce@evil.example>")
                // Auth vorhanden: der Score soll isoliert aus sender_mismatch kommen.
                .addHeader("Authentication-Results", "mail.example.com; spf=pass")
                .build();
    }

    @Test
    void senderMismatchIsDetectedInAppPath() {
        MailMessage m = mismatchedSender();
        // From steht NICHT in der Header-Map (MessageConverter kopiert ihn nicht) —
        // der alte Pfad haette hier 0 geliefert.
        assertNull(m.getHeaders().get("From"));
        int score = SyncService.score(m);
        assertEquals(20, score, "sender_mismatch (20 Punkte) erwartet, war: " + score);
    }

    @Test
    void bothPipelinesScoreIdentically() {
        MailMessage m = mismatchedSender();
        assertEquals(MessageScoring.score(m, new SpamHeuristicScorer()), SyncService.score(m));
    }

    @Test
    void matchingSenderDoesNotTriggerMismatch() {
        MailMessage m = MailMessage.builder()
                .from("Bank Service", "service@bank.example")
                .to("Kunde", "kunde@example.com")
                .subject("Ihre Rechnung")
                .plainTextBody("Bitte zahlen Sie die Rechnung.")
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"))
                .addHeader("Return-Path", "<bounce@bank.example>")
                // Auth vorhanden, damit missing_auth (20) nicht in den Score zaehlt
                // und der Test isoliert die Mismatch-Regel prueft.
                .addHeader("Authentication-Results", "mail.example.com; spf=pass")
                .build();
        assertTrue(SyncService.score(m) < 20, "kein Mismatch bei gleicher Domain");
    }
}
