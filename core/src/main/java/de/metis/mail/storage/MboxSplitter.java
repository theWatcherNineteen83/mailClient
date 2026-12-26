package de.metis.mail.storage;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

/**
 * Splits an mbox file into individual EML messages.
 *
 * <p>R-012 (Review F1): Trennt am mboxo-Separator {@code "From "} am Zeilenanfang
 * (RFC 4155, Appendix A) — nicht an {@code ">From "}. Rumpfzeilen der Form
 * {@code >+From } sind Stuffing und werden um genau ein {@code '>'} entschaerft
 * (mboxrd-Regel): {@code ">From "} → {@code "From "}, {@code ">>From "} →
 * {@code ">From "} (zitiertes From bleibt als Zitat erhalten).
 */
public class MboxSplitter {

    private static final String MBOX_DELIMITER = "From ";

    /** Anzahl fuehrender '>' vor einem "From " (0 = kein Stuffing). */
    private static int stuffedFromLevel(String line) {
        int k = 0;
        while (k < line.length() && line.charAt(k) == '>') k++;
        return k > 0 && line.startsWith(MBOX_DELIMITER, k) ? k : 0;
    }

    /**
     * Split an mbox file into individual EML strings.
     *
     * @param mboxPath Path to the mbox file
     * @return List of EML message strings
     * @throws IOException If file cannot be read
     */
    public List<String> split(Path mboxPath) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(mboxPath)) {
            return splitLines(reader.lines().iterator());
        }
    }

    /**
     * Split an mbox string into individual EML strings.
     *
     * @param mboxContent The mbox content
     * @return List of EML message strings
     */
    public List<String> split(String mboxContent) {
        if (mboxContent == null || mboxContent.isEmpty()) {
            return new ArrayList<>();
        }
        return splitLines(Arrays.asList(mboxContent.split("\n", -1)).iterator());
    }

    private static List<String> splitLines(Iterator<String> lines) {
        List<String> messages = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        while (lines.hasNext()) {
            String line = lines.next();
            if (line.startsWith(MBOX_DELIMITER)) {
                flush(current, messages);
                current.append(line).append('\n');
            } else if (stuffedFromLevel(line) > 0) {
                // mboxrd-Unescaping: genau ein '>' entfernen.
                current.append(line.substring(1)).append('\n');
            } else {
                current.append(line).append('\n');
            }
        }
        flush(current, messages);
        return messages;
    }

    private static void flush(StringBuilder current, List<String> messages) {
        trimTrailingWhitespace(current);
        if (current.length() > 0) {
            messages.add(current.toString());
        }
        current.setLength(0);
    }

    private static void trimTrailingWhitespace(StringBuilder sb) {
        while (sb.length() > 0 && Character.isWhitespace(sb.charAt(sb.length() - 1))) {
            sb.setLength(sb.length() - 1);
        }
    }
}
