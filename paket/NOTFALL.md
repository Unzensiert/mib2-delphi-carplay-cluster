# Notfall-Leiter für das Radio (Touran 5T, Delphi MIB2 Standard, P0231D)

Stufen vom harmlosesten zum aufwendigsten. Immer mit der niedrigsten passenden Stufe anfangen. Belegtes und Vermutetes ist getrennt gekennzeichnet.

**Grundregel: Ohne vorher getesteten Notzugang (Abschnitt 0) wird nichts installiert.**

**Wichtig am Radio:** Skripte immer mit `/bin/sh` starten, `sh` allein findet das Radio nicht. In den Beispielen steckt die Mod-Karte in `/sdc2`. Steckt sie in `/sdc1`, den Pfad anpassen. Hat das Auto nur einen USB-Anschluss, müssen iPhone und LAN-Adapter umgesteckt werden.

**Notzugang belegt (ein Testauto, Dezember 2026):** Telnet auf 192.168.1.4 geht als root ohne Passwort, sofort nach dem Anstecken des Adapters. Testmenü und Entwicklermodus waren nicht nötig. Der Zugang übersteht Neustarts. Fehlendes Telnet ohne Adapter ist kein Notfall. FTP lehnt root ohne Passwort ab, Dateien also per SD-Karte übertragen.

## 0. Notzugang vorher testen (ohne Mod, am unveränderten Radio)

### Hardware

| Teil | Hinweis |
|---|---|
| USB-Ethernet-Adapter **fürs Radio** mit Chipsatz **ASIX AX88772A/B** | Edimax EU-4208 (AX88772B), funktioniert. **Kein** Realtek RTL8152/8153 am Radio. |
| Adapter **am Computer** | beliebig, der Chipsatz ist hier egal. |
| LAN-Kabel | direkt Radio-Adapter ↔ Mac-Adapter |
| Computer | mit Telnet (siehe unten) |
| Diagnosegerät | VCDS, OBDeleven oder OBD11, für Steuergerät 5F (Entwicklermodus) |
| Batterieladegerät | Radio und Zündung laufen lange, die Batterie darf nicht einbrechen (Absturzursache 17: unterbrochene Installation) |
| SD-Karte FAT32 | für Mod-Dateien und Notschalter. Für Stufe 3 mindestens 8 GB. |

### Telnet auf dem Mac einrichten (einmalig)

macOS hat seit 10.13 kein Telnet mehr:

```sh
brew install inetutils
```

Feste Adresse für den USB-LAN-Adapter: **Systemeinstellungen → Netzwerk → (USB-LAN-Adapter) → Details → TCP/IP**. „IPv4 konfigurieren: Manuell“, IP-Adresse `192.168.1.10`, Teilnetzmaske `255.255.255.0`, Router leer lassen.

### Ablauf

**Im Testauto genügten die Schritte 3 bis 6.** Die Schritte 1 und 2 stammen von Robpol86 (Delphi 08xx, US-Gerät) und waren hier nicht nötig.

Quelle: <https://robpol86.com/mib2_comp_media.html>

1. Mit dem Diagnosegerät in Steuergerät **5F** den **Entwicklermodus** einschalten (Anpassung „Developer Mode“ bzw. „Entwicklermodus“ auf aktiv). Vorher den alten Wert notieren.
2. Radio neu starten. Im Testmenü (grünes Engineering-Menü, laut Robpol86 nach dem Entwicklermodus erreichbar) **Ethernet** einschalten.
3. Edimax-Adapter an den USB-Port des Radios (Mittelkonsole), LAN-Kabel zum Mac.
4. Am Mac im Terminal:
   ```sh
   ping 192.168.1.4
   telnet 192.168.1.4
   ```
   Laut Robpol86 Anmeldung als `root` ohne Passwort.
5. Erfolg: Eingabezeile des Radios. Prüfen, aber nichts ändern:
   ```sh
   echo $PATH
   type mkdir sync cat chmod gzip mv
   ls /extbin/apps/hmi/HMI/ /sdc1 /sdc2
   mount
   gzip -c -n < /extbin/apps/hmi/HMI/runHMI.sh > /tmp/k.gz && gzip -lv /tmp/k.gz
   gzip -c -n < /extbin/apps/hmi/HMI/config/bundles.properties > /tmp/k.gz && gzip -lv /tmp/k.gz
   rm /tmp/k.gz
   ```
   Meldet `type` für einen Befehl „not found“, vor allem Weiteren `PATH=$PATH:/ffs/bin:/ffs/sbin; export PATH` eingeben und noch einmal prüfen.

   Das Radio hat **kein `cksum`** (Befund 22.12.2026 aus den Firmware-Abbildern), deshalb der Umweg über `gzip`. In der zweiten Zeile jeder Ausgabe stehen die Prüfsumme (Spalte `crc`) und die Größe (Spalte `uncompressed`). Erwartet (Werksstand): runHMI.sh `a0645886` und `12815`, bundles.properties `c18faf62` und `8685`. Liegt das Paket schon auf der Karte, zeigt `/bin/sh /sdc2/titel-mod/status.sh` dasselbe bequemer. Weichen die Werte ab, nicht installieren und erst klären.
