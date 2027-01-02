package de.metis.mail.desktop;

import de.metis.mail.db.MailStore;
import de.metis.mail.db.StoredMessage;
import de.metis.mail.db.SyncService;
import de.metis.mail.module.ClamAvScanner;
import de.metis.mail.module.ClamdClient;
import de.metis.mail.sync.MboxImporter;
import de.metis.mail.update.ReleaseClient;
import de.metis.mail.update.ReleaseInfo;
import de.metis.mail.update.Semver;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.*;

/**
 * Hauptfenster der Desktop-Shell (M4-001/M4-002).
 * Alle Texte via I18n; Layout zur Laufzeit umschaltbar via LayoutPreset.
 */
public final class MailFrame extends JFrame {

    private final MailStore store;
    private final UiSettings settings;
    /** R-017 (C8): Lesebereich (Vorschau/Badge/Browser-Export) als eigene Komponente. */
    private final ReaderView readerView;
    /** R-017 (C8): Anhang-Leiste unter dem Leser als eigene Komponente. */
    private final AttachmentBar attachmentBar;

    private long accountId;
    private final Map<String, Long> folders = new LinkedHashMap<>(); // Anzeige-Name -> Ordner-ID
    private final Map<String, String> folderKeyByDisplay = new HashMap<>(); // Anzeige -> i18n-Schlüssel
    /** M4-023: Ordner-Anzeige -> [gesamt, ungelesen] fuer die Ordnerliste. */
    private final Map<String, int[]> folderStats = new HashMap<>();
    private long folderStatsAccount = -1;
    private String currentFolderDisplay;

    // Komponenten (werden je Layout neu angeordnet, nie neu erfunden)
    private final DefaultListModel<String> folderModel = new DefaultListModel<>();
    private final JList<String> folderList = new JList<>(folderModel);
    private final MessageTableModel tableModel = new MessageTableModel();
    private final JTable messageTable = new JTable(tableModel);
    private final JTextField searchField = new PlaceholderTextField("search.placeholder");
    private final JTextField quickFilter = new PlaceholderTextField("filter.quick");
    private final JLabel accountHeader = new JLabel();
    /** M4-003: Konto-Umschalter — Wechsel lädt Ordner und Mails des gewählten Kontos. */
    private final JComboBox<String> accountBox = new JComboBox<>();
    private boolean populatingAccounts;
    private String currentAccountName;
    /** M4-006: Anhang-Leiste unter dem Leser (Name, Groesse, Oeffnen/Speichern) — in AttachmentBar. */
    private JPanel readerHost;
    /** M4-004: Paging der Mail-Liste (500er-Seiten aus dem Store). */
    private static final int PAGE_SIZE = 500;
    private int pageIndex;
    private int pageCount = 1;
    private JButton prevPageBtn;
    private JButton nextPageBtn;

    private final JLabel statusLeft = new JLabel();
    private final JLabel statusRight = new JLabel();
    /** M4-008: dauerhafter Sync-Status des aktiven Kontos (aus UiSettings). */
    private final JLabel syncStatusLabel = new JLabel();
    private final JToolBar toolBar = new JToolBar();
    private final JPanel centerPanel = new JPanel(new BorderLayout());
    private JSplitPane lastSplitA, lastSplitB;

    private LayoutPreset layout;
    /** R-006: unterdrueckt doppelte Body-Ladevorgaenge beim Restaurieren der Selektion. */
    private boolean restoringSelection;
    /** M4-004: Vorschau-Modus — integriert (Java) oder im Standardbrowser des Systems. */
    private String previewMode;
    private boolean groupedThreads;
    private String lookKey;
    private String themeKey;
    /** F-ClamAV: Virenscan fuer Anhaenge aktiviert (persistiert in UiSettings). */
    private boolean clamavOn;

    public MailFrame(MailStore store, UiSettings settings, LayoutPreset preset) {
        this.store = store;
        this.settings = settings;
        this.layout = preset;
        this.groupedThreads = "true".equals(settings.get("group.threads", "false"));
        this.lookKey = System.getProperty("mailclient.laf", settings.get("ui.laf", "auto"));
        if (!LookFeel.isAvailable(this.lookKey)) this.lookKey = "auto";
        this.themeKey = System.getProperty("mailclient.theme", settings.get("ui.theme", Theme.AUTO));
        Theme.set(this.themeKey);
        this.previewMode = System.getProperty("mailclient.preview", settings.get("ui.preview", "integrated"));
        this.clamavOn = "true".equals(settings.get("clamav.enabled", "false"));
        // R-017 (C8): Leser und Anhang-Leiste als eigene Komponenten (Verhalten unveraendert).
        // M4-013: integrierte Vorschau mit WebKit (JavaFX), automatischer Fallback JEditorPane.
        this.readerView = new ReaderView(store, settings, () -> "browser".equals(previewMode),
                this::selectedMessage, statusLeft::setText, statusRight::setText, this::onMessageSelected,
                () -> HtmlPreviewPanes.create(settings));
        // F-ClamAV: Scanner je Aufruf frisch aus den Einstellungen (Aenderung wirkt sofort).
        this.attachmentBar = new AttachmentBar(store, this, statusLeft::setText, this::clamavScanner);

        setTitle("MailClient");
        setIconImages(loadAppIcons());
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1200, 760);
        setLocationRelativeTo(null);

