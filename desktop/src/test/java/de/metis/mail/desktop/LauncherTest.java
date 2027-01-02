package de.metis.mail.desktop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** M4-028: Erweiterungs-JAR neben dem Slim-JAR finden. */
class LauncherTest {

    @TempDir
    Path dir;

    @Test
    void findExtJarPrefersSameVersion() throws Exception {
        Path slim = dir.resolve("MailClient-0.2.8-slim.jar");
        Files.writeString(slim, "x");
        Files.writeString(dir.resolve("MailClient-0.2.7-ext.jar"), "x");
        Files.writeString(dir.resolve("MailClient-0.2.8-ext.jar"), "x");
        Path ext = Launcher.findExtJar(slim);
        assertNotNull(ext);
        assertEquals("MailClient-0.2.8-ext.jar", ext.getFileName().toString());
    }

    @Test
    void findExtJarFallsBackToOtherVersion() throws Exception {
        Path slim = dir.resolve("MailClient-0.3.0-slim.jar");
        Files.writeString(slim, "x");
        Files.writeString(dir.resolve("MailClient-0.2.7-ext.jar"), "x");
        Path ext = Launcher.findExtJar(slim);
        assertNotNull(ext);
        assertEquals("MailClient-0.2.7-ext.jar", ext.getFileName().toString());
    }

    @Test
    void findExtJarReturnsNullWhenMissing() throws Exception {
        Path slim = dir.resolve("MailClient-0.2.8-slim.jar");
        Files.writeString(slim, "x");
        assertNull(Launcher.findExtJar(slim));
    }

    @Test
    void findExtJarLooksInParentFolder() throws Exception {
        Path sub = Files.createDirectory(dir.resolve("updates"));
        Path slim = sub.resolve("MailClient-0.2.8-slim.jar");
        Files.writeString(slim, "x");
        Files.writeString(dir.resolve("MailClient-0.2.8-ext.jar"), "x");
        Path ext = Launcher.findExtJar(slim);
        assertNotNull(ext);
        assertEquals("MailClient-0.2.8-ext.jar", ext.getFileName().toString());
    }
}