6. Telnet beenden (`exit`). Entwicklermodus darf bleiben, solange du die Mods testest. Danach auf den notierten Wert zurück.

Klappt Schritt 4 nicht: **nicht installieren.**

Windows statt Mac (nur ergänzend): Telnet-Client unter „Windows-Features“ aktivieren, Adapter-IPv4 auf 192.168.1.10/24, dann `telnet 192.168.1.4`.

## 1. SD-Notschalter (ohne Telnet)

Gilt für Titel-, Anruf- und Navi-Mod. Beim Treiberteil des Navi-Mods nach dem Einstecken der Karte einige Sekunden warten und das iPhone ab- und wieder anstecken.

1. Am Mac eine **leere Datei** `kombimod-aus` ins Wurzelverzeichnis einer FAT32-SD-Karte legen:
   ```sh
   touch /Volumes/<KARTE>/kombimod-aus
   ```
2. Karte ins Radio stecken. Startet der Mod beim nächsten Start der Bedienoberfläche, gibt er sofort auf. Läuft er gerade, baut er sich binnen etwa 2 s zurück, und das Kombi zeigt wieder „Apple CarPlay“.
3. Karte steckenlassen, bis Stufe 2 erledigt ist.

Wirkt nur, wenn die Bedienoberfläche startet und den Mod lädt. Eine Änderung an `bundles.properties` macht der Notschalter nicht rückgängig.

## 2. Rückbau per Telnet

Wenn Telnet geht (Abschnitt 0), mit dem Skript:

```sh
cd /sdc2/titel-mod        # oder /sdc1, siehe "ls /sdc1 /sdc2"
/bin/sh uninstall.sh
```

Wenn das Skript fehlt oder nicht läuft, die gleichen Schritte von Hand. Jede Zeile einzeln eingeben:

**1. Treiberteil des Navi-Mods abschalten** (schadet nicht, wenn er nicht installiert ist):

```sh
mount -uw /extbin
rm -f /extbin/apps/kombinav/an /extbin/apps/kombinav/probe /extbin/apps/bin/mm-ipod
sync
```

Ab Werk gibt es nur `/extbin/apps/usr/bin/mm-ipod`. Diese Datei **nicht** löschen. Der Ordner `/extbin/apps/kombinav` darf bleiben, ohne Startskript ist er wirkungslos.

**2. Sicherung prüfen und zurückspielen:**

```sh
gzip -c -n < /extbin/apps/kombimod/backup/bundles.properties.orig > /tmp/k.gz && gzip -lv /tmp/k.gz
```

Erwartet `crc` = `c18faf62`, `uncompressed` = `8685`. Sonst die Sicherung von der SD-Karte nehmen: `/sdc2/titel-mod/backup/bundles.properties.orig`.

```sh
cp -p /extbin/apps/kombimod/backup/bundles.properties.orig /extbin/apps/hmi/HMI/config/bundles.properties
gzip -c -n < /extbin/apps/hmi/HMI/config/bundles.properties > /tmp/k.gz && gzip -lv /tmp/k.gz
rm /tmp/k.gz
rm -rf /extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89
rm -rf /extbin/apps/kombimod
sync
```

Danach Radio neu starten. `runHMI.sh` wurde vom Titel-Mod nie verändert, sie muss nicht zurückgespielt werden.

Startet nur die Bedienoberfläche nicht (Bildschirm schwarz, Telnet geht): Stufe 2 genügt. Nach `cp` und `rm` neu starten.

## 3. Neu-Flash per SD-Karte mit dem Original-Update

Quelle der Dateien: dein eigenes Original-Update `MST2_EU_VW_P0231D`, vorher bereitlegen (4,63 GiB entpackt, 1.676 Dateien, größte 224 MiB, passt also auf FAT32).

