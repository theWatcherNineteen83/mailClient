package de.metis.mail.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-014 (C6): Standardordner-Namen haben EINE Definition (MailStore.DEFAULT_FOLDERS);
 * SyncService.INBOX_LOCAL ist ein Alias, kein zweites Literal.
 */
class MailStoreStandardFoldersTest {

    @TempDir
    Path tmp;

    @Test
    void defaultFoldersAreTheCanonicalFour() {
        assertEquals(List.of("Posteingang", "Gesendet", "Archiv", "Papierkorb"), MailStore.DEFAULT_FOLDERS);
        assertEquals(MailStore.FOLDER_INBOX, SyncService.INBOX_LOCAL);
        assertEquals("Gesendet", MailStore.FOLDER_SENT);
        assertEquals("Archiv", MailStore.FOLDER_ARCHIVE);
        assertEquals("Papierkorb", MailStore.FOLDER_TRASH);
    }

    @Test
    void defaultFoldersCanBeCreatedForNewAccount() throws Exception {
        try (MailStore store = new MailStore(tmp.resolve("folders.db"), tmp.resolve("att"))) {
            long acc = store.createAccount("K", "imap", "imap.example.com", 993,
                    "smtp.example.com", 465, "u");
            for (String folder : MailStore.DEFAULT_FOLDERS) {
                store.getOrCreateFolder(acc, folder);
            }
            Map<String, Long> folders = store.foldersOf(acc);
            for (String folder : MailStore.DEFAULT_FOLDERS) {
                assertTrue(folders.containsKey(folder), folder + " fehlt");
            }
        }
    }
}
