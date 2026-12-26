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
| `navi` | Abbiegepfeil, Entfernung und Straße der CarPlay-Route | Java und eine vorgeladene Bibliothek im iPhone-Treiber | **hoch** |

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

**Bitte beachten:** Das ist ein Hobbyprojekt. Ich verkaufe nichts, codiere und installiere nichts für andere und prüfe auch nicht, ob dein Auto passt. Vergleiche deinen Stand mit der Tabelle oben: Ist er nicht genau gleich, funktioniert es bei dir nicht.

## Stand 25.12.2026

**Im Auto bestätigt**

- Alle drei Module starten nach einem Neustart von selbst.
- Titel, Pause und Quellenwechsel, eingehende und ausgehende Anrufe.
- Pfeile mit Apple Karten und Google Maps. Links, rechts, geradeaus, Kreisverkehr, Wenden und Ziel zeichnet das Kombi richtig.
- Telnet geht auf diesem 02xx-Gerät als root ohne Passwort, sobald ein USB-LAN-Adapter steckt.

**Noch offen**

- Langzeitverhalten. Der Mod läuft erst seit Kurzem und nur in einem Auto.
- `uninstall.sh` lief noch nie auf einem echten Radio, nur gegen Kopien der Werksdateien.
- Im veröffentlichten Quellcode fehlt aus Lizenzgründen eine kleine Kreisverkehr-Regel, die im Testauto enthalten ist (siehe [BUILDING.md](BUILDING.md)). Diese Fassung ist nur am PC getestet.
- Das iPhone meldet Entfernungen teils nur alle paar Sekunden (einmal nach 15 s). Die Meterzahl kann also springen.
- Selten blieb nach einem Anruf der Name im Kombi stehen. Teams-Anrufe sind nicht getestet.

**Verlass dich beim Fahren nie auf die Pfeile.** Sie können falsch sein, zu spät kommen oder fehlen.

## Ein Treiberfehler, der auch andere betreffen kann

Der Werkstreiber `ipod-drvr-iap2.so` dieses Stands verarbeitet **ein iAP2-Paket je USB-Weckruf**. Kommen zwei Pakete auf einen Weckruf, bleibt eines liegen. Weil das Radio dem iPhone nur ein unbestätigtes Paket erlaubt, wartet danach jede Nachricht auf die Wiederholung nach 2000 ms. Im Auto gemessen: einzelne Nachrichten im Abstand von 2,008 bis 2,018 s, Routendaten fast eine Minute zu spät, Titel 20 bis 30 s zu spät.

Unsere Bibliothek liest nach jedem Weckruf weiter, bis nichts mehr wartet. Danach kommen die Nachrichten im Abstand von rund 7 ms, und die Titel sind schnell da. mst2-cluster-nav beschreibt dasselbe Verhalten auf TechniSat-Geräten und löst es genauso.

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
