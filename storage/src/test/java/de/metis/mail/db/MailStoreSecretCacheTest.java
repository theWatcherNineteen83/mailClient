package de.metis.mail.db;

import de.metis.mail.model.MailMessage;
import de.metis.mail.security.SecretProtector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-016 (Review D4/D6): Passwort-Entschluesselung wird gecacht (PBKDF2 ~40 ms
 * pro Konto pro Aufruf), und nebenlaeufige Store-Zugriffe (Sync-Worker + EDT)
 * laufen ueber die synchronisierte eine Connection ohne Fehler.
 */
class MailStoreSecretCacheTest {

    @TempDir
    Path dir;

    /** Zaehlt reveal-Aufrufe — teuer wie PBKDF2, aber deterministisch. */
    private static final class CountingProtector implements SecretProtector {
        final AtomicInteger reveals = new AtomicInteger();
        @Override public boolean isProtected(String stored) { return stored != null && stored.startsWith("enc:"); }
        @Override public String protect(String plain) { return plain == null ? null : "enc:" + plain; }
        @Override public String reveal(String stored) {
            reveals.incrementAndGet();
            return stored == null ? null : stored.substring(4);
        }
    }

    private static MailMessage msg(String id) {
        return MailMessage.builder()
                .from("A", "a@example.com").to("B", "b@example.com")
                .subject("s" + id).plainTextBody("b")
                .sentDate(Instant.parse("2026-12-01T10:00:00Z"))
                .addHeader("Message-ID", id).build();
    }

    @Test
    void repeatedListAccountsDecryptsEachSecretOnlyOnce() throws SQLException {
        MailStore store = new MailStore(dir.resolve("mail.db"), null);
        CountingProtector p = new CountingProtector();
        store.setSecretProtector(p);
        store.createAccount("a1", "a1@x.de", "imap", "h", 993, "ssl", "sh", 465, "ssl", "u1", "pw1");
        store.createAccount("a2", "a2@x.de", "imap", "h", 993, "ssl", "sh", 465, "ssl", "u2", "pw2");

        List<MailStore.StoredAccount> first = store.listAccounts();
        assertEquals("pw1", first.get(0).password());
        assertEquals("pw2", first.get(1).password());
        int afterFirst = p.reveals.get();
        assertEquals(2, afterFirst, "jedes Konto einmal entschluesselt");

        for (int i = 0; i < 5; i++) store.listAccounts();
        assertEquals(afterFirst, p.reveals.get(), "Cache: keine erneute PBKDF2-Arbeit");

        // Neues Passwort = neuer Ciphertext = genau eine neue Entschluesselung.
        store.updateAccount(first.get(0).id(), "a1", "a1@x.de", "imap", "h", 993, "ssl",
                "sh", 465, "ssl", "u1", "pw1-neu");
        assertEquals("pw1-neu", store.listAccounts().get(0).password());
        assertEquals(afterFirst + 1, p.reveals.get());
    }

    @Test
    void concurrentUpsertsAreSerializedWithoutErrors() throws Exception {
        MailStore store = new MailStore(dir.resolve("mail.db"), null);
        long acc = store.createAccount("conc", "imap", "h", 993, "sh", 465, "u@x.de");
        long f1 = store.getOrCreateFolder(acc, "F1");
        long f2 = store.getOrCreateFolder(acc, "F2");
        int perThread = 40;
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        java.util.function.BiConsumer<Long, String> worker = (folder, prefix) -> {
            try {
                start.await();
                for (int i = 0; i < perThread; i++) {
                    store.upsertMessages(folder, List.of(new SyncItem(msg("<" + prefix + i + "@x>"), 0)));
                    store.countMessages(folder);
                }
            } catch (Throwable t) {
                error.compareAndSet(null, t);
            }
        };
        Thread t1 = new Thread(() -> worker.accept(f1, "t1-"));
        Thread t2 = new Thread(() -> worker.accept(f2, "t2-"));
        t1.start();
        t2.start();
        start.countDown();
        t1.join(30_000);
        t2.join(30_000);
        assertNull(error.get(), "nebenlaeufige Store-Zugriffe duerfen nicht fehlschlagen: " + error.get());
        assertEquals(perThread, store.countMessages(f1));
        assertEquals(perThread, store.countMessages(f2));
    }
}
