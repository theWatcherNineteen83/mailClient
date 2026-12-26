package de.metis.mail.desktop;

import javax.swing.Timer;

/**
 * R-016 (Review D5): Entprellt schnelle Aufrufe (z. B. Suche bei jedem
 * Tastendruck). Der Aktion wird erst {@code delayMs} nach dem LETZTEN Aufruf
 * ausgefuehrt — aus N Tastendruecken wird ein Reload.
 *
 * <p>Swing-Timer: die Aktion laeuft auf dem EDT, kein IO im Aufrufer.
 */
public final class Debouncer {

    private final Timer timer;

    public Debouncer(int delayMs, Runnable action) {
        timer = new Timer(delayMs, e -> action.run());
        timer.setRepeats(false);
    }

    /** Stossst eine (neu) verzoegerte Ausfuehrung an; laufende wird verworfen. */
    public void call() {
        timer.restart();
    }

    /** Fuer Tests: ist eine Ausfuehrung vorgemerkt? */
    public boolean isPending() {
        return timer.isRunning();
    }
}
