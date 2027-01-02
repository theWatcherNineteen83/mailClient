# mailClient — Modular Java Mail Client

Modularer E-Mail-Client in Java (17+) mit Sicherheits- und Spam-Filter-Modulen.
Entstanden aus einem Brainwriting-Konzept: die ersten Module wurden von **Metis AGI**
generiert, Integration, Bugfixes, Tests, UI und Build kommen von **Prometheus** (OpenClaw Agent).

## Download & Start

- **Aktuelles Release:** [v0.2.8](https://github.com/theWatcherNineteen83/mailClient/releases/latest)
- **Direkt:** [MailClient-0.2.8.jar](https://github.com/theWatcherNineteen83/mailClient/releases/download/v0.2.8/MailClient-0.2.8.jar) · schlank: [MailClient-0.2.8-slim.jar](https://github.com/theWatcherNineteen83/mailClient/releases/download/v0.2.8/MailClient-0.2.8-slim.jar) + [MailClient-0.2.8-ext.jar](https://github.com/theWatcherNineteen83/mailClient/releases/download/v0.2.8/MailClient-0.2.8-ext.jar)
- Voraussetzung: **Java 17+** (prüfen mit `java -version`) — empfohlene JRE: **[Azul Zulu](https://www.azul.com/downloads/)** (kostenlos, Windows/Linux/macOS)
- **Dokumentation:** in der App unter **Hilfe → Dokumentation**; ClamAV-Einrichtung: [docs/CLAMAV.md](docs/CLAMAV.md)
- Start aus der Konsole, damit Meldungen sichtbar sind: `java -jar MailClient-0.2.8.jar`
- Der JAR-Dateiname folgt dem Release-Tag (`v0.2.8` → `MailClient-0.2.8.jar`, seit M4-016).
- Die SQLite-Natives für Windows/macOS/Linux liegen im Jar — keine Zusatzinstallation nötig.
- Seit M4-013 enthält das Jar zusätzlich die **JavaFX-WebView-Natives (WebKit) für Linux**
  (Größe ~72 MB statt ~17 MB). Auf Windows/macOS fällt die integrierte Vorschau automatisch
  auf die einfache Swing-Ansicht (JEditorPane) zurück; ein Build auf der Zielplattform nimmt
  den passenden JavaFX-Klassifikator. Abschalten: `-Dmailclient.preview.engine=swing`.
- Seit M4-027 gibt es zusätzlich ein **schlankes JAR** `MailClient-<Version>-slim.jar`
  (~2,6 MB statt ~67 MB): ohne JavaFX/WebKit und ohne SQLite-Natives fremder Plattformen
  (nur Windows x86_64 + Linux x86_64). Die HTML-Vorschau fällt dort automatisch auf
  JEditorPane zurück.
- Seit M4-028 liegt daneben das **Erweiterungs-JAR** `MailClient-<Version>-ext.jar`
  (JavaFX/WebKit + SQLite-Natives fremder Plattformen, ~67 MB). Legt man es neben das
  Slim-JAR, startet die App beides zusammen und nutzt wieder die echte WebKit-Vorschau
  (`-Dmailclient.ext=<Pfad>` für einen anderen Ort). Fehlt es, bleibt der JEditorPane-Fallback.
  Die Update-Funktion lädt nur das Slim-JAR (bzw. beim Fat-JAR das volle JAR) — das
  Erweiterungs-JAR wird nicht mitaktualisiert.

### Ablageort der Daten

Reihenfolge: `-Dmailclient.data=<Pfad>` → `location.txt` im Benutzerprofil → `portable.txt`
neben dem Jar → bestehendes `~/MailClient-Daten` → OS-Standard (Windows `%APPDATA%\MailClient`,
macOS `~/Library/Application Support/MailClient`, Linux `~/.local/share/mailclient`).
Im Programm: **Datei → Datenordner…** (Portabel / Benutzerverzeichnis / eigener Ordner).
Der Start loggt den benutzten Ordner. Inhalt: `mail.sqlite`, `attachments/`, `keyring.key`.

## Module (M0–M3 fertig, M4 weitgehend live)

| Paket | Klasse | Zweck |
|---|---|---|
| `de.metis.mail.model` | `MailAddress`, `MailMessage` | RFC-5322-Adressen, immutables Mail-Modell mit Builder |
| `de.metis.mail.security` | `HtmlSanitizer` | HTML-Whitelist-Sanitizer (Tag-Rewriter, Attribut-/Scheme-Filter) |
| `de.metis.mail.security` | `AttachmentPolicy` | Anhang-Blockliste, Doppelendungs-Erkennung, SHA-256 |
| `de.metis.mail.security` | `AuthenticationResultsParser` | SPF/DKIM/DMARC aus Authentication-Results-Headern |
| `de.metis.mail.security` | `SecurityBadge` | Ampel-Logik GREEN/YELLOW/RED/UNKNOWN + Label/Tooltip |
| `de.metis.mail.security` | `MailKeyring`, `SecretProtector`, `KeyringFileProtector` | Passwort-Verschlüsselung (AES-256-GCM, PBKDF2) mit lokalem Keyring |
| `de.metis.mail.spam` | `SpamHeuristicScorer` | Lokale Spam-Heuristik (0–100) |
| `de.metis.mail.storage` | `MboxSplitter`, `SearchQueryBuilder` | mbox → EML; sichere SQL-Suchklauseln (Platzhalter, ESCAPE) |
| `de.metis.mail.module` | `ClamdClient` | ClamAV TCP-Client (PING/VERSION/INSTREAM, 4-Byte-Längenpräfix) |
| `de.metis.mail.protocol` | `ImapMailClient`, `Pop3MailClient`, `SmtpMailClient`, `MailClientConfig`, `MessageConverter` | IMAP/POP3/SMTP via Jakarta Mail |
| `de.metis.mail.db` | `MailStore`, `StoredMessage`, `SyncItem`, `SyncService` | SQLite (Schema v7: accounts/folders/messages/attachments + auth_spf/dkim/dmarc + content_id + spam_reasons), Suche (FTS5), Papierkorb, Sync |
| `de.metis.mail.sync`, `...threading` | `MailSyncService`, `MessageThreader` | Sync-Pipeline, JWZ-Threading |
| `de.metis.mail.desktop` | `MailDesktopApp`, `MailFrame`, `AccountDialog`, `ComposeDialog`, `AppPaths`, `PreviewExport`, `Theme`, `UiSettings`, `LayoutPreset`, `I18n`, `DemoData`, `MenuBarAssembler`, `LayoutAssembler`, `ReaderView`, `AttachmentBar`, `ToolBarAssembler`, `MailHeaderView`, `FxHtmlPane`, `PreviewPane` | Swing-Shell (M4): Konten-CRUD, Sync, Papierkorb, Suche, Sicherheits-Ampel, Vorschau, Design/Layouts, DE/EN |

## Sicherheit

- **Passwörter verschlüsselt** in SQLite (Präfix `enc1:`), Schlüssel in `keyring.key` (Rechte 0600,
  beim ersten Start zufällig erzeugt). Klartext-Altbestand bleibt lesbar.
- **HTML-Sanitizer** vor jeder Anzeige (Whitelist, keine Skripte/Event-Handler). Seit M4-013
  erlaubt er **gefilterte Inline-Styles** (Eigenschaften-Whitelist; `url()`, `expression`,
  `javascript:`, `behavior`, `@import` fliegen raus) sowie harmlose Struktur-Tags und
  Tabellen-Attribute — `<style>`-Blöcke und `<script>` bleiben entfernt. Die WebView-Vorschau
  läuft mit **abgeschaltetem JavaScript** und deaktivierten Links (`pointer-events: none`). Die Vorschau im
  Systembrowser bekommt zusätzlich eine restriktive CSP (`default-src 'none'`) — damit lädt der
  Browser keine entfernten Bilder/Skripte nach (kein Tracking-Pixel).
  **Review 26.12.2026 (B2/B3) — behoben in Phase 5b:** Der Sanitizer ist jetzt ein linearer
  Zeichen-Scanner (kein Regex-Backtracking mehr); kaputte Tags werden escaped/verworfen,
  lange Tags können keinen `StackOverflowError` mehr auslösen (`HtmlSanitizerRobustnessTest`).
- **SPF/DKIM/DMARC** je Mail gespeichert (Schema v3) und als Ampel im Leser sichtbar.
- **SQL-Suche** ausschließlich mit Parametern; Benutzereingaben werden nie in SQL geklebt.
- **ClamAV**: `ClamdClient` live gegen einen echten clamd verifiziert — EICAR ergibt
  `stream: Eicar-Test-Signature FOUND`, eine saubere Mail `stream: OK`.
  **Seit 26.12.2026 in der App verdrahtet (Phase 5c, opt-in):** Datei → „ClamAV-Scan“
  aktiviert den Scan beim Öffnen von Anhängen (`ClamAvScanner`). INFECTED = harter Stopp;
  ist clamd nicht erreichbar, bleibt der Anhang nutzbar (Fail-open, Statuszeile) — die
  `AttachmentPolicy` prüft seit Phase 5b (R-009) **immer, vor dem Scan** (gesperrt = Stopp,
  verdächtig = Rückfrage), Dateinamen werden sanitisiert (`AttachmentNames`).

## Review 26.12.2026 — behoben in Phase 5b (26.12.2026)

Ein externes Code-Review (Claude) wurde am 26.12.2026 vollständig gegen den Code verifiziert
(22 Befundgruppen) und anschließend als **Phase 5b (R-001…R-017)** umgesetzt:
Reply/Forward-Versand mit Konto-Kontext, Papierkorb-Ansicht, korrekter Gelesen-Flag-Sync,
Konto-Umschalter, Selektions-Restore, Threading im App-Pfad, Anhang-Policy beim Öffnen +
Dateiname-Sanitizing, gehärteter HTML-Sanitizer, erzwungenes STARTTLS + Server-Identität +
Timeouts, fiktive Demo-Daten mit Einmal-Seed, vereinheitlichtes Spam-Scoring, Duplikate
konsolidiert, UID-inkrementeller Sync mit Flag-Batch, Passwort-Cache + Such-Debounce.
**Abnahme: 313 Tests, 0 Fehler** (`gradlew build`; Baseline 223 → +90 Regressionstests).

- **Befundlage + Umsetzungsstand:** [.specify/review-2026-12-26.md](.specify/review-2026-12-26.md)
- **Orientierung für Agenten (Claude u. a.):** [CLAUDE.md](CLAUDE.md)
- **Status:** Phase 5b in [.specify/tasks.md](.specify/tasks.md) abgeschlossen (R-001…R-017).
  **Phase 5c (26.12.2026): ClamAV-Verdrahtung (opt-in), FTS5-Volltextsuche (Schema v5),
  mbox-Import-UI umgesetzt.**
  **M4-012/M4-013 (28.12.2026): Lesekopf (Minimalform ↔ Details inkl. Spam-Begründung) und
  HTML-Vorschau mit WebKit (JavaFX WebView, Fallback JEditorPane).**
  **M4-014 (28.12.2026): Sicherheitsprüfungen stufen automatisch hoch — ≥2 von 3 SPF/DKIM/DMARC
  nicht erfüllt = Spam (Score ≥65), 1 von 3 = Spamverdacht (≥30), Bestandsmails migriert
  (Schema v7).**
  **M4-015…M4-026 (28.12.2026): Spam-Score auch in der Minimalform; JAR-Version folgt dem
  Release-Tag; ClamAV-Selbsttest (VERSION + EICAR) im Server-Dialog; Update-Funktion
  (GitHub-Release-Prüfung, SHA-256-geprüfter Download, Neustart); Schriftgröße in der
  Menüleiste (80–160 %); Anhang-Spalte 📎; Komplett-Virenscan; nur noch 2 Layouts
  (Default, Kompakt); Ordnerzähler (gesamt/ungelesen); mbox-Export; Hilfe-Dokumentation +
  ClamAV-Anleitung; Datei-Menü neu sortiert — 404 Tests, 0 Fehler.**
  Strato-Livetest ✅ 02.01.2027 erfolgreich (Georg). Offen: M5 (Android).

## Build

```bash
GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build   # kompilieren + 404 JUnit-5-Tests
gradle test       # nur Tests
gradle :desktop:fatJar   # MailClient-<Version>.jar — ein File, Start per java -jar (JDK 17+)
gradle :desktop:slimJar  # MailClient-<Version>-slim.jar — ohne WebKit, ~2,6 MB (M4-027)
gradle :desktop:extJar   # MailClient-<Version>-ext.jar — WebKit + fremde SQLite-Natives (M4-028)
```

Voraussetzung: JDK 17+ (entwickelt mit JDK 25 + Gradle 9.9; die CI baut mit Temurin 21).

**CI:** GitHub Actions führt bei jedem Push auf `main` Build, Tests sowie Fat- und Slim-Jar aus.
Tags `v*` erzeugen automatisch ein Release mit beiden Jars angehängt.

## Projektstruktur

```
├── settings.gradle          # Multi-Project: root + core + protocol + storage + desktop
├── core/                    # Model, Security (Sanitizer, Badge, Keyring), Spam, Storage-Utils
├── protocol/                # IMAP, POP3, SMTP via Jakarta Mail
├── storage/                 # SQLite-Store, Sync, Threading, Papierkorb
├── desktop/                 # Swing-Shell (M4) + Fat-Jar-Build
├── .specify/                # spec-kit: constitution, spec, spec-ui, plan, tasks, review-2026-12-26
├── CLAUDE.md                # Orientierung für Claude/Agenten: Build, Konventionen, bekannte Fallen
├── screenshots/             # UI-Screenshots (Hell/Dunkel)
└── brainwriting_java_mail_client.md   # Ursprüngliches Konzept
```

## Performance (M3-004, real gemessen)

100.000 Mails gegen eine echte SQLite-DB (kali):

| Operation | Zeit |
|---|---|
| 100K Inserts (Batch-Upsert, WAL) | 1,1 s (~94K msg/s) |
| Deep-Page-Query (offset 99950, limit 50) | 82 ms |
| LIKE-Suche | 58 ms |
| Voll-Read aller Zeilen (für Threading) | 458 ms |

→ 150K+ Mails sind für dieses Design problemlos machbar. Attachment-Binärdaten liegen
als Dateien auf Disk, nur Metadaten in der DB (hält die DB schlank).

## Roadmap

- **M0 ✅:** Core Foundation — Model, Security, Spam, Storage
- **M1 ✅:** IMAP, POP3, SMTP via Jakarta Mail (GreenMail-Integrationstests)
- **M2 ✅:** Security-Tests gegen bekannte Angriffe (27 XSS-Vektoren, Attachment-Evasion, clamd-Protokolltest, **EICAR-Livetest gegen echtes clamd am 13.10.2026**)
- **M3 ✅:** SQLite-Storage, Sync, Threading, 100K-Perf-Test
- **M4 🟡:** Desktop-UI in **Swing**. Live: Shell, 2 Layout-Presets (Default, Kompakt), Sprachumschaltung, Design-Menü,
  Farbschema Hell/Dunkel/Automatisch, Konto-Verwaltung (Anlegen mit Strato-Preset und Verbindungstest,
  **Bearbeiten/Löschen**, **Konto-Umschalter**), **echter IMAP/POP3-Sync mit Statuszeile**,
  **Papierkorb (Wiederherstellen / endgültig löschen / leeren)**, **SQL-Suche mit Feld-Präfixen**
  (`from:`, `subject:`, `has:attachment:`), **SPF/DKIM/DMARC-Ampel**, **Vorschau integriert oder im
  Systembrowser**, **wählbarer Ablageort (portabel / Benutzerprofil)**, Threading-Umschaltung,
  Spam-Prozent-Ampel, Build+Release über GitHub Actions,
  **SMTP-Versand mit Anhängen** (M4-007), **Anhang-Leiste im Leser** öffnen/speichern (M4-006)
  - **Seit 19.10.2026 zusätzlich:** **Paging-UI** (500er-Seiten, Zurück/Weiter, „Seite X von Y“), **Flag-/Lösch-Sync zum IMAP-Server** (gesehen/flag/gelöscht über Message-ID, reversibel ohne expunge) und **dauerhafte Sync-Statusanzeige je Konto**,
  **Tracking-Schutz**: die integrierte Vorschau entfernt entfernte Bilder (`img src` http/https/ftp), Opt-in per Ansicht → „Bilder dieses Absenders laden“.
  - **Seit 26.12.2026 zusätzlich (Phase 5b + 5c):** alle Review-Fixes R-001…R-017
    (siehe `.specify/review-2026-12-26.md`), **FTS5-Volltextsuche über den ganzen Body**
    (Schema v5, LIKE-Fallback), **mbox-Import** (Datei → „mbox importieren…“, Ordner „Import“),
    **ClamAV-Anhangscan** (opt-in, INFECTED = Stopp, Fail-open bei totem Daemon).
  - **Seit 28.12.2026 zusätzlich (M4-012/013):** **Lesekopf** über dem Leser — Minimalform
    zeigt nur Absender- und Empfänger-Adresse, Umschalter „Details“ blendet Von/An/Cc, Betreff,
    Datum, Message-ID, SPF/DKIM/DMARC sowie den **Spam-Score mit Regel-Begründung** ein
    (Schema v6 `spam_reasons`); **HTML-Vorschau mit JavaFX WebView (WebKit)** statt JEditorPane,
    JavaScript aus, Links inaktiv, entfernte Bilder weiter standardmäßig blockiert; sanitiser
    erlaubt jetzt **gefilterte Inline-Styles** und Struktur-Tags (h1–h6, blockquote, Tabellen-Attribute);
  - **M4-014:** **Sicherheitsprüfungen stufen Spam-Urteil hoch** — ≥2 von 3 SPF/DKIM/DMARC
    nicht erfüllt → Spam (Score-Untergrenze 65), 1 von 3 → Spamverdacht (30); fehlende
    Protokollangaben zählen nicht als Fehlschlag; Backfill für Bestandsmails (Schema v7).
  - **M4-015/M4-016/M4-017:** Spam-Score steht auch in der Minimalkopfzeile (mit
    Dark-Mode-Farben); JAR-Version wird aus dem Release-Tag abgeleitet (`MailClient-0.2.6.jar`);
    **ClamAV-Anbindungstest** (VERSION + EICAR-INSTREAM muss `FOUND` liefern) als Button
    „Testen“ im ClamAV-Server-Dialog und automatisch nach dem Speichern.
  - **M4-018:** **Update-Funktion** — Hilfe → „Nach Updates suchen…“ prüft GitHub Releases,
    lädt `MailClient-<version>.jar` nach `<Datenordner>/updates/`, prüft SHA-256 gegen den
    GitHub-Digest und startet nach Rückfrage neu (`-Dmailclient.waitForPid`); stiller
    Start-Check max. 1×/24 h (`update.checkOnStartup=false` deaktiviert).
  - **M4-019…M4-022:** Schriftgrößen-Feld `− / 100 % / +` in der Menüleiste (persistiert
    `ui.fontScale`, skaliert App + Vorschau), Anhang-Spalte `📎` in der Mail-Liste,
    Datei → „Alle Nachrichten auf Viren scannen“ (alle Anhänge via ClamAV, Zusammenfassung),
    Layouts auf **Default** und **Kompakt** (ehem. Foxmail) reduziert.
  - **M4-023…M4-026:** Ordnerzähler `(gesamt/ungelesen)` links im Baum, mbox-Export
    (Datei → E-Mail-Konto), Hilfe → Dokumentation + ClamAV-Installationsanleitung (auch in
    [docs/CLAMAV.md](docs/CLAMAV.md)), neuer „Über“-Dialog, Datei-Menü neu sortiert
    (Mails abrufen, E-Mail-Konto▸, Virenscanner▸, Datenordner, Beenden).
    Teststand: **404 JUnit-5-Tests, 0 Failures**.
  - **M4-027 (02.01.2027):** zweites, schlankes JAR `MailClient-<Version>-slim.jar`
    (~2,6 MB) neben dem Fat-Jar — ohne JavaFX/WebKit und ohne SQLite-Natives fremder
    Plattformen (Windows/Linux x86_64); Vorschau fällt auf JEditorPane zurück.
    Update-Funktion überspringt das Slim-Jar und lädt weiter das volle Jar.
    Teststand: **405 JUnit-5-Tests, 0 Failures**.
  - **M4-028 (02.01.2027):** Erweiterungs-JAR `MailClient-<Version>-ext.jar` neben dem
    Slim-JAR (JavaFX/WebKit + SQLite-Natives fremder Plattformen). Ein Launcher lädt
    Slim- und Ext-JAR zusammen → volle WebKit-Vorschau; Updates laden nur das Slim-JAR.
    Teststand: **410 JUnit-5-Tests, 0 Failures**.
  - *Offen:* HiDPI/Tray (Backlog), Android-UI (M5) — Strato-Livetest ✅ 02.01.2027
- **M5:** Android-UI

Details: [.specify/tasks.md](.specify/tasks.md) · UI-Vorgabe: [.specify/spec-ui.md](.specify/spec-ui.md)

## Mitwirkende

- **Metis AGI** (miniedi): erste Modulgenerationen (`MailAddress`, `MailMessage`, `AttachmentPolicy`,
  `HtmlSanitizer`, `ClamdClient`, `SpamHeuristicScorer`, `MboxSplitter`, `AuthenticationResultsParser`),
  dazu `MailKeyring`, `SecurityBadge`, `SearchQueryBuilder` — jeweils compile-geprüft, danach Review,
  Bugfix und Test durch Prometheus.
- **Prometheus** (OpenClaw Agent): Architektur, Integration, Bugfixes (BUG-001…005), 199 Tests,
  Swing-UI, CI/CD, Releases, Dokumentation.

## Lizenz

Apache License 2.0 (siehe LICENSE)
