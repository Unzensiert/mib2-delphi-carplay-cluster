# Gesamtanleitung: Neuinstallation vom Werksstand

Titel, Anrufe und Abbiegepfeile von CarPlay im Kombi. Nur für VW MIB2 Standard von Delphi mit `MST2_EU_VW_P0231D`, HMI `H25.14.89` STD2Nav_EU. Die Skripte prüfen das und brechen sonst ohne Änderung ab.

**Stand 25.12.2026:** In einem einzigen Auto (Touran 5T, Kombi mit einfarbigem Display) laufen alle drei Teile dauerhaft. Dort wurden sie nacheinander und mit Zwischenständen eingebaut. Der Ablauf hier fasst das zusammen. Am Stück ist er nur am PC gegen Kopien der Werksdateien geprüft.

**Auf eigene Gefahr.** Das Radio kann unbrauchbar werden. Nie während der Fahrt am Radio arbeiten.

## Vorher

1. `NOTFALL.md` lesen. Abschnitt 0 (Notzugang per Telnet) **am unveränderten Radio testen**. Klappt er nicht: nicht installieren.
2. Eigenes Original-Update `MST2_EU_VW_P0231D` bereitlegen.
3. Batterieladegerät anschließen, Auto steht, Zündung an, iPhone abgesteckt.
4. SD-Karte (FAT32): die Ordner `titel-mod` und `navi-mod` nebeneinander ins Wurzelverzeichnis. Prüfsummen vergleichen. Auf der Karte darf keine Datei `kombimod-aus` liegen.

In den Beispielen steckt die Karte in `/sdc2`. Jeder Schritt braucht den Erfolg des vorigen. Kommt „ABBRUCH“, anhalten.

## Stufe 1: Titel

```sh
/bin/sh /sdc2/titel-mod/status.sh
/bin/sh /sdc2/titel-mod/install.sh
```

Radio neu starten, iPhone anstecken, Musik abspielen, 15 Minuten im Stand beobachten. Zeigt `status.sh` danach `titel: probe-ok=ok` und lief alles normal:

```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh titel
```

## Stufe 2: Anrufe

```sh
/bin/sh /sdc2/titel-mod/install.sh anruf
```

Radio neu starten, über CarPlay telefonieren, prüfen, dann:

```sh
/bin/sh /sdc2/titel-mod/aktivieren.sh anruf
```

## Stufe 3: Pfeile (hohes Risiko)

Erst, wenn Stufe 1 einige Tage unauffällig lief. iPhone ab, LAN-Adapter an:

```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh probe
/bin/sh /sdc2/titel-mod/install.sh navi
```

`install.sh navi` stellt Option 4 ein (Pfeil und Meterzahl, kein Balken). Radio neu starten und 2 Minuten warten.

**Im Stand ohne iPhone:** `/bin/sh /sdc2/titel-mod/navi-option.sh bild rechts`. In der Ansicht „Navigation“ muss ein Pfeil nach rechts erscheinen. Danach `navi-option.sh test-aus`.

**Mit iPhone:** LAN-Adapter ab, iPhone an und nicht zwischendurch abziehen. Musik, Anruf und Laden prüfen, dann eine Route in Apple Karten starten. Danach ohne Neustart wieder LAN-Adapter an und `status.sh`. Ziel: Treiberzustand 4, Rueckstau 0-mal, verworfen 0.

War alles in Ordnung:

```sh
/bin/sh /sdc2/navi-mod/install-nativ.sh an
/bin/sh /sdc2/titel-mod/aktivieren.sh navi
```

## Ausschalten und Rückbau

| Was | Wie |
|---|---|
| Sofort aus, ohne Telnet | SD-Karte mit leerer Datei `kombimod-aus` einstecken, iPhone ab und wieder an |
| Nur ein Teil aus | `/bin/sh /sdc2/titel-mod/aktivieren.sh titel aus` (oder `anruf aus`, `navi aus`), dann Neustart |
| Treiberteil weg | `/bin/sh /sdc2/navi-mod/uninstall-nativ.sh` |
| Alles weg | `/bin/sh /sdc2/titel-mod/uninstall.sh`, danach `/bin/sh /sdc2/navi-mod/uninstall-nativ.sh` |

Der Rückbau ist am PC byteweise geprüft, `uninstall.sh` lief am Radio aber noch nie.

## Einzelheiten

`titel-mod/ANLEITUNG.md`, `anruf-mod/ANLEITUNG.md`, `navi-mod/ANLEITUNG.md`, `ABSTURZ-CHECKLISTE.md`.
