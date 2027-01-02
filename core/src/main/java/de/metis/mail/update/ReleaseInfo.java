package de.metis.mail.update;

import java.util.List;

/**
 * M4-018 (28.12.2026): GitHub-Release-Info fuer die Update-Funktion.
 */
public record ReleaseInfo(String tagName, String name, String body, String htmlUrl, List<Asset> assets) {

    /** Ein Release-Asset (Download-Datei). */
    public record Asset(String name, String url, long size, String digest) { }

    /**
     * Das volle MailClient-JAR (MailClient-*.jar, ohne -slim/-ext); null wenn
     * nicht vorhanden. Erweiterungs-JARs werden nie als Update geladen.
     */
    public Asset findJar() {
        return findJar(false);
    }

    /**
     * Passendes Update-JAR: {@code slim=true} liefert das schlanke
     * {@code MailClient-*-slim.jar} (M4-027/028), sonst das volle JAR.
     * {@code MailClient-*-ext.jar} (Erweiterungen) wird immer uebersprungen.
     * Fehlt die gewuenschte Variante, wird die andere genommen.
     */
    public Asset findJar(boolean slim) {
        if (assets == null) return null;
        Asset full = null;
        Asset thin = null;
        for (Asset a : assets) {
            String n = a.name();
            if (n == null || !n.startsWith("MailClient-") || !n.endsWith(".jar")) continue;
            if (n.endsWith("-ext.jar")) continue;
            if (n.endsWith("-slim.jar")) {
                if (thin == null) thin = a;
            } else if (full == null) {
                full = a;
            }
        }
        if (slim) return thin != null ? thin : full;
        return full != null ? full : thin;
    }
}
