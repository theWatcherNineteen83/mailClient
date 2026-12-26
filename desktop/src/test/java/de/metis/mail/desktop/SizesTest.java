package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/** R-014 (C6): eine Groessenformatierung, immer mit Dezimalpunkt (Locale.ROOT). */
class SizesTest {

    @Test
    void formatsBytesKbAndMb() {
        assertEquals("0 B", Sizes.human(0));
        assertEquals("512 B", Sizes.human(512));
        assertEquals("1023 B", Sizes.human(1023));
        assertEquals("1.0 KB", Sizes.human(1024));
        assertEquals("2.0 KB", Sizes.human(2048));
        assertEquals("1.0 MB", Sizes.human(1024 * 1024));
        assertEquals("5.0 MB", Sizes.human(5L * 1024 * 1024));
    }

    @Test
    void decimalSeparatorIsIndependentOfDefaultLocale() {
        Locale old = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY); // Komma-Locale darf nicht durchschlagen
            assertEquals("1.5 KB", Sizes.human(1536));
        } finally {
            Locale.setDefault(old);
        }
    }
}
