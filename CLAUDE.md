# CLAUDE.md — Orientierung für Claude (und andere Agenten) in diesem Repo

> Lies zuerst `.specify/review-2026-12-26.md` (verifizierte Befundlage) und `.specify/tasks.md`
> (Status + Next Actions). Dieses File hier ist die Kurzreferenz, damit keine Missverständnisse
> zwischen Doku und Code entstehen.

## Was das Projekt ist

Modularer Java-Mail-Client (Java 17+, entwickelt mit JDK 25 / Gradle 9.5), Swing-Desktop-UI.
Module: `core` (Modell, Security, Spam, Storage-Utils), `protocol` (IMAP/POP3/SMTP via Jakarta
Mail), `storage` (SQLite-MailStore, Sync, Threading), `desktop` (Swing-Shell + Fat-Jar).
Öffentliches Repo: keine echten personenbezogenen Daten in Code, Demo-Daten oder Screenshots.

## Bauen & Testen (einzige Abnahme)

```bash
GRADLE_OPTS="-Xmx3g" ./gradlew --no-daemon build   # kompiliert + alle JUnit-5-Tests
./gradlew :desktop:fatJar                          # MailClient-0.1.0.jar (JDK 17+ startbar)
```

- JDK 17+ nötig; auf kali stirbt der Gradle-Daemon mit Default-Heap → `--no-daemon` + 3g.
- CI: `.github/workflows/build.yml` baut bei jedem Push auf `main`; Tags `v*` erzeugen ein
  Release mit Jar. Testzahlen immer aus den JUnit-XML ableiten, nicht schätzen.
- Netzwerk-Tests laufen gegen GreenMail auf Loopback (unprivilegierte Ports), keine echten
  Server. Ein Strato-Livetest ist offen und braucht Georgs Zugangsdaten — nicht eigenmächtig.

## Verbindliche Dokumentationskette (spec-kit)

`.specify/constitution.md` → `spec.md` / `spec-ui.md` → `plan.md` → `tasks.md`.
Nach jeder Code-Änderung: betroffene tasks.md-Zeile mit Datum + Commit + Evidenz nachziehen,
README nur bei nutzersichtbarer Änderung. Reihenfolge der anstehenden Arbeit:
**Review-Fixes (A/B) → Duplikate (C) → Performance (D) → neue Funktionen (F/M5)**,
siehe `.specify/review-2026-12-26.md`.

## Bekannte Fallen (Stand 26.12.2026, Commit ff1bfeb)

Diese Punkte sind verifiziert — bitte nicht aus alten README-/tasks-Formulierungen ableiten:

1. **„FERTIG"-Status ≠ verdrahtet.** Mehrere M4-Features existieren als Klasse, sind aber im
   App-Pfad nicht oder falsch angeschlossen (Threading, Reply/Forward-SMTP, Papierkorb,
   Konto-Umschalter). Details: review-2026-12-26.md, Abschnitte A/C.
2. **Header-Map ist unvollständig.** `MessageConverter.toMailMessage` kopiert nur 6 Header
   (Message-ID, In-Reply-To, References, Authentication-Results, Return-Path, Content-Type).
   `From` steht nur im Modell (`getFrom()`), nicht in `getHeaders()`. Wer Header liest, muss das
   wissen (Spam-Score-Bug C1).
3. **Ordner-Namen sind deutsche Konstanten** („Posteingang", „Gesendet", „Archiv",
   „Papierkorb"), Anzeige läuft über I18n. Remote-Mapping ist fix INBOX/Sent/Trash
   (`MailFrame.remoteFolderFor`), keine echten Server-Ordner.
4. **Eine geteilte SQLite-Connection** (`MailStore.conn`) für alle Threads; Transaktionen
   (`upsertMessages`, `applyThreadIds`) schalten AutoCommit darauf um. Nebenläufige Writes
   sind damit nicht sicher (D6).
5. **`folders.last_uid` existiert, wird aber nicht benutzt** — Sync ist immer „letzte 200 Mails
   voll" (D1). Nicht auf inkrementellen Sync vertrauen.
6. **Sanitizer ist regex-basiert** und hat bekannte Lücken (kaputte Tags B2, StackOverflow B3).
   HTML-Sicherheit nicht als gegeben annehmen; die Browser-Vorschau hat zusätzlich CSP, die
   integrierte JEditorPane-Ansicht nicht.
7. **AttachmentPolicy prüft nur ausgehende Anhänge** im Composer; empfangene werden beim
   Öffnen nicht geprüft, Dateiname ungeprüft als Pfad benutzt (B1/B4).
8. **Zwei Sync-Pipelines:** `de.metis.mail.db.SyncService` (App) und
   `de.metis.mail.sync.MailSyncService` (M3, Tests). Unterschiedliches Scoring (C1).
9. **Zwei MailAddress-Typen:** `model.MailAddress` und innere Klasse `MailMessage.MailAddress`.
10. **Demo-Daten werden beim Start neu gesät**, wenn das Konto „Georg Privat" fehlt
    (`MailDesktopApp`). Aktuell enthält `DemoData` eine echt wirkende Adresse — vor allen
    weiteren Arbeiten durch fiktive ersetzen (Abschnitt E des Reviews).
11. **MboxSplitter trennt auf `>From ` statt `From `** — für Standard-mbox falsch (F1).
    Der Kommentar „RFC 4180" ist falsch; mbox ist RFC 4155.

## Konventionen

- Commit-Stil: `feat(M4-xxx): …`, `fix(M4-xxx): …`, `docs: …` — deutsche Beschreibung,
  ASCII-Umlaute in Code-Kommentaren sind okay, Doku darf echte Umlaute.
- Tests: JUnit 5, pro Bugfix ein Regressionstest; GreenMail für Protokoll-Integration.
- UI-Texte ausschließlich über `I18n` (de/en), keine hartkodierten Strings im UI.
- Kein IO auf dem EDT (SwingWorker); Passwort-Entschlüsselung ist teuer (~40 ms/Konto, PBKDF2).
- Änderungen committen und pushen ist erlaubt (eigene Changes); Releases nur über Tag `v*`.
- Bei Unklarheit über Soll-Verhalten: `.specify/spec.md` / `spec-ui.md` lesen, sonst Georg
  fragen — nicht aus dem Alt-Code ableiten und stillschweigend festschreiben.
