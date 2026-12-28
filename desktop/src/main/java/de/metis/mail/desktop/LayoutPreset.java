package de.metis.mail.desktop;

import java.util.Locale;

/**
 * Die mitgelieferten Layout-Presets (spec-ui.md §2): Default und Kompakt
 * (ehemals "Foxmail" — umbenannt 28.12.2026, M4-022; Thunderbird/Outlook/Gmail
 * wurden entfernt).
 */
public enum LayoutPreset {
    DEFAULT,
    COMPACT;

    /** Legacy-Werte: FOXMAIL -> COMPACT; entfernte Presets -> DEFAULT. */
    public static LayoutPreset fromString(String s) {
        if (s == null || s.isBlank()) return DEFAULT;
        String v = s.trim().toUpperCase(Locale.ROOT);
        if ("FOXMAIL".equals(v)) return COMPACT;
        try {
            return valueOf(v);
        } catch (IllegalArgumentException e) {
            return DEFAULT;
        }
    }

    /** I18n-Schlüssel für Menü-Labels. */
    public String i18nKey() {
        return switch (this) {
            case DEFAULT -> "menu.view.layout.default";
            case COMPACT -> "menu.view.layout.compact";
        };
    }
}
