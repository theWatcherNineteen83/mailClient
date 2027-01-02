# CLAUDE.md — Orientierung für Claude (und andere Agenten) in diesem Repo

> Lies zuerst `.specify/review-2026-12-26.md` (verifizierte Befundlage) und `.specify/tasks.md`
> (Status + Next Actions). Dieses File hier ist die Kurzreferenz, damit keine Missverständnisse
> zwischen Doku und Code entstehen.

## Was das Projekt ist

Modularer Java-Mail-Client (Java 17+, entwickelt mit JDK 25 / Gradle 9.9), Swing-Desktop-UI.
Module: `core` (Modell, Security, Spam, Storage-Utils), `protocol` (IMAP/POP3/SMTP via Jakarta
Mail), `storage` (SQLite-MailStore, Sync, Threading), `desktop` (Swing-Shell + Fat-Jar).
Öffentliches Repo: keine echten personenbezogenen Daten in Code, Demo-Daten oder Screenshots.

## Bauen & Testen (einzige Abnahme)

```bash
GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build   # kompiliert + alle JUnit-5-Tests
./gradlew :desktop:fatJar                          # MailClient-<Version>.jar (JDK 17+ startbar)
./gradlew :desktop:slimJar                         # MailClient-<Version>-slim.jar (M4-027, ~2,6 MB)
./gradlew :desktop:extJar                          # MailClient-<Version>-ext.jar (M4-028, WebKit + fremde SQLite-Natives)
```

- JDK 17+ nötig; auf kali stirbt der Gradle-Daemon mit Default-Heap → `--no-daemon` + 3g.
- CI: `.github/workflows/build.yml` baut bei jedem Push auf `main`; Tags `v*` erzeugen ein
  Release mit Jar. Testzahlen immer aus den JUnit-XML ableiten, nicht schätzen.
- Netzwerk-Tests laufen gegen GreenMail auf Loopback (unprivilegierte Ports), keine echten
  Server. Strato-Livetest ✅ 02.01.2027 erfolgreich durch Georg; Zugangsdaten bleiben außerhalb des Repos — nicht eigenmächtig nutzen.

## Verbindliche Dokumentationskette (spec-kit)

`.specify/constitution.md` → `spec.md` / `spec-ui.md` → `plan.md` → `tasks.md`.
Nach jeder Code-Änderung: betroffene tasks.md-Zeile mit Datum + Commit + Evidenz nachziehen,
README nur bei nutzersichtbarer Änderung. Phase 5b (R-001…R-017) UND Phase 5c
(F-ClamAV, F-FTS5, F-mbox) sind abgeschlossen (355 Tests grün, Commit 86e1827).
**M4-012/M4-013 (28.12.2026): Lesekopf + HTML-Vorschau via JavaFX WebView** (Commit 8b69dfc).
**M4-014 (28.12.2026): Sicherheitsprüfungen stufen Spam-Score hoch** (Schema v7, 404 Tests).
**M4-015…M4-026: Lesekopf-Spam-Score kompakt, JAR-Version aus dem Tag** (`MailClient-0.2.6.jar`),
**ClamAV-Selbsttest**, **Update-Funktion**, **Schriftgrößen-Steuerung** (UiFontScale,
ui.fontScale), **Anhang-Spalte**, **Komplett-Virenscan**, **Default/Kompakt**, **Ordnerzähler**,
**mbox-Export**, **Hilfe-Doku/Über** (HelpDialogs + help/documentation_*.html), **Datei-Menü neu**.
**M4-027 (02.01.2027):** schlankes JAR `MailClient-<Version>-slim.jar` (ohne JavaFX/WebKit,
nur SQLite-Natives fuer Windows/Linux x86_64; Update ueberspringt `-slim.jar`).
**M4-028 (02.01.2027):** Erweiterungs-JAR `MailClient-<Version>-ext.jar` (JavaFX/WebKit +
fremde SQLite-Natives); `Launcher` laedt Slim + Ext zusammen, wenn das Ext-JAR neben dem
Slim-JAR liegt; Update waehlt per `findJar(slim)` nur das passende JAR (nie `-ext.jar`).
Offen: **M5 Android** (Strato-Livetest ✅ 02.01.2027).

