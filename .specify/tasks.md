# Implementation Tasks

**Project:** Modular Java Mail Client (`de.metis.mail`)
**Author:** Prometheus (OpenClaw Agent)
**Date:** 11.10.2026 (letzte Änderung: 28.12.2026 — M4-012 Lesekopf + M4-013 HTML-Engine)
**Status:** In Arbeit — Review-Fixes (Phase 5b) vor M5

## Task Breakdown

### Phase 1: Core Foundation (M0)

| Task | Description | Status | Owner |
|---|---|---|---|
| M0-001 | Create Gradle multi-project repository structure | ✅ DONE | Prometheus (12.10.) |
| M0-002 | Implement MailAddress (RFC 5322 parsing, display, validation) | ✅ DONE | Metis |
| M0-003 | Implement MailMessage data model (From/To/Subject/Date/Body) | ✅ DONE | Metis |
| M0-004 | Implement HTML sanitizer (whitelist, no exceptions) | ✅ DONE | Prometheus (Bugfix 12.10.) |
| M0-005 | Implement attachment policy (type blocking, size limits) | ✅ DONE | Metis |
| M0-006 | Write unit tests for M0 modules | ✅ DONE | Prometheus (12.10., 44 JUnit-5-Tests grün) |

### Phase 2: Protocols (M1)

| Task | Description | Status | Owner |
|---|---|---|---|
| M1-001 | Implement IMAP protocol support via Jakarta Mail | ✅ DONE | Prometheus (12.10., `protocol`-Modul) |
| M1-002 | Implement SMTP protocol support via Jakarta Mail | ✅ DONE | Prometheus (12.10., `protocol`-Modul) |
| M1-003 | Implement basic authentication (username/password) | ✅ DONE | Prometheus (12.10., MailClientConfig) |
| M1-004 | Test against real IMAP/SMTP servers | ✅ DONE | Prometheus (12.10., GreenMail-Integrationstests: 4/4 grün, inkl. Round-Trip + Wrong-Password) |
| M1-005 | POP3-Unterstützung (auf Georgs Wunsch, 12.10.) | ✅ DONE | Prometheus (12.10., `Pop3MailClient` + 4 GreenMail-POP3-Tests: Fetch, Delete/Expunge, Wrong-Password, Not-Connected) |

### Phase 3: Security & Spam (M2)

| Task | Description | Status | Owner |
|---|---|---|---|
| M2-001 | Implement SPF/DKIM/DMARC header analysis | ✅ DONE | Prometheus (Bugfix 12.10.) |
| M2-002 | Implement local spam heuristic scoring | ✅ DONE | Prometheus (Bugfix 12.10.) |
| M2-003 | Implement ClamAV TCP client | ✅ DONE | Prometheus (Bugfix 12.10.) |
| M2-004 | Test security features against known attacks | ✅ DONE | Prometheus (12.10.: 27 XSS-Vektoren, 18 Attachment-Evasion-Cases, ClamdClient-Protokolltest gegen Mock-clamd inkl. EICAR + Chunk-Framing. 103 Tests gesamt, 0 Failures. Hinweis: auf kali läuft kein clamd — Spamfilter nutzt VirusTotal. Echter EICAR-Livetest optional nach clamav-daemon-Install) |

### Phase 4: Storage & Threading (M3)

| Task | Description | Status | Owner |
|---|---|---|---|
| M3-001 | Implement SQLite database schema | ✅ DONE | Prometheus (12.10., `storage`-Modul: MailStore mit accounts/folders/messages/attachments, WAL, Indizes, Attachments auf Disk) |
| M3-002 | Implement email sync logic | ✅ DONE | Prometheus (12.10., MailSyncService: IMAP+POP3 → Spam-Score → SQLite-Upsert, Dedupe per Message-ID) |
| M3-003 | Implement message threading | ✅ DONE | Prometheus (12.10., MessageThreader: JWZ-lite über References/In-Reply-To, zyklusfest, 10 Unit-Tests) |
| M3-004 | Optimize for large mailboxes (100K+ emails) | ✅ DONE | Prometheus (12.10., Perf-Test real gemessen: 100K Inserts 1,1 s (~94K msg/s), Deep-Page 82 ms, LIKE-Suche 58 ms, Voll-Read 458 ms) |

### Phase 5: Desktop UI (M4) — **Swing** (Vorgabe: `.specify/spec-ui.md`, Georg 12.10.2026)

