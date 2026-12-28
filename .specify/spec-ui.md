# UI-Vorgabe (M4/M5) — Desktop-Client

Stand: 28.12.2026, ausformuliert von Georg, niedergeschrieben von Prometheus.

## 1. Technologie

- **Swing** (Georgs Entscheidung, 12.10.2026).
- Begründung pro Swing: im JDK enthalten (keine Runtime-Abhängigkeit), ausgereift,
  riesiges Ökosystem, System-Look-and-Feel plattformnativ.
- **Abgewogener JavaFX-Vorteil** (dokumentiert für die Entscheidung, nicht als Widerspruch):
  - JavaFX-WebView (WebKit) rendert modernes HTML — Swing hat nur `JEditorPane`
    (HTML 3.2 / CSS-Basis-Support). Moderne HTML-Mails sehen in Swing grober aus.
  - JavaFX hat CSS-Theming, Property-Binding, bessere HiDPI-Skalierung.
  - **Konsequenz für Swing:** HTML-Rendering über `JEditorPane` mit unserem
    `HtmlSanitizer` als Vorstufe (Whitelist-Tags/Attribute passen ohnehin gut zu
    JEditorPanes begrenztem CSS-Support). Qualitätsziel: lesbare Darstellung,
    keine Pixel-Perfektion. Später optional: WebView per JavaFX-Embedding
    (JFXPanel) oder JxBrowser nachrüstbar — Layout-System bleibt davon unberührt.

## 2. Layout-System (Kernanforderung)

