# CarPlay-Titel, Anrufe und Abbiegepfeile im VW-Kombi – MIB2 Standard **Delphi 02xx**

[English](README.md)

> [!CAUTION]
> **Erst in einem einzigen Auto getestet.** Der Mod ändert Dateien auf dem Radio, im schlimmsten Fall ist es danach unbrauchbar. Benutzung auf eigene Gefahr.
> Nicht installieren ohne funktionierenden Root-Zugang (Telnet), das Original-Update und einen Rückweg, den du **vorher ausprobiert** hast.
> Radio und Mod nie während der Fahrt bedienen.

## Was er tut

| Modul | Zeigt im Kombi | Wie | Risiko |
|---|---|---|---|
| `titel` | Titel, Interpret und Album statt des festen Texts „Apple CarPlay“ | nur Java | mittel |
| `anruf` | Anrufstatus und Anrufer bei CarPlay | nur Java | mittel |
| `navi` | Abbiegepfeil, Entfernung oder Balken, Straße und, wenn die App sie schickt, Spuren und Nebenstraßen der CarPlay-Route | Java und eine vorgeladene Bibliothek im iPhone-Treiber | **hoch** |

**Soweit ich finden konnte (Dezember 2026), ist das**

- das erste öffentliche Projekt, das CarPlay-Titel, Anrufe oder Abbiegepfeile auf einem Delphi-**02xx**-Gerät ins Kombi bringt. Bisherige Projekte decken TechniSat/Preh oder Delphi **08xx** (STD2 Plus) ab.
- das erste öffentliche Projekt, das CarPlay-Abbiegepfeile auf dem **einfarbigen** Display eines analogen **MQB**-Kombis zeichnet. Auf der älteren PQ-Plattform (Passat B7, TechniSat-Radio, ein anderes einfarbiges Kombi) war [mst2-carplay-navigation-mfd](https://github.com/TsvetomirGT/mst2-carplay-navigation-mfd) ein paar Tage früher. Andere zeigen sie im digitalen Cockpit oder auf einem kleinen Farbdisplay, und Android-Auto-Pfeile auf dem einfarbigen Display.

Kennst du ein früheres, ist ein Pull Request mit dem Link willkommen.

**Anderes Radio?** Dieses Paket passt nur auf Delphi 02xx. Für TechniSat-Geräte (Softwarestand endet auf `T`) gibt es [mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) (MQB mit dem digitalen Active Info Display) und [mst2-carplay-navigation-mfd](https://github.com/TsvetomirGT/mst2-carplay-navigation-mfd) (PQ mit dem einfarbigen Display). Ob das erste auch auf dem einfarbigen Display eines analogen MQB-Kombis zeichnet, steht dort nicht. Das sind nicht meine Projekte, und ich habe sie nicht getestet.

**[Kombi-Simulator ausprobieren](https://unzensiert.github.io/vw-cluster-nav-symbols/)** ([Quellcode](https://github.com/Unzensiert/vw-cluster-nav-symbols)): alle Symbole, die dieses Kombi zeichnen kann. Der Mod selbst nutzt noch nicht alle.

⭐ **Hilft dir das weiter? Ein Stern hilft anderen, es zu finden.** Auch den [Vorbildern](#vorbilder-und-lizenz).

## Nur für genau diesen Stand

| | |
|---|---|
| Gerät | Discover Media, MIB2 Standard, **Delphi** (z. B. 3Q0 035 846) |
| Train | `MST2_EU_VW_P0231D`, MU 0633 |
| HMI | `H25.14.89` STD2Nav_EU |
| Kombi | VW Touran 5T mit einfarbigem Display in der Mitte |

Die Skripte vergleichen Prüfsummen und verweigern jeden anderen Stand. **Diese Prüfungen nicht entfernen.**

**Nicht gepflegt:** Ich teile das so, wie es ist. Es gibt keinen Support, Issues sind abgeschaltet, und ich verspreche keine Korrekturen oder Updates. Mach dir einen Fork und verbessere es, die Lizenz erlaubt das für nicht-kommerzielle Nutzung.

**Bitte beachten:** Das ist ein Hobbyprojekt. Ich verkaufe nichts, codiere und installiere nichts für andere und prüfe auch nicht, ob dein Auto passt. Vergleiche deinen Stand mit der Tabelle oben: Ist er nicht genau gleich, funktioniert es bei dir nicht.

## Stand 26.12.2026

Was sich geändert hat: [CHANGELOG.md](CHANGELOG.md) (englisch).

**Im Auto bestätigt**

- Alle drei Module starten nach einem Neustart von selbst.
- Titel, Pause und Quellenwechsel, eingehende und ausgehende Anrufe.
- Pfeile mit Apple Karten und Google Maps, mit der alten Anzeige (Option 4). Links, rechts, geradeaus, Kreisverkehr, Wenden und Ziel zeichnet das Kombi richtig.
- Die neue Anzeige (Option 7) auf einer Stadtfahrt von rund 7 Minuten mit der Navi-App eines Drittanbieters: Links, rechts, Wenden und Ziel stimmten. Über 300 m stand die Meterzahl, darunter der Balken.
- Der neue Treiberteil: Das iPhone nimmt die erweiterte Anmeldung beim ersten Versuch an. CarPlay lief normal.
- Im Stand zeichnet das Kombi alle neuen Symbole (leichte und scharfe Pfeile, Kreisverkehr-Ausfahrten, Nebenstraßen, Gabelung, Ausfahrt, Spuren): siehe [CLUSTER-PICTURES.md](CLUSTER-PICTURES.md).
- Balken und Spuren zusammen, als Testbilder im Stand: mit 3 und mit 6 Spuren sauber gezeichnet.
- Telnet geht auf diesem 02xx-Gerät als root ohne Passwort, sobald ein USB-LAN-Adapter steckt.

**Im Auto noch nicht geprüft**

- **Option 7 mit einer echten Route durch einen Kreisverkehr, mit Spuren, Autobahn-Ausfahrten, Ausfahrtnummern, leichten oder scharfen Kurven und Nebenstraßen.** Die Umrechnung aus den CarPlay-Daten ist nur am PC getestet. Auf der Testfahrt kam nichts davon vor.
- Apple Karten und Google Maps mit Option 7, ein Anruf über Teams.
- Langzeitverhalten. Der Mod läuft erst seit Kurzem und nur in einem Auto.
- `uninstall.sh` lief noch nie auf einem echten Radio, nur gegen Kopien der Werksdateien.
- Im veröffentlichten Quellcode fehlt aus Lizenzgründen eine kleine Kreisverkehr-Regel, die im Testauto enthalten ist (siehe [BUILDING.md](BUILDING.md)). Diese Fassung ist nur am PC getestet.

**Bekannte Eigenheiten**

- **Falsche Systemzeit:** Im Testauto beginnt die Systemzeit des Radios seit einem Neustart über den Ein/Aus-Knopf bei jedem Start am 01.02.2015. Im normalen Betrieb stört das nicht. Drei Starts hintereinander, die je unter etwa 2 Minuten dauern, schalten aber alle drei Module ab, bis man sie per Telnet wieder einschaltet. Siehe [`paket/navi-mod/JAVA.md`](paket/navi-mod/JAVA.md).
- Rechnet eine App oft neu, steht jedes Mal bis zu einer Sekunde „Straße folgen“. Direkt nach einer Neuberechnung kommt der Pfeil früh, auch über 300 m.
- Unter 10 m steht nur der Pfeil, ohne Zahl und Balken.
- Das iPhone meldet Entfernungen teils nur alle paar Sekunden (einmal nach 15 s). Die Meterzahl kann also springen.
- Selten blieb nach einem Anruf der Name im Kombi stehen. Teams-Anrufe sind nicht getestet.

**Verlass dich beim Fahren nie auf die Pfeile.** Sie können falsch sein, zu spät kommen oder fehlen.

## Ein Treiberfehler, der auch andere betreffen kann

Der Werkstreiber `ipod-drvr-iap2.so` dieses Stands verarbeitet **ein iAP2-Paket je USB-Weckruf**. Kommen zwei Pakete auf einen Weckruf, bleibt eines liegen. Weil das Radio dem iPhone nur ein unbestätigtes Paket erlaubt, wartet danach jede Nachricht auf die Wiederholung nach 2000 ms. Im Auto gemessen: einzelne Nachrichten im Abstand von 2,008 bis 2,018 s, Routendaten fast eine Minute zu spät, Titel 20 bis 30 s zu spät.

Die Bibliothek liest nach jedem Weckruf weiter, bis nichts mehr wartet. Danach kommen die Nachrichten im Abstand von rund 7 ms, und die Titel sind schnell da. mst2-cluster-nav beschreibt dasselbe Verhalten auf TechniSat-Geräten und löst es genauso.

## Anleitung

Die Anleitungen sind auf Englisch, die Skripte melden sich auf Deutsch.

- [Alle technischen Befunde](FINDINGS.md): CarPlay-Daten, Kombi-Protokoll, Pfeile, Treiberfallen
- [Neuinstallation vom Werksstand](paket/INSTALL.md)
- [Notfall und Rückbau](paket/RECOVERY.md), **zuerst lesen**
- Module: [Titel](paket/titel-mod/INSTALL.md), [Anrufe](paket/anruf-mod/INSTALL.md), [Pfeile](paket/navi-mod/INSTALL.md)
- [Wie das Projekt entstanden ist](HISTORY.md), mit Gründen, Zwischenständen und Irrwegen (Englisch)
- [Selbst bauen](BUILDING.md) (Englisch). Fertige Binärdateien und Dateien von VW, Delphi oder Apple gibt es hier **nicht**, du brauchst deine eigene Firmware.

## Vorbilder und Lizenz

Ohne diese Projekte gäbe es den Mod nicht: [tetesh/mst2-delphi-mod](https://github.com/tetesh/mst2-delphi-mod), [perkthefox/mst2-cluster-nav](https://github.com/perkthefox/mst2-cluster-nav) von Anton Perk, [MrGame11/mib-std2-AAtoKombi](https://github.com/MrGame11/mib-std2-AAtoKombi) und weitere, siehe [README.md](README.md#shout-outs). Die Autoren sind hier nicht beteiligt, bitte keine Supportanfragen an sie.

**Nur nicht-kommerzielle Nutzung.** Die Dateien haben verschiedene Lizenzen, siehe [LICENSE.md](LICENSE.md). Keine Gewährleistung, keine Haftung. Keine Verbindung zu Volkswagen, Delphi/Aptiv oder Apple. Alle Marken gehören ihren Inhabern. Größtenteils mit KI-Hilfe geschrieben (Claude, geprüft mit Codex). Um Freischaltcodes oder Komponentenschutz geht es hier nicht.