## Bekannte Fallen (Stand 26.12.2026 NACH Phase 5b + 5c)

Die Review-Befunde A/B/C1–C8/D/E/F1 sind behoben; Phase 5c (ClamAV/FTS5/mbox) ist
verdrahtet. M4-012…M4-026 sind seit 28.12.2026 fertig (404 Tests grün). Verbleibende Fakten
und neue Fallstricke — bitte nicht aus alten README-/tasks-Formulierungen ableiten:

1. **Header-Map ist unvollständig (weiterhin).** `MessageConverter.toMailMessage` kopiert nur
   6 Header (Message-ID, In-Reply-To, References, Authentication-Results, Return-Path,
   Content-Type). `From` steht nur im Modell (`getFrom()`). Das Spam-Scoring liest deshalb
   über `de.metis.mail.spam.MessageScoring` aus dem Modell (C1-Fix) — wer selbst Header
   liest, muss das wissen.
2. **Ordner-Namen sind deutsche Konstanten**, jetzt EINZIG in `MailStore.FOLDER_INBOX/SENT/
   ARCHIVE/TRASH` + `MailStore.DEFAULT_FOLDERS` definiert (`SyncService.INBOX_LOCAL` ist ein
   Alias). Anzeige über I18n. Remote-Mapping ist fix INBOX/Sent/Trash
   (`MailFrame.remoteFolderForMessage`), keine echten Server-Ordner.
3. **Eine geteilte SQLite-Connection** (`MailStore.conn`) für alle Threads — jetzt sind alle
   öffentlichen MailStore-Methoden `synchronized` (D6-Fix: serialisiert statt
   Connection-pro-Thread). Transaktionen schalten AutoCommit um; Zugriffe außerhalb des
   MailStore-Locks bleiben unsicher.
4. **`folders.last_uid` wird benutzt** (D1-Fix): IMAP-Sync ist UID-inkrementell
   (`fetchMessagesSinceUid`, FetchProfile-Prefetch), `last_uid` steigt nur vorwärts.
   **Achtung RFC 3501:** `UID FETCH (last+1):*` liefert ohne neue Mails die LETZTE Mail
   erneut (Range-Umkehr) — `ImapMailClient` filtert deshalb `UID > sinceUid`. Diesen Filter
   nicht entfernen; `ImapUidBatchTest` deckt das ab.
5. **Sanitizer ist ein linearer Zeichen-Scanner** (kein Regex mehr, B2/B3-Fix): kaputte Tags
   werden escaped/verworfen, keine Backtracking-Explosion. Die Browser-Vorschau hat
   zusätzlich CSP, die integrierte JEditorPane-Ansicht nicht.
6. **AttachmentPolicy prüft jetzt auch empfangene Anhänge beim Öffnen** (B1/B4-Fix):
   GESPERRT = Stopp, VERDAECHTIG = Rückfrage; Temp-Datei erst nach Freigabe, Name über
   `AttachmentNames.sanitize`. Blockliste inkl. bat/cmd/ps1/psm1/cpl. ClamAV-Scan ist
   weiterhin NICHT verdrahtet (F2-Backlog).
7. **Zwei Sync-EntryPoint-Klassen bleiben:** `db.SyncService` (App) und `sync.MailSyncService`
   (M3/Tests) — Scoring (`MessageScoring`) und Threading (`rethread`) sind aber vereinheitlicht
   (C1-Fix). Wer Sync-Logik ändert, muss beide Pfade prüfen.
8. **Zwei MailAddress-Typen — bewusst:** `model.MailAddress` ist ein strikter RFC-5322-Parser
   mit Validierung, `MailMessage.MailAddress` ein reines Name/E-Mail-DTO. Nicht ohne Grund
   zusammenlegen (C6, Javadoc-Querverweise).
