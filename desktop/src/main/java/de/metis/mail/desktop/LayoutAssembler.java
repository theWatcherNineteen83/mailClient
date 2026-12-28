package de.metis.mail.desktop;

import javax.swing.*;
import java.awt.*;

/**
 * R-017 (Review C8): Platzierung der Komponenten je LayoutPreset, aus MailFrame
 * extrahiert und headless testbar. Reine Struktur — dieselbe Anordnung wie zuvor.
 *
 * <p>M4-022 (28.12.2026): nur noch DEFAULT (3 Spalten: Ordner | Liste über Leser)
 * und COMPACT (ehem. Foxmail: Ordner | Liste mit Textvorschau | Leser rechts).
 * Komponenten werden je Layout nur neu angeordnet, nie neu erfunden.
 * R-008: Jedes Layout enthaelt den Lesebereich (readerHost).
 */
public final class LayoutAssembler {

    /** Die beiden Splitpanes des Layouts. */
    public record Splits(JSplitPane a, JSplitPane b) { }

    private LayoutAssembler() { }

    /** Ordnet Ordnerliste, Mail-Liste und Leser im centerPanel an; liefert die Splits zurueck. */
    public static Splits assemble(JPanel centerPanel, LayoutPreset layout,
                                  JScrollPane foldersScroll, JScrollPane tableScroll,
                                  JPanel readerHost, JLabel accountHeader,
                                  JTextField quickFilter, String folderTitle) {
        JSplitPane lastSplitA = null;
        JSplitPane lastSplitB = null;

        switch (layout) {
            case DEFAULT -> {
                JSplitPane inner = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, readerHost);
                inner.setResizeWeight(0.45);
                lastSplitA = inner;
                JSplitPane outer = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, foldersScroll, inner);
                outer.setResizeWeight(0.18);
                lastSplitB = outer;
                centerPanel.add(outer, BorderLayout.CENTER);
            }
            case COMPACT -> {
                // Kompakt-Vorbild: drei Spalten — Konto/Ordner | Liste mit Textvorschau | Lesebereich rechts
                foldersScroll.setPreferredSize(new Dimension(210, 100));
                foldersScroll.getViewport().setBackground(Theme.listBg());
                JPanel leftCol = new JPanel(new BorderLayout());
                leftCol.setBackground(Theme.listBg());
                leftCol.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.border()));
                leftCol.add(accountHeader, BorderLayout.NORTH);
                leftCol.add(foldersScroll, BorderLayout.CENTER);
                JPanel headBar = new JPanel(new BorderLayout());
                headBar.setBackground(Theme.header());
                headBar.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                JLabel title = new JLabel(folderTitle == null ? "" : folderTitle);
                title.setFont(title.getFont().deriveFont(Font.BOLD, 13f));
                title.setForeground(Theme.text());
                headBar.add(title, BorderLayout.WEST);
                JLabel unreadHint = new JLabel(I18n.tr("compact.hint"));
                unreadHint.setForeground(Theme.textSoft());
                headBar.add(unreadHint, BorderLayout.EAST);
                JPanel listCol = new JPanel(new BorderLayout());
                listCol.add(headBar, BorderLayout.NORTH);
                listCol.add(tableScroll, BorderLayout.CENTER);
                JSplitPane inner = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCol, readerHost);
                inner.setResizeWeight(0.48);
                inner.setDividerSize(6);
                lastSplitA = inner;
                JSplitPane outer = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftCol, inner);
                outer.setResizeWeight(0.17);
                outer.setDividerSize(0);
                lastSplitB = outer;
                centerPanel.add(outer, BorderLayout.CENTER);
            }
        }
        if (lastSplitA != null) lastSplitA.setDividerLocation(0.45);
        if (lastSplitB != null) lastSplitB.setDividerLocation(0.18);
        final JSplitPane splitA = lastSplitA;
        final JSplitPane splitB = lastSplitB;
        SwingUtilities.invokeLater(() -> {
            if (splitA != null) splitA.setDividerLocation(0.45);
            if (splitB != null) splitB.setDividerLocation(200);
        });
        return new Splits(lastSplitA, lastSplitB);
    }
}