1. Archiv am Mac entpacken (z. B. mit „The Unarchiver“ oder `7z x`). **Der Inhalt der obersten Ebene** gehört ins Wurzelverzeichnis einer leeren FAT32-Karte (≥ 8 GB): die Datei `metainfo2.txt` und die Ordner `STD2Nav_EU_VW`, `STD2Plus_EU_VW`, `STD2_EU_VW`, `ALPS_BT_CU`. Belegt durch die Archivliste: `metainfo2.txt` liegt in der Wurzel des Archivs.
2. Batterieladegerät an, Zündung an, Türen zu.
3. Karte ins Radio. Update im Menü starten: **Menü/Setup → Systeminformationen → Softwareaktualisierung** (so üblich bei MIB2 Standard; genaue Bezeichnung in deiner Sprache nicht geprüft). Alternativ im Engineering-Menü unter „Software update“. Quelle SD wählen, Update bestätigen.
4. Nicht unterbrechen. Das kann über eine Stunde dauern.

Was das bewirkt (laut `metainfo2.txt`, belegt): `EXTBIN_APPS.bin` wird nach `/extbin/apps_bak/` geschrieben (`DeleteDestinationDirBeforeCopy = "True"`). Dazu kommen die System-Abbilder EMB, STDB, STDF usw. **Vermutung:** Damit wird `/extbin/apps` samt `bundles.properties` vollständig ersetzt, auch eigene Verzeichnisse darin verschwinden. Ob dabei auch `/extbin/apps/kombimod` gelöscht wird, ist nicht belegt.

Voraussetzung: Die Bedienoberfläche muss so weit laufen, dass das Menü erreichbar ist. **Offen:** Ob Delphi-Geräte ohne laufende Bedienoberfläche einen erzwungenen Update-Modus haben (z. B. beim Start mit Karte oder über den blauen „Emergency Update“-Bildschirm, der in den 08xx-Projekten auftauchte), ist öffentlich nicht verlässlich beschrieben.

## 4. Letzter Ausweg

**Vermutung:** Auch Werkstätten spielen die Software per SD-Karte oder USB ein. Die Diagnose nutzen sie nur für Codierung und Komponentenschutz. Ein Neu-Flash über OBD ist nicht realistisch, denn rund 4,6 GiB über den Fahrzeugbus dauern zu lange.

Startet das Radio weder für ein SD-Update, noch ist es per Telnet erreichbar, bleibt:

- ein **Reparaturdienst**, der den Speicher des Radios direkt bespielt, oder
- ein **Tauschgerät** (Komponentenschutz und Codierung beachten).

**Deine eigenen Rettungswege sind Telnet (Stufe 2) und SD-Update (Stufe 3).** OBD dient nur zum Codieren, etwa des Entwicklermodus.

## Welche Stufe braucht welche Mod-Komponente im schlimmsten Fall?

| Komponente | Was kann schiefgehen | Schlimmster Fall | Stufe |
|---|---|---|---|
| Titel-Mod, Java-Klassen (`TestInterface-H25.14.89/`) | Fehler im Mod | Der Mod schaltet sich selbst ab (Fehlerzähler, Probestart, Absturzzähler). Kombi zeigt „Apple CarPlay“. | 1, sonst 2 |
| Titel-Mod, `bundles.properties` | H25 prüft die Datei doch (offen) und reagiert wie 08xx bei runHMI.sh mit „Emergency Update“/EMB | Radio startet ins Notfall-Update | 2, falls Telnet noch geht, sonst 3 |
| Titel-Mod, Klassenverzeichnis wird von J9 nicht akzeptiert | Bundle startet nicht, Fehlermeldung im Protokoll | Werksverhalten | keine nötig, nur 2 zum Aufräumen |
| Navi-Mod, Treiberteil (`bin/mm-ipod`, `kombinav/`) | iPhone lehnt ab, oder der iPhone-Treiber stürzt ab | CarPlay fällt aus. Ob das Radio dabei neu startet, ist offen (im Test nie passiert). Notschalter und Kurzlauf-Zähler greifen beim nächsten Anstecken. | 1, sonst 2 |
| Navi-Mod, Java-Teil (gleiches Bundle) | falsche oder keine Pfeile | Modul schaltet sich ab, Werksanzeige | 1, sonst 2 |
| Anruf-Mod (`kombimod.anruf`, gleiches Bundle) | Kombi reagiert auf die selbst gesendeten Anrufmeldungen unerwartet (offen, Codex R2-8) | Anrufanzeige falsch oder leer; Schalter `anruf-an` löschen bzw. Notschalter | 1, sonst 2 |
