package de.metis.mail.desktop;

import javax.swing.*;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * R-017 (Review C8): Menue-Aufbau, aus MailFrame extrahiert und headless testbar.
 * Reine Struktur — dieselben Menues, I18n-Texte und Aktionen wie zuvor in MailFrame.
 */
public final class MenuBarAssembler {

    /** Aktionen des Menues (von MailFrame verdrahtet). */
    public record Actions(Runnable newMail, Runnable addAccount, Runnable editAccount,
                          Runnable deleteAccount, Runnable sync, Runnable dataDir, Runnable quit,
                          Runnable reply, Runnable forward, Runnable read, Runnable delete,
                          Runnable restore, Runnable emptyTrash,
                          Runnable openBrowser, Runnable loadImages, Runnable about,
                          Consumer<LayoutPreset> layout, Consumer<String> language,
                          Consumer<String> theme, Consumer<String> look,
                          Consumer<String> preview, Consumer<Boolean> threads,
                          Runnable importMbox, Runnable clamavServer, Consumer<Boolean> clamavEnabled,
                          Runnable updateCheck, Runnable scanAllVirus, IntConsumer fontSize,
                          Runnable exportMbox, Runnable clamavInstallHelp, Runnable documentation) {
        /** Kompatibilitaet: Aufrufer ohne mbox-Import/ClamAV (bestehende Tests). */
        public Actions(Runnable newMail, Runnable addAccount, Runnable editAccount,
                       Runnable deleteAccount, Runnable sync, Runnable dataDir, Runnable quit,
                       Runnable reply, Runnable forward, Runnable read, Runnable delete,
                       Runnable restore, Runnable emptyTrash,
                       Runnable openBrowser, Runnable loadImages, Runnable about,
                       Consumer<LayoutPreset> layout, Consumer<String> language,
                       Consumer<String> theme, Consumer<String> look,
                       Consumer<String> preview, Consumer<Boolean> threads) {
            this(newMail, addAccount, editAccount, deleteAccount, sync, dataDir, quit,
                    reply, forward, read, delete, restore, emptyTrash,
                    openBrowser, loadImages, about, layout, language, theme, look, preview, threads,
                    () -> { }, () -> { }, b -> { }, () -> { }, () -> { }, d -> { },
                    () -> { }, () -> { }, () -> { });
        }

        /** Kompatibilitaet: Aufrufer ohne Update-Pruefung. */
        public Actions(Runnable newMail, Runnable addAccount, Runnable editAccount,
                       Runnable deleteAccount, Runnable sync, Runnable dataDir, Runnable quit,
                       Runnable reply, Runnable forward, Runnable read, Runnable delete,
                       Runnable restore, Runnable emptyTrash,
                       Runnable openBrowser, Runnable loadImages, Runnable about,
                       Consumer<LayoutPreset> layout, Consumer<String> language,
                       Consumer<String> theme, Consumer<String> look,
                       Consumer<String> preview, Consumer<Boolean> threads,
                       Runnable importMbox, Runnable clamavServer, Consumer<Boolean> clamavEnabled) {
            this(newMail, addAccount, editAccount, deleteAccount, sync, dataDir, quit,
                    reply, forward, read, delete, restore, emptyTrash,
                    openBrowser, loadImages, about, layout, language, theme, look, preview, threads,
                    importMbox, clamavServer, clamavEnabled, () -> { }, () -> { }, d -> { },
                    () -> { }, () -> { }, () -> { });
        }
    }

    private MenuBarAssembler() { }

    /** Kompatibilitaet: Aufrufer ohne ClamAV-Status (bestehende Tests). */
    public static JMenuBar assemble(LayoutPreset current, String lookKey, String previewMode,
                                    boolean groupedThreads, Actions a) {
        return assemble(current, lookKey, previewMode, groupedThreads, false, a);
    }

