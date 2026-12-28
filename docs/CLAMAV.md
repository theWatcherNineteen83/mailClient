# ClamAV-Installationsanleitung für MailClient

MailClient prüft Anhänge über einen lokalen **clamd** (ClamAV-Daemon, TCP-Port 3310).
Ohne erreichbaren clamd bleiben Anhänge nutzbar (Fail-open), werden aber als „nicht prüfbar“ markiert.

> **ClamWin reicht nicht:** ClamWin ist ein GUI-Frontend für die ClamAV-Engine und liefert
> `clamscan.exe`/`freshclam.exe`, aber **keinen clamd-Dienst**. MailClient spricht das
> clamd-Protokoll (INSTREAM) — installiere daher das offizielle ClamAV (siehe unten).

## Windows

1. **ClamAV für Windows** installieren: <https://www.clamav.net/downloads>
   (Windows-Builds enthalten `clamd.exe`, `clamscan.exe`, `freshclam.exe`).
2. `clamd.conf` bearbeiten (z. B. `C:\Program Files\ClamAV\clamd.conf`):
   ```
   TCPSocket 3310
   TCPAddr 127.0.0.1
   DatabaseDirectory C:\Program Files\ClamAV\database
   LogFile C:\Program Files\ClamAV\clamd.log
   ```
3. Signaturen aktualisieren: `freshclam.exe`.
4. clamd als Dienst einrichten/starten: `clamd.exe --install`, danach
   `net start "ClamAV Daemon"` (Dienstname kann je nach Installation abweichen).
5. In MailClient: **Datei → Virenscanner → ClamAV-Einstellungen…**
   Host `127.0.0.1`, Port `3310`, dann **Testen** klicken.
   Der Test schickt VERSION + den EICAR-Teststream; erwartet wird `FOUND`.
   Im Dialog **ClamAV installieren…** (bzw. **Hilfe → ClamAV-Installationsanleitung**)
   steht dieselbe Anleitung direkt im Programm.

## Linux (Debian/Ubuntu)

```bash
sudo apt install clamav clamav-daemon clamav-freshclam
sudo freshclam
```

In `/etc/clamav/clamd.conf`:

```
TCPSocket 3310
TCPAddr 127.0.0.1
```

```bash
sudo systemctl restart clamav-daemon
sudo systemctl status clamav-daemon
```

Danach in MailClient unter **ClamAV-Einstellungen…** Host `127.0.0.1`, Port `3310` eintragen und **Testen**.

## Testen

- **ClamAV-Einstellungen… → Testen**: VERSION-Abfrage + EICAR-Teststream per INSTREAM.
  Erfolgreich = „ClamAV bereit: <Version> — EICAR-Test erkannt (Eicar-Test-Signature)“.
- **Datei → Virenscanner → Alle Nachrichten prüfen**: scannt alle Anhänge aller Nachrichten
  und zeigt eine Zusammenfassung (sauber / infiziert / nicht prüfbar).

## Troubleshooting

- *Connection refused*: clamd läuft nicht → Dienst starten; Port/Adresse in `clamd.conf` prüfen.
- *Leere Antwort / Protokollfehler*: falscher Dienst auf dem Port (z. B. ClamWin ohne clamd).
- *EICAR nicht erkannt*: Signaturen veraltet → `freshclam` ausführen; ggf. EICAR-Erkennung in `clamd.conf` nicht deaktiviert haben.
- Einstellungen des Scanners liegen in der SQLite-Datei des Datenordners (`ui_settings`:
  `clamav.enabled`, `clamav.host`, `clamav.port`).
