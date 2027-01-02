package de.metis.mail.update;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M4-018 (28.12.2026): Update-Pruefung gegen GitHub Releases —
 * Versionsvergleich, JSON-Parsing, Download mit SHA-256-Pruefung.
 */
class UpdateCheckerTest {

    @TempDir
    Path dir;

    private HttpServer server;
    private volatile String releaseJson;
    private volatile byte[] jarBytes;
    private volatile boolean failDownload;

    private static String sha256(byte[] data) throws Exception {
        return "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    @BeforeEach
    void start() throws Exception {
        jarBytes = "fake-jar-payload-0123456789".getBytes(StandardCharsets.UTF_8);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/releases/latest", ex -> {
            byte[] body = releaseJson.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream out = ex.getResponseBody()) { out.write(body); }
        });
        server.createContext("/download/MailClient-0.2.4.jar", ex -> {
            if (failDownload) {
                ex.sendResponseHeaders(500, -1);
                ex.close();
                return;
            }
            ex.sendResponseHeaders(200, jarBytes.length);
            try (OutputStream out = ex.getResponseBody()) { out.write(jarBytes); }
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        releaseJson = "{\"tag_name\":\"v0.2.4\",\"name\":\"v0.2.4\",\"html_url\":\"https://example/r/tag/v0.2.4\","
                + "\"body\":\"Notes\",\"assets\":[{\"name\":\"MailClient-0.2.4.jar\",\"size\":" + jarBytes.length + ","
                + "\"browser_download_url\":\"" + base + "/download/MailClient-0.2.4.jar\",\"digest\":\"" + sha256(jarBytes) + "\"}]}";
    }

    @AfterEach
    void stop() {
        if (server != null) server.stop(0);
    }

    @Test
    void semverComparesNumericParts() {
        assertTrue(Semver.isNewer("v0.2.4", "0.2.3"));
        assertFalse(Semver.isNewer("v0.2.3", "0.2.3"));
        assertFalse(Semver.isNewer("v0.2.2", "0.2.3"));
        assertTrue(Semver.isNewer("v0.10.0", "0.9.9"));
        assertTrue(Semver.isNewer("1.0.0", "0.99.99"));
        assertEquals(0, Semver.compare("v0.2.3", "0.2.3"));
        assertEquals("0.2.3", Semver.normalize(" v0.2.3 "));
    }

    @Test
    void latestReleaseParsesAssets() throws Exception {
        ReleaseClient client = new ReleaseClient("http://127.0.0.1:" + server.getAddress().getPort());
        ReleaseInfo rel = client.latest();
        assertEquals("v0.2.4", rel.tagName());
        ReleaseInfo.Asset jar = rel.findJar();
        assertNotNull(jar);
        assertEquals("MailClient-0.2.4.jar", jar.name());
        assertEquals(jarBytes.length, jar.size());
        assertTrue(jar.digest().startsWith("sha256:"));
    }

    @Test
    void downloadVerifiesSha256AndWritesTarget() throws Exception {
        ReleaseClient client = new ReleaseClient("http://127.0.0.1:" + server.getAddress().getPort());
        ReleaseInfo.Asset jar = client.latest().findJar();
        AtomicBoolean progressed = new AtomicBoolean();
        Path out = client.download(jar, dir, bytes -> progressed.set(true));
        assertArrayEquals(jarBytes, Files.readAllBytes(out));
        assertEquals("MailClient-0.2.4.jar", out.getFileName().toString());
        assertTrue(progressed.get());
        assertFalse(Files.exists(dir.resolve("MailClient-0.2.4.jar.part")));
    }

    @Test
    void downloadRejectsWrongDigestAndLeavesNoFile() throws Exception {
        ReleaseClient client = new ReleaseClient("http://127.0.0.1:" + server.getAddress().getPort());
        ReleaseInfo.Asset good = client.latest().findJar();
        ReleaseInfo.Asset bad = new ReleaseInfo.Asset(good.name(), good.url(), good.size(),
                "sha256:0000000000000000000000000000000000000000000000000000000000000000");
        assertThrows(IOException.class, () -> client.download(bad, dir, null));
        assertFalse(Files.exists(dir.resolve("MailClient-0.2.4.jar")));
    }

    @Test
    void downloadRejectsMissingDigest() throws Exception {
        ReleaseClient client = new ReleaseClient("http://127.0.0.1:" + server.getAddress().getPort());
        ReleaseInfo.Asset good = client.latest().findJar();
        ReleaseInfo.Asset noDigest = new ReleaseInfo.Asset(good.name(), good.url(), good.size(), null);
        IOException ex = assertThrows(IOException.class, () -> client.download(noDigest, dir, null));
        assertTrue(ex.getMessage().contains("Digest"));
    }

    @Test
    void httpErrorBecomesIOException() throws Exception {
        failDownload = true;
        ReleaseClient client = new ReleaseClient("http://127.0.0.1:" + server.getAddress().getPort());
        ReleaseInfo.Asset good = client.latest().findJar();
        assertThrows(IOException.class, () -> client.download(good, dir, null));
    }

    /** M4-028: Slim-JAR waehlt das Slim-JAR, Fat-JAR das volle; -ext.jar nie. */
    @Test
    void findJarChoosesSlimOrFullAndSkipsExt() {
        ReleaseInfo rel = new ReleaseInfo("v0.3.0", "v0.3.0", "", "", List.of(
                new ReleaseInfo.Asset("MailClient-0.3.0-ext.jar", "https://example/ext", 1, null),
                new ReleaseInfo.Asset("MailClient-0.3.0-slim.jar", "https://example/slim", 2, null),
                new ReleaseInfo.Asset("MailClient-0.3.0.jar", "https://example/full", 3, null)));
        assertEquals("MailClient-0.3.0-slim.jar", rel.findJar(true).name());
        assertEquals("MailClient-0.3.0.jar", rel.findJar(false).name());
        assertEquals("MailClient-0.3.0.jar", rel.findJar().name());
    }

    /** M4-027: Das Update muss das volle Jar nehmen, nicht das schlanke. */
    @Test
    void findJarSkipsSlimJar() {
        ReleaseInfo rel = new ReleaseInfo("v0.3.0", "v0.3.0", "", "", List.of(
                new ReleaseInfo.Asset("MailClient-0.3.0-slim.jar", "https://example/slim", 1, null),
                new ReleaseInfo.Asset("MailClient-0.3.0.jar", "https://example/full", 2, null)));
        ReleaseInfo.Asset jar = rel.findJar();
        assertNotNull(jar);
        assertEquals("MailClient-0.3.0.jar", jar.name());
    }
}