- Klassisches 3-Spalten-Layout als Basis: **Ordnerbaum | Mail-Liste | Lesebereich**.
- **Aber: Layouts sind vom Anwender zur Laufzeit tauschbar** (umschaltbar per Menü/Settings).
- Mitgelieferte Layout-Presets (Stand 28.12.2026, M4-022 — aufgeräumt):
  1. **Default** — klassisches 3-Spalten-Layout (Ordner | Liste über Lesebereich)
  2. **Kompakt** (ehemals „Foxmail", umbenannt wegen möglicher Namensrechte) — 3 Spalten:
     Ordner/Konto | Liste mit Textvorschau | Lesebereich rechts
- Die früheren Presets Thunderbird/Outlook/Gmail wurden entfernt (geschützte Namen, Pflegeaufwand).
  Alte `ui.layout`-Werte werden migriert: `FOXMAIL` → `COMPACT`, entfernte Presets → `DEFAULT`.
- Technische Umsetzung: `MailUILayout`-Interface (Komponenten-Lieferant + Anordnung),
  Presets als Implementierungen; Umschalten ohne Neustart, Persistenz der Wahl in SQLite.

## 3. Threading

- **Als Option** (umschaltbar pro Ansicht/Account): flache Liste ODER Konversations-Gruppierung.
- Backend steht: `MessageThreader` (M3-003), thread_id in SQLite.

## 4. Account-Verwaltung

- **Mehrere E-Mail-Konten**, vollständig per UI verwaltet (Anlegen/Bearbeiten/Löschen/Test-Login).
- Pro Account: Protokoll (IMAP/POP3), Host/Port/Security (NONE/STARTTLS/SSL), Benutzer,
  Passwort (verschlüsselt gespeichert — nie Klartext in SQLite), SMTP-Einstellungen.
- Sync-Status pro Account sichtbar; manueller + automatischer Abruf.

## 5. Pflicht-Features (erste Version)

- Mail-Liste mit Sortierung (Datum/Absender/Betreff/Spam-Score), Paging für große Postfächer
- Lesebereich: Text + HTML (saniert), Header-Anzeige, SPF/DKIM/DMARC-Status-Badge
- Spam-Anzeige: Score + Ampel/Badge pro Mail (aus M2-Heuristik)
- Suche (Betreff/Absender/Inhalt) über die SQLite-Suche
- Attachments: anzeigen, öffnen (Desktop-Integration), speichern unter
- Schreiben/Antworten/Antworten an alle/Weiterleiten (SMTP, Multipart, Attachments)
- Flag/Gelesen/Ungesehen/Löschen (Soft-Delete lokal, IMAP-Flag-Sync wo möglich)
- Ordnerbaum (IMAP: Server-Ordner; POP3: nur Posteingang + lokale Ordner)

## 6. Nicht in der ersten Version (Backlog)

- Verschlüsselung (S/MIME, PGP), Signatur-Editor, Filter-/Regel-Engine,
  Benachrichtigungen (Tray), Kalenderschnittstellen, Offline-Cache-Strategie über
  Erstsync hinaus, Android-UI (M5) erst nach M4-Fertigstellung.

## 7. Qualitätsrahmen (Constitution gilt)

- Core/Protocol/Storage-Module bleiben UI-frei; `desktop/`-Modul hängt nur an ihnen.
- UI-Code auf dem EDT; Sync/Netz immer in Worker-Threads (SwingWorker/Executor),
  keine blockierenden IO-Aufrufe im EDT.
- Jede Layout-/Feature-Einheit mit Tests (Kopfbereiche: Model-Bindung, Preset-Logik),
  UI-Smoke-Tests headless wo möglich.

## 8. Umsetzungsstand (13.10.2026)

Erledigt: Swing-Shell mit 5 Layout-Presets (inkl. Foxmail), Sprachumschaltung DE/EN,
Design-Menü (plattformgefiltert), Farbschema Hell/Dunkel/Automatisch (SQLite-persistiert),
Konten-Verwaltung (Anlegen mit Strato-Preset + Live-Verbindungstest, **Bearbeiten/Löschen**,
**Konto-Umschalter** in der Toolbar), **echter IMAP/POP3-Sync** mit Statuszeilen-Feedback,
**Papierkorb** (Löschen → Papierkorb, Wiederherstellen, endgültig löschen, Papierkorb leeren),
**Suche in SQL** mit Feld-Präfixen (`from:`, `subject:`, `has:attachment:`),
**SPF/DKIM/DMARC-Ampel** im Leser, **Vorschau wahlweise integriert (JEditorPane) oder im
Standardbrowser des Systems**, **wählbarer Ablageort**, Threading-Umschaltung, Spam-Prozent-Ampel,
Icon/Logo.

Offen (Backlog M4): SMTP-Versand (M4-007), Attachment-UI öffnen/speichern (M4-006), Paging-UI,
HiDPI/Tray, Flag- und Lösch-Sync zum IMAP-Server.

### 8.1 Vorschau im Systembrowser (Implementierungsdetail)

`PreviewExport` schreibt das bereits sanitisierte HTML als UTF-8-Datei mit
`Content-Security-Policy: default-src 'none'; img-src data:; style-src 'unsafe-inline'`
und übergibt sie an `Desktop.browse`. Damit lädt der Browser **keine entfernten Bilder oder
Skripte** nach (kein Tracking-Pixel beim reinen Ansehen). Ist kein Desktop/Browser verfügbar,
bleibt die integrierte Ansicht aktiv und die Statuszeile meldet den Grund.

Menü: **Ansicht → Vorschau öffnen mit** (Integriert / Standardbrowser, in SQLite persistiert) sowie
**Ansicht → Ausgewählte Mail im Browser öffnen** für den Einzelfall.

### 8.2 Ablageort (Implementierungsdetail)

`AppPaths.resolveDataDir()` löst in dieser Reihenfolge auf:

1. `-Dmailclient.data=<Pfad>`
2. `location.txt` im Benutzerprofil (vom Menü geschrieben: `portable`, `user` oder ein Pfad)
3. Marker `portable.txt` neben dem Jar
4. bestehendes `~/MailClient-Daten` (Abwärtskompatibilität)
5. OS-Standard (Windows `%APPDATA%\MailClient`, macOS `~/Library/Application Support/MailClient`,
   Linux `~/.local/share/mailclient`)

Menü: **Datei → Datenordner…** (Portabel / Benutzerverzeichnis / eigener Ordner / Ordner öffnen).
Der Start gibt den benutzten Ordner auf der Konsole aus; Änderungen greifen nach einem Neustart.

### 8.3 Papierkorb (Implementierungsdetail)

`MailStore` bietet `listDeleted`/`countDeleted` (Papierkorb-Ansicht), `restore`,
`purge` (endgültig, inklusive Anhang-Dateien von der Platte) und `purgeDeleted`
(Papierkorb leeren). Die vier Standard-Ordner werden für jedes Konto sichergestellt.
⚠️ Grenze: Das Löschen wirkt **lokal** — der IMAP-Server wird (noch) nicht informiert.


### 8.4 Lesekopf und HTML-Engine (Umsetzung 28.12.2026)

- **Lesekopf (M4-012, §9):** `MailHeaderView` über dem Mailtext. Minimalform (Standard)
  zeigt `Von: <absender>` und `An: <empfänger>` (nur E-Mail-Adressen). Der Umschalter
  „Details“/„Weniger“ blendet die Detailform ein (Von mit Name, An, Cc, Betreff, Datum,
  Message-ID, In-Reply-To, SPF/DKIM/DMARC, Spam-Score + Regel-Begründung). Zustand in
  `ui_settings` → `reader.header.detailed` (Default `false`). Begründung kommt aus
  Schema v6 (`messages.spam_reasons`, befüllt von `MailSyncService` via
  `MessageScoring.explain`).
- **HTML-Vorschau (M4-013, §10):** `PreviewPane`-Abstraktion; `FxHtmlPane` rendert mit
  JavaFX WebView (WebKit 21.0.13, JFXPanel) — JavaScript aus, Links per CSS deaktiviert,
  Remote-Bilder weiter durch M4-010-Vorverarbeitung entfernt, Inline-Bilder als data:-URI,
  Theme-CSS hell/dunkel. `SwingHtmlPane` bleibt als automatischer Fallback (auch per
  `-Dmailclient.preview.engine=swing` erzwingbar). `HtmlSanitizer` erlaubt gefilterte
  Inline-Styles plus Struktur-Tags/Tabellen-Attribute; `<style>`-Blöcke bleiben entfernt.
  Fat-Jar ~72 MB (Linux-WebKit-Natives).
- **Abnahme 28.12.2026:** 375 Tests, 0 Failures; xvfb-Probe: WebKit aktiv, Tabelle/
  Blockquote/Farben gerendert, Lesekopf-Details (Spam 35/100 + Regeln) sichtbar (OCR).
  Commit 8b69dfc.

## 12. Schriftgröße, Anhang-Anzeige, Komplett-Virenscan (M4-019…M4-021, 28.12.2026)

- **Schriftgrößen-Feld (M4-019):** oben in der Menüleiste neben `Hilfe`: `−` / `100 %` / `+`.
  80–160 % in 10-%-Schritten, persistiert in `ui_settings` (`ui.fontScale`). Skaliert alle
  Swing-Komponenten und Menüs (Basisgröße je Komponente gemerkt, kein Kumulieren), die
  WebKit-Vorschau per Seiten-Zoom und den JEditorPane-Fallback per CSS.
- **Anhang-Anzeige (M4-020):** eigene Spalte `📎` in der Mail-Übersichtstabelle
  (`StoredMessage.hasAttachment` via `EXISTS`-Abfrage auf `attachments`, Tooltip
  „E-Mail hat einen Anhang“).
- **Alle Nachrichten auf Viren scannen (M4-021):** Datei → „Alle Nachrichten auf Viren scannen“
  prüft alle Anhänge aller Mails über ClamAV (Werkzeug: `MailStore.listAllAttachments()`),
  Fortschritt in der Statuszeile, Abschluss-Dialog mit {n} geprüft / sauber / infiziert /
  nicht prüfbar und Liste der Funde. Benötigt aktivierten Virenscan (sonst Hinweis).

## 13. Ordnerzähler, mbox-Export, Hilfe-Doku, Datei-Menü (M4-023…M4-026, 28.12.2026)

- **Ordnerzähler (M4-023):** In der Ordnerliste links steht je Ordner `Name (gesamt/ungelesen)`
  mit Tooltip; Papierkorb zählt soft-gelöschte Mails des Kontos. Zeigt nur ungelesene
  (nicht gelöschte) Nachrichten.
- **mbox-Export (M4-024):** Datei → E-Mail-Konto → mbox exportieren… exportiert den aktuell
  gewählten Ordner als mbox (Envelope, Header, Text/HTML, Anhänge multipart/base64, mboxrd).
- **Hilfe (M4-025):** Hilfe → Dokumentation (HTML aus Jar-Ressource, Links extern),
  Hilfe → ClamAV-Installationsanleitung; Über zeigt Version, Module, Links (GitHub, Releases).
  Im Repo: docs/CLAMAV.md; README verlinkt Azul Zulu JRE; GitHub-Homepage = Azul-Downloads.
- **Datei-Menü (M4-026):** 1 Neue Mail · 2 Mails abrufen · 3 E-Mail-Konto ▸ (Anlegen,
  Bearbeiten, Löschen, mbox importieren…, mbox exportieren…) · 4 Virenscanner ▸
  (Virenscan aktiv, ClamAV-Einstellungen…, ClamAV installieren…, Alle Nachrichten prüfen) ·
  5 Datenordner · 6 Beenden.



## 11. Programminterne Update-Funktion (M4-018, Entscheidung 28.12.2026)

- **Prüfung:** GitHub-Releases-API (`/repos/theWatcherNineteen83/mailClient/releases/latest`,
  HTTPS, User-Agent, kein Token). `tag_name` wird semver mit der Manifest-Version
  `Implementation-Version` verglichen (im Fat-Jar aus dem Release-Tag gesetzt).
- **Auslöser:** Menü **Hilfe → Nach Updates suchen…** (Dialog: installierte/neueste Version,
  Download mit Fortschritt in der Statuszeile, Neustartangebot). Beim Start ein stiller Check
  max. 1×/24 h (`ui_settings` `update.lastCheck`, abschaltbar `update.checkOnStartup=false`),
  der nur einen Statuszeilen-Hinweis setzt.
- **Download/Sicherheit:** Asset `MailClient-<version>.jar` wird nach
  `<Datenordner>/updates/` geladen; **SHA-256 muss zum GitHub-Asset-Digest passen**
  (fehlt der Digest → Ablehnung), sonst wird die Datei verworfen. Kein automatischer Start
  ohne Rückfrage; Größe wird geprüft; Dateiname auf `[A-Za-z0-9._-]` begrenzt.
- **Neustart:** neues JAR bleibt versioniert liegen; die neue Instanz wird mit
  `-Dmailclient.waitForPid=<alte PID>` und `-Dmailclient.data=<Datenordner>` gestartet und
  wartet, bis die alte Instanz beendet ist (Windows-Dateilock, SQLite nicht doppelt offen).
  Alte `MailClient-*.jar`/`.part` im Update-Ordner räumt der nächste Start auf
  (laufendes JAR ausgenommen).
- **Umsetzung:** keine neue Abhängigkeit — `java.net.http.HttpClient`, kleiner JSON-Parser
  in `de.metis.mail.update` (`ReleaseClient`, `ReleaseInfo`, `Semver`, `MiniJson`),
  UI in `MailFrame` + `UpdateInstaller`.



## 9. Lesekopf im Lesebereich (Entscheidung 28.12.2026)

**Beschluss (Georg, 28.12.2026):** Der Lesebereich zeigt über dem Mailtext einen
Lesekopf. Standard ist die **Minimalform**: Absender- und Empfänger-Adresse
(E-Mail-Adressen, ohne Namen) sowie seit M4-015 (Georg, 28.12.2026) der **Spam-Score
kompakt** (`Spam: 45 % (Verdächtig)`, farbig nach Ampelstufe), z. B.

```
Von: alice@example.com   An: bob@example.com   Spam: 45 % (Verdächtig)   [Details]
```

In der Detailansicht wandert der Spam-Score in die Detailzeile (mit Begründung) und
wird oben ausgeblendet.

Ein Umschalter **„Details" / „Weniger"** wechselt in die ausführliche Form. Die Wahl
wird in `ui_settings` unter `reader.header.detailed` gespeichert (Standard: aus =
Minimalform, damit der Leser ruhig bleibt).

**Detailform** (leere Felder werden weggelassen):
- Von (Name und Adresse), An, Cc
- Betreff, Datum (lokal formatiert)
- Message-ID, In-Reply-To (falls vorhanden)
- Sicherheit: SPF / DKIM / DMARC (Status je Check)
- **Spamfilter-Ergebnis:** Score 0–100 mit Ampelstufe (gleiche Schwellen wie die
  Liste: <30 grün, <60 gelb, sonst rot) und die auslösenden Heuristik-Regeln mit
  Punktwerten (z. B. „Fehlende Authentifizierung +20, Dringlichkeitswörter +15").
  Die Begründung wird beim Sync mitgespeichert (Schema v6, Spalte
  `spam_reasons`); bei Alt-Mails ohne gespeicherte Begründung erscheint der Score
  mit Hinweis „Begründung nicht gespeichert".

Die bestehende Sicherheits-Ampel (Badge) bleibt zusätzlich im Kopf sichtbar.

**Vorrang der Sicherheitsprüfungen (M4-014, Georg 28.12.2026):** Sind bei SPF/DKIM/DMARC
mindestens **2 von 3** gemeldeten Prüfungen nicht erfüllt (Status ≠ `pass`), ist die Mail
mindestens als **Spam** einzustufen (Score-Untergrenze **65**, also über der 60er-Schwelle,
rot). Bei **1 von 3** nicht erfüllten Prüfungen mindestens **Spamverdacht** (Untergrenze
**30**, orange). Nicht im `Authentication-Results`-Header genannte Protokolle gelten als
unbekannt und nicht als Fehlschlag; ohne jeden Prüfwert keine Hochstufung. Die Anhebung
erscheint in der Begründung als `auth_checks_<n>` („2 von 3 Sicherheitsprüfungen nicht
erfüllt +N") und wird bei Bestandsmails beim Upgrade auf Schema v7 einmalig nachgezogen.

**Nicht Teil davon:** Roh-Header (Received, List-Unsubscribe …). Dafür werden
weiterhin keine vollständigen Header gespeichert (vgl. CLAUDE.md Falle 1); ein
späterer Roh-Header-Dialog wäre ein eigenes Feature.

## 10. HTML-Vorschau — Renderer (Entscheidung 28.12.2026)

Frage Georg: „Die Mailvorschau sieht noch sehr einfach aus — wie macht das
Thunderbird oder Outlook?" — Antwort und Konsequenz:

- **Thunderbird** rendert HTML-Mails mit **Gecko** (derselben Engine wie Firefox),
  **Outlook** (klassisch) mit dem **Word-/MSHTML-Renderer**, das neue Outlook und
  Outlook Web mit **Chromium/Edge WebView2**. Alle drei betten also eine echte
  Browser-Engine ein, führen kein JavaScript aus und blockieren entfernte Inhalte
  standardmäßig.
- **Entscheidung:** Die integrierte Vorschau nutzt **JavaFX WebView (WebKit)**,
  eingebettet per `JFXPanel`. Ist JavaFX/WebKit auf der Plattform nicht verfügbar,
  fällt die Vorschau automatisch auf das bisherige `JEditorPane` zurück (kein
  Fehlerdialog, Hinweis im Log). Der Modus „Vorschau im Systembrowser" bleibt
  unverändert.
- **Sicherheit bleibt vorgelagert:** `HtmlSanitizer` läuft vor jeder Anzeige;
  JavaScript ist in der WebView abgeschaltet; Links sind in der Vorschau nicht
  anklickbar (`pointer-events: none`) — extern öffnen wie bisher über
  *Ansicht → Ausgewählte Mail im Browser öffnen*; entfernte Bilder bleiben
  standardmäßig entfernt (Opt-in je Absender, M4-010); geladen wird nur der
  sanitisierte HTML-String per `loadContent` (keine Basis-URL), Inline-Bilder
  (`cid:`) als `data:`-URIs.
- **Darstellung:** WebView erhält ein Basis-CSS aus `Theme` (Schrift, Text- und
  Hintergrundfarbe für Hell/Dunkel); eigenes CSS der Mail hat Vorrang.
- **Build-Kosten (bewusst akzeptiert):** `org.openjfx`-Abhängigkeiten
  (`javafx-base/graphics/controls/swing/web/media`) mit OS/Arch-Klassifikator.
  Das Fat-Jar wächst dadurch um ca. 55 MB (WebKit-Natives) und ist für WebKit an
  die Build-Plattform gebunden; auf anderen Plattformen greift der
  `JEditorPane`-Fallback. Abschaltbar per `-Dmailclient.preview.engine=swing`
  (bzw. `preview.engine` in `ui_settings`).

