# Navi-Mod: CarPlay-Abbiegepfeile im Kombi

**HOHES RISIKO, denn der Treiberteil greift in den Empfang aller iPhone-Daten ein.** Läuft im Testauto dauerhaft (Stand 25.12.2026), aber erst seit Kurzem und nur in einem einzigen Auto. Nur für: Touran 5T, Delphi MIB2 Standard, Train `MST2_EU_VW_P0231D`, HMI H25.14.89 STD2Nav_EU. Jede andere Version lehnen die Skripte ab.

## Stand 25.12.2026

**Im Auto belegt**
- Pfeile, Entfernung und Straße erscheinen, auch nach einem Neustart von selbst. Getestet mit Apple Karten und Google Maps.
- Testbilder: links, rechts, geradeaus, Kreisverkehr, Wenden und Ziel zeichnet das Kombi richtig. Option 4 sieht am saubersten aus.
- Der Treiberteil holt liegengebliebene Pakete nach. Seitdem kommen Nachrichten im Abstand von rund 7 ms statt 2 s. CarPlay, Musik, Anrufe und Laden liefen dabei normal.

**Offen**
- Langzeittest über mehrere Tage, Rückbau mit `uninstall.sh` am Radio.
- Das iPhone meldet Entfernungen teils nur alle paar Sekunden, einmal lagen 15 s dazwischen. Die Meterzahl springt dann. Warum, ist nicht geklärt.

## Der 2-Sekunden-Fehler im Werkstreiber

`ipod-drvr-iap2.so` verarbeitet je USB-Weckruf genau ein Paket. Treffen zwei Pakete auf einen Weckruf, bleibt eines liegen. Weil das Radio dem iPhone nur ein unbestätigtes Paket erlaubt, wartet danach jede Nachricht auf die Wiederholung des iPhones nach 2000 ms. Das bremst alles, was über diese Verbindung kommt, auch Musiktitel. Im Auto gemessen, im Simulator mit dem echten Treibercode nachgestellt und durch das Nachholen behoben. Dasselbe Verhalten beschreibt mst2-cluster-nav für TechniSat-Geräte.

**Wichtig am Radio:** Skripte immer mit `/bin/sh` starten, `sh` allein findet das Radio nicht. In den Beispielen steckt die Mod-Karte in `/sdc2`. Steckt sie in `/sdc1`, den Pfad anpassen. Hat das Auto nur einen USB-Anschluss, müssen iPhone und LAN-Adapter umgesteckt werden.

## Was es macht

1. **Treiberteil** (`libkombinav.so`): sagt dem iPhone beim Anstecken, dass es ein Kombi für Abbiegehinweise gibt, und liest die Routendaten mit.
2. **Java-Teil** (Modul `navi` im Titel-Mod-Paket): macht daraus Pfeil, Entfernung und Straße im Kombi.

Es wird **keine Werksdatei für den Pfeile-Teil geändert**. Neu sind nur `/extbin/apps/bin/mm-ipod` (Startskript) und `/extbin/apps/kombinav/`. Das Radio findet das Startskript vor dem Original, es startet immer das Original.

## Voraussetzungen

1. Notzugang per Telnet getestet (`paket/NOTFALL.md`, Abschnitt 0).
2. **Titel-Mod läuft im Auto seit einigen Tagen ohne Auffälligkeit.** Er beweist, dass der Einbauweg auf deinem Radio trägt.
3. Auf der SD-Karte liegen die Ordner `titel-mod` und `navi-mod` **nebeneinander**.
4. Auto steht, Zündung an, Batterieladegerät dran. iPhone abgesteckt.

## Schritt für Schritt

Jeder Schritt hat einen eigenen Test. Erst weiter, wenn er klappt.

**1. Treiberteil einbauen, noch aus**
```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh
```
Das Skript prüft vorher am Radio, ob sich die Bibliothek laden lässt. Danach iPhone anstecken: CarPlay muss ganz normal laufen. iPhone abstecken.

**2. Treiberteil einmal zur Probe**
```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh probe
```
iPhone anstecken, 5 Minuten CarPlay benutzen: Musik, Telefonat, Navigation starten. Das Kombi zeigt noch keine Pfeile. Das iPhone dabei nicht abziehen, der Probestart gilt nur für ein Anstecken. Danach:
```sh
/bin/sh /sdc2/titel-mod/status.sh
```
In der Zeile **„Treiberzustand“** steht, wie weit es kam (Tabelle unten). **4 ist das Ziel**, dafür muss am iPhone eine Route laufen. Steht dort noch „Probestart noch nicht verbraucht“, lief der Mod gar nicht mit. Nach dem Abstecken gilt automatisch wieder das Original.

