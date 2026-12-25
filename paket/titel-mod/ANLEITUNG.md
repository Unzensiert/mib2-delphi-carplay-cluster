# Titel-Mod: CarPlay-Musiktitel im Kombi

**Läuft im Testauto dauerhaft (Stand 25.12.2026).** Titel, Pause und Quellenwechsel funktionieren, neue Titel kommen schnell. Der Alltagstest über mehrere Tage steht noch aus.

**Wichtig am Radio:** Skripte immer mit `/bin/sh` starten, `sh` allein findet das Radio nicht. In den Beispielen steckt die Mod-Karte in `/sdc2`. Steckt sie in `/sdc1`, den Pfad anpassen. Hat das Auto nur einen USB-Anschluss, müssen iPhone und LAN-Adapter umgesteckt werden.

Gerät: VW Touran 5T, Discover Media MIB2 Standard von Delphi, `MST2_EU_VW_P0231D`, HMI `H25.14.89`, Variante `STD2Nav_EU`. Auf jedem anderen Stand bricht das Installationsskript ab.

## Was der Mod tut

Wenn CarPlay die Audioquelle ist, zeigt das Kombi ab Werk nur „Apple CarPlay“. Der Mod ersetzt diesen Text durch Titel, Interpret und Album.

- **Woher die Daten kommen:** Das Delphi-Programm `CarPlay` liest die Titeldaten vom iPhone-Treiber und meldet sie über die interne Schnittstelle `DSICarplay` (Attribut 3) an die Bedienoberfläche. Die VW-Bedienoberfläche hört dort ab Werk nicht hin. Der Mod meldet sich zusätzlich als Zuhörer an. Ersatzweise liest er die PPS-Datei `nowplaying`, solange über DSI noch nie etwas kam.
- **Wie es ins Kombi geht:** Die Werksfunktion für die Senderanzeige im Kombi (BAP AudioSD, Funktion 21) bleibt unverändert. Der Mod schaltet sich nur zwischen sie und ihren Sendeweg. Er ändert nur eine Meldung, deren erster Text genau „Apple CarPlay“ ist. Alles andere geht unverändert durch: Radio, USB, Bluetooth und Android Auto.
- **Ohne Titel** (Pause länger als 3 s mit Status „gestoppt“, Handy ab, ungültige Daten) kommt wieder der Werkstext.
- Texte werden auf 72 Byte gekürzt. Das ist die Grenze, die das Werk selbst setzt. Umlaute werden dabei nicht zerschnitten. Emojis und Symbole werden entfernt; besteht der Titel nur daraus, bleibt der Werkstext „Apple CarPlay“.

## Was am Gerät verändert wird

| Datei | Änderung | Werksdatei? |
|---|---|---|
| `/extbin/apps/hmi/HMI/runHMI.sh` | **keine** | ja, bleibt byte-gleich |
| `/extbin/apps/hmi/HMI/config/bundles.properties` | Lateload-Liste `…,71` → `…,71,57`, dazu 3 Zeilen für Bundle 57 | ja, Sicherung auf Gerät und SD |
| `/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/` | neues Verzeichnis mit 32 `.class`-Dateien (Titel-, Anruf- und Navi-Modul; Navi ist ohne `install.sh navi` aus) | nein, neu |
| `/extbin/apps/kombimod/` | Schalter, Zähler, Sicherung | nein, neu |

**Warum so:** Bei Delphi-Geräten mit 08xx führt eine veränderte `runHMI.sh` (Größe oder Prüfsumme) nach einigen Minuten zum „Emergency Update“ (tetesh/mst2-delphi-mod, Issue 7). Deshalb bleibt sie unangetastet. Der Werks-Bootclasspath enthält bereits einen Eintrag `$MIBJAR/TestInterface-H25.14.89` ohne „.jar“. Diese Datei gibt es ab Werk nicht, die echte heißt `TestInterface-H25.14.89.jar`. Der Mod legt genau dort ein Klassenverzeichnis an.

**Annahmen und was der Test im Auto ergab (25.12.2026):** 1 ist bestätigt. Zu 2: In den ersten rund 15 Minuten und nach mehreren Neustarts kam kein „Emergency Update“, langfristig ist das offen. 3 ist bestätigt.

