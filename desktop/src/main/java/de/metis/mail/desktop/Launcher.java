package de.metis.mail.desktop;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * M4-028 (02.01.2027): Einstiegspunkt fuer Slim- und Fat-JAR.
 *
 * <p>Das Slim-JAR enthaelt kein JavaFX/WebKit. Liegt neben ihm ein
 * Erweiterungs-JAR ({@code MailClient-*-ext.jar}), werden beide in einen
 * gemeinsamen ClassLoader geladen — die HTML-Vorschau laeuft dann mit der
 * echten WebKit-Engine, waehrend das Slim-JAR klein bleibt und Updates nur
 * das Slim-JAR ersetzen. Fehlt das Erweiterungs-JAR, startet die App direkt
 * und faellt auf JEditorPane zurueck (HtmlPreviewPanes).
 */
public final class Launcher {

    private Launcher() { }

    public static void main(String[] args) throws Exception {
        if (!hasJavaFx() && startWithExtJar(args)) return;
        MailDesktopApp.main(args);
    }

    /** JavaFX im eigenen ClassLoader verfuegbar? (Fat-JAR: ja, Slim-JAR: nein) */
    static boolean hasJavaFx() {
        try {
            Class.forName("javafx.embed.swing.JFXPanel", false, Launcher.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static boolean startWithExtJar(String[] args) throws Exception {
        Path self = selfJar();
        if (self == null) return false;
        Path ext = findExtJar(self);
        if (ext == null) return false;
        URLClassLoader cl = new URLClassLoader(
                new URL[] { self.toUri().toURL(), ext.toUri().toURL() },
                ClassLoader.getPlatformClassLoader());
        Thread.currentThread().setContextClassLoader(cl);
        Class<?> app = Class.forName("de.metis.mail.desktop.MailDesktopApp", true, cl);
        Method main = app.getMethod("main", String[].class);
        try {
            main.invoke(null, (Object) args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) throw ex;
            if (cause instanceof Error err) throw err;
            throw new RuntimeException(cause);
        }
        return true;
    }

    /** Pfad des laufenden JARs, oder null wenn nicht aus einem JAR gestartet. */
    static Path selfJar() {
        try {
            var src = Launcher.class.getProtectionDomain().getCodeSource();
            if (src == null || src.getLocation() == null) return null;
            Path p = Path.of(src.getLocation().toURI());
            return Files.isRegularFile(p) && p.getFileName().toString().endsWith(".jar") ? p : null;
        } catch (URISyntaxException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Sucht das Erweiterungs-JAR: {@code -Dmailclient.ext=<Pfad>} zuerst, sonst
     * neben dem JAR (bevorzugt gleiche Version, sonst irgendein {@code *-ext.jar}),
     * danach im Elternordner (Update-Ordner {@code <Daten>/updates/}).
     */
    static Path findExtJar(Path self) {
        String prop = System.getProperty("mailclient.ext");
        if (prop != null && !prop.isBlank()) {
            Path p = Path.of(prop);
            if (Files.isRegularFile(p)) return p;
        }
        if (self == null) return null;
        Path dir = self.toAbsolutePath().getParent();
        Path hit = extInDir(dir, versionOf(self.getFileName().toString()));
        if (hit != null) return hit;
        if (dir != null && dir.getParent() != null) return extInDir(dir.getParent(), null);
        return null;
    }

    private static Path extInDir(Path dir, String preferVersion) {
        if (dir == null || !Files.isDirectory(dir)) return null;
        List<Path> candidates = new ArrayList<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "MailClient-*-ext.jar")) {
            for (Path p : ds) candidates.add(p);
        } catch (IOException e) {
            return null;
        }
        if (candidates.isEmpty()) return null;
        candidates.sort(Comparator.comparing(p -> p.getFileName().toString()));
        if (preferVersion != null) {
            for (Path p : candidates) {
                if (p.getFileName().toString().equals("MailClient-" + preferVersion + "-ext.jar")) return p;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /** "MailClient-0.2.7-slim.jar" → "0.2.7"; sonst null. */
    private static String versionOf(String jarName) {
        if (!jarName.startsWith("MailClient-")) return null;
        String rest = jarName.substring("MailClient-".length());
        int dash = rest.indexOf('-');
        if (dash <= 0) return null;
        return rest.substring(0, dash);
    }
}