| Task | Description | Status | Owner |
|---|---|---|---|
| M4-001 | Swing-UI-Shell: Hauptfenster, Menü, neues Modul `desktop/` | ✅ FERTIG 12.10.2026 | Prometheus |
| M4-002 | Pluggables Layout-System: `MailUILayout`-Interface + Presets Default/Thunderbird/Outlook/Gmail (+Foxmail), zur Laufzeit tauschbar, Wahl persistiert | ✅ FERTIG 12.10.2026 | Prometheus |
| M4-003 | Account-Verwaltung per UI: mehrere Konten (IMAP/POP3+SMTP), CRUD, Test-Login, Passwörter verschlüsselt gespeichert | 🟡 TEILWEISE 13.10.2026: **Anlage-Maske fertig** (Datei→E-Mail-Konto anlegen: Name, E-Mail, IMAP/POP3, Server/Port/Verschlüsselung Empfang+SMTP, Benutzer, Kennwort, Standard-Ports automatisch, Strato-Preset, Verbindungstest live, SQLite-Persistenz Schema v2 inkl. v1-Migration, AccountSchemaTest 4 Tests grün) ✅; Konto-Umschalter + Konten bearbeiten/loeschen per UI FERTIG 13.10.2026 (ComboBox-Umschalter in der Toolbar, Wechsel laedt Ordner + Mails des Kontos, Menue Datei -> Konto bearbeiten/loeschen mit Rueckfrage, MailStore.updateAccount/deleteAccount mit CASCADE, AccountCrudTest 3 Tests gruen, Commit fe43df0); echter Sync ins Postfach FERTIG 13.10.2026 (SyncService + Menü „Mails synchronisieren“, SwingWorker, Commit 4a03945), Passwort-Verschlüsselung (Metis-Ziel MailKeyring läuft) (aktuell Klartext in SQLite — Keyring folgt) | Prometheus |
| M4-004 | Mail-Liste + Lesebereich: Sortierung, Paging, HTML saniert via JEditorPane, Header + SPF/DKIM/DMARC-Badge, Spam-Ampel | 🟡 TEILWEISE 12.10.2026: Liste/Leser/sanitiertes HTML/Spam-Ampel als Prozent (0-100, Schwellen 30/60) ✅; **SPF/DKIM/DMARC-Ampel FERTIG 13.10.2026** (Schema v3: auth_spf/auth_dkim/auth_dmarc je Mail, Migration v2→v3, Badge im Leser mit Label/Farbe/Tooltip, AuthResultsStorageTest 2 Tests, Commit 7a69c98) ✅; **Paging-UI FERTIG 18.10.2026** — 500er-Seiten aus dem Store (countMessages/countDeleted + listMessages/listDeleted mit Offset), Buttons Zurueck/Weiter in der Toolbar, Seitenzustand in der Statuszeile (Seite X von Y), Ruecksetzen bei Ordner-/Kontowechsel, Suche bleibt ungepagte Trefferliste; i18n-Keys paging.* in de+en; Build gruen, 217 Tests, 0 Failures (Commit e1de682) | Prometheus |
| M4-005 | Threading als Option: flache Liste ↔ Konversations-Gruppierung umschaltbar (Backend: MessageThreader/thread_id) | 🟡 TEILWEISE — Backend fertig 12.10.2026, aber **nicht verdrahtet**: `applyThreadIds`/`MessageThreader` werden nur in Tests aufgerufen, im App-Pfad bleibt `thread_id` leer (Review 26.12.2026, A7) **→ behoben in Phase 5b (26.12.2026): R-007.** | Prometheus |
| M4-006 | Suche + Attachments: Suchfeld (SQLite-Suche), Attachments anzeigen/oeffnen/speichern | ✅ FERTIG 17.10.2026: Suchfeld + Schnellfilter (SQLite, Feld-Praefixe) ✅; **Attachment-UI FERTIG** — Anhang-Leiste unter dem Leser (Anzahl, Liste mit Groesse/MIME), Oeffnen (Temp-Datei + Desktop.open) und Speichern (JFileChooser), Doppelklick oeffnet, fehlende Platten-Datei wird gemeldet; MailStore.listAttachments/readAttachment + Record StoredAttachment; IO im SwingWorker (Commit 9bcc5de). **Review 26.12.2026:** Suche ohne Debounce + nur subject/from/preview (kein Body-Volltext, F); Anhang-Öffnen mit Pfad-Traversal + ohne Policy-Prüfung (B1/B4); Layoutwechsel stapelt Listener (D5) — siehe review-2026-12-26.md **→ behoben in Phase 5b (26.12.2026): R-008/R-009/R-016.** | Prometheus |
| M4-007 | Composer: Schreiben/Antworten/Antw. an alle/Weiterleiten via SMTP, Multipart + Attachments | ✅ FERTIG 17.10.2026: Neu/Antwort (mit Zitat)/Weiterleitung → Gesendet-Ordner (lokal) ✅; **SMTP-Versand FERTIG** — MailSender sendet ueber den SMTP-Server des aktiven Kontos (SmtpMailClient, SSL/STARTTLS/NONE), Absender = Konto-E-Mail; ohne SMTP-Daten Fallback auf lokale Ablage; **Anhaenge FERTIG** — Datei anfuegen/entfernen mit AttachmentPolicy-Pruefung (gesperrte Endungen werden abgelehnt), MIME-Typ automatisch, Versand im SwingWorker; Mail zusaetzlich lokal im Gesendet-Ordner gespiegelt (Commit 25792ab). **Review 26.12.2026:** Reply/Forward ohne Konto-Kontext → versendet nichts, nur lokale Ablage ohne Fehlermeldung (A1); Anhang-Entfernen löscht falschen Index (A2) — siehe review-2026-12-26.md **→ behoben in Phase 5b (26.12.2026): R-001/R-002.** | Prometheus |
| M4-008 | Flags/Sync: Gelesen/Ungesehen/Flag/Soft-Delete, Sync-Status pro Account, Worker-Threads (kein IO auf EDT) | 🟡 TEILWEISE 17.10.2026: Gelesen/Flag/Soft-Delete + SwingWorker ✅; Sync-Status in der Statuszeile ✅ (sync.running/sync.done/sync.fail inkl. Fehlertext); **Papierkorb FERTIG** 13.10.2026 (MailTrashTest 4 Tests, Commit d2d96c1) ✅; **Flag-/Loesch-Sync + dauerhafte Statusanzeige FERTIG 19.10.2026** — ImapMailClient.applyFlags() setzt SEEN/FLAGGED/DELETED ueber die Message-ID (kein expunge, reversibel), SyncService.pushFlag() mit POP3/Demo-Fehlertexten, MailFrame spiegelt Gelesen/Loeschen im SwingWorker; Sync-Ergebnis je Konto in ui_settings persistiert und rechts in der Statuszeile (gruen/rot, Tooltip). ImapFlagSyncTest (GreenMail) 2 Tests, Commit 9d54608/0ac1339. **Review 26.12.2026:** Papierkorb-Ansicht findet nichts (setDeleted verschiebt folder_id nicht, A3); „Gelesen" trifft ganze Seite + macht gelesene Mails serverseitig ungelesen (Flag-Inversion, A4); Flag-Sync pro Mail neue Verbindung + Ordner-Scan (D2) — siehe review-2026-12-26.md **→ behoben in Phase 5b (26.12.2026): R-003/R-004/R-015.** | Prometheus |
| M4-009 | Polish: System-LAF, HiDPI, Tray (Backlog), Smoke-Tests headless | 🟡 TEILWEISE 13.10.2026: System-LAF + Design-Menü plattformgefiltert (GTK nur Linux, Windows-LAF nur Windows) + Logo-Icon ✅; **Farbschema Hell/Dunkel/Automatisch verdrahtet** (Menü Ansicht→Farbschema, ui.theme in SQLite, Theme-Palette ersetzt Hardcodes, Dark-Reader-CSS, ThemeTest 11 Tests grün) ✅; CI: GitHub Actions grün inkl. Release-Jar ab v0.1.2-m4 (GreenMail-Tests auf unprivilegierte Loopback-Ports umgestellt) ✅; HiDPI/Tray Backlog | Prometheus |
| M4-010 | Vorschau wahlweise integriert oder im Standardbrowser des Systems | ✅ FERTIG 13.10.2026: Ansicht → „Vorschau öffnen mit" (integriert / Systembrowser, in SQLite persistiert) + „Ausgewählte Mail im Browser öffnen"; PreviewExport schreibt UTF-8 + restriktive CSP (default-src none, kein Tracking), Desktop.browse mit Fallback auf integriert; PreviewExportTest 3 Tests (Commit d2d96c1) **Erweiterung 18.10.2026 — Inline-Bilder (cid:) FERTIG**: Content-ID im Converter erfasst (Modell+Converter), in Schema v4 gespeichert (Migration v3→v4), CidResolver ersetzt cid:-Verweise; Systembrowser per data: (CSP img-src data:), integrierte JEditorPane-Ansicht per file:// aus dem sicheren Temp-Ordner. Grund für file://: JEditorPane loest data:-URIs nicht auf (HTML-3.2-Limit) — NICHT aus Sicherheitsgruenden (data: ist nach Sanitizer+CSP unbedenklich). Dateinamen strikt [A-Za-z0-9._-], je Mail ein eigenes Unterverzeichnis gegen Ueberschreiben. Commits 020ec42/2487194/cd2e2d1/c279c8b/afa6d7c/d3a9a30 **Erweiterung 19.10.2026 — Tracking-Schutz FERTIG**: HtmlSanitizer.sanitize(html, stripRemoteImages) entfernt http(s)/ftp aus img src in der integrierten Vorschau (alt-Text bleibt, data:/cid:/file: unberuehrt), Zaehler lastRemoteImagesStripped() + Statuszeilen-Hinweis, Opt-in je Absender (Ansicht -> Bilder dieses Absenders laden, preview.images.<adresse> in ui_settings); 4 neue Tests, 223 gesamt, Commit ab0b094. **Review 26.12.2026:** Tracking-Schutz umgehbar (kaputte Tags, B2) + StackOverflowError bei langen Tags (B3) — Status „geschlossen" war verfrüht, siehe review-2026-12-26.md **→ behoben in Phase 5b (26.12.2026): R-010.** | Prometheus |
| M4-011 | Ablageort der Daten wählbar (portabel neben dem Jar oder Benutzerprofil) | ✅ FERTIG 13.10.2026: AppPaths mit Auflösung -Dmailclient.data > location.txt > portable.txt neben dem Jar > ~/MailClient-Daten > OS-Standard (Windows %APPDATA%\\MailClient); Menü Datei → Datenordner… (Portabel/Benutzerverzeichnis/eigener Ordner/öffnen), Start loggt den Ordner; AppPathsTest 6 Tests (Commit d2d96c1) | Prometheus |