    /** Baut die Menueleiste frisch auf (Sprach-/Theme-/Layoutwechsel rufen neu auf). */
    public static JMenuBar assemble(LayoutPreset current, String lookKey, String previewMode,
                                    boolean groupedThreads, boolean clamavOn, Actions a) {
        JMenuBar mb = new JMenuBar();

        JMenu file = mb.add(new JMenu(I18n.tr("menu.file")));
        // M4-026: Datei-Menue neu sortiert (Georg 28.12.2026).
        file.add(item(I18n.tr("menu.file.new"), a.newMail()));
        file.add(item(I18n.tr("menu.file.sync"), a.sync()));
        file.addSeparator();

        JMenu account = new JMenu(I18n.tr("menu.file.account"));
        account.add(item(I18n.tr("menu.file.addaccount"), a.addAccount()));
        account.add(item(I18n.tr("menu.file.editaccount"), a.editAccount()));
        account.add(item(I18n.tr("menu.file.deleteaccount"), a.deleteAccount()));
        account.addSeparator();
        account.add(item(I18n.tr("menu.file.importmbox"), a.importMbox()));
        account.add(item(I18n.tr("menu.file.exportmbox"), a.exportMbox()));
        file.add(account);

        JMenu virus = new JMenu(I18n.tr("menu.file.virus"));
        JCheckBoxMenuItem clam = new JCheckBoxMenuItem(I18n.tr("menu.file.clamav"), clamavOn);
        clam.addActionListener(e -> a.clamavEnabled().accept(clam.isSelected()));
        virus.add(clam);
        virus.add(item(I18n.tr("menu.file.clamav.server"), a.clamavServer()));
        virus.add(item(I18n.tr("menu.file.clamav.install"), a.clamavInstallHelp()));
        virus.add(item(I18n.tr("menu.file.scanall"), a.scanAllVirus()));
        file.add(virus);

        file.addSeparator();
        file.add(item(I18n.tr("menu.file.datadir"), a.dataDir()));
        file.addSeparator();
        file.add(item(I18n.tr("menu.file.quit"), a.quit()));

        JMenu edit = mb.add(new JMenu(I18n.tr("menu.edit")));
        edit.add(item(I18n.tr("menu.edit.reply"), a.reply()));
        edit.add(item(I18n.tr("menu.edit.forward"), a.forward()));
        edit.addSeparator();
        edit.add(item(I18n.tr("menu.edit.read"), a.read()));
        edit.add(item(I18n.tr("menu.edit.delete"), a.delete()));
        edit.add(item(I18n.tr("menu.edit.restore"), a.restore()));
        edit.add(item(I18n.tr("menu.edit.emptytrash"), a.emptyTrash()));

        JMenu view = mb.add(new JMenu(I18n.tr("menu.view")));
        JMenu layouts = new JMenu(I18n.tr("menu.view.layout"));
        view.add(layouts);
        ButtonGroup lg = new ButtonGroup();
        for (LayoutPreset p : LayoutPreset.values()) {
            JRadioButtonMenuItem m = new JRadioButtonMenuItem(I18n.tr(p.i18nKey()), p == current);
            m.addActionListener(e -> a.layout().accept(p));
            lg.add(m);
            layouts.add(m);
        }
        JMenu langs = new JMenu(I18n.tr("menu.view.language"));
        view.add(langs);
        ButtonGroup langGroup = new ButtonGroup();
        for (String code : new String[]{"de", "en"}) {
            JRadioButtonMenuItem m = new JRadioButtonMenuItem(
                    "de".equals(code) ? "Deutsch" : "English", code.equals(I18n.language()));
            m.addActionListener(e -> a.language().accept(code));
            langGroup.add(m);
            langs.add(m);
        }
        JMenu themes = new JMenu(I18n.tr("menu.view.theme"));
        view.add(themes);
        ButtonGroup themeGroup = new ButtonGroup();
        for (String key : new String[]{Theme.LIGHT, Theme.DARK, Theme.AUTO}) {
            JRadioButtonMenuItem m = new JRadioButtonMenuItem(I18n.tr("theme." + key), key.equals(Theme.mode()));
            m.addActionListener(e -> a.theme().accept(key));
            themeGroup.add(m);
            themes.add(m);
        }
        JMenu looks = new JMenu(I18n.tr("menu.view.look"));
        view.add(looks);
        ButtonGroup lookGroup = new ButtonGroup();
        for (String key : new String[]{"auto", "gtk", "windows", "nimbus", "metal"}) {
            if (!LookFeel.isAvailable(key)) continue;
            JRadioButtonMenuItem m = new JRadioButtonMenuItem(I18n.tr("look." + key), key.equals(lookKey));
            m.addActionListener(e -> a.look().accept(key));
            lookGroup.add(m);
            looks.add(m);
        }
        JMenu previews = new JMenu(I18n.tr("menu.view.preview"));
        view.add(previews);
        ButtonGroup previewGroup = new ButtonGroup();
        for (String key : new String[]{"integrated", "browser"}) {
            JRadioButtonMenuItem m = new JRadioButtonMenuItem(I18n.tr("preview." + key), key.equals(previewMode));
            m.addActionListener(e -> a.preview().accept(key));
            previewGroup.add(m);
            previews.add(m);
        }
        view.add(item(I18n.tr("menu.view.openbrowser"), a.openBrowser()));
        view.add(item(I18n.tr("menu.view.loadimages"), a.loadImages()));
        view.addSeparator();
        JCheckBoxMenuItem thr = new JCheckBoxMenuItem(I18n.tr("menu.view.threads"), groupedThreads);
        thr.addActionListener(e -> a.threads().accept(thr.isSelected()));
        view.add(thr);

        JMenu help = mb.add(new JMenu(I18n.tr("menu.help")));
        // M4-025: Dokumentation + ClamAV-Anleitung, dann Update + Ueber.
        help.add(item(I18n.tr("menu.help.docs"), a.documentation()));
        help.add(item(I18n.tr("menu.help.clamav"), a.clamavInstallHelp()));
        help.addSeparator();
        help.add(item(I18n.tr("menu.help.update"), a.updateCheck()));
        help.add(item(I18n.tr("menu.help.about"), a.about()));

        // M4-019: Schriftgroessen-Feld oben in der Leiste neben Hilfe (─ / 100 % / +).
        mb.add(Box.createHorizontalGlue());
        JPanel fontPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
        fontPanel.setOpaque(false);
        Font base = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        JButton minus = new JButton("\u2212");
        minus.setFont(base);
        minus.setToolTipText(I18n.tr("font.minus.tip"));
        minus.setMargin(new java.awt.Insets(1, 7, 1, 7));
        minus.setFocusable(false);
        minus.addActionListener(e -> a.fontSize().accept(-UiFontScale.STEP));
        JLabel size = new JLabel(UiFontScale.percent() + " %", SwingConstants.CENTER);
        size.setFont(base);
        size.setPreferredSize(new Dimension(48, 20));
        JButton plus = new JButton("+");
        plus.setFont(base);
        plus.setToolTipText(I18n.tr("font.plus.tip"));
        plus.setMargin(new java.awt.Insets(1, 7, 1, 7));
        plus.setFocusable(false);
        plus.addActionListener(e -> a.fontSize().accept(UiFontScale.STEP));
        fontPanel.add(minus);
        fontPanel.add(size);
        fontPanel.add(plus);
        UiFontScale.apply(fontPanel);
        mb.add(fontPanel);
        return mb;
    }

    private static JMenuItem item(String text, Runnable action) {
        JMenuItem m = new JMenuItem(text);
        m.addActionListener(e -> action.run());
        return m;
    }
}
