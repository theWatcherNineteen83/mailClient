package de.metis.mail.protocol;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-014 (C4/C6): Security-Switch und Security-Parsing haben genau EINE
 * Implementierung (ConnectionHardening.applySecurity / MailClientConfig.parseSecurity).
 */
class SecurityConsolidationTest {

    @Test
    void parseSecurityIsTolerantWithSslDefault() {
        assertEquals(MailClientConfig.Security.SSL, MailClientConfig.parseSecurity(null));
        assertEquals(MailClientConfig.Security.SSL, MailClientConfig.parseSecurity("  "));
        assertEquals(MailClientConfig.Security.SSL, MailClientConfig.parseSecurity("kaputt"));
        assertEquals(MailClientConfig.Security.SSL, MailClientConfig.parseSecurity("ssl"));
        assertEquals(MailClientConfig.Security.SSL, MailClientConfig.parseSecurity(" SSL "));
        assertEquals(MailClientConfig.Security.STARTTLS, MailClientConfig.parseSecurity("starttls"));
        assertEquals(MailClientConfig.Security.NONE, MailClientConfig.parseSecurity("none"));
    }

    @Test
    void applySecuritySslUsesImplicitTlsPrefixAndStoreProtocol() {
        Properties p = new Properties();
        String prefix = ConnectionHardening.applySecurity(p, "mail.imap", MailClientConfig.Security.SSL, true);
        assertEquals("mail.imaps", prefix);
        assertEquals("true", p.getProperty("mail.imaps.ssl.enable"));
        assertEquals("imaps", p.getProperty("mail.store.protocol"));
    }

    @Test
    void applySecurityStarttlsKeepsBasePrefix() {
        Properties p = new Properties();
        String prefix = ConnectionHardening.applySecurity(p, "mail.pop3", MailClientConfig.Security.STARTTLS, true);
        assertEquals("mail.pop3", prefix);
        assertEquals("true", p.getProperty("mail.pop3.starttls.enable"));
        assertEquals("pop3", p.getProperty("mail.store.protocol"));
    }

    @Test
    void applySecuritySmtpSetsTransportProtocol() {
        Properties p = new Properties();
        String prefix = ConnectionHardening.applySecurity(p, "mail.smtp", MailClientConfig.Security.SSL, false);
        assertEquals("mail.smtps", prefix);
        assertEquals("smtps", p.getProperty("mail.transport.protocol"));

        Properties p2 = new Properties();
        ConnectionHardening.applySecurity(p2, "mail.smtp", MailClientConfig.Security.NONE, false);
        assertEquals("smtp", p2.getProperty("mail.transport.protocol"));
        assertNull(p2.getProperty("mail.smtp.starttls.enable"));
        assertNull(p2.getProperty("mail.smtp.ssl.enable"));
    }
}