| M4-012 | Lesekopf im Lesebereich: Minimalform (nur Absender-/Empfänger-Adresse) ↔ Detailform (Von/An/Cc, Betreff, Datum, Message-ID, SPF/DKIM/DMARC, Spam-Score + Regel-Begründung); Umschalter persistiert (reader.header.detailed) | ✅ FERTIG 28.12.2026: Schema **v6** (`messages.spam_reasons`, Migration v5→v6); `SpamHeuristicScorer.explain()` + `MessageScoring.explain/encode/parse` liefern Regeln→Punkte; `MailSyncService` speichert die Begründung, `StoredMessage` neu mit `ccAddrs`/`spamReasons`; `MailHeaderView` (Minimalform nur Absender-/Empfänger-Adresse; „Details“/„Weniger“ zeigt Von/An/Cc, Betreff, Datum, Message-ID, In-Reply-To, SPF/DKIM/DMARC, Spam-Score mit Ampelstufe + Regel-Begründung; Alt-Mails ohne Begründung mit Hinweis); Zustand in `ui_settings` `reader.header.detailed`; i18n de+en. Tests: SpamExplanationTest (5), MailHeaderViewTest (5), SpamReasonsStorageTest (2 inkl. v5-Migration), ReaderViewTest +1. 375 Tests grün. Commit 8b69dfc. | Prometheus |
| M4-013 | HTML-Vorschau mit echter Browser-Engine: JavaFX WebView (WebKit) via JFXPanel, JS aus, Links inaktiv, Sanitizer vorgelagert, Inline-Bilder als data:-URI; automatischer Fallback JEditorPane | ✅ FERTIG 28.12.2026: `PreviewPane`-Abstraktion + `FxHtmlPane` (JavaFX WebView 21.0.13: JavaScript aus, Links per CSS `pointer-events:none`, `loadContent` nur mit sanitisiertem HTML ohne Basis-URL, Inline-Bilder als `data:`-URI, Theme-CSS hell/dunkel) + `SwingHtmlPane` (bisheriges JEditorPane) + `HtmlPreviewPanes.create` mit automatischem Fallback und `-Dmailclient.preview.engine=swing`; `HtmlSanitizer` erweitert um **gefilterte Inline-Styles** (Eigenschaften-Whitelist, kein `url()`/`expression`/`javascript`/`behavior`/`@import`), Struktur-Tags (h1–h6, blockquote, pre, …) und Tabellen-Attribute (colspan/rowspan/align/bgcolor/border/cellpadding/cellspacing validiert); `<style>`-Blöcke und `<script>` bleiben entfernt. `ReaderView.component()` liefert Lesekopf+Badge+Vorschau. Live-Probe unter xvfb: `WEB=true`, gerenderte Tabelle/Blockquote/Farben + Details per OCR bestätigt. Fat-Jar 71,8 MB (Linux-WebKit-Natives); 375 Tests grün. Commit 8b69dfc. | Prometheus |

| M4-014 | Spam-Einstufung nach Sicherheitsprüfungen (Georg 28.12.2026): ≥2 von 3 SPF/DKIM/DMARC nicht erfüllt → Spam, 1 von 3 → Spamverdacht | ✅ FERTIG 28.12.2026: `SecurityBadge.failedChecks()` (zählt nur gemeldete, nicht bestandene Prüfungen; fehlende Protokolle = unbekannt, kein Fehlschlag) + `AuthenticationResultsParser.summarizeHeader()`; `MessageScoring.explain()` hebt den Score auf mindestens **65** (Spam, >60-Schwelle) bei ≥2 Fehlern bzw. **30** (Spamverdacht) bei 1 Fehler an und schreibt `auth_checks_<n>=delta` in die Begründung; Schema **v7** mit einmaligem Backfill für Bestandsmails (auth_* vorhanden, Score unter Schwelle; bestehende Begründungen werden ergänzt). i18n de/en. Tests: AuthSpamRuleTest (8), SpamReasonsStorageTest +1 (v6→v7-Backfill mit 5 Fällen). 384 Tests grün. | Prometheus |

| M4-015 | Spam-Score auch in der Minimalform des Lesekopfs anzeigen | ✅ FERTIG 28.12.2026: `MailHeaderView` zeigt neben Von/An den kompakten Spam-Score (`Spam: 45 % (Verdächtig)`, Ampelfarbe, Tooltip); in der Detailansicht ausgeblendet (dort Detailzeile mit Begründung). i18n `spam.compact` de/en; MailHeaderViewTest erweitert. 384 Tests grün. | Prometheus |
| M4-016 | JAR-Version aus dem Release-Tag (statt fix 0.1.0) | ✅ FERTIG 28.12.2026: Root-Version 0.2.3, `desktop/build.gradle` `archiveVersion` = `APP_VERSION` (CI, aus Tag `vX.Y.Z`) oder Projektversion; Workflow übergibt Tag-Namen, Artifact/Release-Glob `MailClient-*.jar`. Release-Assets heißen damit `MailClient-0.2.3.jar` u. s. w. | Prometheus |

