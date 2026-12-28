package de.metis.mail.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.LongConsumer;

/**
 * M4-018 (28.12.2026): GitHub-Releases-Client fuer die Update-Funktion.
 *
 * <p>Sicherheit: nur HTTPS (API-Basis), Download wird gegen den vom GitHub-API
 * gelieferten SHA-256-Digest geprueft; Dateiname wird auf [A-Za-z0-9._-]
 * begrenzt. Fehler werden als IOException gemeldet — der Aufrufer zeigt sie
 * an oder ignoriert sie (Startup-Check).
 */
public final class ReleaseClient {

    public static final String DEFAULT_API =
            "https://api.github.com/repos/theWatcherNineteen83/mailClient";

    private final String apiBase;
    private final HttpClient http;

    public ReleaseClient() {
        this(DEFAULT_API);
    }

    public ReleaseClient(String apiBase) {
        this.apiBase = apiBase.endsWith("/") ? apiBase.substring(0, apiBase.length() - 1) : apiBase;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /** Neuestes Release (GitHub "latest" = ohne Drafts/Prereleases). */
    public ReleaseInfo latest() throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(apiBase + "/releases/latest"))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "MailClient-Updater")
                .GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() != 200) {
            throw new IOException("GitHub-API HTTP " + res.statusCode());
        }
        return parseRelease(res.body());
    }

    /** Parst die JSON-Antwort der Releases-API. */
    public static ReleaseInfo parseRelease(String json) throws IOException {
        try {
            Object rootObj = MiniJson.parse(json);
            if (!(rootObj instanceof Map<?, ?> root)) throw new IOException("kein JSON-Objekt");
            String tag = str(root.get("tag_name"));
            if (tag == null || tag.isBlank()) throw new IOException("tag_name fehlt");
            String name = str(root.get("name"));
            String body = str(root.get("body"));
            String htmlUrl = str(root.get("html_url"));
            List<ReleaseInfo.Asset> assets = new ArrayList<>();
            if (root.get("assets") instanceof List<?> list) {
                for (Object o : list) {
                    if (!(o instanceof Map<?, ?> a)) continue;
                    String an = str(a.get("name"));
                    String url = str(a.get("browser_download_url"));
                    long size = a.get("size") instanceof Number n ? n.longValue() : 0L;
                    String digest = str(a.get("digest"));
                    if (an != null && url != null) {
                        assets.add(new ReleaseInfo.Asset(an, url, size, digest));
                    }
                }
            }
            return new ReleaseInfo(tag, name, body, htmlUrl, assets);
        } catch (RuntimeException e) {
            throw new IOException("Release-JSON unlesbar: " + e.getMessage(), e);
        }
    }

    /**
     * Laedt das Asset in {@code dir}, prueft Groesse + SHA-256 (Digest muss
     * mitgegeben sein) und verschiebt es atomar an seinen Zielnamen.
     * progress erhaelt (bytesRead, totalOder0).
     */
    public Path download(ReleaseInfo.Asset asset, Path dir, LongConsumer progress)
            throws IOException, InterruptedException {
        if (asset.digest() == null || !asset.digest().startsWith("sha256:")) {
            throw new IOException("Asset ohne SHA-256-Digest — Download abgelehnt");
        }
        String expected = asset.digest().substring("sha256:".length()).trim().toLowerCase();
        String safeName = asset.name().replaceAll("[^A-Za-z0-9._-]", "_");
        if (!safeName.startsWith("MailClient-") || !safeName.endsWith(".jar")) {
            throw new IOException("Unerwarteter Asset-Name: " + asset.name());
        }
        Files.createDirectories(dir);
        Path part = dir.resolve(safeName + ".part");
        MessageDigest md = sha256();
        long total = 0;
        HttpRequest req = HttpRequest.newBuilder(URI.create(asset.url()))
                .timeout(Duration.ofMinutes(10))
                .header("User-Agent", "MailClient-Updater")
                .GET().build();
        HttpResponse<InputStream> res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() != 200) {
            throw new IOException("Download HTTP " + res.statusCode());
        }
        try (InputStream in = res.body(); OutputStream out = Files.newOutputStream(part)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                md.update(buf, 0, n);
                total += n;
                if (progress != null) progress.accept(total);
            }
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        if (asset.size() > 0 && total != asset.size()) {
            Files.deleteIfExists(part);
            throw new IOException("Groesse weicht ab: " + total + " statt " + asset.size());
        }
        String actual = HexFormat.of().formatHex(md.digest());
        if (!actual.equals(expected)) {
            Files.deleteIfExists(part);
            throw new IOException("SHA-256 stimmt nicht — Download verworfen");
        }
        Path target = dir.resolve(safeName);
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
