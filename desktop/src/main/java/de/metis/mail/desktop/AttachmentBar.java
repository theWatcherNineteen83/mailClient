package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import de.metis.mail.security.AttachmentPolicy;

import javax.swing.*;
import java.awt.*;
import java.sql.SQLException;
import java.util.function.Consumer;

/**
 * R-017 (Review C8): Anhang-Leiste unter dem Leser, aus MailFrame extrahiert.
 * Oeffnen = temporaer speichern und starten; Speichern = Datei-Dialog.
 *
 * <p>R-009: Daten lesen + Policy im Hintergrund, Dialog/Entscheidung auf dem EDT,
 * Temp-Datei erst NACH Freigabe. Vorschlagsnamen sind entschaerft (AttachmentNames).
 *
 * <p>R-016/D5: Das Panel wird bei jedem Layoutwechsel geleert (kein Stapeln von
 * Komponenten/Listenern); der Doppelklick-Listener wird genau einmal registriert.
 */
public final class AttachmentBar {

    private final MailStore store;
    private final Component dialogParent;
    private final Consumer<String> status;
    /** R-009: ausgehende Anhang-Policy auch fuer eingehende Oeffnen/Speichern-Aktionen. */
    private final AttachmentPolicy policy = AttachmentPolicy.createDefault();
    private final DefaultListModel<MailStore.StoredAttachment> model = new DefaultListModel<>();
    private final JList<MailStore.StoredAttachment> list = new JList<>(model);
    private final JPanel panel = new JPanel(new BorderLayout());
    private final JLabel label = new JLabel();

    public AttachmentBar(MailStore store, Component dialogParent, Consumer<String> status) {
        this.store = store;
        this.dialogParent = dialogParent;
        this.status = status;
        // R-016/D5: Doppelklick-Listener nur einmal (nicht je Layoutwechsel).
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
    }

