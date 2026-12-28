package de.metis.mail.desktop;

import de.metis.mail.db.StoredMessage;
import de.metis.mail.spam.MessageScoring;

import javax.swing.*;
import java.awt.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * M4-012 (28.12.2026): Lesekopf ueber dem Mailtext.
 *
 * <p>Standard (Minimalform, Spec-UI 9): nur Absender- und Empfaenger-Adresse.
 * Der Umschalter "Details" zeigt zusaetzlich Von (Name+Adresse), An, Cc, Betreff,
 * Datum, Message-ID, In-Reply-To, SPF/DKIM/DMARC und das Spamfilter-Ergebnis
 * (Score + ausloesende Regeln mit Punkten). Die Wahl wird in UiSettings unter
 * {@code reader.header.detailed} persistiert.
 */
public final class MailHeaderView {

    public static final String SETTING_DETAILED = "reader.header.detailed";

    private final UiSettings settings;
    private final JPanel root = new JPanel(new BorderLayout());
    private final JPanel compact = new JPanel(new BorderLayout());
    private final JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
    private final JLabel fromLabel = new JLabel();
    private final JLabel toLabel = new JLabel();
    private final JButton toggle = new JButton();
    private final JPanel detail = new JPanel(new GridBagLayout());
    private final List<String> detailTexts = new ArrayList<>();

    private boolean detailed;
    private StoredMessage current;
    private String[] currentAuth = new String[]{null, null, null};

    public MailHeaderView(UiSettings settings) {
        this.settings = settings;
        this.detailed = "true".equals(settings.get(SETTING_DETAILED, "false"));

        root.setOpaque(true);
        root.setBackground(Theme.header());
        compact.setOpaque(false);
        left.setOpaque(false);
        detail.setOpaque(false);
        detail.setBorder(BorderFactory.createEmptyBorder(2, 0, 4, 0));

        fromLabel.setFont(fromLabel.getFont().deriveFont(Font.PLAIN, 11f));
        toLabel.setFont(toLabel.getFont().deriveFont(Font.PLAIN, 11f));
        left.add(fromLabel);
        left.add(toLabel);
        compact.add(left, BorderLayout.CENTER);

        toggle.setBorderPainted(false);
        toggle.setContentAreaFilled(false);
        toggle.setFocusPainted(false);
        toggle.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        toggle.setFont(toggle.getFont().deriveFont(Font.PLAIN, 11f));
        toggle.addActionListener(e -> setDetailed(!detailed));
        JPanel toggleWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        toggleWrap.setOpaque(false);
        toggleWrap.add(toggle);
        compact.add(toggleWrap, BorderLayout.EAST);

        root.add(compact, BorderLayout.NORTH);
        root.add(detail, BorderLayout.CENTER);
        detail.setVisible(detailed);
        updateToggle();
        applyTheme();
    }

    /** Die Swing-Komponente fuer den Lesebereich. */
    public JComponent component() {
        return root;
    }

    public boolean isDetailed() {
        return detailed;
    }

    /** Umschalten; die Wahl wird in ui_settings gespeichert. */
    public void setDetailed(boolean on) {
        this.detailed = on;
        settings.put(SETTING_DETAILED, String.valueOf(on));
        applyTheme();
        rebuildDetail();
        detail.setVisible(detailed);
        updateToggle();
        root.revalidate();
        root.repaint();
    }

    /** Mail anzeigen; auth = [spf, dkim, dmarc] aus MailStore.authResults. */
    public void show(StoredMessage m, String[] auth) {
        this.current = m;
        this.currentAuth = auth == null ? new String[]{null, null, null} : auth;
        applyTheme();
        fromLabel.setText(I18n.tr("header.from") + ": " + orDash(m.fromAddr()));
        toLabel.setText(I18n.tr("header.to") + ": " + orDash(m.toAddrs()));
        rebuildDetail();
        detail.setVisible(detailed);
        updateToggle();
        root.revalidate();
        root.repaint();
    }

    /** Keine Mail ausgewaehlt. */
    public void clear() {
        current = null;
        fromLabel.setText("");
        toLabel.setText("");
        detail.removeAll();
        detailTexts.clear();
        detail.setVisible(false);
    }

    /** Nur fuer Tests: sichtbare Textzeilen (Label: Wert) der Detailansicht. */
    List<String> detailTexts() {
        return List.copyOf(detailTexts);
    }