9. **Demo-Daten sind fiktiv** (RFC-2606 `example.com`, Konto „Demo-Konto") und werden nur
   EINMAL gesät (`DemoData.seedOnce`, Marker in `ui_settings`) — ein gelöschtes Demo-Konto
   kommt nicht zurück (E-Fix).
10. **MboxSplitter trennt auf `From ` (RFC 4155)** und entstufft mboxrd (`>>From ` → genau
    ein `>` entfernen, F1-Fix). `MboxSplitter` hat weiterhin keinen Aufrufer in der App
    (Import-UI ist F-Backlog).
11. **Java-Textblöcke entfernen trailing Whitespace**, und der Zeilenumbruch direkt nach dem
    öffnenden `"""` ist Trenner, kein Inhalt. SQL per Textblock-Konkatenation braucht ein
    explizites Leerzeichen (`"SELECT " + COLS + " " + """…`), sonst entsteht `SELECTid…`.
12. **Spam-Scoring-Tests isolieren:** `missing_auth` gibt allein 20 Punkte — Tests müssen
    einen `Authentication-Results`-Header setzen, um einzelne Regeln zu prüfen.
13. **C8 erledigt (R-017):** `MailFrame` ist jetzt 1045 Zeilen (vorher 1529). Extrahiert:
    ToolBarAssembler, AttachmentNames, Debouncer, Sizes, MenuBarAssembler, LayoutAssembler,
    ReaderView, AttachmentBar, SpamPercentRenderer. MailFrame behält Datenladung, Aktionen,
    Sync, Flags, Paging, Status, Theme/LAF. Neue UI-Logik gehört in die passende Komponente,
    nicht zurück in MailFrame. Test-Falle: Scrollbar-Pfeile (`MetalScrollButton`) sind
    technisch `JButton` — Button-Zähltests müssen nach Label-Text filtern.
14. **FTS5-MATCH braucht den Tabellennamen, nicht den Alias:** `JOIN messages_fts f … f MATCH ?`
    wirft `no such column: f` — korrekt ist `messages_fts MATCH ?`. Der Fehler fiel erst
    im Test auf, weil `search()` still auf LIKE zurückfällt (WARNUNG im Log beachten).
    Nutzereingaben nie roh in MATCH — nur über `SearchQueryBuilder.ftsMatch` (gequotete
    Präfix-Tokens). Freie Volltextsuche = FTS ∪ LIKE (dedupliziert); Feldpräfixe bleiben LIKE.
15. **Attachment-Natur vor MIME-Typ:** `MessageConverter.extractContent` prüft zuerst
    Disposition/Dateiname — ein text/plain-Teil mit Dateiname ist ein ANHANG. Früher
    wurde er als Body geschluckt (Regression: MessageConverterTextAttachmentTest).
16. **ClamAV ist Fail-open (bewusst):** unerreichbarer clamd blockiert nichts
    (UNAVAILABLE + Statuszeile); nur INFECTED stoppt hart. Die AttachmentPolicy (R-009)
    läuft immer und VOR dem Scan; policy-blockierte Anhänge gehen nie zum Daemon.
    Schema ist v5 (FTS5); `MailStore.FOLDER_IMPORT` = „Import“ ist lokal — keine
    Flag-Spiegelung zum Server (`remoteFolderFor` → null).
17. **Schema v6 + Spam-Begründung (M4-012):** `messages.spam_reasons` (Format
    `key=points,key=points`) wird vom `MailSyncService` über `MessageScoring.explain()`
    gefüllt; `StoredMessage` hat neu `ccAddrs`/`spamReasons`. DemoData und ComposeDialog
    nutzen den 2-Arg-Konstruktor `new SyncItem(m, score)` → Begründung `NULL` (Lesekopf
    zeigt dann „Begründung nicht gespeichert“). Wer Score-Logik ändert: `SpamHeuristicScorer.explain`
    ist die Quelle, `score()` delegiert nur.
18. **Zwei Vorschau-Engines (M4-013):** `ReaderView` kennt nur `PreviewPane`;
    `FxHtmlPane` (JavaFX WebView/WebKit) lädt per `loadContent` (keine Basis-URL), JS ist aus,
    Links sind per CSS `pointer-events:none` deaktiviert, Inline-Bilder gehen als `data:`-URI
    rein; `SwingHtmlPane` (JEditorPane-Fallback) braucht `CidResolver.solveToFiles` (file://),
    weil JEditorPane keine data:-URIs kann. Tests dürfen `FxHtmlPane` **nicht headless**
    instanziieren (JavaFX-Toolkit braucht Display) — `ReaderView`-Standardkonstruktor nutzt
    deshalb Swing; Live-Probe unter xvfb oder `-Dmailclient.preview.engine=swing`.
    Das Fat-Jar enthält Linux-WebKit-Natives (~72 MB) und fällt auf anderen Plattformen
    automatisch auf Swing zurück.
19. **Sanitizer erlaubt seit M4-013 gefilterte Inline-Styles:** `style`-Attribut läuft durch
    `HtmlSanitizer.sanitizeStyle` (Eigenschaften-Whitelist, kein `url()`, `expression`,
    `javascript`, `behavior`, `@import`, `\`/comments); `<style>`-Blöcke und `<script>`
    bleiben entfernt. Neue Tags h1–h6/blockquote/pre/… und Tabellen-Attribute
    (colspan/rowspan/align/bgcolor/border/cellpadding/cellspacing) werden validiert.
    Wer weitere Properties/Tags braucht: nur mit Test in `HtmlSanitizerStyleTest` + XSS-Korpus.
20. **`ReaderView.component()`** (nicht mehr `scrollPane()`) liefert Lesekopf (`MailHeaderView`)
    + Badge + Vorschau; `AttachmentBar.wrap` nimmt `JComponent`. Umschalter-Zustand:
    `ui_settings` Key `reader.header.detailed` (Default false = Minimalform).
21. **Auth-Spam-Regel (M4-014):** `MessageScoring.explain()` hebt den Score nach
    `SecurityBadge.failedChecks(auth_spf,dmarc)` an: ≥2 gemeldete, nicht bestandene
    Prüfungen → Untergrenze 65 (Spam), 1 → 30 (Spamverdacht). Nicht im
    `Authentication-Results`-Header genannte Protokolle zählen **nicht** als Fehlschlag;
    ohne Prüfwerte keine Hochstufung. Bestandsdaten werden beim Upgrade auf Schema **v7**
    in `MailStore.backfillAuthSpamPolicy()` einmalig angehoben. Wer die Schwellen ändert:
    `MessageScoring.AUTH_SPAM_SCORE`/`AUTH_SUSPECT_SCORE`; die Liste färbt >60 rot/≥30 orange
    (SpamPercentRenderer), der Lesekopf <30/<60.
22. **JAR-Version (M4-016):** `desktop/build.gradle` setzt `archiveVersion` auf
    `APP_VERSION` (CI: Tag ohne führendes `v`) bzw. `project.version` (Root, aktuell 0.2.4).
    Beim Release-Tag also `MailClient-0.2.4.jar`; Workflow-Glob `MailClient-*.jar` — wer
    den Dateinamen fest verdrahtet, bricht den Release.
23. **ClamAV-Selbsttest (M4-017):** `ClamAvScanner.selfTest(host, port)` = VERSION +
    EICAR-INSTREAM (muss `FOUND` liefern). `ClamdClient.streamScan` sendet real
    `nINSTREAM\n` (clamd-Eigenart!) — Mock-Server müssen `INSTREAM` UND `nINSTREAM`
    akzeptieren, sonst antworten sie `ERROR` (Testfalle in ClamAvSelfTestTest gelöst).
    Dialog: „Testen“ + automatisch nach Speichern; Fail-open-Verhalten von `scan()` bleibt.
24. **Update-Funktion (M4-018):** `ReleaseClient` spricht die GitHub-API (`/releases/latest`),
    prüft SHA-256 gegen `asset.digest` (fehlt er → Abbruch) und legt das JAR unter
    `<Datenordner>/updates/` ab. Der Neustart läuft über `-Dmailclient.waitForPid=<alte PID>`
    (MailDesktopApp wartet, bevor DB/GUI starten) + `-Dmailclient.data`. Version kommt aus
    Manifest `Implementation-Version` (Fat-Jar: `APP_VERSION`), Test-Override
    `-Dmailclient.version`. Einstellungen: `update.lastCheck`, `update.checkOnStartup`.
    `update.lastCheck` setzt der Start-Check erst nach erfolgreicher API-Antwort (max. 1×/24 h).
25. **`ServerSocket.close()` weckt blockiertes `accept()` nicht zuverlässig** (JDK-abhängig,
    lokal JDK 25 vs. CI Temurin 21): Der Mock-Listener kann nach close() weiter
    Antworten liefern. „Unerreichbarer Server“-Tests deshalb mit einem Port bauen,
    der NIE einen Listener hatte (Probe-`ServerSocket(0)` ohne Accept-Thread binden,
    Port merken, schließen) — nicht den laufenden Mock schließen und hoffen.

26. **LayoutPreset (M4-022):** nur noch `DEFAULT` und `COMPACT` (ehemals FOXMAIL, umbenannt
    wegen Namensrechten). `fromString` migriert Altwert `FOXMAIL` → COMPACT und entfernte
    Presets (THUNDERBIRD/OUTLOOK/GMAIL) → DEFAULT; nicht wieder Fälle ergänzen, ohne
    `LayoutAssemblerTest` und `spec-ui.md` §2 zu pflegen. i18n-Keys: `menu.view.layout.compact`,
    `compact.hint`.
27. **Globale Schriftgröße (M4-019):** `UiFontScale` (80–160 %, Schritt 10) speichert die
    Basisschrift je JComponent als Client-Property `mailclient.baseFont`, damit mehrfaches
    Anwenden nicht kumuliert. `apply()` muss Sonderfälle `JFrame/JDialog` → RootPane,
    `JMenuBar` (kein Container!) → `getMenu(i)`, `JMenu` → `getMenuComponents()` behandeln.
    WebView bekommt den Faktor als `WebView.setZoom`, SwingHtmlPane per CSS. Persistenz
    `ui.fontScale`; nach Änderung wird der Menübaum neu gebaut und die Vorschau neu gerendert.
28. **Anhang-Spalte + Komplettscan (M4-020/021):** `StoredMessage.hasAttachment` kommt aus
    `EXISTS(...)` in beiden MESSAGE_COLS-Strings (Spalte 5, 📎 nicht mit Spam-Spalte 4
    verwechseln). `MailStore.listAllAttachments()` liefert `AttachmentRef` für den
    Komplett-Virenscan; der Komplettscan braucht `clamav.enabled` und meldet
    sauber/infiziert/nicht prüfbar (Fail-open bei totem clamd bleibt).

29. **Menü-Umbau + Hilfe-Doku (M4-025/026):** `MenuBarAssembler.Actions` hat jetzt 31 Komponenten
    (zuletzt exportMbox, clamavInstallHelp, documentation); die beiden Kompat-Konstruktoren
    (22/25 Args) setzen die neuen auf No-op — Tests nutzen sie weiter. Datei-Menü: Mails
    abrufen, E-Mail-Konto▸, Virenscanner▸ (Checkbox „Virenscan aktiv“, Einstellungen,
    Installieren…, Alle Nachrichten prüfen), Datenordner, Beenden. Hilfe-Doku liegt als
    HTML-Ressource `desktop/src/main/resources/help/documentation_{de,en}.html` im Jar;
    `HelpDialogs` rendert sie in JEditorPane (Links → Systembrowser). Ordnerzähler:
    `MailStore.folderStats(accountId)`/deletedStats + Renderer in MailFrame; mbox-Export:
    `MboxExporter.exportFolder` (mboxrd-Escaping, multipart, 500er-Seiten).
## Konventionen

- Commit-Stil: `feat(M4-xxx): …`, `fix(M4-xxx): …`, `docs: …` — deutsche Beschreibung,
  ASCII-Umlaute in Code-Kommentaren sind okay, Doku darf echte Umlaute.
- Tests: JUnit 5, pro Bugfix ein Regressionstest; GreenMail für Protokoll-Integration.
- UI-Texte ausschließlich über `I18n` (de/en), keine hartkodierten Strings im UI.
- Kein IO auf dem EDT (SwingWorker); Passwort-Entschlüsselung ist teuer (~40 ms/Konto, PBKDF2).
- Änderungen committen und pushen ist erlaubt (eigene Changes); Releases nur über Tag `v*`.
- Bei Unklarheit über Soll-Verhalten: `.specify/spec.md` / `spec-ui.md` lesen, sonst Georg
  fragen — nicht aus dem Alt-Code ableiten und stillschweigend festschreiben.