        // R-006: valueIsAdjusting-Guard — sonst feuert der Listener mehrfach pro Klick
        // und Bodies werden doppelt geladen.
        messageTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !restoringSelection) onMessageSelected();
        });
        folderList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) onFolderSelected();
        });
        // R-005: Konto-Umschalter EINMAL verdrahten (nicht in buildToolBar mit
        // kaputtem getItemListeners()-Guard).
        ToolBarAssembler.wireAccountBox(accountBox, this::onAccountSelected);
        // R-016/D5: Suche entprellt (300 ms nach dem letzten Tastendruck statt
        // Reload bei JEDEM Tastendruck).
        Debouncer searchDebounce = new Debouncer(300, this::reloadMessages);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { searchDebounce.call(); }
            public void removeUpdate(DocumentEvent e) { searchDebounce.call(); }
            public void changedUpdate(DocumentEvent e) { searchDebounce.call(); }
        });
        quickFilter.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { searchDebounce.call(); }
            public void removeUpdate(DocumentEvent e) { searchDebounce.call(); }
            public void changedUpdate(DocumentEvent e) { searchDebounce.call(); }
        });

        buildMenus();
        buildToolBar();
        add(toolBar, BorderLayout.NORTH);
        add(centerPanel, BorderLayout.CENTER);
        add(buildStatusBar(), BorderLayout.SOUTH);

        try {
            loadData();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Datenfehler", JOptionPane.ERROR_MESSAGE);
        }
        applyLayout();
        updateStatus();
        // M4-019: gespeicherte Schriftgroesse anwenden (gestern gesetztes ui.fontScale).
        UiFontScale.apply(this);
        UiFontScale.applyDefaults();
        scheduleStartupUpdateCheck();
    }

    /** Sumone-Logo (Ressource icons/app_<n>.png) in allen Fenstergößen. */
    private static java.util.List<Image> loadAppIcons() {
        java.util.List<Image> out = new java.util.ArrayList<>();
        for (int size : new int[]{16, 24, 32, 48, 128, 256}) {
            try (java.io.InputStream in = MailFrame.class.getResourceAsStream("/icons/app_" + size + ".png")) {
                if (in != null) {
                    java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(in);
                    if (img != null) out.add(img);
                }
            } catch (Exception ignored) { }
        }
        return out;
    }

    /** Setzt Sprache neu und baut Menü/Labels/Inhalte frisch auf. */
    public void switchLanguage(String code) {
        I18n.setLanguage(code);
        settings.put("ui.language", code);
        rebuildFolderLabels();
        buildMenus();
        applyLayout();
        reloadMessages();
        updateStatus();
        repaint();
    }

    public void switchLayout(LayoutPreset p) {
        this.layout = p;
        settings.put("ui.layout", p.name());
        applyLayout();
    }

    public boolean isGroupedThreads() { return groupedThreads; }

    // ---------- Aufbau ----------

    private JPanel buildStatusBar() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        statusRight.setHorizontalAlignment(SwingConstants.RIGHT);
        p.add(statusLeft, BorderLayout.WEST);
        syncStatusLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 12));
        JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        east.add(syncStatusLabel);
        east.add(statusRight);
        p.add(east, BorderLayout.EAST);
        return p;
    }

    private void buildToolBar() {
        // R-005/R-008: Aufbau extrahiert (ToolBarAssembler), Suchfeld in allen Layouts.
        ToolBarAssembler.PagingButtons paging = ToolBarAssembler.assemble(toolBar, accountBox,
                searchField, layout, new ToolBarAssembler.Actions(
                        this::openCompose, this::replyToSelected, this::forwardSelected,
                        this::markSelectedRead, this::deleteSelected,
                        () -> changePage(-1), () -> changePage(1)));
        prevPageBtn = paging.prev();
        nextPageBtn = paging.next();
    }

    private void buildMenus() {
        // R-017 (C8): Menue-Aufbau extrahiert (MenuBarAssembler), headless testbar.
        setJMenuBar(MenuBarAssembler.assemble(layout, lookKey, previewMode, groupedThreads, clamavOn,
                new MenuBarAssembler.Actions(
                        this::openCompose, this::openAccountDialog, this::editAccount, this::deleteAccount,
                        this::syncAllAccounts, this::showDataDirDialog, this::dispose,
                        this::replyToSelected, this::forwardSelected, this::markSelectedRead,
                        this::deleteSelected, this::restoreSelected, this::emptyTrash,
                        readerView::openSelectedInBrowser, readerView::allowImagesForSender,
                        () -> HelpDialogs.showAbout(this),
                        this::switchLayout, this::switchLanguage, this::switchTheme,
                        this::switchLookFeel, this::switchPreviewMode, this::setGroupedThreads,
                        this::importMbox, this::openClamavDialog, this::setClamavEnabled,
                        this::checkForUpdates, this::scanAllMessagesForViruses,
                        this::changeFontScale,
                        this::exportMbox,
                        () -> HelpDialogs.showClamAvHelp(this),
                        () -> HelpDialogs.showDocumentation(this))));
    }

    private void showAbout() {
        // M4-025: Ueber-Dialog mit Version + Links (HTML).
        HelpDialogs.showAbout(this);
    }

    /** R-007: Thread-Gruppierung umschalten; beim Einschalten Threads des Ordners berechnen. */
    private void setGroupedThreads(boolean on) {
        groupedThreads = on;
        settings.put("group.threads", String.valueOf(on));
        if (on) rethreadCurrentFolder();
        reloadMessages();
    }

    /** Ordner-Anzeigenamen bei Sprachwechsel aus der DB neu aufbauen. */
    private void rebuildFolderLabels() {
        try {
            loadData();
        } catch (SQLException ex) {
            statusLeft.setText("Fehler: " + ex.getMessage());
        }
    }

    // ---------- Layout ----------

    private void applyLayout() {
        centerPanel.removeAll();
        JScrollPane foldersScroll = new JScrollPane(folderList);
        foldersScroll.setPreferredSize(new Dimension(200, 100));
        foldersScroll.setBorder(BorderFactory.createEmptyBorder());
        JScrollPane tableScroll = new JScrollPane(messageTable);
        // R-017 (C8): Leser + Anhang-Leiste kommen aus ReaderView/AttachmentBar.
        // M4-012/M4-013: ReaderView.component() liefert Lesekopf + Badge + Vorschau.
        JComponent readerComponent = readerView.component();
        readerHost = attachmentBar.wrap(readerComponent);

        boolean previewMode = layout == LayoutPreset.COMPACT;
        messageTable.setRowHeight(previewMode ? 46 : 20);
        messageTable.setShowGrid(false);
        messageTable.setIntercellSpacing(new Dimension(0, 0));
        messageTable.setBackground(Theme.surface());
        messageTable.setForeground(Theme.text());
        messageTable.setSelectionBackground(Theme.header());
        messageTable.setSelectionForeground(Theme.text());
        messageTable.getTableHeader().setBackground(Theme.header());
        messageTable.getTableHeader().setForeground(Theme.text());
        folderList.setBackground(Theme.listBg());
        folderList.setForeground(Theme.text());
        folderList.setSelectionBackground(Theme.header());
        folderList.setSelectionForeground(Theme.text());
        // M4-023: Zaehler (gesamt/ungelesen) in der Ordnerliste; Tooltip erklaert die Zahlen.
        folderList.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object value,
                    int idx, boolean sel, boolean foc) {
                super.getListCellRendererComponent(l, value, idx, sel, foc);
                String name = String.valueOf(value);
                int[] c = folderStats.get(name);
                if (c != null) {
                    setText(name + "  (" + c[0] + "/" + c[1] + ")");
                    setToolTipText(I18n.tr("folder.count.tip", c[0], c[1]));
                } else {
                    setText(name);
                    setToolTipText(null);
                }
                return this;
            }
        });
        accountHeader.setForeground(Theme.accent());
        statusLeft.setForeground(Theme.textSoft());
        statusRight.setForeground(Theme.textSoft());
        messageTable.getColumnModel().getColumn(4).setCellRenderer(new SpamPercentRenderer());
        messageTable.getColumnModel().getColumn(4).setPreferredWidth(64);
        // M4-020: Anhang-Spalte (📎) in der Uebersichtstabelle.
        messageTable.getColumnModel().getColumn(5).setPreferredWidth(28);
        messageTable.getColumnModel().getColumn(5).setMaxWidth(34);
        messageTable.getColumnModel().getColumn(5).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            @Override public java.awt.Component getTableCellRendererComponent(javax.swing.JTable t, Object v,
                    boolean sel, boolean focus, int row, int col) {
                super.getTableCellRendererComponent(t, v, sel, focus, row, col);
                setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
                setToolTipText((v != null && !String.valueOf(v).isEmpty()) ? I18n.tr("attach.present") : null);
                return this;
            }
        });
        messageTable.getTableHeader().setToolTipText(I18n.tr("col.spam.tip"));
        tableModel.setShowPreview(previewMode);

        // R-017 (C8): Platzierung je Preset extrahiert (LayoutAssembler).
        LayoutAssembler.Splits splits = LayoutAssembler.assemble(centerPanel, layout,
                foldersScroll, tableScroll, readerHost, accountHeader, quickFilter, currentFolderDisplay);
        lastSplitA = splits.a();
        lastSplitB = splits.b();
        accountHeader.setFont(accountHeader.getFont().deriveFont(Font.BOLD, 13f));
        accountHeader.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        buildToolBar();
        centerPanel.revalidate();
        centerPanel.repaint();
    }

    // ---------- Daten ----------

    /** Konten in den Umschalter füllen; aktuelles Konto bleibt gewählt (M4-003). */
    private void refreshAccountBox(List<MailStore.StoredAccount> all) {
        populatingAccounts = true;
        try {
            String keep = currentAccountName;
            accountBox.removeAllItems();
            for (MailStore.StoredAccount a : all) {
                accountBox.addItem(a.name());
            }
            if (keep != null && all.stream().anyMatch(a -> a.name().equals(keep))) {
                accountBox.setSelectedItem(keep);
            } else if (!all.isEmpty()) {
                accountBox.setSelectedIndex(0);
            }
        } finally {
            populatingAccounts = false;
        }
    }

    private void loadData() throws SQLException {
        List<MailStore.StoredAccount> all = store.listAccounts();
        final String preferred = currentAccountName;
        String target = preferred != null && all.stream().anyMatch(a -> a.name().equals(preferred))
                ? preferred
                : (all.isEmpty() ? null : all.get(0).name());
        refreshAccountBox(all);
        if (target == null) {
            currentAccountName = null;
            accountId = -1;
            folderModel.clear();
            folders.clear();
            folderKeyByDisplay.clear();
            currentFolderDisplay = null;
            tableModel.setRows(new ArrayList<>(), I18n.language());
            accountHeader.setText(I18n.tr("account.none"));
            updateStatus();
            return;
        }
        loadAccount(target, all);
    }

    /** Ordner + Mails eines Kontos laden (Konto-Umschalter). */
    private void loadAccount(String accountName, List<MailStore.StoredAccount> all) throws SQLException {
        currentAccountName = accountName;
        accountId = store.accountIdByName(accountName);
        // Standard-Ordner sicherstellen — auch fuer Demo- und Bestandskonten (M4-008)
        for (String folder : MailStore.DEFAULT_FOLDERS) { // R-014 (C6)
            store.getOrCreateFolder(accountId, folder);
        }
        folderModel.clear();
        folders.clear();
        folderKeyByDisplay.clear();
        Map<String, Long> dbFolders = store.foldersOf(accountId);
        for (Map.Entry<String, Long> e : dbFolders.entrySet()) {
            String key = folderKeyFor(e.getKey());
            // F-mbox: Nicht-Standardordner (z. B. Import) zeigen ihren DB-Namen,
            // nicht den Posteingang-Text (sonst doppelte Anzeigenamen).
            String display = key.startsWith("folder.") ? I18n.tr(key) : key;
            folderKeyByDisplay.put(display, key);
            folders.put(display, e.getValue());
            folderModel.addElement(display);
        }
        pageIndex = 0;
        currentFolderDisplay = folderModel.isEmpty() ? null : folderModel.get(0);
        folderList.setSelectedValue(currentFolderDisplay, true);
        MailStore.StoredAccount acc = all == null ? null
                : all.stream().filter(a -> a.name().equals(accountName)).findFirst().orElse(null);
        String host = acc == null || acc.host() == null ? "-" : acc.host();
        accountHeader.setText(I18n.tr("account.header", accountName, host));
        updateSyncStatusLabel();
        // R-007: Threads beim Laden des Kontos berechnen (Bestand ohne Sync).
        rethreadCurrentFolder();
        reloadMessages();
    }

    /** R-007: Threading des aktuell gewaehlten Ordners (Fehler nicht in die UI reichen). */
    private void rethreadCurrentFolder() {
        Long folderId = currentFolderDisplay == null ? null : folders.get(currentFolderDisplay);
        if (folderId == null) return;
        try {
            store.rethread(folderId);
        } catch (SQLException e) {
            statusLeft.setText("Threading: " + e.getMessage());
        }
    }

    /** Konto-Umschalter: Wechsel lädt Ordner + Mails des gewählten Kontos. */
    private void onAccountSelected() {
        if (populatingAccounts) return;
        Object sel = accountBox.getSelectedItem();
        if (sel == null) return;
        String name = String.valueOf(sel);
        if (name.equals(currentAccountName)) return;
        try {
            loadAccount(name, store.listAccounts());
            updateStatus();
        } catch (SQLException e) {
            statusLeft.setText(I18n.tr("sync.fail", name, e.getMessage()));
        }
    }

    private String folderKeyFor(String dbName) {
        return switch (dbName) {
            case MailStore.FOLDER_INBOX -> "folder.inbox";
            case MailStore.FOLDER_SENT -> "folder.sent";
            case MailStore.FOLDER_ARCHIVE -> "folder.archive";
            case MailStore.FOLDER_TRASH -> "folder.trash";
            // F-mbox: lokale Ordner ohne Server-Entsprechung behalten ihren Namen.
            default -> dbName;
        };
    }

    private void onFolderSelected() {
        String sel = folderList.getSelectedValue();
        if (sel != null) {
            currentFolderDisplay = sel;
            pageIndex = 0;
            reloadMessages();
            updateStatus();
        }
    }

    private void reloadMessages() {
        Long folderId = currentFolderDisplay == null ? null : folders.get(currentFolderDisplay);
        if (folderId == null) return;
        try {
            // Suche laeuft in SQL (Platzhalter + Parameter ueber SearchQueryBuilder),
            // inklusive Feld-Praefixen from: / subject: / has:attachment.
            // Im Papierkorb zeigen wir die soft-geloeschten Mails (M4-008).
            String q = effectiveQuery();
            List<StoredMessage> rows;
            // Paging: nur die aktuelle 500er-Seite laden, Zaehler aus dem Store (M4-004).
            int offset = pageIndex * PAGE_SIZE;
            long total;
            if (isTrashSelected()) {
                // R-003: Papierkorb = deleted=1 ueber ALLE Ordner des Kontos
                // (setDeleted verschiebt folder_id nicht).
                total = store.countDeletedInAccount(accountId);
                if (q.isBlank()) rows = store.listDeletedInAccount(accountId, PAGE_SIZE, offset);
                else { rows = store.listDeletedInAccount(accountId, Integer.MAX_VALUE, 0); offset = 0; }
                if (!q.isBlank()) {
                    String needle = q.toLowerCase(Locale.ROOT);
                    rows = rows.stream().filter(m ->
                            (m.subject() != null && m.subject().toLowerCase(Locale.ROOT).contains(needle))
                                    || (m.fromName() != null && m.fromName().toLowerCase(Locale.ROOT).contains(needle))
                                    || (m.fromAddr() != null && m.fromAddr().toLowerCase(Locale.ROOT).contains(needle)))
                            .toList();
                }
            } else {
                total = q.isBlank() ? store.countMessages(folderId) : -1;
                rows = q.isBlank()
                        ? store.listMessages(folderId, PAGE_SIZE, offset)
                        : store.search(folderId, q, PAGE_SIZE);
            }
            int found = q.isBlank() ? (int) Math.max(total, 0) : rows.size();
            pageCount = Math.max(1, (found + PAGE_SIZE - 1) / PAGE_SIZE);
            if (pageIndex >= pageCount) {
                pageIndex = pageCount - 1;
                reloadMessages();
                return;
            }
            if (groupedThreads) {
                rows = new ArrayList<>(rows);
                rows.sort(Comparator.comparing((StoredMessage m) -> m.threadId() == null ? m.id() : m.threadId())
                        .thenComparing(StoredMessage::sentDate));
            }
            tableModel.setRows(rows, I18n.language());
            folderStatsAccount = accountId;
            refreshFolderStats();
            updateStatus();
        } catch (SQLException e) {
            statusLeft.setText("Fehler: " + e.getMessage());
        }
    }

    private String effectiveQuery() {
        String a = searchField.getText() == null ? "" : searchField.getText().trim();
        String b = quickFilter.getText() == null ? "" : quickFilter.getText().trim();
        return !a.isEmpty() ? a : b;
    }

    private void onMessageSelected() {
        int v = messageTable.getSelectedRow();
        if (v < 0) return;
        StoredMessage m = tableModel.rowAt(messageTable.convertRowIndexToModel(v));
        try {
            // R-017 (C8): Anzeige/Badge in ReaderView, Anhaenge in AttachmentBar.
            readerView.show(m);
            attachmentBar.load(m);
            if (m.unseen()) {
                store.setUnseen(m.id(), false);
                // R-006: Reload setzt die Selektion zurueck — danach restaurieren,
                // ohne den Body erneut zu laden.
                long keepId = m.id();
                restoringSelection = true;
                try {
                    reloadMessages();
                    int modelRow = tableModel.indexOf(keepId);
                    if (modelRow >= 0) {
                        int viewRow = messageTable.convertRowIndexToView(modelRow);
                        if (viewRow >= 0) messageTable.setRowSelectionInterval(viewRow, viewRow);
                    }
                } finally {
                    restoringSelection = false;
                }
            }
        } catch (SQLException e) {
            readerView.showError("Fehler beim Laden: " + e.getMessage());
        }
    }

    private void markSelectedRead() {
        // R-004: nur die AUSGEWAEHLTEN Mails, nicht die ganze Seite.
        List<StoredMessage> rows = selectedMessages();
        if (rows.isEmpty()) {
            statusRight.setText(I18n.tr("status.noselection"));
            return;
        }
        try {
            for (StoredMessage m : rows) store.setUnseen(m.id(), false);
            reloadMessages();
        } catch (SQLException ignored) { }
        // M4-008: Flag-Aenderung zusaetzlich zum IMAP-Server spiegeln (im Hintergrund).
        // R-004: immer unseen=false pushen (nicht den alten Zustand invertieren);
        // DELETED/FLAGGED bleiben unangetastet (null).
        pushFlagRemote(rows, false, null);
    }

    /**
     * M4-008: Spiegelt eine lokale Flag-Aenderung (gesehen bzw. geloescht) auf den
     * IMAP-Server. Laeuft im Hintergrund; Fehler landen in der Statuszeile.
     * R-004: null = Flag nicht anfassen; der Remote-Ordner wird je Mail aus ihrem
     * eigenen lokalen Ordner abgeleitet (Papierkorb-Ansicht!).
     */
    private void pushFlagRemote(List<StoredMessage> changed, Boolean unseen, Boolean deletedFlag) {
        if (changed == null || changed.isEmpty()) return;
        MailStore.StoredAccount acc = accountByName(currentAccountName);
        if (acc == null || !SyncService.hasCredentials(acc)
                || "pop3".equalsIgnoreCase(acc.protocol())) {
            return; // Demo-/POP3-Konten haben keinen Server-Ordner fuer Flags
        }
        new SwingWorker<List<String>, Void>() {
            @Override protected List<String> doInBackground() {
                SyncService sync = new SyncService();
                // R-015 (D2): ein Batch ueber EINE Verbindung statt eine Verbindung pro Mail.
                List<SyncService.RemoteFlagChange> changes = new ArrayList<>();
                for (StoredMessage m : changed) {
                    String folder = remoteFolderForMessage(m);
                    // F-mbox: lokale Ordner (Import) haben keine Server-Entsprechung.
                    if (folder == null) continue;
                    changes.add(new SyncService.RemoteFlagChange(folder,
                            m.messageId(), unseen, null, deletedFlag));
                }
                if (changes.isEmpty()) return List.of();
                SyncService.FlagResult r = sync.pushFlags(acc, changes);
                List<String> errors = new ArrayList<>();
                if (!r.ok() && r.error() != null) errors.add(r.error());
                return errors;
            }
            @Override protected void done() {
                try {
                    List<String> errors = get();
                    if (!errors.isEmpty()) statusRight.setText(I18n.tr("sync.flags.fail", errors.get(0)));
                } catch (Exception e) {
                    statusRight.setText(I18n.tr("sync.flags.fail", String.valueOf(e.getMessage())));
                }
            }
        }.execute();
    }

    /** Konto-Record zum aktuellen Umschalter-Wert (null bei Demo/keinem Konto). */
    private MailStore.StoredAccount accountByName(String name) {
        if (name == null) return null;
        try {
            for (MailStore.StoredAccount a : store.listAccounts()) {
                if (name.equals(a.name())) return a;
            }
        } catch (SQLException ignored) { }
        return null;
    }

    /**
     * Lokaler Ordner -> IMAP-Ordnername. Setzt voraus, dass lokale Standardordner
     * Server-Ordnern gleichen Namens entsprechen (Testkonten: GreenMail-INBOX).
     */
    private String remoteFolderFor(String display) {
        String key = folderKeyByDisplay.get(display);
        if ("folder.trash".equals(key)) return "Trash";
        if ("folder.sent".equals(key)) return "Sent";
        // F-mbox: Nicht-Standardordner (Import) sind lokal — keine Server-Spiegelung.
        if (key == null || !key.startsWith("folder.")) return null;
        return "INBOX";
    }

    /** R-004: Remote-Ordner aus dem EIGENEN lokalen Ordner der Mail (nicht der Ansicht). */
    private String remoteFolderForMessage(StoredMessage m) {
        for (Map.Entry<String, Long> e : folders.entrySet()) {
            if (e.getValue() == m.folderId()) return remoteFolderFor(e.getKey());
        }
        return "INBOX";
    }

    /** Alle aktuell selektierten Mails (R-004). */
    private List<StoredMessage> selectedMessages() {
        List<StoredMessage> out = new ArrayList<>();
        for (int v : messageTable.getSelectedRows()) {
            out.add(tableModel.rowAt(messageTable.convertRowIndexToModel(v)));
        }
        return out;
    }

    // ---------- Aktionen: Compose, Antwort, Weiterleitung, Löschen ----------

    private StoredMessage selectedMessage() {
        int v = messageTable.getSelectedRow();
        return v < 0 ? null : tableModel.rowAt(messageTable.convertRowIndexToModel(v));
    }

    private long sentFolderId() {
        Long id = folders.get(I18n.tr("folder.sent"));
        return id == null ? 0L : id;
    }

    private void openCompose() {
        // M4-007: Absender + SMTP-Konto aus dem aktiven Konto ableiten
        ComposeDialog.openNew(this, store, sentFolderId(), currentAccountName, currentAccountEmail(), this::reloadMessages);
    }

    /** M4-003: Konto-Eingabemaske öffnen; nach Speichern Statusmeldung. */
    private void openAccountDialog() {
        String name = AccountDialog.open(this, store);
        if (name != null) {
            currentAccountName = name;
            try {
                loadData();
            } catch (SQLException e) {
                statusLeft.setText(I18n.tr("account.err.save", e.getMessage()));
            }
            statusLeft.setText(I18n.tr("account.saved", name));
        }
    }

    /** Name des im Umschalter gewählten Kontos (oder null, wenn keins existiert). */
    private String selectedAccountName() {
        Object sel = accountBox.getSelectedItem();
        if (sel != null) return String.valueOf(sel);
        return currentAccountName;
    }

    /** M4-003: gewähltes Konto bearbeiten (Felder vorbefüllt, Speichern aktualisiert). */
    private void editAccount() {
        String name = selectedAccountName();
        if (name == null) {
            showInfo(I18n.tr("account.none"));
            return;
        }
        try {
            MailStore.StoredAccount acc = store.listAccounts().stream()
                    .filter(a -> a.name().equals(name)).findFirst().orElse(null);
            if (acc == null) {
                statusLeft.setText(I18n.tr("account.none"));
                return;
            }
            String saved = AccountDialog.openEdit(this, store, acc);
            if (saved != null) {
                currentAccountName = saved;
                loadData();
                statusLeft.setText(I18n.tr("account.saved", saved));
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, I18n.tr("account.err.save", e.getMessage()),
                    I18n.tr("account.title.edit"), JOptionPane.ERROR_MESSAGE);
        }
    }

    /** M4-003: gewähltes Konto löschen (Rückfrage) — Ordner/Mails gehen per CASCADE mit. */
    private void deleteAccount() {
        String name = selectedAccountName();
        if (name == null) {
            showInfo(I18n.tr("account.none"));
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, I18n.tr("account.delete.confirm", name),
                I18n.tr("account.delete.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.YES_OPTION) return;
        try {
            store.deleteAccount(store.accountIdByName(name));
            if (name.equals(currentAccountName)) currentAccountName = null;
            loadData();
            updateStatus();
            statusLeft.setText(I18n.tr("account.deleted", name));
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, I18n.tr("account.err.delete", e.getMessage()),
                    I18n.tr("account.delete.title"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void replyToSelected() {
        withBodyOfSelected((m, body) -> ComposeDialog.openReply(this, store, sentFolderId(), m, body,
                currentAccountName, currentAccountEmail(), this::reloadMessages));
    }

    private void forwardSelected() {
        withBodyOfSelected((m, body) -> ComposeDialog.openForward(this, store, sentFolderId(), m, body,
                currentAccountName, currentAccountEmail(), this::reloadMessages));
    }

    /** R-001: Absenderadresse des aktiven Kontos (null ohne Konto). */
    private String currentAccountEmail() {
        if (currentAccountName == null) return null;
        try {
            for (MailStore.StoredAccount a : store.listAccounts()) {
                if (a.name().equals(currentAccountName)) return a.email();
            }
        } catch (SQLException ignored) { }
        return null;
    }

    /** Textkörper async laden (kein DB-IO auf der EDT), dann Dialog öffnen. */
    private void withBodyOfSelected(java.util.function.BiConsumer<StoredMessage, String> action) {
        StoredMessage m = selectedMessage();
        if (m == null) {
            statusRight.setText(I18n.tr("status.noselection"));
            return;
        }
        new SwingWorker<String, Void>() {
            @Override protected String doInBackground() throws Exception {
                String[] b = store.getBodies(m.id());
                if (b == null) return null;
                return b[0] != null && !b[0].isBlank() ? b[0] : b[1];
            }
            @Override protected void done() {
                try { action.accept(m, get()); }
                catch (Exception ignored) { action.accept(m, null); }
            }
        }.execute();
    }

    private void deleteSelected() {
        StoredMessage m = selectedMessage();
        if (m == null) {
            statusRight.setText(I18n.tr("status.noselection"));
            return;
        }
        boolean inTrash = isTrashSelected();
        if (inTrash) {
            int ok = JOptionPane.showConfirmDialog(this, I18n.tr("delete.confirm", m.subject()),
                    I18n.tr("delete.confirm.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (ok != JOptionPane.YES_OPTION) return;
        }
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception {
                if (inTrash) {
                    store.purge(m.id());
                } else {
                    store.setDeleted(m.id(), true);
                }
                return null;
            }
            @Override protected void done() {
                try { get(); }
                catch (Exception e) {
                    JOptionPane.showMessageDialog(MailFrame.this,
                            e.getMessage(), I18n.tr("toolbar.delete"), JOptionPane.ERROR_MESSAGE);
                    return;
                }
                statusLeft.setText(inTrash
                        ? I18n.tr("status.purged", m.subject())
                        : I18n.tr("status.deleted", m.subject()));
                if (!inTrash) pushFlagRemote(List.of(m), null, true);
                reloadMessages();
            }
        }.execute();
    }

    /** M4: Ablageort der Daten waehlen (portabel neben dem Jar oder im Benutzerprofil). */
    private void showDataDirDialog() {
        AppPaths.Env env = AppPaths.systemEnv();
        java.nio.file.Path current = AppPaths.resolveDataDir();
        String info = I18n.tr("datadir.current", current.toAbsolutePath().toString())
                + "\n\n" + I18n.tr("datadir.hint");
        Object[] options = {
                I18n.tr("datadir.portable"),
                I18n.tr("datadir.user"),
                I18n.tr("datadir.custom"),
                I18n.tr("datadir.open"),
                I18n.tr("account.cancel")
        };
        int choice = JOptionPane.showOptionDialog(this, info, I18n.tr("datadir.title"),
                JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[4]);
        try {
            switch (choice) {
                case 0 -> {
                    AppPaths.writeMode(env, AppPaths.MODE_PORTABLE);
                    dataDirNote(AppPaths.portableDir(env));
                }
                case 1 -> {
                    AppPaths.writeMode(env, AppPaths.MODE_USER);
                    dataDirNote(AppPaths.userDir(env));
                }
                case 2 -> {
                    JFileChooser chooser = new JFileChooser();
                    chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
                    chooser.setDialogTitle(I18n.tr("datadir.custom"));
                    if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                        java.nio.file.Path chosen = chooser.getSelectedFile().toPath().toAbsolutePath();
                        AppPaths.writeMode(env, chosen.toString());
                        dataDirNote(chosen);
                    }
                }
                case 3 -> {
                    if (Desktop.isDesktopSupported()) {
                        Desktop.getDesktop().open(current.toFile());
                    } else {
                        statusLeft.setText(I18n.tr("preview.failed", "Desktop nicht verfuegbar"));
                    }
                }
                default -> { }
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, I18n.tr("datadir.err", String.valueOf(e.getMessage())),
                    I18n.tr("datadir.title"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void dataDirNote(java.nio.file.Path target) {
        JOptionPane.showMessageDialog(this,
                I18n.tr("datadir.saved", target.toAbsolutePath().toString()),
                I18n.tr("datadir.title"), JOptionPane.INFORMATION_MESSAGE);
    }

    /** M4-004: Vorschau-Modus umschalten (integriert / Standardbrowser), persistiert. */
    private void switchPreviewMode(String key) {
        this.previewMode = key;
        settings.put("ui.preview", key);
        statusLeft.setText(I18n.tr("preview." + key));
        StoredMessage m = selectedMessage();
        if (m != null) {
            onMessageSelected();
        }
    }

    /** true, wenn der aktuell gewaehlte Ordner der Papierkorb ist. */
    private boolean isTrashSelected() {
        return "folder.trash".equals(folderKeyByDisplay.get(currentFolderDisplay));
    }

    /** M4-008: Mail aus dem Papierkorb zurueckholen. */
    private void restoreSelected() {
        StoredMessage m = selectedMessage();
        if (m == null) {
            statusRight.setText(I18n.tr("status.noselection"));
            return;
        }
        if (!isTrashSelected()) {
            statusLeft.setText(I18n.tr("status.nottrash"));
            return;
        }
        try {
            store.restore(m.id());
            statusLeft.setText(I18n.tr("status.restored", m.subject()));
            // R-004: Wiederherstellen auch auf dem Server spiegeln (DELETED=false).
            pushFlagRemote(List.of(m), null, false);
            reloadMessages();
        } catch (SQLException e) {
            statusLeft.setText(I18n.tr("sync.fail", m.subject(), e.getMessage()));
        }
    }

    /** M4-008: Papierkorb des aktuellen Kontos endgueltig leeren. */
    private void emptyTrash() {
        if (accountId < 0 || !isTrashSelected()) {
            statusLeft.setText(I18n.tr("status.nottrash"));
            return;
        }
        try {
            int pending = store.countDeletedInAccount(accountId);
            if (pending == 0) {
                statusLeft.setText(I18n.tr("trash.empty.none"));
                return;
            }
            int ok = JOptionPane.showConfirmDialog(this, I18n.tr("trash.empty.confirm", pending),
                    I18n.tr("trash.empty.title"), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (ok != JOptionPane.YES_OPTION) return;
            int removed = store.purgeDeletedInAccount(accountId);
            statusLeft.setText(I18n.tr("status.trash.emptied", removed));
            reloadMessages();
        } catch (SQLException e) {
            statusLeft.setText(I18n.tr("sync.fail", "-", e.getMessage()));
        }
    }

    private List<StoredMessage> visibleRows() {
        List<StoredMessage> out = new ArrayList<>();
        for (int i = 0; i < messageTable.getRowCount(); i++) {
            out.add(tableModel.rowAt(messageTable.convertRowIndexToModel(i)));
        }
        return out;
    }

    /** M4-008: dauerhafter Sync-Status des aktiven Kontos (aus UiSettings, ueberlebt Neustart). */
    private void updateSyncStatusLabel() {
        if (syncStatusLabel == null) return;
        String name = currentAccountName;
        if (name == null) {
            syncStatusLabel.setText("");
            syncStatusLabel.setToolTipText(null);
            return;
        }
        String raw = settings.get("sync.status." + name, "");
        if (raw.isBlank()) {
            syncStatusLabel.setText(I18n.tr("sync.status.never"));
            syncStatusLabel.setToolTipText(null);
            return;
        }
        String[] parts = raw.split("\\|", 3);
        boolean ok = "ok".equals(parts[0]);
        String when = parts.length > 1 ? formatSyncTime(parts[1]) : "?";
        String detail = parts.length > 2 ? parts[2] : "";
        syncStatusLabel.setText(ok
                ? I18n.tr("sync.status.ok", when)
                : I18n.tr("sync.status.fail", when));
        syncStatusLabel.setToolTipText(ok
                ? I18n.tr("sync.status.ok.tip", name, detail)
                : I18n.tr("sync.status.fail.tip", name, detail));
        syncStatusLabel.setForeground(ok ? new Color(0x2E7D32) : new Color(0xC62828));
    }

    private static String formatSyncTime(String epochMillis) {
        try {
            java.time.Instant t = java.time.Instant.ofEpochMilli(Long.parseLong(epochMillis));
            return java.time.format.DateTimeFormatter.ofPattern("dd.MM. HH:mm")
                    .withZone(java.time.ZoneId.systemDefault()).format(t);
        } catch (NumberFormatException e) {
            return "?";
        }
    }

    private void updateStatus() {
        int n = tableModel.getRowCount();
        String folder = currentFolderDisplay == null ? "-" : currentFolderDisplay;
        if (pageCount > 1) {
            statusLeft.setText(I18n.tr("status.count", n, folder)
                    + "  ·  " + I18n.tr("paging.page", pageIndex + 1, pageCount));
        } else {
            statusLeft.setText(I18n.tr("status.count", n, folder));
        }
        if (prevPageBtn != null) prevPageBtn.setEnabled(pageIndex > 0);
        if (nextPageBtn != null) nextPageBtn.setEnabled(pageIndex < pageCount - 1);
    }

    /** M4-004: Seitenwechsel in der Mail-Liste. */
    private void changePage(int delta) {
        int target = pageIndex + delta;
        if (target < 0 || target >= pageCount) return;
        pageIndex = target;
        reloadMessages();
        messageTable.clearSelection();
        readerView.clear();
    }

    /**
     * M4-003/M4-008: Alle Konten mit echten Zugangsdaten im Hintergrund abrufen.
     * Netzwerk-IO läuft im SwingWorker, die Statuszeile zeigt Fortschritt und Ergebnis.
     */
    private void syncAllAccounts() {
        List<MailStore.StoredAccount> accounts;
        try {
            accounts = store.listAccounts().stream().filter(SyncService::hasCredentials).toList();
        } catch (SQLException e) {
            statusLeft.setText(I18n.tr("sync.fail", "-", e.getMessage()));
            return;
        }
        if (accounts.isEmpty()) {
            statusLeft.setText(I18n.tr("sync.noaccounts"));
            return;
        }
        statusLeft.setText(I18n.tr("sync.running"));
        final SyncService service = new SyncService();
        new SwingWorker<List<SyncService.SyncResult>, Void>() {
            @Override
            protected List<SyncService.SyncResult> doInBackground() {
                List<SyncService.SyncResult> out = new ArrayList<>();
                for (MailStore.StoredAccount acc : accounts) {
                    out.add(service.syncAccount(store, acc));
                }
                return out;
            }

            @Override
            protected void done() {
                StringBuilder sb = new StringBuilder();
                List<SyncService.SyncResult> results = new ArrayList<>();
                try {
                    results = get();
                    for (SyncService.SyncResult r : results) {
                        if (sb.length() > 0) sb.append("  ·  ");
                        sb.append(r.ok()
                                ? I18n.tr("sync.done", r.account(), r.fetched())
                                : I18n.tr("sync.fail", r.account(), r.error()));
                    }
                } catch (Exception e) {
                    sb.setLength(0);
                    sb.append(I18n.tr("sync.fail", "-", String.valueOf(e.getMessage())));
                }
                statusLeft.setText(sb.toString());
                // M4-008: Ergebnis je Konto persistieren und in der Statuszeile rechts anzeigen.
                try {
                    for (SyncService.SyncResult r : results) {
                        settings.put("sync.status." + r.account(),
                                (r.ok() ? "ok|" : "fail|") + System.currentTimeMillis() + "|"
                                        + (r.ok() ? String.valueOf(r.fetched()) : String.valueOf(r.error())));
                    }
                } catch (Exception ignored) { }
                updateSyncStatusLabel();
                reloadMessages();
            }
        }.execute();
    }

    private void showInfo(String what) {
        JOptionPane.showMessageDialog(this, what + ": Demo-Shell — " + I18n.tr("about.text"));
    }

    // ---------- F-mbox: Import ----------

    /**
     * F-mbox (26.12.2026): mbox-Datei in den lokalen Import-Ordner des aktiven
     * Kontos importieren. Datei-IO + Parsing laufen im SwingWorker.
     */
    private void importMbox() {
        if (accountId < 0) {
            statusLeft.setText(I18n.tr("import.none"));
            return;
        }
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle(I18n.tr("import.choose"));
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("mbox", "mbox", "mbx"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        final java.nio.file.Path file = fc.getSelectedFile().toPath();
        final long targetAccount = accountId;
        statusLeft.setText(I18n.tr("import.running"));
        new SwingWorker<MboxImporter.ImportResult, Void>() {
            @Override protected MboxImporter.ImportResult doInBackground() {
                return new MboxImporter().importMbox(store, targetAccount, file);
            }
            @Override protected void done() {
                try {
                    MboxImporter.ImportResult r = get();
                    if (!r.ok()) {
                        statusLeft.setText(I18n.tr("import.fail", r.error()));
                        return;
                    }
                    statusLeft.setText(I18n.tr("import.done", r.imported(), r.failed()));
                    loadData();
                    // Import-Ordner sichtbar machen und auswaehlen.
                    folderList.setSelectedValue(MailStore.FOLDER_IMPORT, true);
                } catch (Exception e) {
                    statusLeft.setText(I18n.tr("import.fail", String.valueOf(e.getMessage())));
                }
            }
        }.execute();
    }

    // ---------- F-ClamAV: Virenscan fuer Anhaenge ----------

    /** Scanner aus den aktuellen Einstellungen (fuer AttachmentBar, je Aufruf frisch). */
    private ClamAvScanner clamavScanner() {
        int port;
        try {
            port = Integer.parseInt(settings.get("clamav.port", String.valueOf(ClamAvScanner.DEFAULT_PORT)));
        } catch (NumberFormatException e) {
            port = ClamAvScanner.DEFAULT_PORT;
        }
        return new ClamAvScanner(clamavOn, settings.get("clamav.host", ClamAvScanner.DEFAULT_HOST), port);
    }

    /** Menue-Checkbox: Virenscan an/aus, persistiert. */
    private void setClamavEnabled(boolean on) {
        clamavOn = on;
        settings.put("clamav.enabled", String.valueOf(on));
        statusLeft.setText(I18n.tr(on ? "clamav.enabled.on" : "clamav.enabled.off"));
    }

    /** Host/Port des clamd einstellen und Erreichbarkeit im Hintergrund pruefen. */
    private void openClamavDialog() {
        JTextField host = new JTextField(settings.get("clamav.host", ClamAvScanner.DEFAULT_HOST), 16);
        JTextField port = new JTextField(settings.get("clamav.port", String.valueOf(ClamAvScanner.DEFAULT_PORT)), 6);
        JPanel panel = new JPanel(new BorderLayout(6, 6));
        JPanel fields = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        fields.add(new JLabel(I18n.tr("clamav.host")));
        fields.add(host);
        fields.add(new JLabel(I18n.tr("clamav.port")));
        fields.add(port);
        // M4-017: Virenscanner-Test direkt im Dialog (VERSION + EICAR-Teststream).
        JButton testBtn = new JButton(I18n.tr("clamav.test"));
        JLabel testResult = new JLabel(" ");
        testBtn.addActionListener(e -> {
            testResult.setText(I18n.tr("clamav.test.running"));
            runClamavSelfTest(host.getText(), port.getText(), testResult::setText);
        });
        fields.add(testBtn);
        panel.add(fields, BorderLayout.CENTER);
        panel.add(testResult, BorderLayout.SOUTH);
        if (JOptionPane.showConfirmDialog(this, panel, I18n.tr("clamav.title"),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        final String h = host.getText().isBlank() ? ClamAvScanner.DEFAULT_HOST : host.getText().trim();
        int p;
        try {
            p = Integer.parseInt(port.getText().trim());
            if (p <= 0 || p > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            p = ClamAvScanner.DEFAULT_PORT;
        }
        settings.put("clamav.host", h);
        settings.put("clamav.port", String.valueOf(p));
        final int fp = p;
        // Nach dem Speichern: Anbindungstest inkl. EICAR (statt nur VERSION).
        runClamavSelfTest(h, String.valueOf(fp), statusLeft::setText);
    }

    /**
     * M4-017: prueft im Hintergrund, ob clamd erreichbar ist und den EICAR-Teststream
     * als FOUND meldet (Engine + Signaturen + Protokoll). Ergebnis geht an sink.
     */
    private void runClamavSelfTest(String hostText, String portText, java.util.function.Consumer<String> sink) {
        final String h = hostText == null || hostText.isBlank()
                ? ClamAvScanner.DEFAULT_HOST : hostText.trim();
        int p;
        try {
            p = Integer.parseInt(portText == null ? "" : portText.trim());
            if (p <= 0 || p > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            p = ClamAvScanner.DEFAULT_PORT;
        }
        final int fp = p;
        new SwingWorker<ClamAvScanner.SelfTest, Void>() {
            @Override protected ClamAvScanner.SelfTest doInBackground() {
                return ClamAvScanner.selfTest(h, fp);
            }
            @Override protected void done() {
                try {
                    ClamAvScanner.SelfTest r = get();
                    if (r.ok()) {
                        sink.accept(I18n.tr("clamav.test.ok",
                                r.version() == null ? "?" : r.version(),
                                r.signature() == null ? "?" : r.signature()));
                    } else {
                        sink.accept(I18n.tr("clamav.test.fail", r.response() == null ? "?" : r.response()));
                    }
                } catch (Exception e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    sink.accept(I18n.tr("clamav.test.fail", String.valueOf(cause.getMessage())));
                }
            }
        }.execute();
    }





    // ---------- M4-023: Zaehler an der Ordnerliste ----------

    /** Aktualisiert Gesamt-/Ungelesen-Zaehler je Ordner (Spalte links im Baum). */
    private void refreshFolderStats() {
        folderStats.clear();
        if (folderStatsAccount <= 0) {
            folderList.repaint();
            return;
        }
        try {
            Map<Long, int[]> byId = store.folderStats(accountId);
            int[] deleted = store.deletedStats(accountId);
            for (Map.Entry<String, Long> e : folders.entrySet()) {
                String key = folderKeyByDisplay.get(e.getKey());
                if ("folder.trash".equals(key)) {
                    folderStats.put(e.getKey(), deleted);
                } else {
                    int[] c = byId.get(e.getValue());
                    folderStats.put(e.getKey(), c == null ? new int[]{0, 0} : c);
                }
            }
        } catch (SQLException ignored) {
            // Zaehler sind Komfort: Fehler nicht in die UI durchreichen
        }
        folderList.repaint();
    }

    // ---------- M4-024: mbox-Export ----------

    /** Aktuellen Ordner als mbox-Datei exportieren (SwingWorker). */
    private void exportMbox() {
        if (accountId < 0 || currentFolderDisplay == null) {
            statusLeft.setText(I18n.tr("export.none"));
            return;
        }
        Long fid = folders.get(currentFolderDisplay);
        if (fid == null) return;
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle(I18n.tr("export.choose"));
        fc.setSelectedFile(new java.io.File("mailclient-export.mbox"));
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("mbox", "mbox", "mbx"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        final java.nio.file.Path out = fc.getSelectedFile().toPath();
        final long folderId = fid;
        statusLeft.setText(I18n.tr("export.running"));
        new SwingWorker<Integer, Void>() {
            @Override protected Integer doInBackground() throws Exception {
                return new de.metis.mail.sync.MboxExporter().exportFolder(store, folderId, out);
            }
            @Override protected void done() {
                try {
                    statusLeft.setText(I18n.tr("export.done", get(), out.getFileName().toString()));
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    statusLeft.setText(I18n.tr("export.fail", String.valueOf(cause.getMessage())));
                }
            }
        }.execute();
    }

    // ---------- M4-019: globale Schriftgroesse ----------

    /** + / - in der Menueleiste: skaliert die ganze Anwendung inkl. Vorschau. */
    private void changeFontScale(int delta) {
        int next = UiFontScale.clamp(UiFontScale.percent() + delta);
        if (next == UiFontScale.percent()) return;
        UiFontScale.setPercent(next);
        settings.put("ui.fontScale", String.valueOf(next));
        buildMenus();
        UiFontScale.apply(this);
        UiFontScale.applyDefaults();
        applyLayout();
        int row = messageTable.getSelectedRow();
        if (row >= 0) onMessageSelected();
        revalidate();
        repaint();
    }

    // ---------- M4-021: Komplett-Virenscan aller Nachrichten ----------

    private boolean virusScanAllRunning;

    /** Menue Datei -> Alle Nachrichten auf Viren scannen: prueft alle Anhaenge via ClamAV. */
    private void scanAllMessagesForViruses() {
        if (virusScanAllRunning) {
            statusLeft.setText(I18n.tr("clamav.scanall.busy"));
            return;
        }
        if (!clamavOn) {
            statusLeft.setText(I18n.tr("clamav.scanall.off"));
            JOptionPane.showMessageDialog(this, I18n.tr("clamav.scanall.off"),
                    I18n.tr("clamav.scanall.title"), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        virusScanAllRunning = true;
        statusLeft.setText(I18n.tr("clamav.scanall.running"));
        new SwingWorker<VirusScanSummary, Integer>() {
            @Override protected VirusScanSummary doInBackground() throws Exception {
                List<MailStore.AttachmentRef> refs = store.listAllAttachments();
                ClamAvScanner scanner = clamavScanner();
                int clean = 0, infected = 0, unavailable = 0, i = 0;
                List<String> bad = new ArrayList<>();
                for (MailStore.AttachmentRef ref : refs) {
                    i++;
                    byte[] data;
                    try {
                        data = store.readAttachment(ref.attachment());
                    } catch (Exception ex) {
                        data = null;
                    }
                    ClamAvScanner.Result r = data == null
                            ? new ClamAvScanner.Result(ClamAvScanner.Status.UNAVAILABLE, "Datei fehlt")
                            : scanner.scan(data);
                    switch (r.status()) {
                        case CLEAN -> clean++;
                        case INFECTED -> {
                            infected++;
                            bad.add(ref.subject() + " — " + ref.attachment().fileName() + ": " + r.detail());
                        }
                        case UNAVAILABLE -> unavailable++;
                        default -> { }
                    }
                    if (i % 5 == 0) publish(i);
                }
                return new VirusScanSummary(refs.size(), clean, infected, unavailable, bad);
            }
            @Override protected void process(java.util.List<Integer> chunks) {
                statusLeft.setText(I18n.tr("clamav.scanall.running.n", chunks.get(chunks.size() - 1)));
            }
            @Override protected void done() {
                virusScanAllRunning = false;
                try {
                    VirusScanSummary s = get();
                    if (s.total() == 0) {
                        statusLeft.setText(I18n.tr("clamav.scanall.none"));
                        JOptionPane.showMessageDialog(MailFrame.this, I18n.tr("clamav.scanall.none"),
                                I18n.tr("clamav.scanall.title"), JOptionPane.INFORMATION_MESSAGE);
                        return;
                    }
                    String summary = I18n.tr("clamav.scanall.result",
                            s.total(), s.clean(), s.infected(), s.unavailable());
                    statusLeft.setText(summary);
                    StringBuilder sb = new StringBuilder(summary);
                    for (String b : s.infectedItems()) sb.append("\n• ").append(b);
                    JOptionPane.showMessageDialog(MailFrame.this, sb.toString(),
                            I18n.tr("clamav.scanall.title"),
                            s.infected() > 0 ? JOptionPane.WARNING_MESSAGE : JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    statusLeft.setText(I18n.tr("clamav.scanall.fail", String.valueOf(cause.getMessage())));
                }
            }
        }.execute();
    }

    /** Ergebnis des Komplett-Virenscans. */
    private record VirusScanSummary(int total, int clean, int infected, int unavailable,
                                    List<String> infectedItems) { }

    // ---------- M4-018: Update-Funktion (GitHub Releases) ----------

    /** Menue Hilfe -> Nach Updates suchen: prueft GitHub Releases, bietet Download + Neustart an. */
    private void checkForUpdates() {
        statusLeft.setText(I18n.tr("update.checking"));
        new SwingWorker<ReleaseInfo, Void>() {
            @Override protected ReleaseInfo doInBackground() throws Exception {
                return new ReleaseClient().latest();
            }
            @Override protected void done() {
                try {
                    ReleaseInfo rel = get();
                    String current = AppVersion.current();
                    if (!Semver.isNewer(rel.tagName(), current)) {
                        statusLeft.setText(I18n.tr("update.upToDate", current));
                        JOptionPane.showMessageDialog(MailFrame.this, I18n.tr("update.upToDate", current),
                                I18n.tr("update.title"), JOptionPane.INFORMATION_MESSAGE);
                        return;
                    }
                    // M4-028: Slim-JAR aktualisiert nur das Slim-JAR, Fat-JAR das volle.
                    ReleaseInfo.Asset jar = rel.findJar(UpdateInstaller.runningSlim());
                    if (jar == null) {
                        JOptionPane.showMessageDialog(MailFrame.this, I18n.tr("update.noasset", rel.tagName()),
                                I18n.tr("update.title"), JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    int opt = JOptionPane.showConfirmDialog(MailFrame.this,
                            I18n.tr("update.available", rel.tagName(), current),
                            I18n.tr("update.title"), JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
                    if (opt == JOptionPane.YES_OPTION) downloadAndInstall(jar, rel.tagName());
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    String msg = I18n.tr("update.check.fail", String.valueOf(cause.getMessage()));
                    statusLeft.setText(msg);
                    JOptionPane.showMessageDialog(MailFrame.this, msg,
                            I18n.tr("update.title"), JOptionPane.WARNING_MESSAGE);
                }
            }
        }.execute();
    }

    /** Laedt das Release-JAR (SHA-256-geprueft) und bietet den Neustart an. */
    private void downloadAndInstall(ReleaseInfo.Asset asset, String tag) {
        statusLeft.setText(I18n.tr("update.downloading", tag, 0));
        new SwingWorker<Path, Integer>() {
            private int lastBucket = -1;
            @Override protected Path doInBackground() throws Exception {
                Path dir = UpdateInstaller.updatesDir();
                return new ReleaseClient().download(asset, dir, bytes -> {
                    if (asset.size() > 0) {
                        int pct = (int) Math.min(100, bytes * 100 / asset.size());
                        int bucket = pct / 5;
                        if (bucket != lastBucket) {
                            lastBucket = bucket;
                            publish(pct);
                        }
                    }
                });
            }
            @Override protected void process(java.util.List<Integer> chunks) {
                statusLeft.setText(I18n.tr("update.downloading", tag, chunks.get(chunks.size() - 1)));
            }
            @Override protected void done() {
                try {
                    Path jar = get();
                    statusLeft.setText(I18n.tr("update.ready", jar.getFileName().toString()));
                    int opt = JOptionPane.showConfirmDialog(MailFrame.this,
                            I18n.tr("update.restart.confirm", tag), I18n.tr("update.title"),
                            JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
                    if (opt == JOptionPane.YES_OPTION) {
                        try {
                            UpdateInstaller.relaunch(jar, AppPaths.resolveDataDir());
                            System.exit(0);
                        } catch (Exception launchEx) {
                            JOptionPane.showMessageDialog(MailFrame.this,
                                    I18n.tr("update.download.failed", String.valueOf(launchEx.getMessage())),
                                    I18n.tr("update.title"), JOptionPane.WARNING_MESSAGE);
                        }
                    }
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    String msg = I18n.tr("update.download.failed", String.valueOf(cause.getMessage()));
                    statusLeft.setText(msg);
                    JOptionPane.showMessageDialog(MailFrame.this, msg,
                            I18n.tr("update.title"), JOptionPane.WARNING_MESSAGE);
                }
            }
        }.execute();
    }

    /** M4-018: stiller Start-Check (max. 1x/Tag; abschaltbar per update.checkOnStartup=false). */
    private void scheduleStartupUpdateCheck() {
        if ("false".equals(settings.get("update.checkOnStartup", "true"))) return;
        long last = 0;
        try {
            last = Long.parseLong(settings.get("update.lastCheck", "0"));
        } catch (NumberFormatException ignored) { }
        if (System.currentTimeMillis() - last < 24L * 60 * 60 * 1000) return;
        new SwingWorker<ReleaseInfo, Void>() {
            @Override protected ReleaseInfo doInBackground() throws Exception {
                ReleaseInfo rel = new ReleaseClient().latest();
                settings.put("update.lastCheck", String.valueOf(System.currentTimeMillis()));
                return rel;
            }
            @Override protected void done() {
                try {
                    ReleaseInfo rel = get();
                    if (Semver.isNewer(rel.tagName(), AppVersion.current())) {
                        statusLeft.setText(I18n.tr("update.available.status", rel.tagName()));
                    }
                } catch (Exception ignored) {
                    // offline / Rate-Limit: still bleiben
                }
            }
        }.execute();
    }

    /** Farbschema (Hell/Dunkel/Automatisch) zur Laufzeit wechseln, persistieren, neu aufbauen. */
    public void switchTheme(String key) {
        themeKey = key;
        Theme.set(key);
        settings.put("ui.theme", key);
        SwingUtilities.updateComponentTreeUI(this);
        applyLayout();
        reloadMessages();
        int v = messageTable.getSelectedRow();
        if (v >= 0) onMessageSelected();
        statusRight.setText(I18n.tr("theme.active", I18n.tr("theme." + Theme.mode())));
        repaint();
    }

    /** Look&Feel zur Laufzeit wechseln und Persistenz aktualisieren. */
    public void switchLookFeel(String key) {
        try {
            String active = LookFeel.apply(key);
            lookKey = key;
            settings.put("ui.laf", key);
            SwingUtilities.updateComponentTreeUI(this);
            applyLayout();
            statusRight.setText(I18n.tr("look.active", active));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    I18n.tr("look.fail", ex.getMessage()), I18n.tr("menu.view.look"), JOptionPane.WARNING_MESSAGE);
        }
    }

    /** Kopfzeilen-Mail selektieren (für automatisierte Screenshots/Tests). */
    public void selectFirstMessage() {
        if (messageTable.getRowCount() > 0) {
            messageTable.setRowSelectionInterval(0, 0);
            messageTable.requestFocusInWindow();
        }
    }

    /** Für Screenshot-Läufe: Compose-Aktionen auslösbar machen. */
    public void triggerCompose(String mode) {
        switch (mode) {
            case "reply" -> replyToSelected();
            case "forward" -> forwardSelected();
            default -> openCompose();
        }
    }

    /** Für Screenshot-Läufe: Konto-Dialog öffnen (modal, Timer für Shot vorher starten). */
    public void triggerAccountDialog() {
        openAccountDialog();
    }

    /** Für Screenshot-Läufe: Layout + Sprache von außen setzen. */
    public void configureFor(String layoutName, String lang) {
        LayoutPreset p = LayoutPreset.fromString(layoutName);
        if (!p.name().equals(layout.name())) switchLayout(p);
        if (lang != null && !lang.equals(I18n.language())) switchLanguage(lang);
    }
}
