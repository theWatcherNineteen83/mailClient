package de.metis.mail.update;

import java.util.List;

/**
 * M4-018 (28.12.2026): GitHub-Release-Info fuer die Update-Funktion.
 */
public record ReleaseInfo(String tagName, String name, String body, String htmlUrl, List<Asset> assets) {

    /** Ein Release-Asset (Download-Datei). */
    public record Asset(String name, String url, long size, String digest) { }

    /**
     * Das volle MailClient-JAR (MailClient-*.jar); das schlanke
     * {@code MailClient-*-slim.jar} (M4-027) wird uebersprungen, damit ein
     * Update die WebView-Vorschau nicht still abschaltet. Null wenn nicht vorhanden.
     */
    public Asset findJar() {
        if (assets == null) return null;
        for (Asset a : assets) {
            if (a.name() != null && a.name().startsWith("MailClient-") && a.name().endsWith(".jar")
                    && !a.name().endsWith("-slim.jar")) {
                return a;
            }
        }
        return null;
    }
}
