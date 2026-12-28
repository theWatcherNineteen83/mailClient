package de.metis.mail.desktop;

import javax.swing.*;
import javax.swing.plaf.FontUIResource;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * M4-019 (28.12.2026): globale Schriftgroesse (80–160 %, Schritt 10 %) fuer die
 * gesamte Anwendung inkl. Mailvorschau. Bestehende Komponenten werden anhand
 * ihrer urspruenglichen Schrift (Client-Property) skaliert; Menues und
 * Menueleisten werden mitgeskaliert. Die WebKit-Vorschau nutzt den Faktor als Zoom.
 */
final class UiFontScale {

    static final int MIN = 80;
    static final int MAX = 160;
    static final int STEP = 10;
    private static final String BASE_KEY = "mailclient.baseFont";
    private static final Map<Object, Float> defaultBaseSizes = new HashMap<>();
    private static int percent = 100;

    private UiFontScale() { }

    static int percent() { return percent; }
    static float factor() { return percent / 100f; }
    static int clamp(int p) { return Math.max(MIN, Math.min(MAX, p)); }
    static void setPercent(int p) { percent = clamp(p); }

    /** Skaliert alle Komponenten-Fonts ab der Wurzel (Menues inklusive). */
    static void apply(Component root) {
        if (root == null) return;
        scaleFont(root);
        if (root instanceof JFrame f) { apply(f.getRootPane()); return; }
        if (root instanceof JDialog d) { apply(d.getRootPane()); return; }
        if (root instanceof JWindow w) { apply(w.getRootPane()); return; }
        if (root instanceof JRootPane rp) {
            apply(rp.getMenuBar());
            apply(rp.getLayeredPane());
            return;
        }
        if (root instanceof JMenuBar bar) {
            for (int i = 0; i < bar.getMenuCount(); i++) apply(bar.getMenu(i));
            return;
        }
        if (root instanceof JMenu menu) {
            for (Component c : menu.getMenuComponents()) apply(c);
            return;
        }
        if (root instanceof Container cont) {
            for (Component c : cont.getComponents()) apply(c);
        }
    }

    private static void scaleFont(Component c) {
        Font base;
        if (c instanceof JComponent jc) {
            base = (Font) jc.getClientProperty(BASE_KEY);
            if (base == null) {
                base = c.getFont();
                if (base != null) jc.putClientProperty(BASE_KEY, base);
            }
        } else {
            base = c.getFont();
        }
        if (base != null) {
            c.setFont(base.deriveFont(base.getSize2D() * factor()));
        }
    }

    /** Skaliert UI-Default-Fonts fuer neu erzeugte Dialoge (nicht kumulativ). */
    static void applyDefaults() {
        UIDefaults d = UIManager.getDefaults();
        for (Object key : new ArrayList<>(d.keySet())) {
            Object v = UIManager.get(key);
            if (v instanceof FontUIResource fur) {
                float base = defaultBaseSizes.computeIfAbsent(key, k -> fur.getSize2D());
                d.put(key, new FontUIResource(fur.deriveFont(base * factor())));
            }
        }
    }
}
