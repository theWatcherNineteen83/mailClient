package de.metis.mail.protocol;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-011 (Review B5/D3): Timeouts + TLS-Haertung muessen in allen drei
 * Protokoll-Clients gesetzt sein; STARTTLS darf nicht still auf Klartext
 * zurueckfallen, SSL/STARTTLS muss die Server-Identitaet pruefen.
 */
class ConnectionHardeningTest {

    private static MailClientConfig cfg(MailClientConfig.Security s) {
        return new MailClientConfig("mail.example.com", 993, "u", "p", s);
    }

    @Test
    void imapStarttlsIsRequiredAndIdentityChecked() {
        Properties p = ImapMailClient.buildProperties(cfg(MailClientConfig.Security.STARTTLS));
        assertEquals("true", p.getProperty("mail.imap.starttls.enable"));
        assertEquals("true", p.getProperty("mail.imap.starttls.required"), "kein stiller Klartext-Downgrade");
        assertEquals("true", p.getProperty("mail.imap.ssl.checkserveridentity"));
    }

    @Test
    void imapSslChecksServerIdentity() {
        Properties p = ImapMailClient.buildProperties(cfg(MailClientConfig.Security.SSL));
        assertEquals("true", p.getProperty("mail.imaps.ssl.checkserveridentity"));
    }

    @Test
    void pop3StarttlsIsRequiredAndIdentityChecked() {
        Properties p = Pop3MailClient.buildProperties(cfg(MailClientConfig.Security.STARTTLS));
        assertEquals("true", p.getProperty("mail.pop3.starttls.required"));
        assertEquals("true", p.getProperty("mail.pop3.ssl.checkserveridentity"));
    }

    @Test
    void smtpStarttlsIsRequiredAndIdentityChecked() {
        Properties p = SmtpMailClient.buildProperties(cfg(MailClientConfig.Security.STARTTLS));
        assertEquals("true", p.getProperty("mail.smtp.starttls.required"));
        assertEquals("true", p.getProperty("mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    void smtpSslChecksServerIdentity() {
        Properties p = SmtpMailClient.buildProperties(cfg(MailClientConfig.Security.SSL));
        assertEquals("true", p.getProperty("mail.smtps.ssl.checkserveridentity"));
    }

    @Test
    void allClientsHaveTimeouts() {
        Properties imap = ImapMailClient.buildProperties(cfg(MailClientConfig.Security.NONE));
        Properties pop3 = Pop3MailClient.buildProperties(cfg(MailClientConfig.Security.NONE));
        Properties smtp = SmtpMailClient.buildProperties(cfg(MailClientConfig.Security.NONE));
        assertEquals("15000", imap.getProperty("mail.imap.connectiontimeout"));
        assertEquals("30000", imap.getProperty("mail.imap.timeout"));
        assertEquals("30000", imap.getProperty("mail.imap.writetimeout"));
        assertEquals("15000", pop3.getProperty("mail.pop3.connectiontimeout"));
        assertEquals("30000", pop3.getProperty("mail.pop3.timeout"));
        assertEquals("15000", smtp.getProperty("mail.smtp.connectiontimeout"));
        assertEquals("30000", smtp.getProperty("mail.smtp.timeout"));
        assertEquals("30000", smtp.getProperty("mail.smtp.writetimeout"));
    }

    @Test
    void noneSecurityDoesNotForceTls() {
        Properties p = ImapMailClient.buildProperties(cfg(MailClientConfig.Security.NONE));
        assertNull(p.getProperty("mail.imap.starttls.required"));
        assertNull(p.getProperty("mail.imap.ssl.checkserveridentity"));
    }
}
