package de.metis.mail.desktop;

/**
 * R-009 (Review B1): Dateinamen aus fremden Mails sind Angreifer-kontrolliert.
 * Vor dem Schreiben auf die Platte (Temp-Ordner fuer Desktop.open oder Speichern)
 * wird der Name entschaerft: kein Pfad, keine Traversierung, keine Steuerzeichen.
 */
public final class AttachmentNames {

    private static final int MAX_LENGTH = 120;
    private static final String FALLBACK = "anhang";

    private AttachmentNames() { }

    /** Liefert einen sicheren, flachen Dateinamen (nie null/leer, nie ein Pfad). */
    public static String sanitize(String fileName) {
        if (fileName == null || fileName.isBlank()) return FALLBACK;
        // Pfadanteile abschneiden (Unix- und Windows-Separatoren).
        String name = fileName.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        // Steuerzeichen (inkl. NUL, Newlines, RTL-Overrides) entfernen.
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c >= 0x20 && c != 0x7F && c != '\u202E' && c != '\u202D') sb.append(c);
        }
        name = sb.toString().strip();
        // Traversierung und reine Punkt-Namen neutralisieren.
        while (name.startsWith(".")) name = name.substring(1);
        name = name.replace(":", "_"); // Windows-Laufwerksbuchstaben/ADS
        if (name.isBlank()) return FALLBACK;
        if (name.length() > MAX_LENGTH) {
            // Endung erhalten, wenn sinnvoll.
            int dot = name.lastIndexOf('.');
            String ext = dot > 0 && name.length() - dot <= 10 ? name.substring(dot) : "";
            name = name.substring(0, MAX_LENGTH - ext.length()) + ext;
        }
        return name;
    }

    /** true, wenn der Name unschaedlich ist (fuer Tests/Diagnose). */
    public static boolean isFlatSafeName(String name) {
        return name != null && !name.isBlank()
                && !name.contains("/") && !name.contains("\\")
                && !name.contains("..") && !name.startsWith(".")
                && name.chars().noneMatch(c -> c < 0x20 || c == 0x7F);
    }
}