| M4-017 | ClamAV-Virenscanner-Test: Anbindung/Installation prüfen (VERSION + EICAR-INSTREAM) | ✅ FERTIG 28.12.2026 (Georg): `ClamAvScanner.selfTest(host, port)` — VERSION-Abfrage + EICAR-Teststream (68 Bytes, Standard-Testdatei), Erfolg nur bei `FOUND`; wirft nie (Fehler → `SelfTest.ok=false`). UI: Button „Testen“ im Dialog Datei → ClamAV-Server… (Ergebnis im Dialog) und automatischer Selbsttest nach Speichern statt reiner VERSION-Abfrage; i18n `clamav.test.*` de/en. Tests: ClamAvSelfTestTest (4: EICAR-Konstante, FOUND→ok, OK→nicht ok, unerreichbar ohne Exception). 388 Tests grün. | Prometheus |

| M4-018 | Programminterne Update-Funktion: GitHub-Release prüfen, JAR laden, SHA-256 prüfen, Neustart | ✅ FERTIG 28.12.2026: `de.metis.mail.update` (`ReleaseClient` — GitHub-API `/releases/latest`, `ReleaseInfo`, `Semver`, `MiniJson` ohne neue Abhängigkeit); Download nach `<Datenordner>/updates/` mit Größen- und **SHA-256-Prüfung gegen `asset.digest`** (fehlt Digest → Ablehnung, Abweichung → `.part` gelöscht); Menü **Hilfe → Nach Updates suchen…** (Dialog, Fortschritt in Statuszeile, Neustart-Abfrage), stiller Start-Check 1×/24 h (`update.lastCheck`, `update.checkOnStartup`); Neustart über `-Dmailclient.waitForPid=<PID>` + `-Dmailclient.data` (neue Instanz wartet auf Ende der alten), alte JARs im Update-Ordner werden beim Start aufgeräumt; Manifest `Implementation-Version` aus `APP_VERSION`. Tests: UpdateCheckerTest (6: Semver, JSON, Download+SHA, falscher/fehlender Digest, HTTP-Fehler). Live gegen GitHub geprüft (v0.2.3, Asset + Digest gelesen). 394 Tests grün. | Prometheus |

| M4-019 | Schriftgrößen-Feld in der Menüleiste (neben Hilfe): ± in 10-%-Schritten, ganze App inkl. Mailvorschau | ✅ FERTIG 28.12.2026: UiFontScale (80–160 %, Basis-Font je Komponente als Client-Property, kein Kumulieren; Menüs werden mitgeskaliert; UI-Defaults für neue Dialoge); Menüleiste enthält − / 100 % / + (Tooltips, I18n); Persistenz ui.fontScale; WebKit-Vorschau per WebView.setZoom, JEditorPane-Fallback per CSS; MailFrame wendet gespeicherte Größe beim Start an und re-rendert die Vorschau nach Änderung. Tests: FontScaleTest (3). |
| M4-020 | Anzeige „hat Anhang“ in der Mail-Übersichtstabelle | ✅ FERTIG 28.12.2026: StoredMessage.hasAttachment via EXISTS(SELECT 1 FROM attachments …) in beiden MESSAGE_COLS-Queries; neue Spalte 📎 (Breite 28, Tooltip „E-Mail hat einen Anhang“), i18n de/en; MessageTableModelTest +1. |
| M4-021 | „Alle Nachrichten auf Viren scannen“ | ✅ FERTIG 28.12.2026: MailStore.listAllAttachments() (AttachmentRef mit messageId/subject), Menü Datei → „Alle Nachrichten auf Viren scannen“; SwingWorker scannt alle Anhänge über ClamAvScanner (Fortschritt in Statuszeile), Abschluss-Dialog: {n} geprüft / sauber / infiziert / nicht prüfbar + Fundliste; Hinweis wenn Virenscan deaktiviert. Test: AttachmentOverviewTest (1). |
| M4-022 | Layouts aufräumen: nur Default + Kompakt (ehem. Foxmail), umbenannt | ✅ FERTIG 28.12.2026: LayoutPreset = DEFAULT, COMPACT; fromString migriert FOXMAIL→COMPACT und entfernte Presets (THUNDERBIRD/OUTLOOK/GMAIL) →DEFAULT; LayoutAssembler nur noch 2 Fälle; I18n menu.view.layout.compact (Kompakt/Compact), compact.hint; Thunderbird/Outlook/Gmail-Keys entfernt; Tests: LayoutAssemblerTest (Legacy-Mapping, beide Layouts 2 Splits, Reader enthalten), MenuBarAssemblerTest angepasst. |

