package de.metis.mail.desktop;

import java.util.Locale;

/**
 * R-014 (C6): EINE menschenlesbare Groessenformatierung fuer Anhaenge
 * (vorher identisch in ComposeDialog und MailFrame; ComposeDialog nutzte
 * dabei die Default-Locale, jetzt einheitlich Locale.ROOT).
 */
final class Sizes {

    private Sizes() { }

    /** Bytes als "B"/"KB"/"MB" mit einer Nachkommastelle, Dezimalpunkt immer ".". */
    static String human(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", n / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", n / (1024.0 * 1024.0));
    }
}