Weiter mit Schritt 3 nur, wenn CarPlay sauber lief und der Zustand 2, 3 oder 4 war.

**3. Treiberteil dauerhaft**
```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh an
```

**4. Java-Teil einschalten**
```sh
/bin/sh /sdc2/titel-mod/install.sh navi
```
Radio neu starten, iPhone anstecken, Route in Apple Karten starten, **im Stand** mindestens 2 Minuten beobachten. Danach kurze Probefahrt, am besten mit Beifahrer. Erst dann:
```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh navi
```

## Optionen: So wird die Route ans Kombi gemeldet

Umschalten geht per Telnet in Sekunden, ohne Neustart und ohne neue Dateien:

```sh
/bin/sh /sdc2/titel-mod/navi-option.sh            # zeigt die Wahl
/bin/sh /sdc2/titel-mod/navi-option.sh 2          # dauerhaft Option 2
/bin/sh /sdc2/titel-mod/navi-option.sh wechsel    # alle reihum, je 30 s, Nummer steht vor dem Straßennamen
/bin/sh /sdc2/titel-mod/navi-option.sh bild rechts 2   # im Stand: Pfeil sofort auslösen, ohne iPhone
/bin/sh /sdc2/titel-mod/navi-option.sh test       # im Stand: alle Testbilder, 6 Minuten
/bin/sh /sdc2/titel-mod/navi-option.sh test-aus
```

| Option | Vorbild | Anzeigeart (39) | Zielführung (17) | Balken |
|---|---|---|---|---|
| 1 | bisheriger Mod, Reihenfolge wie mst2-cluster-nav | wie vom Werk | zuletzt | nein |
| 2 | AAtoKombi (Android Auto) | fest 0 = Pfeile | zuerst | ja, mit Meterzahl |
| 3 | Werksnavigation | wie vom Werk | zuerst | ja, ohne Meterzahl |
| 4 | wie 2 | fest 0 | zuerst | nein |
| 5 | wie 2, in drei Schritten mit je gut 1 s Pause | fest 0 | nach der Ansicht | ja |
| 6 | wie 2, Pfeil immer statt erst ab 1000 m | fest 0 | zuerst | ja |

Option 3 ist am PC bei vier Abbiegungen bytegleich mit dem, was der echte Werkscode für dieselbe Abbiegung sendet (Funktionen 17, 18, 20 bis 23, 38, 39). Spurpfeile (24) und Zielinfo (46) sendet der Mod nicht.

**Testbilder nur im Stand.** Eine echte CarPlay-Route und das eingebaute Navi gehen immer vor.

## Wie weit kam es?

`/bin/sh /sdc2/titel-mod/status.sh` zeigt den „Treiberzustand“ seit dem Radiostart:

| Zustand | Bedeutung |
|---|---|
| 1 | Erweiterung dem iPhone angeboten |
| 2 | iPhone hat sie angenommen |
| 3 | Radio hat um Routendaten gebeten |
| 4 | **Routendaten kommen an** |
| 5 | iPhone hat abgelehnt oder der SD-Notschalter ist aktiv. CarPlay läuft wie ab Werk. |
| 6 | Erweiterung passte nicht in die Anmeldung. CarPlay läuft wie ab Werk. |

Darunter steht die Zeile **„Start-Anfrage“**. Sie zeigt, wie weit die Bitte um Routendaten kam:

| Anzeige | Bedeutung |
|---|---|
| (Zeile fehlt) | Noch nicht versucht. Der Versuch kommt etwa 2 s nach Zustand 2. |
| Verbindung noch nicht bereit | Der Treiber hat die Verbindung noch nicht freigegeben. Neuer Versuch alle 5 s. |
| Senden läuft gerade | Bleibt das stehen, hängt das Senden. |
| Senden fehlgeschlagen, Fehler … | Mit Fehlernummer. 260 = iPhone hat nicht rechtzeitig geantwortet. |
| Senden fehlgeschlagen, USB-Verbindung gestört | Meist wurde das iPhone gerade abgesteckt. Die Fehlernummer ist nur ein Hinweis. |
| gesendet, iPhone hat den Empfang bestätigt | Gehört zu Zustand 3. Bleibt es dabei, liefert das iPhone keine Daten: Läuft eine Route? |