| M4-023 | Ordnerliste links: Anzahl Nachrichten gesamt + ungelesen je Ordner | ✅ FERTIG 28.12.2026: MailStore.folderStats(accountId) (folder_id → [gesamt, ungelesen], ohne soft-geloeschte) + deletedStats(accountId) fuer den Papierkorb; JList-Renderer zeigt `Name  (gesamt/ungelesen)` mit Tooltip „x Nachrichten, y ungelesen“; refreshFolderStats() in reloadMessages; Test AttachmentOverviewTest.folderStatsCountTotalAndUnreadExcludingDeleted. |
| M4-024 | mbox-Export (Datei → E-Mail-Konto → mbox exportieren…) | ✅ FERTIG 28.12.2026: `MboxExporter` exportiert den aktuellen Ordner als mbox (Envelope `From - <Datum>`, Header, Text/HTML-Body, Anhänge als multipart/base64, RFC-2047-Betreff, mboxrd-Escaping) in Seiten zu 500; UI: JFileChooser + SwingWorker; Tests MboxExportTest (2 inkl. Roundtrip mit MboxSplitter). |
| M4-025 | Hilfe: Dokumentation + ClamAV-Installationsanleitung, „Über“ aktualisiert | ✅ FERTIG 28.12.2026: `HelpDialogs` (HTML in JEditorPane, Links öffnen Systembrowser); Ressourcen `help/documentation_{de,en}.html`; Hilfe → Dokumentation, Hilfe → ClamAV-Installationsanleitung, Über mit Version/Modulen/Links; `docs/CLAMAV.md` im Repo; README: Azul-Zulu-JRE-Link, GitHub-Repo-Homepage auf Azul-Downloads gesetzt. |
| M4-026 | Datei-Menü neu sortiert (Neue Mail, Mails abrufen, E-Mail-Konto▸, Virenscanner▸, Datenordner, Beenden) | ✅ FERTIG 28.12.2026: Untermenüs E-Mail-Konto (Anlegen/Bearbeiten/Löschen/mbox importieren/exportieren) und Virenscanner (Virenscan aktiv [Checkbox], ClamAV-Einstellungen…, ClamAV installieren…, Alle Nachrichten prüfen); „Mails synchronisieren“ → „Mails abrufen“; Help-Menü um Dokumentation + ClamAV-Anleitung erweitert; MenuBarAssembler.Actions um exportMbox/clamavInstallHelp/documentation erweitert (Kompat-Konstruktoren); Tests: MenuBarAssemblerTest (Reihenfolge, Untermenüs, Hilfe-Einträge). |
| M4-027 | Zweites, schlankes JAR neben dem Fat-Jar (kleinere Update-Pakete) | ✅ FERTIG 02.01.2027: Gradle-Task `:desktop:slimJar` → `MailClient-<Version>-slim.jar` (2,6 MB statt 67 MB): ohne JavaFX/WebKit (Natives + Klassen), ohne SQLite-Natives fremder Plattformen (nur Linux/x86_64 + Windows/x86_64); HTML-Vorschau fällt automatisch auf JEditorPane zurück. `ReleaseInfo.findJar()` überspringt `-slim.jar` (Update lädt weiter das volle Jar); CI baut/uploadt beide Jars. Smoke-Test unter Xvfb: App startet, SQLite-Native lädt, Fallback-Log „JavaFX WebView nicht verfuegbar“. Tests: UpdateCheckerTest.findJarSkipsSlimJar → 405 Tests. |
| M4-028 | Erweiterungs-JAR neben dem Slim-JAR (WebKit + fremde SQLite-Natives), Updates nur Slim | ✅ FERTIG 02.01.2027: Gradle-Task `:desktop:extJar` → `MailClient-<Version>-ext.jar` (~67 MB: JavaFX/WebKit + SQLite-Natives ausser Linux/Windows x86_64). Neuer `Launcher` (Main-Class beider Jars): findet `MailClient-*-ext.jar` neben dem Slim-JAR (`-Dmailclient.ext` oder Elternordner) und laedt Slim+Ext in einen URLClassLoader → FxHtmlPane/WebView aktiv; fehlt Ext → JEditorPane-Fallback. `UpdateInstaller` kopiert das Ext-JAR neben das neue Slim-JAR und raeumt es nicht weg; `ReleaseInfo.findJar(slim)` waehlt Slim- bzw. Voll-JAR (nie `-ext.jar`), `MailFrame` nutzt `runningSlim()`. Tests: LauncherTest (4), UpdateCheckerTest.findJarChoosesSlimOrFullAndSkipsExt → 410 Tests. Xvfb: Slim+Ext → JavaFX-WebView startet (kein Fallback), Slim allein → Fallback-Log. |

### Phase 5b: Review-Fixes (Review 26.12.2026, Befundlage: `.specify/review-2026-12-26.md`)

Reihenfolge verbindlich: R-001…R-013 (Fehler/Sicherheit) → R-014…R-016 (Duplikate/Performance)
→ danach erst neue Funktionen/M5. Jeder Fix mit Regressionstest, Abnahme über `gradlew build`.

