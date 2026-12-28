package de.metis.mail.update;

/**
 * M4-018 (28.12.2026): einfacher Semver-Vergleich fuer Release-Tags ("v0.2.3").
 */
public final class Semver {

    private Semver() { }

    /** Entfernt fuehrendes v/V und Whitespace. */
    public static String normalize(String version) {
        if (version == null) return "";
        String v = version.trim();
        while (v.startsWith("v") || v.startsWith("V")) v = v.substring(1);
        return v;
    }

    private static int[] parts(String version) {
        String v = normalize(version);
        int cut = Math.min(indexOrMax(v, '-'), indexOrMax(v, '+'));
        if (cut < v.length()) v = v.substring(0, cut);
        String[] split = v.split("\\.");
        int[] out = new int[]{0, 0, 0};
        for (int i = 0; i < Math.min(3, split.length); i++) {
            try {
                out[i] = Integer.parseInt(split[i].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }

    private static int indexOrMax(String s, char c) {
        int i = s.indexOf(c);
        return i < 0 ? s.length() : i;
    }

    /** >0 wenn a neuer als b, 0 wenn gleich, <0 wenn a aelter. */
    public static int compare(String a, String b) {
        int[] pa = parts(a);
        int[] pb = parts(b);
        for (int i = 0; i < 3; i++) {
            if (pa[i] != pb[i]) return Integer.compare(pa[i], pb[i]);
        }
        return 0;
    }

    public static boolean isNewer(String candidate, String current) {
        return compare(candidate, current) > 0;
    }
}
