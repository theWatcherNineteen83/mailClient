package de.metis.mail.desktop;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ersetzt cid:-Verweise im BEREITS SANITISIERTEN HTML durch data:-URIs.
 * Nur Rasterbilder werden eingebettet; alles andere verliert das src-Attribut.
 */
public final class CidResolver {

    /** Ein Inline-Bild aus der Mail (contentId ohne spitze Klammern). */
    public record InlineImage(String contentId, String mimeType, byte[] data) { }

    private static final Pattern CID_SRC = Pattern.compile("(?i)\\bsrc=\"cid:([^\"]*)\"");
    private static final Set<String> ALLOWED =
            Set.of("image/png", "image/jpeg", "image/jpg", "image/gif", "image/webp");
    private static final int MAX_IMAGE_BYTES = 5_000_000;

    private CidResolver() { }

    public static String inline(String sanitizedHtml, List<InlineImage> images) {
        return rewrite(sanitizedHtml, images, CidResolver::toDataUri);
    }

    private static String toDataUri(InlineImage img) {
        String mime = allowedMime(img);
        if (mime == null) return null;
        return "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(img.data());
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }

    /**
     * Wie {@link #inline(String, List)}, schreibt aber jedes eingebettete Rasterbild
     * als echte Datei in {@code dir} und ersetzt den cid:-Verweis durch eine
     * file://-URI. Das ist der Pfad fuer die integrierte JEditorPane-Ansicht, die
     * data:-URIs nicht aufloest, aber file:// lokal laden kann.
     *
     * <p>Sicherheit: Nur {@link #ALLOWED}-Rasterbilder unter {@link #MAX_IMAGE_BYTES}
     * werden geschrieben; der Dateiname wird strikt auf [A-Za-z0-9._-] begrenzt, damit
     * keine Pfad- oder Traversal-Spielerei moeglich ist.
     */
    public static String solveToFiles(String sanitizedHtml, List<InlineImage> images, Path dir) {
        return solveToFiles(sanitizedHtml, images, dir, "msg");
    }

    public static String solveToFiles(String sanitizedHtml, List<InlineImage> images, Path dir, String msgKey) {
        Path msgDir = dir.resolve(sanitizeSegment(msgKey));
        return rewrite(sanitizedHtml, images, img -> writeImageFile(img, msgDir));
    }

    /**
     * R-014 (C3): EINE Ersetzungsschleife fuer data:- und file:-Ausgabe.
     * Map-Aufbau, cid-Suche, &amp;-Dekodierung, URL-Decode-Fallback und
     * Cache pro Content-Id sind identisch; nur die URI-Erzeugung unterscheidet sich.
     */
    private static String rewrite(String html, List<InlineImage> images,
                                  java.util.function.Function<InlineImage, String> uriFor) {
        if (html == null || !html.toLowerCase(Locale.ROOT).contains("cid:")) {
            return html;
        }
        Map<String, InlineImage> byCid = new HashMap<>();
        if (images != null) {
            for (InlineImage img : images) {
                if (img != null && img.contentId() != null && img.data() != null) {
                    byCid.putIfAbsent(img.contentId().toLowerCase(Locale.ROOT), img);
                }
            }
        }
        Map<String, String> cache = new HashMap<>(); // jedes Bild nur einmal verarbeiten
        Matcher m = CID_SRC.matcher(html);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String raw = m.group(1).replace("&amp;", "&");
            InlineImage img = byCid.get(raw.toLowerCase(Locale.ROOT));
            if (img == null) {
                img = byCid.get(decode(raw).toLowerCase(Locale.ROOT));
            }
            String uri = null;
            if (img != null) {
                final InlineImage found = img;
                uri = cache.computeIfAbsent(
                        found.contentId().toLowerCase(Locale.ROOT), k -> uriFor.apply(found));
            }
            String replacement = uri == null ? "" : "src=\"" + uri + "\"";
            m.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Normalisierter MIME-Typ oder null, wenn kein erlaubtes Rasterbild / zu gross. */
    private static String allowedMime(InlineImage img) {
        String mime = img.mimeType() == null ? ""
                : img.mimeType().split(";")[0].strip().toLowerCase(Locale.ROOT);
        if (!ALLOWED.contains(mime) || img.data().length > MAX_IMAGE_BYTES) {
            return null;
        }
        return mime.equals("image/jpg") ? "image/jpeg" : mime;
    }

    private static String sanitizeSegment(String s) {
        if (s == null || s.isBlank()) return "msg";
        String safe = s.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isBlank() ? "msg" : safe;
    }

    private static String writeImageFile(InlineImage img, Path dir) {
        String mime = allowedMime(img);
        if (mime == null) return null;
        String ext = switch (mime) {
            case "image/png" -> "png";
            case "image/jpeg" -> "jpg";
            case "image/gif" -> "gif";
            case "image/webp" -> "webp";
            default -> "bin";
        };
        String safe = img.contentId().replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.isBlank()) safe = "img";
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve(safe + "." + ext);
            Files.write(file, img.data());
            return file.toUri().toString();
        } catch (IOException e) {
            return null;
        }
    }
}
