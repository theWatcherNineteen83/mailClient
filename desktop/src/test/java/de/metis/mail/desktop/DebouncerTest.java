package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-016 (Review D5): Schnelle Aufrufe (Tastendruecke) werden entprellt —
 * die Aktion laeuft einmal nach dem letzten Aufruf, nicht pro Aufruf.
 */
class DebouncerTest {

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void rapidCallsCollapseIntoOneExecution() throws InterruptedException {
        AtomicInteger runs = new AtomicInteger();
        CountDownLatch done = new CountDownLatch(1);
        Debouncer d = new Debouncer(100, () -> {
            runs.incrementAndGet();
            done.countDown();
        });
        for (int i = 0; i < 8; i++) {
            d.call();
            Thread.sleep(20);
        }
        assertTrue(done.await(3, TimeUnit.SECONDS), "Aktion muss nach dem letzten Aufruf laufen");
        Thread.sleep(250); // sicherstellen, dass keine weitere Ausfuehrung folgt
        assertEquals(1, runs.get(), "8 Tastendruecke = 1 Reload");
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    void separatedCallsEachExecute() throws InterruptedException {
        AtomicInteger runs = new AtomicInteger();
        CountDownLatch first = new CountDownLatch(1);
        Debouncer d = new Debouncer(50, () -> {
            runs.incrementAndGet();
            first.countDown();
        });
        d.call();
        assertTrue(first.await(3, TimeUnit.SECONDS), "erste Ausfuehrung muss laufen");
        d.call();
        // zweites Signal abwarten
        long deadline = System.currentTimeMillis() + 3000;
        while (runs.get() < 2 && System.currentTimeMillis() < deadline) Thread.sleep(20);
        assertEquals(2, runs.get());
    }
}