    /**
     * Baut die Leiste um den Leser frisch auf und liefert den fertigen Host
     * (Leser + Anhang-Leiste) fuer das Layout zurueck.
     */
    public JPanel wrap(JScrollPane readerScroll) {
        // R-016/D5: Panel bei jedem Layoutwechsel leeren — frueher stapelten sich
        // Komponenten und Listener, ein Doppelklick oeffnete Anhaenge mehrfach.
        panel.removeAll();
        label.setFont(label.getFont().deriveFont(Font.BOLD, 11f));
        label.setBorder(BorderFactory.createEmptyBorder(3, 8, 3, 8));
        list.setVisibleRowCount(3);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object value,
                    int index, boolean selected, boolean focused) {
                super.getListCellRendererComponent(l, value, index, selected, focused);
                if (value instanceof MailStore.StoredAttachment a) {
                    setText(a.fileName() + "  (" + Sizes.human(a.size()) + ")");
                    setToolTipText(a.mimeType() + (a.onDisk() ? "" : " · nur Metadaten"));
                }
                return this;
            }
        });
        JButton openBtn = new JButton(I18n.tr("attach.open"));
        JButton saveBtn = new JButton(I18n.tr("attach.save"));
        openBtn.addActionListener(e -> openSelected());
        saveBtn.addActionListener(e -> saveSelected());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        buttons.add(openBtn);
        buttons.add(saveBtn);

        panel.add(label, BorderLayout.NORTH);
        panel.add(new JScrollPane(list), BorderLayout.CENTER);
        panel.add(buttons, BorderLayout.SOUTH);
        panel.setVisible(false);

        JPanel right = new JPanel(new BorderLayout());
        right.add(readerScroll, BorderLayout.CENTER);
        right.add(panel, BorderLayout.SOUTH);
        return right;
    }

    /** Anhaenge der gewaehlten Mail laden (nur Metadaten aus der DB, kein Datei-IO auf der EDT). */
    public void load(StoredMessage m) {
        model.clear();
        try {
            for (MailStore.StoredAttachment a : store.listAttachments(m.id())) {
                model.addElement(a);
            }
        } catch (SQLException e) {
            // Anhaenge sind optional: Fehler nicht in die UI durchreichen
        }
        int n = model.getSize();
        label.setText(n == 0 ? "" : " " + I18n.tr("attach.count", n) + " ");
        panel.setVisible(n > 0);
    }

    private MailStore.StoredAttachment selectedAttachment() {
        return list.getSelectedValue();
    }

    private void openSelected() {
        MailStore.StoredAttachment a = selectedAttachment();
        if (a == null) { status.accept(I18n.tr("attach.noselection")); return; }
        // R-009: Daten lesen + Policy im Hintergrund, Dialog/Entscheidung auf dem EDT,
        // Temp-Datei erst NACH Freigabe schreiben.
        new SwingWorker<AttachmentData, Void>() {
            @Override protected AttachmentData doInBackground() throws Exception {
                return readAndCheck(a);
            }
            @Override protected void done() {
                try {
                    AttachmentData d = get();
                    if (d == null) { status.accept(I18n.tr("attach.nodesk")); return; }
                    if (!attachmentAllowed(d)) return;
                    new SwingWorker<java.nio.file.Path, Void>() {
                        @Override protected java.nio.file.Path doInBackground() throws Exception {
                            return writeTempAttachment(a, d.data());
                        }
                        @Override protected void done() {
                            try {
                                java.nio.file.Path file = get();
                                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                                    Desktop.getDesktop().open(file.toFile());
                                    status.accept(I18n.tr("attach.opened", a.fileName()));
                                } else {
                                    status.accept(I18n.tr("attach.noopen"));
                                }
                            } catch (Exception e) {
                                status.accept(I18n.tr("attach.err", e.getMessage()));
                            }
                        }
                    }.execute();
                } catch (Exception e) {
                    status.accept(I18n.tr("attach.err", e.getMessage()));
                }
            }
        }.execute();
    }

    private void saveSelected() {
        MailStore.StoredAttachment a = selectedAttachment();
        if (a == null) { status.accept(I18n.tr("attach.noselection")); return; }
        JFileChooser fc = new JFileChooser();
        // R-009: Vorschlagsname entschaerft (kein Pfad/Traversierung aus der Mail).
        fc.setSelectedFile(new java.io.File(AttachmentNames.sanitize(a.fileName())));
        if (fc.showSaveDialog(dialogParent) != JFileChooser.APPROVE_OPTION) return;
        java.io.File target = fc.getSelectedFile();
        new SwingWorker<AttachmentData, Void>() {
            @Override protected AttachmentData doInBackground() throws Exception {
                return readAndCheck(a);
            }
            @Override protected void done() {
                try {
                    AttachmentData d = get();
                    if (d == null) { status.accept(I18n.tr("attach.nodesk")); return; }
                    if (!attachmentAllowed(d)) return;
                    new SwingWorker<Void, Void>() {
                        @Override protected Void doInBackground() throws Exception {
                            java.nio.file.Files.write(target.toPath(), d.data());
                            return null;
                        }
                        @Override protected void done() {
                            try {
                                get();
                                status.accept(I18n.tr("attach.saved", target.getAbsolutePath()));
                            } catch (Exception e) {
                                status.accept(I18n.tr("attach.err", e.getMessage()));
                            }
                        }
                    }.execute();
                } catch (Exception e) {
                    status.accept(I18n.tr("attach.err", e.getMessage()));
                }
            }
        }.execute();
    }

    /** R-009: Anhang-Daten + Policy-Urteil (im Hintergrund berechnet). */
    private record AttachmentData(byte[] data, AttachmentPolicy.Result result) { }

    private AttachmentData readAndCheck(MailStore.StoredAttachment a) throws Exception {
        byte[] data = store.readAttachment(a);
        if (data == null) return null;
        return new AttachmentData(data, policy.checkAttachment(a.fileName(), data));
    }

    /** R-009: GESPERRT = harter Stopp, VERDAECHTIG = Warn-Dialog mit Entscheidung. EDT! */
    private boolean attachmentAllowed(AttachmentData d) {
        if (d.result().isBlocked()) {
            JOptionPane.showMessageDialog(dialogParent,
                    I18n.tr("attach.blocked.text", d.result().reason()),
                    I18n.tr("attach.blocked.title"), JOptionPane.WARNING_MESSAGE);
            return false;
        }
        if (d.result().isSuspicious()) {
            int choice = JOptionPane.showConfirmDialog(dialogParent,
                    I18n.tr("attach.suspicious.text", d.result().reason()),
                    I18n.tr("attach.suspicious.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            return choice == JOptionPane.YES_OPTION;
        }
        return true;
    }

    /** Anhang in ein Temp-Verzeichnis schreiben (fuer Desktop.open); Name entschaerft (R-009). */
    private java.nio.file.Path writeTempAttachment(MailStore.StoredAttachment a, byte[] data) throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("mailclient-att-");
        java.nio.file.Path file = dir.resolve(AttachmentNames.sanitize(a.fileName()));
        java.nio.file.Files.write(file, data);
        return file;
    }

    /** Nur fuer Tests: das Anhang-Panel. */
    JPanel panel() {
        return panel;
    }

    /** Nur fuer Tests: Anzahl geladener Anhaenge. */
    int count() {
        return model.getSize();
    }
}
