package de.metis.mail.desktop;

import de.metis.mail.db.StoredMessage;
import org.junit.jupiter.api.Test;

import javax.swing.DefaultListModel;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-001/R-002 (Review 26.12.2026, A1/A2): Antwort/Weiterleitung muessen den
 * Konto-Kontext tragen (sonst still nur lokale Ablage), und das Entfernen von
 * Anhaengen muss die AUSGEWAEHLTEN Indizes treffen, nicht die Schleifenposition.
 */
class ComposeDialogTest {

    private static StoredMessage original() {
        return new StoredMessage(1, 10, "<orig@x>", null, null,
                "alice@example.com", "Alice", "bob@example.com", null, "Hallo",
                Instant.parse("2026-12-01T10:00:00Z"), "Vorschau", 0, null, true, false, false, null);
    }

    @Test
    void replyPrefillCarriesAccountContext() {
        ComposeDialog.Prefill p = ComposeDialog.prefillReply(original(), "Text",
                "Mein Konto", "bob@example.com");
        assertEquals("Mein Konto", p.accountName(), "Antwort braucht das SMTP-Konto (A1)");
        assertEquals("bob@example.com", p.fromAddress());
        assertEquals("alice@example.com", p.to());
        assertEquals("Re: Hallo", p.subject());
        assertTrue(p.body().contains("> Text"));
    }

    @Test
    void forwardPrefillCarriesAccountContext() {
        ComposeDialog.Prefill p = ComposeDialog.prefillForward(original(), "Text",
                "Mein Konto", "bob@example.com");
        assertEquals("Mein Konto", p.accountName(), "Weiterleitung braucht das SMTP-Konto (A1)");
        assertEquals("bob@example.com", p.fromAddress());
        assertEquals("Fw: Hallo", p.subject());
        assertTrue(p.body().contains("alice@example.com"));
    }

    @Test
    void replyDoesNotDoubleRePrefix() {
        StoredMessage m = new StoredMessage(1, 10, "<o@x>", null, null,
                "a@x", "A", null, null, "Re: Hallo", Instant.now(), "p", 0, null, false, false, false, null);
        assertEquals("Re: Hallo", ComposeDialog.prefillReply(m, "t", "k", "f@x").subject());
    }

    private static MailSender.OutgoingAttachment att(String name) {
        return new MailSender.OutgoingAttachment(name, "text/plain", new byte[]{1});
    }

    @Test
    void removeAttachmentUsesSelectedIndicesNotLoopPosition() {
        DefaultListModel<String> model = new DefaultListModel<>();
        List<MailSender.OutgoingAttachment> atts = new ArrayList<>();
        for (String n : new String[]{"a.txt", "b.txt", "c.txt", "d.txt"}) {
            model.addElement(n);
            atts.add(att(n));
        }
        // Auswahl: b (Index 1) und d (Index 3). Frueher wurde i=1 und i=0 entfernt -> a statt d.
        ComposeDialog.removeAtIndices(model, atts, new int[]{1, 3});
        assertEquals(List.of("a.txt", "c.txt"), List.of(model.get(0), model.get(1)));
        assertEquals(List.of("a.txt", "c.txt"), atts.stream().map(MailSender.OutgoingAttachment::fileName).toList());
    }

    @Test
    void removeAttachmentMiddleSelection() {
        DefaultListModel<String> model = new DefaultListModel<>();
        List<MailSender.OutgoingAttachment> atts = new ArrayList<>();
        for (String n : new String[]{"a", "b", "c"}) {
            model.addElement(n);
            atts.add(att(n));
        }
        ComposeDialog.removeAtIndices(model, atts, new int[]{1});
        assertEquals(List.of("a", "c"), atts.stream().map(MailSender.OutgoingAttachment::fileName).toList());
    }

    @Test
    void buildOutgoingIsSharedBetweenSmtpAndLocalMirror() {
        var msg = MailSender.buildOutgoing("from@x", "to1@x, to2@x", "Betreff", "Body",
                List.of(att("datei.txt")));
        assertEquals("from@x", msg.getFrom().get(0).getEmail());
        assertEquals(2, msg.getTo().size());
        assertEquals("Betreff", msg.getSubject());
        assertEquals("Body", msg.getPlainTextBody());
        assertEquals(1, msg.getAttachments().size());
        assertFalse(msg.isUnseen());
        assertNotNull(msg.getHeaders().get("Message-ID"));
    }
}
