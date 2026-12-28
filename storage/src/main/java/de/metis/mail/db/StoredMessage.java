package de.metis.mail.db;

import java.time.Instant;

/**
 * A message row as stored in SQLite (metadata only, no bodies).
 *
 * <p>M4-012: {@code ccAddrs} (bisher nur in der Tabelle) und {@code spamReasons}
 * (Begruendung des Spam-Scores, Schema v6) ergaenzt fuer den Lesekopf.
 */
public record StoredMessage(
        long id,
        long folderId,
        String messageId,
        String inReplyTo,
        String refs,
        String fromAddr,
        String fromName,
        String toAddrs,
        String ccAddrs,
        String subject,
        Instant sentDate,
        String preview,
        int spamScore,
        String spamReasons,
        boolean unseen,
        boolean flagged,
        boolean deleted,
        Long threadId) {
}