| Task | Description | Status | Owner |
|---|---|---|---|
| R-001 | A1: Reply/Forward mit Konto-Kontext + sichtbare Warnung ohne SMTP | ✅ FERTIG 26.12.2026: ComposeDialog.openReply/openForward mit accountName/fromAddress (Prefill-Record); sichtbare Warnung ohne SMTP (compose.localonly). Test: ComposeDialogTest. | Prometheus |
| R-002 | A2: removeSelectedAttachment idx[i] statt i | ✅ FERTIG 26.12.2026: removeSelectedAttachment nutzt idx[i] (Konvertierung View→Model). Test: ComposeDialogTest. | Prometheus |
| R-003 | A3: Papierkorb sichtbar machen (deleted=1 über Konto-Ordner oder Umzug) | ✅ FERTIG 26.12.2026: MailStore.listDeletedInAccount/countDeletedInAccount/purgeDeletedInAccount (JOIN folders, deleted=1, konto-gebunden); Papierkorb-Ansicht in MailFrame über accountId. Tests: MailTrashAccountTest. | Prometheus |
| R-004 | A4: Gelesen nur Selektion + unseen=false pushen (GreenMail-Test) | ✅ FERTIG 26.12.2026: applyFlags(folder, messageId, unseen, flagged, deleted) mit null=nicht anfassen; Gelesen nur Selektion, unseen=false wird gepusht. Tests: ImapFlagSyncTest (GreenMail, frische Mail je Test). | Prometheus |
| R-005 | A5: Konto-Umschalter-Listener korrekt anhängen | ✅ FERTIG 26.12.2026: ToolBarAssembler.wireAccountBox mit idempotentem Marker-Listener einmal im Konstruktor (getItemListeners()-Guard war wirkungslos: BasicComboPopup$Handler immer vorhanden). Test: ToolBarAssemblerTest. | Prometheus |
| R-006 | A6: Selektion nach Reload restaurieren + valueIsAdjusting-Guard | ✅ FERTIG 26.12.2026: MessageTableModel.indexOf(messageId) + Selektions-Restore nach Reload (convertRowIndexToView), restoringSelection-Flag + getValueIsAdjusting()-Guard. Test: MessageTableModelTest. | Prometheus |
| R-007 | A7: Threading im App-Pfad verdrahten (applyThreadIds nach Sync) | ✅ FERTIG 26.12.2026: MailStore.rethread(folderId) nach jedem Sync (SyncService + MailSyncService); applyThreadIds im App-Pfad verdrahtet. Tests: MailStoreRethreadTest, SyncIntegrationTest. | Prometheus |
| R-008 | A8: Suchfeld in allen Layouts, Gmail-Leser | ✅ FERTIG 26.12.2026: Suchfeld in ALLEN Layouts (ToolBarAssembler.assemble). Test: ToolBarAssemblerTest. | Prometheus |
| R-009 | B1/B4: Anhang-Dateiname sanitizen + Policy beim Öffnen, Blockliste bat/cmd/ps1 | ✅ FERTIG 26.12.2026: AttachmentNames.sanitize (Pfad/Traversal/Steuerzeichen/RTL-Override, MAX_LENGTH 120); Policy-Check VOR Temp-Datei (GESPERRT=Stopp, VERDAECHTIG=YES/NO auf EDT); Blockliste + bat/cmd/ps1/psm1/cpl. Tests: AttachmentNamesTest, AttachmentPolicyTest. | Prometheus |
| R-010 | B2/B3: Sanitizer gegen kaputte Tags + lange Tags härten | ✅ FERTIG 26.12.2026: HtmlSanitizer ohne Regex-TAG_PATTERN — linearer Zeichen-Scanner (kein Backtracking/StackOverflow), kaputte Tags werden escaped/verworfen. Test: HtmlSanitizerRobustnessTest. | Prometheus |
| R-011 | B5/D3: starttls.required + ssl.checkserveridentity + Timeouts | ✅ FERTIG 26.12.2026: ConnectionHardening (connect 15s/read 30s/write 30s; starttls.required bei STARTTLS; ssl.checkserveridentity bei != NONE) in IMAP/POP3/SMTP. Test: ConnectionHardeningTest. | Prometheus |
| R-012 | E: DemoData fiktiv machen + Seed nur einmalig; F1: MboxSplitter-Trenner | ✅ FERTIG 26.12.2026: DemoData fiktiv (RFC-2606 example.com, Demo-Konto) + seedOnce mit ui_settings-Marker; MboxSplitter trennt an "From " (RFC 4155) inkl. mboxrd-Unstuffing (>>From → genau ein > entfernen). Tests: DemoDataTest, MboxSplitterTest. | Prometheus |
| R-013 | C1: Sync-Pipelines zusammenlegen, From-Spam-Score fixen | ✅ FERTIG 26.12.2026: MessageScoring (core) — From aus dem Modell, Return-Path/Auth case-insensitiv; SyncService.score + MailSyncService.score delegieren dorthin. Tests: SyncScoringTest (sender_mismatch=20 isoliert, beide Pipelines identisch). | Prometheus |
| R-014 | C2–C8: Duplikate konsolidieren (MailStore-Spalten, CidResolver, Protokoll-Basis, MailFrame aufteilen) | ✅ FERTIG 26.12.2026: C2–C7 konsolidiert — MESSAGE_COLS/MESSAGE_COLS_M (eine Spaltenliste), addColumnsIfMissing, bindAccount; CidResolver.rewrite (eine Schleife für data:/file:) + allowedMime; ConnectionHardening.applySecurity + MailClientConfig.parseSecurity (Security-Switch/Parsing einmalig); Sizes.human; MailStore.DEFAULT_FOLDERS/FOLDER_* (SyncService.INBOX_LOCAL=Alias); C5 buildOutgoing war schon gemeinsam. C6-MailAddress: bewusst getrennt (Parser vs. DTO, Javadoc-Querverweise). C4 connect/close: protokollspezifisch belassen (Store/Transport-Typen). **C8-Rest erledigt → R-017 (26.12.2026).** Tests: SecurityConsolidationTest, SizesTest, MailStoreStandardFoldersTest, CidResolverTest/FileTest, AccountCrudTest. | Prometheus |
| R-015 | D1/D2: UID-Sync mit last_uid + FetchProfile, Flag-Batch über eine Verbindung | ✅ FERTIG 26.12.2026: fetchMessagesSinceUid (UIDFolder, FetchProfile-Prefetch, kein 200er-Deckel) + folders.last_uid (nur vorwärts); applyFlagsBatch über eine Verbindung; pushFlags-Batch in SyncService/MailFrame. **Zusatzfund durch Regressionstest:** RFC 3501 Range-Umkehr — "UID FETCH (last+1):*" liefert ohne neue Mails die letzte Mail erneut; UID-Filter eingebaut. Tests: ImapUidBatchTest, MailStoreLastUidTest, SyncIncrementalTest (GreenMail). | Prometheus |
| R-016 | D4/D5/D6: Passwort-Lazy, Such-Debounce, Listener-Stapel, DB-Connection pro Thread | ✅ FERTIG 26.12.2026: revealCache (PBKDF2 ~40ms nur 1x pro Ciphertext, Clear bei Protector-Wechsel); Debouncer 300ms für Suche/QuickFilter; MailStore: 37 öffentliche Methoden synchronized (EINE Connection, serialisiert statt Connection-pro-Thread — Abweichung dokumentiert im Review-Dokument); UiSettings synchronisiert; Anhang-Doppelklick-Listener nur einmal. Tests: MailStoreSecretCacheTest (nebenläufige Upserts), DebouncerTest. | Prometheus |
| R-017 | C8-Rest: MailFrame (1529 Zeilen) weiter aufteilen — Menü-/Layout-/Leser-/Aktions-Extraktion (ToolBarAssembler/AttachmentNames/Debouncer/Sizes bereits extrahiert); reine Struktur, keine Funktionsänderung | ✅ FERTIG 26.12.2026: MailFrame 1529 → 1045 Zeilen. Neu: `MenuBarAssembler` (Menüs + Aktionen-Record), `LayoutAssembler` (Platzierung je Preset, liefert Splits), `ReaderView` (Vorschau/Badge/Browser-Export/Bild-Opt-in), `AttachmentBar` (Anhang-Leiste inkl. R-009-Policy, Doppelklick-Listener einmal im Konstruktor), `SpamPercentRenderer` (eigene Klasse). MailFrame behält Datenladung, Aktionen, Sync, Flags, Paging, Status, Theme/LAF. Verhalten unverändert (reine Verschiebung). Tests: MenuBarAssemblerTest (6), LayoutAssemblerTest (4, R-008-Regression: jeder Layout enthält den Leser), AttachmentBarTest (3, R-016/D5-Regression: kein Stapeln), SpamPercentRendererTest (5), ReaderViewTest (4, M4-010-Regression: Remote-Bilder standardmäßig gesperrt + Opt-in). Commit e399b8e. | Prometheus |


**Abnahme Phase 5b (26.12.2026):** `GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build`
→ BUILD SUCCESSFUL, **313 Tests, 0 Fehler** (core 143, protocol 29, storage 66, desktop 75;
Baseline 223 → +90 Regressionstests). R-001…R-017 umgesetzt (R-014 inkl. C8-Rest über R-017).
Umsetzungsdetails und begründete Abweichungen: `.specify/review-2026-12-26.md`, Abschnitt
„Umsetzungsstand 26.12.2026".

### Phase 5c: Neue Funktionen (F) — 26.12.2026

