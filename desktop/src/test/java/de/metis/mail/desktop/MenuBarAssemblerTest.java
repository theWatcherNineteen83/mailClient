package de.metis.mail.desktop;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R-017 (Review C8): Der Menue-Aufbau liegt in MenuBarAssembler — dieselben Menues,
 * Texte und Aktionen wie zuvor in MailFrame, headless testbar.
 */
class MenuBarAssemblerTest {

    @BeforeEach
    void language() {
        I18n.setLanguage("de");
    }

    private static MenuBarAssembler.Actions noop() {
        Runnable r = () -> { };
        return new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, s -> { }, s -> { }, s -> { }, s -> { }, b -> { });
    }

    private static List<JMenuItem> items(MenuElement root) {
        List<JMenuItem> out = new ArrayList<>();
        for (MenuElement e : root.getSubElements()) {
            if (e instanceof JMenuItem mi) out.add(mi);
            out.addAll(items(e));
        }
        return out;
    }

    private static JMenuItem find(JMenuBar mb, String text) {
        return items(mb).stream()
                .filter(i -> text.equals(i.getText()))
                .findFirst().orElseThrow(() -> new AssertionError("Menueeintrag fehlt: " + text));
    }

    @Test
    void allFourMenusExist() {
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, noop());
        // 4 Menues + Schriftgroessen-Bedienung (Glue + Panel) — Menüs bleiben die ersten vier.
        assertTrue(mb.getMenuCount() >= 4);
        assertEquals(I18n.tr("menu.file"), mb.getMenu(0).getText());
        assertEquals(I18n.tr("menu.edit"), mb.getMenu(1).getText());
        assertEquals(I18n.tr("menu.view"), mb.getMenu(2).getText());
        assertEquals(I18n.tr("menu.help"), mb.getMenu(3).getText());
    }

    @Test
    void fileNewFiresAction() {
        AtomicInteger fired = new AtomicInteger();
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(
                fired::incrementAndGet, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, s -> { }, s -> { }, s -> { }, s -> { }, b -> { });
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, a);
        find(mb, I18n.tr("menu.file.new")).doClick();
        assertEquals(1, fired.get());
    }

    private static List<String> itemTexts(JMenu menu) {
        List<String> out = new ArrayList<>();
        for (Component c : menu.getMenuComponents()) {
            if (c instanceof JMenuItem mi) out.add(mi.getText());
        }
        return out;
    }

    private static JMenu submenu(JMenu parent, String text) {
        for (Component c : parent.getMenuComponents()) {
            if (c instanceof JMenu m && text.equals(m.getText())) return m;
        }
        return null;
    }

    @Test
    void fileMenuHasRequestedOrderAndSubmenus() {
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, noop());
        JMenu file = mb.getMenu(0);
        assertEquals(List.of(
                I18n.tr("menu.file.new"),
                I18n.tr("menu.file.sync"),
                I18n.tr("menu.file.account"),
                I18n.tr("menu.file.virus"),
                I18n.tr("menu.file.datadir"),
                I18n.tr("menu.file.quit")), itemTexts(file));
        assertEquals("Mails abrufen", I18n.tr("menu.file.sync"));

        JMenu account = submenu(file, I18n.tr("menu.file.account"));
        assertNotNull(account, "E-Mail-Konto-Untermenue fehlt");
        assertEquals(List.of(
                I18n.tr("menu.file.addaccount"), I18n.tr("menu.file.editaccount"),
                I18n.tr("menu.file.deleteaccount"), I18n.tr("menu.file.importmbox"),
                I18n.tr("menu.file.exportmbox")), itemTexts(account));

        JMenu virus = submenu(file, I18n.tr("menu.file.virus"));
        assertNotNull(virus, "Virenscanner-Untermenue fehlt");
        assertEquals(List.of(
                I18n.tr("menu.file.clamav"), I18n.tr("menu.file.clamav.server"),
                I18n.tr("menu.file.clamav.install"), I18n.tr("menu.file.scanall")), itemTexts(virus));
    }

    @Test
    void helpMenuContainsDocumentationAndClamavGuide() {
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, noop());
        JMenu help = mb.getMenu(3);
        List<String> texts = itemTexts(help);
        assertEquals(List.of(
                I18n.tr("menu.help.docs"), I18n.tr("menu.help.clamav"),
                I18n.tr("menu.help.update"), I18n.tr("menu.help.about")), texts);
    }

    @Test
    void layoutRadioReflectsCurrentPreset() {
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.COMPACT, "auto", "integrated", false, noop());
        JMenuItem tb = find(mb, I18n.tr(LayoutPreset.COMPACT.i18nKey()));
        JMenuItem def = find(mb, I18n.tr(LayoutPreset.DEFAULT.i18nKey()));
        assertInstanceOf(JRadioButtonMenuItem.class, tb);
        assertTrue(((JRadioButtonMenuItem) tb).isSelected());
        assertFalse(((JRadioButtonMenuItem) def).isSelected());
    }

    @Test
    void layoutClickReportsPreset() {
        AtomicReference<LayoutPreset> got = new AtomicReference<>();
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                got::set, s -> { }, s -> { }, s -> { }, s -> { }, b -> { });
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, a);
        find(mb, I18n.tr(LayoutPreset.COMPACT.i18nKey())).doClick();
        assertEquals(LayoutPreset.COMPACT, got.get());
    }

    @Test
    void threadsCheckboxReportsNewState() {
        AtomicReference<Boolean> got = new AtomicReference<>();
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, s -> { }, s -> { }, s -> { }, s -> { }, got::set);
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, a);
        JMenuItem thr = find(mb, I18n.tr("menu.view.threads"));
        assertInstanceOf(JCheckBoxMenuItem.class, thr);
        assertFalse(((JCheckBoxMenuItem) thr).isSelected());
        thr.doClick();
        assertEquals(Boolean.TRUE, got.get());
    }

    @Test
    void languageClickReportsCode() {
        AtomicReference<String> got = new AtomicReference<>();
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, got::set, s -> { }, s -> { }, s -> { }, b -> { });
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, a);
        find(mb, "English").doClick();
        assertEquals("en", got.get());
    }

    /** F-mbox: Import-Eintrag im Datei-Menue verdrahtet. */
    @Test
    void importMboxItemFiresAction() {
        AtomicInteger fired = new AtomicInteger();
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, s -> { }, s -> { }, s -> { }, s -> { }, b -> { },
                fired::incrementAndGet, r, b -> { });
        JMenuBar mb = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, false, a);
        find(mb, I18n.tr("menu.file.importmbox")).doClick();
        assertEquals(1, fired.get());
    }

    /** F-ClamAV: Checkbox spiegelt den Zustand und meldet Umschalten. */
    @Test
    void clamavCheckboxReflectsStateAndReportsToggle() {
        AtomicReference<Boolean> got = new AtomicReference<>();
        Runnable r = () -> { };
        MenuBarAssembler.Actions a = new MenuBarAssembler.Actions(r, r, r, r, r, r, r, r, r, r, r, r, r, r, r, r,
                p -> { }, s -> { }, s -> { }, s -> { }, s -> { }, b -> { },
                r, r, got::set);
        JMenuBar on = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, true, a);
        JMenuItem clam = find(on, I18n.tr("menu.file.clamav"));
        assertInstanceOf(JCheckBoxMenuItem.class, clam);
        assertTrue(((JCheckBoxMenuItem) clam).isSelected());
        clam.doClick();
        assertEquals(Boolean.FALSE, got.get());

        JMenuBar off = MenuBarAssembler.assemble(LayoutPreset.DEFAULT, "auto", "integrated", false, false, a);
        assertFalse(((JCheckBoxMenuItem) find(off, I18n.tr("menu.file.clamav"))).isSelected());
        // Server-Eintrag existiert und ist verdrahtet (kein Crash beim Klick).
        find(off, I18n.tr("menu.file.clamav.server")).doClick();
    }
}
