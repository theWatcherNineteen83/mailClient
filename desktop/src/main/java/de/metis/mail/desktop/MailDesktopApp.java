package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.security.KeyringFileProtector;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Einstiegspunkt der Desktop-Shell (M4).
 * Datenhaltung: SQLite unter ~/MailClient-Daten; Demo-Bestand wird beim
 * ersten Start befüllt, bis der echte IMAP/POP3-Sync (M1/M3) angebunden wird.
 */
public final class MailDesktopApp {

    public static void main(String[] args) throws Exception {
        waitForOldInstance();
        Path dataDir = AppPaths.resolveDataDir();
        Files.createDirectories(dataDir);
        // M4-018: alte Update-JARs aufraeumen (laufendes JAR bleibt unangetastet).
        UpdateInstaller.cleanupOldJars();
        System.out.println("[MailClient] Datenordner: " + dataDir.toAbsolutePath());
        String jdbc = "jdbc:sqlite:" + dataDir.resolve("mail.sqlite");

        UiSettings settings = new UiSettings(jdbc);
        try {
            LookFeel.apply(System.getProperty("mailclient.laf", settings.get("ui.laf", "auto")));
        } catch (Exception fallback) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
        }
        String lang = System.getProperty("mailclient.lang", settings.get("ui.language", "de"));
        I18n.setLanguage(lang);
        // M4-019: globale Schriftgroesse aus den Einstellungen (Default 100 %).
        try {
            UiFontScale.setPercent(Integer.parseInt(settings.get("ui.fontScale", "100")));
        } catch (NumberFormatException ignored) {
            UiFontScale.setPercent(100);
        }

        LayoutPreset preset = LayoutPreset.fromString(
                System.getProperty("mailclient.layout", settings.get("ui.layout", "DEFAULT")));

        MailStore store = new MailStore(jdbc, dataDir.resolve("attachments"));
        // M4-003: Konto-Passwoerter verschluesselt ablegen (Keyring-Datei neben der DB, Rechte 0600)
        store.setSecretProtector(new KeyringFileProtector(dataDir.resolve("keyring.key")));
        // R-012: Demo-Bestand nur einmalig saeen (Marker in ui_settings) —
        // ein geloeschtes Demo-Konto kommt nicht bei jedem Start zurueck.
        DemoData.seedOnce(store, settings);

        SwingUtilities.invokeLater(() -> {
            MailFrame frame = new MailFrame(store, settings, preset);
            frame.addWindowListener(new WindowAdapter() {
                @Override public void windowClosed(WindowEvent e) {
                    settings.close();
                    try { store.close(); } catch (Exception ignored) { }
                }
            });
            frame.setVisible(true);
            String shot = System.getProperty("mailclient.shot");
            if (shot != null) {
                Timer t = new Timer(1600, e -> {
                    frame.selectFirstMessage();
                    Timer t2 = new Timer(1400, e2 -> {
                        String compose = System.getProperty("mailclient.compose");
                        String dialog = System.getProperty("mailclient.dialog");
                        if (compose == null && dialog == null) {
                            grab(frame, shot);
                            System.exit(0);
                        }
                        // Timer für den Dialog-Schuss VOR dem modalen Öffnen starten
                        // (modale Dialoge blockieren den aufrufenden Code, Timer laufen auf der EDT weiter).
                        String suffix = compose != null ? compose : dialog;
                        Timer t3 = new Timer(3000, e3 -> {
                            grab(frame, shot.replace(".png", "_" + suffix + ".png"));
                            System.exit(0);
                        });
                        t3.setRepeats(false);
                        t3.start();
                        grab(frame, shot);
                        if (compose != null) frame.triggerCompose(compose);
                        else frame.triggerAccountDialog();
                    });
                    t2.setRepeats(false);
                    t2.start();
                });
                t.setRepeats(false);
                t.start();
            }
        });
    }

    /** M4-018: neue Instanz wartet auf das Ende der alten (Relaunch durch Updater). */
    private static void waitForOldInstance() {
        String pid = System.getProperty("mailclient.waitForPid");
        if (pid == null || pid.isBlank()) return;
        try {
            long p = Long.parseLong(pid.trim());
            long deadline = System.currentTimeMillis() + 20_000;
            while (System.currentTimeMillis() < deadline) {
                boolean alive = ProcessHandle.of(p).map(ProcessHandle::isAlive).orElse(false);
                if (!alive) break;
                Thread.sleep(150);
            }
        } catch (Exception ignored) {
            // ungueltige PID oder Interrupt: normal starten
        }
    }

    private static void grab(MailFrame frame, String path) {
        try {
            Robot r = new Robot();
            BufferedImage img = r.createScreenCapture(new Rectangle(0, 0, 1280, 800));
            javax.imageio.ImageIO.write(img, "png", new File(path));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}