    /** Nur fuer Tests: der Umschalter. */
    JButton toggleButton() {
        return toggle;
    }

    /** Nur fuer Tests: Texte der Minimalform. */
    String fromText() {
        return fromLabel.getText();
    }

    String toText() {
        return toLabel.getText();
    }

    /** Nur fuer Tests: ist die Detailansicht sichtbar? */
    boolean detailsVisible() {
        return detail.isVisible();
    }

    private void updateToggle() {
        toggle.setText(detailed ? I18n.tr("header.less") + " \u25b4" : I18n.tr("header.details") + " \u25be");
    }

    private void applyTheme() {
        root.setBackground(Theme.header());
        Color text = Theme.text();
        fromLabel.setForeground(text);
        toLabel.setForeground(text);
        toggle.setForeground(Theme.accent());
    }

    private void rebuildDetail() {
        detail.removeAll();
        detailTexts.clear();
        if (current == null) return;
        StoredMessage m = current;
        int row = 0;

        row = addRow(row, I18n.tr("header.from"), address(m.fromName(), m.fromAddr()), null);
        row = addRow(row, I18n.tr("header.to"), m.toAddrs(), null);
        if (notBlank(m.ccAddrs())) row = addRow(row, I18n.tr("header.cc"), m.ccAddrs(), null);
        row = addRow(row, I18n.tr("header.subject"), m.subject(), null);
        if (m.sentDate() != null) row = addRow(row, I18n.tr("header.date"), formatDate(m.sentDate()), null);
        if (notBlank(m.messageId())) row = addRow(row, I18n.tr("header.messageid"), m.messageId(), null);
        if (notBlank(m.inReplyTo())) row = addRow(row, I18n.tr("header.inreplyto"), m.inReplyTo(), null);
        row = addRow(row, I18n.tr("header.security"), authText(currentAuth), null);
        row = addRow(row, I18n.tr("header.spam"), spamText(m), spamColor(m.spamScore()));
    }

    private int addRow(int row, String name, String value, Color color) {
        JLabel k = new JLabel(name + ":");
        k.setFont(k.getFont().deriveFont(Font.BOLD, 11f));
        k.setForeground(Theme.textSoft());
        JLabel v = new JLabel(value == null ? "" : value);
        v.setFont(v.getFont().deriveFont(Font.PLAIN, 11f));
        v.setForeground(color == null ? Theme.text() : color);

        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.gridx = 0;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new Insets(1, 8, 1, 6);
        detail.add(k, c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        detail.add(v, c);
        detailTexts.add(name + ": " + (value == null ? "" : value));
        return row + 1;
    }

    private static String address(String name, String addr) {
        if (!notBlank(name)) return orDash(addr);
        return name + " <" + orDash(addr) + ">";
    }

    private static String authText(String[] auth) {
        return "SPF: " + orDash(auth[0]) + " \u00b7 DKIM: " + orDash(auth[1])
                + " \u00b7 DMARC: " + orDash(auth[2]);
    }

    /** Spam-Score + Ampelstufe + Regel-Begruendung (M4-012). */
    private static String spamText(StoredMessage m) {
        String levelKey = m.spamScore() < 30 ? "spam.level.low"
                : m.spamScore() < 60 ? "spam.level.mid" : "spam.level.high";
        String base = m.spamScore() + " / 100 (" + I18n.tr(levelKey) + ")";
        Map<String, Integer> reasons = MessageScoring.parseReasons(m.spamReasons());
        if (!reasons.isEmpty()) {
            StringBuilder sb = new StringBuilder(base);
            for (Map.Entry<String, Integer> e : reasons.entrySet()) {
                sb.append(" \u00b7 ").append(I18n.tr("spam.reason." + e.getKey()))
                        .append(" +").append(e.getValue());
            }
            return sb.toString();
        }
        if (m.spamScore() > 0) {
            return base + " \u00b7 " + I18n.tr("header.spam.noreasons");
        }
        return base;
    }

    private static Color spamColor(int score) {
        return score >= 60 ? new Color(0xC62828)
                : score >= 30 ? new Color(0xB4650A) : new Color(0x2E7D32);
    }

    private static String formatDate(Instant date) {
        Locale loc = "de".equals(I18n.language()) ? Locale.GERMAN : Locale.ENGLISH;
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                .withLocale(loc).withZone(ZoneId.systemDefault()).format(date);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String orDash(String s) {
        return notBlank(s) ? s : "\u2014";
    }
}