| Task | Description | Status | Owner |
|---|---|---|---|
| F-ClamAV | ClamAV-Verdrahtung: Anhang-Scan beim Öffnen (opt-in), Menü-Toggle + Server-Dialog | ✅ FERTIG 26.12.2026: `ClamAvScanner` (core) über `ClamdClient.streamScan`; Status DISABLED/CLEAN/INFECTED/UNAVAILABLE. **INFECTED = harter Stopp** (Fehlerdialog, kein Öffnen/Speichern), unerreichbarer clamd = **Fail-open** (UNAVAILABLE, Statuszeile; bewusst dokumentiert — die `AttachmentPolicy` R-009 bleibt immer aktiv und prüft VOR dem Scan). Policy-blockierte Anhänge werden nicht zum Daemon gesendet. Menü Datei → „ClamAV-Scan“ (Checkbox, `clamav.enabled`) + „ClamAV-Server…“ (Host/Port, PING/VERSION-Test im SwingWorker). Tests: ClamAvScannerTest (7, Mock-clamd auf Loopback: EICAR-FOUND, OK, Garbage-Antwort, Signatur mit „OK“ im Namen, Fail-open), AttachmentBarScanTest (5, headless: INFECTED/CLEAN/UNAVAILABLE/Default-aus/Policy-vor-Scan). Commit 86e1827. | Prometheus |
| F-FTS5 | Volltextsuche über Body (nicht nur Preview), FTS5-Index + Migration | ✅ FERTIG 26.12.2026: `MailStore` Schema v5 — External-Content-FTS5 `messages_fts` (subject/from_addr/from_name/body_text/preview, `content='messages'`), Trigger ai/ad/au, einmaliger `rebuild` bei Neuanlage (migriert Altbestand). Freie Volltextsuche nutzt FTS (Präfix-Tokens `"tok"*`, AND) **vereinigt mit LIKE-Treffern** (Dedup per id, Sortierung sentDate/id DESC); Feldpräfixe (`from:`/`subject:`/`has:attachment`) bleiben LIKE. `SearchQueryBuilder.ftsMatch` quotet jedes Token — keine FTS-Syntax aus Nutzereingaben; LIKE-Fallback wenn SQLite ohne FTS5 gebaut ist. Tests: MailStoreFtsTest (10: Body-Treffer jenseits Preview, Präfix, AND, Update-Reindex, Delete/Purge, Reopen-Migration, Injection/Quotes), SearchQueryBuilderFtsTest (5). Commit 86e1827. | Prometheus |
| F-mbox | mbox-Import-UI: Datei → Ordner „Import“ | ✅ FERTIG 26.12.2026: `MboxImporter` (storage) — MboxSplitter (RFC 4155, R-012) → Envelope-Strip → MimeMessage → MessageConverter → `MailSyncService.syncMessages` in `MailStore.FOLDER_IMPORT` („Import“, lokal, keine Server-Spiegelung von Flags). Teilfehler zählen als `failed`, Import läuft weiter. UI: Datei → „mbox importieren…“ (JFileChooser .mbox/.mbx, SwingWorker, Ergebnis-Dialog, Ordner wird selektiert). **Zusatzfix MessageConverter:** text/plain-Teile mit Dateiname/Attachment-Disposition wurden als Body geschluckt — Attachment-Natur entscheidet jetzt vor MIME-Typ. Tests: MboxImporterTest (8: alle Mails, Envelope-Strip, >From im Body, Teilfehler, Anhang-Roundtrip, Dedup), MessageConverterTextAttachmentTest (2), MenuBarAssemblerTest +2 (Import-Eintrag, ClamAV-Checkbox). Commit 86e1827. | Prometheus |

**Abnahme Phase 5c (26.12.2026):** `GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build`
→ BUILD SUCCESSFUL, **355 Tests, 0 Fehler** (core 158, protocol 31, storage 84, desktop 82;
Phase 5b 313 → +42). Commit 86e1827.

**Abnahme M4-023…M4-026 (28.12.2026):** BUILD SUCCESSFUL, **404 Tests, 0 Fehler** (core 188, protocol 31, storage 91, desktop 94); xvfb-Screenshot mit Ordnerzählern/neuer Menüleiste geprüft.
**Abnahme M4-027 (02.01.2027):** BUILD SUCCESSFUL, **405 Tests, 0 Fehler**; Fat-Jar 69 MB, Slim-Jar 2,6 MB; Slim-Jar unter Xvfb gestartet (UI sichtbar, JEditorPane-Fallback).
**Abnahme M4-028 (02.01.2027):** BUILD SUCCESSFUL, **410 Tests, 0 Fehler**; Ext-JAR 67 MB; Xvfb: Slim+Ext → WebView (PlatformImpl startet, kein Fallback), Slim ohne Ext → JEditorPane-Fallback.

**Abnahme M4-019…M4-022 (28.12.2026):** BUILD SUCCESSFUL, **399 Tests, 0 Fehler** (core 188, protocol 31, storage 88, desktop 92); nur noch Default/Kompakt; xvfb-Screenshot geprüft (Menüleiste mit −/100 %/+).

**Abnahme M4-015…M4-018 (28.12.2026):** 394 Tests grün (core 188, protocol 31, storage 87, desktop 88); Fat-Jar lokal als `MailClient-0.2.3.jar` gebaut (Version folgt Root-Projektversion/Tag, Manifest `Implementation-Version=0.2.3`); UpdateCheckerTest gegen lokalen HTTP-Mock, `ReleaseClient.latest()` live gegen GitHub geprüft.

**Abnahme M4-014 (28.12.2026):** `GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build` →
BUILD SUCCESSFUL, **384 Tests, 0 Fehler** (core 178, protocol 31, storage 87, desktop 88;
+9 Tests, Schema v7).

**Abnahme M4-012 + M4-013 (28.12.2026):** `GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build`
→ BUILD SUCCESSFUL, **375 Tests, 0 Fehler** (core 170, protocol 31, storage 86, desktop 88;
+20 Tests). Live-Probe des Fat-Jars unter xvfb: WebKit-Engine aktiv, Kontoauszug-Mail
mit Tabelle/Blockquote/Farben gerendert, Lesekopf-Details (Spam 35/100, Regeln
„Dringlichkeitswörter +15, Fehlende Authentifizierung +20“) per OCR bestätigt.
Commit 8b69dfc.

### Phase 6: Android UI (M5) — erst nach Phase 5b

| Task | Description | Status | Owner |
|---|---|---|---|
| M5-001 | Implement Android UI shell | ⏳ PENDING | Prometheus |
| M5-002 | Handle Android-specific concerns (permissions, notifications) | ⏳ PENDING | Prometheus |
| M5-003 | Polish mobile experience | ⏳ PENDING | Prometheus |

## Bug Reports from Initial Metis Implementation

