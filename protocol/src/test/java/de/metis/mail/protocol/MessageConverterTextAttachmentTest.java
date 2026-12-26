package de.metis.mail.protocol;

import de.metis.mail.model.MailMessage;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * F-mbox-Fix (26.12.2026): text/plain-Anhaenge wurden frueher als Body
 * geschluckt (isMimeType-Pruefung vor Disposition/Dateiname) und gingen
 * beim Import/Sync verloren. Jetzt entscheidet die Attachment-Natur zuerst.
 */
class MessageConverterTextAttachmentTest {

    private MimeMessage mixed(boolean withDisposition) throws Exception {
        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties()));
        msg.setFrom(new InternetAddress("a@example.com"));
        msg.setRecipient(jakarta.mail.Message.RecipientType.TO, new InternetAddress("b@example.com"));
        msg.setSubject("text-anhang");

        MimeMultipart mp = new MimeMultipart("mixed");
        MimeBodyPart body = new MimeBodyPart();
        body.setText("Der eigentliche Body", "UTF-8");
        mp.addBodyPart(body);

        MimeBodyPart att = new MimeBodyPart();
        att.setText("Hallo Anhang", "UTF-8");
        att.setFileName("notiz.txt");
        if (withDisposition) att.setDisposition(Part.ATTACHMENT);
        mp.addBodyPart(att);

        msg.setContent(mp);
        msg.saveChanges();
        return msg;
    }

    @Test
    void textPlainAttachmentWithDispositionSurvives() throws Exception {
        MailMessage m = MessageConverter.toMailMessage(mixed(true));
        assertEquals(1, m.getAttachments().size());
        assertEquals("notiz.txt", m.getAttachments().get(0).getFileName());
        assertArrayEquals("Hallo Anhang".getBytes(StandardCharsets.UTF_8),
                m.getAttachments().get(0).getData());
        assertEquals("Der eigentliche Body", m.getPlainTextBody().trim());
    }

    @Test
    void textPlainPartWithFileNameOnlyIsStillAttachment() throws Exception {
        MailMessage m = MessageConverter.toMailMessage(mixed(false));
        assertEquals(1, m.getAttachments().size());
        assertEquals("notiz.txt", m.getAttachments().get(0).getFileName());
        assertEquals("Der eigentliche Body", m.getPlainTextBody().trim());
    }
}