1. Die J9-VM nimmt ein Verzeichnis in `-Xbootclasspath` an. Bei Java ist das Standard. Für diese J9 2.3 spricht viel dafür: Die Klassenbibliothek des Radios (`com.ibm.oti.vm.AbstractClassLoader` in `delphi.jxe`) behandelt den Eintragstyp 1 ausdrücklich als Verzeichnis (Pfad + Trenner, Datei per `openFile`), Typ 2 als Jar. Das native Laden der Klassen selbst ist damit aber nicht bewiesen. Gilt die Annahme nicht, findet der Bundle-Lader die Klasse nicht, meldet einen Fehler und startet alles andere normal (geprüft im dekompilierten Lader).
2. H25 prüft `bundles.properties` zur Laufzeit nicht gegen `hashes.txt`. Zwei Delphi-Projekte ändern diese Datei auf 08xx im Auto ohne berichtete Folgen. Für H25 ist das nicht belegt. Deshalb nach der Installation 15 Minuten im Stand beobachten (siehe unten).
3. `/extbin` ist beim Start der Bedienoberfläche beschreibbar. Ist es das nicht, startet der Mod gar nicht. `status.sh` zeigt dann „Datenordner nicht beschreibbar“.

## Voraussetzungen (alle erfüllt, sonst nicht installieren)

1. **Notzugang vorher getestet:** Du hast per Telnet über USB-Ethernet eine Root-Shell auf dem Radio bekommen, siehe `paket/NOTFALL.md`, Abschnitt „Notzugang vorher testen“. Ohne funktionierenden Notzugang **nicht installieren**.
2. Dein eigenes Original-Update `MST2_EU_VW_P0231D` liegt bereit (Stufe 3 der Notfall-Leiter).
3. Auto steht, Batterie am Ladegerät, Zündung an, Radio läuft.
4. SD-Karte (FAT32) mit dem Ordner `titel-mod/`, die Klassen vorher selbst gebaut. Nötig sind `dateien/`, `pruefsummen.txt` und die `.sh`-Dateien. `src/`, `test/` und `bauen.py` braucht das Radio nicht.

## Installation (per Telnet)

Wie du die Verbindung herstellst, steht in `NOTFALL.md`. Auf dem Radio:

```sh
ls /sdc1 /sdc2            # wo liegt die Karte? Im Folgenden /sdc2
cd /sdc2/titel-mod
/bin/sh status.sh              # nur lesen: Werksstand?
/bin/sh install.sh             # prüft alles, bricht bei jeder Abweichung ohne Änderung ab
```

Das Skript meldet am Ende „FERTIG“. Es hat genau **einen Probestart** vorgemerkt.

**Probestart:** Radio neu starten (Zündung aus, Tür auf und zu, 2 Minuten warten, Zündung an) oder in der Telnet-Shell nichts tun und auf den nächsten Start warten. Dann:

1. iPhone per Kabel anschließen, CarPlay-Musik abspielen, aufs Kombi schauen (Menü Audio).
2. **15 Minuten im Stand laufen lassen.** Kommt ein blauer Bildschirm „Emergency Update“ oder startet das Radio neu: sofort `/bin/sh uninstall.sh` (siehe Rückbau).
3. `/bin/sh /sdc2/titel-mod/status.sh` zeigt jetzt `titel: probe-ok=ok`, wenn die Bedienoberfläche 60 Sekunden mit dem Mod lief.

**Dauerhaft einschalten** (erst nach erfolgreichem Probestart):

```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh titel
```

Ausschalten ohne Rückbau: `/bin/sh /sdc2/titel-mod/aktivieren.sh titel aus`.

## Schutzmechanismen

| Schutz | Wie |
|---|---|
| Notschalter | Leere Datei `kombimod-aus` auf die SD-Karte (Wurzelverzeichnis) legen. Beim Start startet der Mod dann nicht. Im laufenden Betrieb merkt er es binnen 2 s und baut sich zurück. |
| Probestart | Nach `install.sh` läuft der Mod genau einmal. Dauerhaft erst nach `aktivieren.sh`, und das geht nur, wenn der Probestart 60 s ohne Neustart der Bedienoberfläche lief. |
| Absturzzähler | Jeder Start, der keine 60 s übersteht, zählt, wenn der nächste Start binnen 10 Minuten folgt. Nach 3 solchen Starts in Folge schaltet sich der Mod dauerhaft ab (`titel-aus-grund`). Startet die Bedienoberfläche im selben Boot neu, bevor der Mod eingeschwungen ist, schaltet er sich sofort ab. |
| Fehlerzähler | Ab 20 abgefangenen Fehlern schaltet sich der Mod ab und stellt den Werkszustand der Kombifunktion wieder her. |
| Werksverhalten | Jeder Fehler endet beim Werkstext. Der Mod schreibt nichts in die Werkslisten der Bedienoberfläche und überschattet keine Werksklasse. |
| Protokoll | Nur im RAM, `/dev/shmem/kombimod.status` (eine Zeile). Ausführlich nur mit Datei `/dev/shmem/kombimod-debug`, höchstens 64 KiB. Keine Titel, Namen oder Nummern. |

