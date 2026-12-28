package de.metis.mail.update;

import java.util.List;

/**
 * M4-018 (28.12.2026): GitHub-Release-Info fuer die Update-Funktion.
 */
public record ReleaseInfo(String tagName, String name, String body, String htmlUrl, List<Asset> assets) {

    /** Ein Release-Asset (Download-Datei). */
    public record Asset(String name, String url, long size, String digest) { }

    /** Das MailClient-JAR (MailClient-*.jar); null wenn nicht vorhanden. */
    public Asset findJar() {
        if (assets == null) return null;
        for (Asset a : assets) {
            if (a.name() != null && a.name().startsWith("MailClient-") && a.name().endsWith(".jar")) {
                return a;
            }
        }
        return null;
    }
}
