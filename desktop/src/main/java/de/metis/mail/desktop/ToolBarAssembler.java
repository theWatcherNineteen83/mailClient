package de.metis.mail.desktop;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionListener;

/**
 * R-005/R-008 (Review A5/A8): Toolbar-Aufbau, extrahiert aus MailFrame und
 * headless testbar.
 *
 * <p>A5: Der Konto-Umschalter-Listener wird EINMAL angehaengt ({@link #wireAccountBox}).
 * Der fruehere Guard {@code getItemListeners().length == 0} war nie wahr, weil das
 * Swing-UI (BasicComboPopup$Handler) immer schon einen ItemListener registriert —
 * der ActionListener wurde deshalb nie angehaengt und der Umschalter reagierte nicht.
 *
 * <p>A8: Das Suchfeld ist in ALLEN Layouts Teil der Toolbar (frueher nur Outlook/Gmail).
 */
public final class ToolBarAssembler {

    /** Aktionen der Toolbar (von MailFrame verdrahtet). */
    public record Actions(Runnable newMail, Runnable reply, Runnable forward,
                          Runnable read, Runnable delete,
                          Runnable prevPage, Runnable nextPage) { }

    /** Paging-Buttons zur Aktivierung/Deaktivierung durch die Seitensteuerung. */
    public record PagingButtons(JButton prev, JButton next) { }

    private ToolBarAssembler() { }

    /** Marker-Typ, damit die Verdrahtung idempotent bleibt (mehrfache Aufrufe sicher). */
    private static final class AccountSwitchListener implements ActionListener {
        private final Runnable onSelected;
        AccountSwitchListener(Runnable onSelected) { this.onSelected = onSelected; }
        @Override public void actionPerformed(java.awt.event.ActionEvent e) { onSelected.run(); }
    }

    /** Haengt den Auswahl-Listener genau einmal an (A5). */
    public static void wireAccountBox(JComboBox<String> box, Runnable onSelected) {
        for (ActionListener l : box.getListeners(ActionListener.class)) {
            if (l instanceof AccountSwitchListener) return;
        }
        box.addActionListener(new AccountSwitchListener(onSelected));
    }

    /** Baut die Toolbar frisch auf; das Suchfeld ist in jedem Layout enthalten (A8). */
    public static PagingButtons assemble(JToolBar toolBar, JComboBox<String> accountBox,
                                         JTextField searchField, LayoutPreset layout, Actions a) {
        toolBar.setFloatable(false);
        toolBar.removeAll();
        accountBox.setToolTipText(I18n.tr("account.switch"));
        accountBox.setPreferredSize(new Dimension(200, 28));
        accountBox.setMaximumSize(new Dimension(220, 28));
        toolBar.add(accountBox);
        toolBar.addSeparator();
        JButton newBtn = new JButton(I18n.tr("toolbar.new"));
        JButton replyBtn = new JButton(I18n.tr("toolbar.reply"));
        JButton fwdBtn = new JButton(I18n.tr("toolbar.forward"));
        JButton readBtn = new JButton(I18n.tr("toolbar.read"));
        JButton delBtn = new JButton(I18n.tr("toolbar.delete"));
        newBtn.addActionListener(e -> a.newMail().run());
        replyBtn.addActionListener(e -> a.reply().run());
        fwdBtn.addActionListener(e -> a.forward().run());
        readBtn.addActionListener(e -> a.read().run());
        delBtn.addActionListener(e -> a.delete().run());
        for (JButton b : new JButton[]{newBtn, replyBtn, fwdBtn, readBtn, delBtn}) {
            b.setFocusable(false);
            toolBar.add(b);
        }
        JButton prev = new JButton(I18n.tr("paging.prev"));
        JButton next = new JButton(I18n.tr("paging.next"));
        prev.setToolTipText(I18n.tr("paging.prev.tip"));
        next.setToolTipText(I18n.tr("paging.next.tip"));
        prev.addActionListener(e -> a.prevPage().run());
        next.addActionListener(e -> a.nextPage().run());
        for (JButton b : new JButton[]{prev, next}) {
            b.setFocusable(false);
            toolBar.add(b);
        }
        toolBar.add(Box.createHorizontalGlue());
        // R-008: Suchfeld in ALLEN Layouts (frueher nur OUTLOOK/GMAIL).
        searchField.setPreferredSize(new Dimension(280, 28));
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xC8D2DC)),
                BorderFactory.createEmptyBorder(2, 4, 2, 4)));
        toolBar.add(searchField);
        toolBar.revalidate();
        return new PagingButtons(prev, next);
    }
}
