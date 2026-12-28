package de.metis.mail.db;

import de.metis.mail.model.MailMessage;

/**
 * One mail plus its computed spam score, ready for storage.
 *
 * <p>M4-012: {@code spamReasons} traegt die Begruendung des Scores
 * ({@code key=points,...}, siehe {@code MessageScoring.encodeReasons});
 * null bei Aufrufern ohne Begruendung (Altverhalten).
 */
public record SyncItem(MailMessage message, int spamScore, String spamReasons) {

    /** Kompatibilitaet fuer Aufrufer, die nur einen Score haben. */
    public SyncItem(MailMessage message, int spamScore) {
        this(message, spamScore, null);
    }
}