Die Zeile **„Nachgeholt“** zählt Pakete, die der Werkstreiber liegen gelassen hätte. **„Rueckstau“** sollte 0-mal sein, **„verworfen“** 0.

Alle Werte liegen nur im RAM und sind nach einem Neustart des Radios weg. Straßennamen stehen dort nicht. „navi: Treiberzustand -1“ ist normal, sobald das iPhone abgesteckt ist: Der Treiber ist dann beendet, der Java-Teil bekommt kein Lebenszeichen mehr.

## Ausschalten und Rückbau

- **Ohne Telnet:** leere Datei `kombimod-aus` auf die SD-Karte, einstecken, einige Sekunden warten, iPhone ab- und wieder anstecken. Wieder einschalten: Datei löschen oder Karte ziehen und das Radio neu starten.
- **Nur Pfeile aus:** `/bin/sh /sdc2/titel-mod/aktivieren.sh navi aus`
- **Treiberteil weg:** `/bin/sh /sdc2/navi-mod/uninstall-nativ.sh`
- **Alles weg:** `/bin/sh /sdc2/titel-mod/uninstall.sh`. Das schaltet auch den Treiberteil ab, Reste räumt danach `uninstall-nativ.sh` weg.
- **Von Hand:** siehe `paket/NOTFALL.md`, Stufe 2.

## Schutz vor Abstürzen

- Lehnt das iPhone die Erweiterung ab, meldet sich das Radio beim nächsten Versuch (automatisch, sofort) wie ab Werk an.
- Drei Starts unter etwa 20 Sekunden hintereinander: bis zum Neustart des Radios ohne Mod. Das passiert auch, wenn du das iPhone dreimal schnell umsteckst. Dann fehlen die Pfeile, bis du das Radio neu startest.
- Der Treiberteil wertet nichts aus, er kopiert nur. Fehler in der Auswertung passieren in Java und werden dort abgefangen.
- Der Java-Teil zählt Abstürze beim Einbau und in den ersten 60 Sekunden der Anzeige und schaltet sich nach dreien ab. Stürzt das Radio später wiederholt ab, etwa am Routenende, bitte von Hand abschalten.
- Der Probestart gilt nur für genau diese Bibliothek. Nach einem Update des Mods erst `uninstall-nativ.sh`, dann wieder bei Schritt 1 anfangen.
- Stürzt der iPhone-Treiber trotzdem ab, fällt nach jetzigem Kenntnisstand CarPlay aus, bis du neu ansteckst. Ob das Radio dabei neu startet, ist **nicht belegt**.

## Was du siehst und was nicht

- Pfeile nur links, geradeaus, rechts und Wenden. Leicht, normal und scharf sehen gleich aus.
- Der Pfeil erscheint ab etwa 1000 m, vorher „Straße folgen“ mit Entfernung (Option 6: immer der Pfeil).
- Kennt CarPlay den nächsten Schritt noch nicht, etwa auf einem Parkplatz, erscheint „Straße folgen“ ohne Entfernung.
- Keine Spurpfeile, keine Ausfahrtnummern im Kreisverkehr.
- Führt die eingebaute Navigation, hat sie Vorrang.
- Apps müssen die Daten liefern. Im Test zeigten Apple Karten und Google Maps Pfeile.

**Verlass dich auf der Straße nicht auf die Pfeile, solange du sie nicht auf bekannten Strecken geprüft hast.**

## Bau und Tests (PC)

Ergebnisse vom 25.12.2026: 28 von 28 Simulatortests, Trockenlauf mit bash und mksh je 54 OK, ganze Kette 11/11. `takt_alter_stand_zeigt_rueckstand` stellt den 2-Sekunden-Fehler nach, `takt_neuer_stand_ohne_rueckstand` prüft die Behebung. Einige Tests vergleichen mit älteren Fassungen der Bibliothek (`test/alt/`). Die liegen nicht im Repository, ohne sie werden diese Tests übersprungen.

`python -I bauen_nativ.py` baut die Bibliothek. Tests: `test/alle.sh` (Simulator mit dem echten Treiber), `test/trockenlauf_nativ.sh`, `test/kette.py` + `test/Kette.java` (ganze Kette).

Vorlagen: tetesh/mst2-delphi-mod (PolyForm Noncommercial 1.0.0), mst2-cluster-nav (CC BY-NC-SA 4.0), AAtoKombi (CC BY-NC 4.0). Nur nicht-kommerziell, siehe `LICENSE.md`.