## Rückbau

```sh
/bin/sh /sdc2/titel-mod/uninstall.sh
```

Das Skript stellt `bundles.properties` byteweise aus der Sicherung wieder her (Gerät, sonst SD-Karte) und prüft die Prüfsumme. Danach löscht es das Klassenverzeichnis und den Datenordner. Ist `bundles.properties` weder Werks- noch Mod-Stand, etwa nach einem Software-Update, bricht es ohne Änderung ab. Nur wenn du sicher bist: `/bin/sh uninstall.sh erzwingen`.

Ohne Telnet bleibt die SD-Karte mit `kombimod-aus` als Notschalter. Weitere Stufen stehen in `paket/NOTFALL.md`.

## Was geprüft ist (am PC) und was nicht

| Geprüft | Ergebnis |
|---|---|
| Kompilierung gegen die echten Klassen aus `MIBHMI.jxe` und `delphi.jxe` (J9-Foundation-Bibliothek, Quelltext 1.3, Klassenformat 46) | fehlerfrei |
| Unit-Tests Text, Kürzung, Umlaute, Emoji, PPS-Parser, Fuzzing mit 2 × 20.000 Zufallseingaben | 9/9 |
| Einbautest: **echter Delphi-Bytecode** von `CurrentStationInfo`, `CurrentStationInfo_Status`, `BAPString`, `BAPStageObserver`, `ASLDatapoolImpl` läuft auf dem PC mit nachgebildeter Umgebung. Geprüft werden Ersetzen, Rückbau, andere Quellen unberührt, Längen und Stopp-Frist. | 11/11 |
| Wächter: Probestart, Absturzzähler, kurze Fahrten, Notschalter, kaputte Zählerdateien | 15/15 |
| Anruf-Modul (`paket/anruf-mod/ANLEITUNG.md`) gegen echten Delphi-Bytecode | 13/13 |
| Navi-Modul, Java-Teil (`paket/navi-mod/JAVA.md`): Ringleser, Dekoder, Fuzzing, Einbau gegen echten Delphi-Bytecode | 63/63 |
| Trockenlauf der Skripte gegen Kopien der Werksdateien, mit Abbruchfällen ohne Änderung, byteweisem Rückbau, absichtlich kaputtem `cksum`, falschem gzip-Format, abgeschnittener Prüfliste, Sperre. Seit 25.12.2026 auch mit `mkdir`, das im Temp-Ordner scheitert, und ohne `sh` im Suchpfad, wie am Radio | bash und mksh je 82 OK, dazu Update-Skript je 35 OK / 0 Fehler (`test/trockenlauf-ergebnis.txt`) |
| Befehlsbestand des Radios aus den Firmware-Abbildern (/proc/boot, /ffs, /extbin) | alle benutzten Befehle vorhanden (gzip, cp, mv, rm, mkdir, sync, cat, mount); `cksum` fehlt am Radio, deshalb Prüfsumme per gzip |
| Vier Reviews durch Codex mit Fokus auf Absturzursachen | 44 Befunde, alle selbst geprüft: 37 eingearbeitet, 1 widerlegt, 3 nur im Auto klärbar, 3 als geringes Restrisiko belassen |

**Im Auto bestätigt (25.12.2026):** `install.sh`, `aktivieren.sh`, `aktualisieren.sh`, `navi-option.sh` und `status.sh` laufen auf der Shell des Radios, die Prüfsummen per gzip stimmen, alle drei Module starten nach einem Neustart von selbst. **Noch nie am Radio gelaufen:** `uninstall.sh`. **Früher kamen Titel oft erst nach 20 bis 30 s.** Seit der Treiberteil des Navi-Mods alle wartenden iPhone-Pakete abholt, kommen sie schnell. Ohne den Treiberteil kann die Verzögerung wieder auftreten.

## Neu bauen (am PC)

```powershell
python -I paket\titel-mod\bauen.py
```

```powershell
sh paket/titel-mod/test/trockenlauf.sh "$PWD/firmware-dump/p0231d/extbin"
```

Lizenzhinweis: eigener Code. Er übernimmt die Idee des Kontext-Wrappers aus perkthefox/mst2-cluster-nav (CC BY-NC-SA 4.0). Nur nicht-kommerziell nutzen, siehe `LICENSE.md`.
