package de.metis.mail.desktop;

import de.metis.mail.update.Semver;

/**
 * M4-018: laufende Programmversion — aus dem JAR-Manifest
 * (Implementation-Version, im CI aus dem Release-Tag), ueberschreibbar per
 * -Dmailclient.version (Tests/Dev).
 */
final class AppVersion {

    private AppVersion() { }

    static String current() {
        String v = System.getProperty("mailclient.version");
        if (v != null && !v.isBlank()) return Semver.normalize(v);
        String impl = AppVersion.class.getPackage().getImplementationVersion();
        if (impl != null && !impl.isBlank()) return Semver.normalize(impl);
        return "0.0.0-dev";
    }
}
