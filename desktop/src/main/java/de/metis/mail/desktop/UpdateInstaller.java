package de.metis.mail.desktop;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * M4-018: Updates ablegen, alte JARs aufraeumen und Neustart mit der neuen Version.
 */
final class UpdateInstaller {

    private UpdateInstaller() { }

    /** Zielordner fuer heruntergeladene Updates (im Datenordner). */
    static Path updatesDir() {
        return AppPaths.resolveDataDir().resolve("updates");
    }

    /**
     * Startet das neue JAR als eigenen Prozess. Der neue Prozess wartet per
     * -Dmailclient.waitForPid auf das Ende der alten Instanz (Windows sperrt das
     * laufende JAR; SQLite wird so nicht doppelt geoeffnet).
     */
    static void relaunch(Path newJar, Path dataDir) throws IOException {
        // M4-028: Erweiterungs-JAR (WebKit) mitnehmen, damit das neue Slim-JAR
        // die Vorschau-Engine im Update-Ordner wiederfindet.
        copyExtJarNextTo(newJar);
        String javaHome = System.getProperty("java.home");
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        Path javaBin = Path.of(javaHome, "bin", windows ? "java.exe" : "java");
        List<String> cmd = new ArrayList<>();
        cmd.add(javaBin.toString());
        cmd.add("-Dmailclient.waitForPid=" + ProcessHandle.current().pid());
        if (dataDir != null) cmd.add("-Dmailclient.data=" + dataDir.toAbsolutePath());
        cmd.add("-jar");
        cmd.add(newJar.toAbsolutePath().toString());
        new ProcessBuilder(cmd).inheritIO().start();
    }

    /**
     * Loescht alte MailClient-*.jar/.part im Update-Ordner, ausser der Datei,
     * aus der die aktuelle Instanz laeuft (die kann z. B. unter Windows noch
     * gesperrt sein). Fehler werden bewusst verschluckt.
     */
    static void cleanupOldJars() {
        Path dir = updatesDir();
        if (!Files.isDirectory(dir)) return;
        Path current = currentJar();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "MailClient-*")) {
            for (Path p : ds) {
                String n = p.getFileName().toString();
                boolean candidate = n.endsWith(".jar") || n.endsWith(".jar.part");
                if (!candidate) continue;
                // M4-028: Erweiterungs-JAR nicht wegraeumen (wird nicht mitaktualisiert)
                if (n.endsWith("-ext.jar")) continue;
                if (current != null && Files.isSameFile(p, current)) continue;
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // gesperrte Datei: beim naechsten Start erneut versuchen
                }
            }
        } catch (IOException ignored) {
            // Aufraeumen ist optional
        }
    }

    /** Laeuft die Instanz aus dem Slim-JAR? (Dateiname ...-slim.jar) */
    static boolean runningSlim() {
        Path p = currentJar();
        return p != null && p.getFileName().toString().endsWith("-slim.jar");
    }

    private static void copyExtJarNextTo(Path newJar) {
        Path current = currentJar();
        if (current == null) return;
        Path ext = Launcher.findExtJar(current);
        if (ext == null) return;
        try {
            Path target = newJar.toAbsolutePath().getParent().resolve(ext.getFileName());
            if (!Files.exists(target)) Files.copy(ext, target);
        } catch (IOException ignored) {
            // Kopieren ist optional; fehlt das Ext-JAR, greift der Swing-Fallback
        }
    }

    static Path currentJar() {
        try {
            var src = UpdateInstaller.class.getProtectionDomain().getCodeSource();
            if (src == null || src.getLocation() == null) return null;
            Path p = Path.of(src.getLocation().toURI());
            return p.getFileName() != null && p.getFileName().toString().endsWith(".jar") ? p : null;
        } catch (URISyntaxException | RuntimeException e) {
            return null;
        }
    }
}
