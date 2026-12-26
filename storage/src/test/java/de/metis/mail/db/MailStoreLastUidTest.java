package de.metis.mail.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/** R-015 (D1): last_uid wird gelesen/geschrieben und bewegt sich nur vorwaerts. */
class MailStoreLastUidTest {

    @TempDir
    Path dir;

    @Test
    void lastUidRoundtripAndMonotonic() throws SQLException {
        MailStore store = new MailStore(dir.resolve("mail.db"), null);
        long acc = store.createAccount("uid", "imap", "imap.x.de", 993, "smtp.x.de", 465, "u@x.de");
        long folder = store.getOrCreateFolder(acc, "Posteingang");
        assertEquals(0, store.getLastUid(folder), "Startwert 0 = Erst-Sync");
        store.setLastUid(folder, 42);
        assertEquals(42, store.getLastUid(folder));
        store.setLastUid(folder, 100);
        assertEquals(100, store.getLastUid(folder));
        store.setLastUid(folder, 50);
        assertEquals(100, store.getLastUid(folder), "UID-Fortschritt darf nicht zurueckfallen");
        assertEquals(0, store.getLastUid(999999), "unbekannter Ordner = 0");
    }
}