| Bug | Module | Description | Status |
|---|---|---|---|
| BUG-001 | HtmlSanitizer | `IndexOutOfBoundsException: No group 6` in `processAttributes` — Regex-Gruppenreferenz fehlerhaft | ✅ FIXED 12.10.2026 — Neuschrieb als Tag-Rewriter mit Attribut-Whitelist (href/src/alt/title/width/height), URL-Scheme-Check, script/style-Block-Entfernung. Test grün. |
| BUG-002 | ClamdClient | Fiktives Protokoll (`"PONG: ClamAV"`, `"STREAM: INCR"`) — echtes clamd sagt `"PONG"` / `"stream: OK"` | ✅ FIXED 12.10.2026 — Echtes clamd-TCP-Protokoll. Nachfix M2-004: INSTREAM-Chunks brauchen 4-Byte-Big-Endian-Längenpräfix (nicht rohe Bytes); Protokoll-Konformität gegen Mock-clamd getestet (PING/VERSION/EICAR/Multi-Chunk-Reassembly). |
| BUG-003 | MboxSplitter | `>From `-Escaping funktioniert nicht — Body-Inhalt nach Split fehlt | ✅ FIXED 12.10.2026 — Envelope-Zeile bleibt als `From ...` erhalten, Body-Inhalt (inkl. Zeilen die mit "From" beginnen) bleibt im richtigen Message-Block. Test grün. **Nachtrag 26.12.2026:** Trenner-Semantik war falsch (`>From ` statt `From `, Standard-mbox wurde nicht getrennt) — Review F1, **behoben in R-012** (RFC 4155 + mboxrd-Unstuffing, MboxSplitterTest). |
| BUG-004 | AuthenticationResultsParser | Status-Parsing korrekt (pass/fail), aber `domain`-Feld immer null | ✅ FIXED 12.10.2026 — Domain-Extraktion aus smtp.mailfrom/header.d/header.from. Nachfix M2-004: Rewrite auf RFC-8601-Pattern `(spf\|dkim\|dmarc)=([a-z]+)` — kannte vorher Status `none` nicht und matchte `pass`/`fail` substring-basiert (falsch z.B. bei Domain `pass.example.com`). Test grün. |
| BUG-005 | SpamHeuristicScorer | Feuert zu spät: Test-Spam score nur 25/100 (erwartet >60) | ✅ FIXED 12.10.2026 — 6 Heuristiken (Sender-Mismatch, suspicious TLD in E-Mails UND URL-Hosts, Uppercase-Subject, Link-Count, Urgency-Words, Missing-Auth). Test-Spam: 70/100, Clean: 0/100. Test grün. |

## Verification (18.10.2026, Stand M4-010 Inline-Bilder)

> **Nachtrag 26.12.2026:** Externes Claude-Review durch Prometheus verifiziert (Code-Lektüre +
> empirische Probes, Commit ff1bfeb): 22 Befundgruppen bestätigt, davon mehrere
> Verdrahtungsfehler in „fertig" gemeldeten M4-Features. Verbindliche Befundlage:
> `.specify/review-2026-12-26.md`; Fixes als Phase 5b (R-001…R-016) unten. Baseline bleibt
> 223 Tests / 0 Failures — die Tests prüfen die Klassen, nicht die App-Verdrahtung.

- Gradle Multi-Project (`settings.gradle` + `core/` + `protocol/` + `storage/`): `gradle build` erfolgreich (Gradle 9.5.1, JDK 25, Release-Level 17).
- **223 JUnit-5-Tests, 0 Failures** (`gradle build`) — Stand 18.10.2026, BUILD SUCCESSFUL.
- **Tracking-Schutz (M4-010) GESCHLOSSEN 19.10.2026:** gemessen — die integrierte JEditorPane-Ansicht hat keine CSP und laedt entfernte Bilder. Deshalb entfernt der Sanitizer im Vorschau-Modus http(s)/ftp aus `img src` (alt bleibt), Opt-in je Absender. Systembrowser behaelt seine CSP (default-src none, img-src data:). Commit ab0b094.
- Bauen auf kali: Gradle-Daemon stirbt mit Default-Heap (512 MiB) → `GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build` (nur lokal).
- POP3: `Pop3MailClient` (connect/fetch/count/delete-expunge) + 4 GreenMail-POP3-Integrationstests grün.
- M3-001: `MailStore` (SQLite, WAL, Indizes, Upsert-Dedupe per Message-ID mit Content-Hash-Fallback, Attachments als Dateien auf Disk + Metadaten in DB, Paging, Suche, Flags, Persistenz über Reopen getestet).
- M3-002: `MailSyncService` — IMAP/POP3 → SpamHeuristicScorer → SQLite; End-to-End-Test (SMTP → GreenMail → IMAP-Fetch → Sync → DB) grün; Re-Sync dupliziert nicht; Spam-Score landet in DB.
- M3-003: `MessageThreader` (JWZ-lite: References/In-Reply-To, Empty-Container-Pruning, Zyklus- und Duplikatfest, Thread-ID = kleinste DB-ID); 10 Unit-Tests + Threading-nach-Sync-Integrationstest grün.
- M3-004 (real gemessen auf kali): **100K Inserts: 1,1 s (~94K msg/s)** · Deep-Page-Query (offset 99950): 82 ms · LIKE-Suche: 58 ms · Voll-Read für Threading: 458 ms.
- Frühere Verification (M0/M2) bleibt gültig.
- **103 JUnit-5-Tests, 0 Failures** (`gradle test`): Core (MailAddress, MailMessage, HtmlSanitizer, AttachmentPolicy, AuthParser, SpamScorer, MboxSplitter, ClamdClient-Mock-Protokolltest, SecurityAttack-Korpus) + Protocol (4 GreenMail-Integrationstests).
- M2-004: XSS-Korpus 27 Vektoren (script/onerror/javascript:/data:/iframe/svg/style/Nested-Tag-Reassembly/IE-Conditionals) grün; Attachment-Evasion (Doppelendungen, Case-Mix, Blocklist) grün; ClamdClient gegen Mock-clamd grün.
- Dabei 2 echte Bugs gefunden+gefixt: ClamdClient streamte rohe Bytes ohne Längenpräfix-Chunks; AuthParser ohne `none`-Status + Substring-Matching. Siehe BUG-002/BUG-004.
- Quellen: `core/src/main/java/de/metis/mail/...`, `protocol/src/main/java/de/metis/mail/protocol/...`

## Next Actions

1. **Phase 5b (Review-Fixes R-001…R-016)** — Befundlage `.specify/review-2026-12-26.md`,
   Orientierung für Agenten: `CLAUDE.md` im Repo-Root. Reihenfolge: Fehler/Sicherheit →
   Duplikate → Performance → neue Funktionen.
2. ~~M4-008 abschliessen~~ — erledigt 19.10.2026 (9d54608/0ac1339); Restfehler aus dem
   Review (A3/A4/D2) laufen als R-003/R-004/R-015.
3. ~~M4-009 Paging-UI~~ — erledigt 18.10.2026 (e1de682), siehe M4-004.
4. Danach Phase 6 (Android UI, M5-001 ... M5-003) — **erst nach Phase 5b**.
5. ~~IMAP/SMTP/POP3-Livetest gegen das Strato-Postfach~~ — ✅ erledigt 02.01.2027: Livetest erfolgreich (Georg, mit seinen Zugangsdaten; keine Zugangsdaten im Repo).
6. Code-Erzeugung: Metis (qwen3.8:27b) fuer Feature-Klassen, lokales Ollama auf miniedi (codestral-agent /
   devstral-small-2 / qwen3.8:27b) fuer gezielte Methoden - Abnahme immer ueber `gradle build`.
7. Review-Arbeitsregel: jeder Fix mit Regressionstest + tasks.md-Evidenz (Datum/Commit);
   README nur bei nutzersichtbarer Änderung nachziehen.
