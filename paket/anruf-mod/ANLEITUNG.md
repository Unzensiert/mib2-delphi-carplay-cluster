# Anruf-Mod: CarPlay-Anrufe im Kombi

**Läuft im Testauto dauerhaft (Stand 25.12.2026).** Normale Anrufe rein und raus sowie WhatsApp raus werden sofort angezeigt. Teams ist nicht getestet. Beobachtet: Nach dem Auflegen blieb selten der Name im Kombi stehen.

**Wichtig am Radio:** Skripte immer mit `/bin/sh` starten, `sh` allein findet das Radio nicht. In den Beispielen steckt die Mod-Karte in `/sdc2`. Steckt sie in `/sdc1`, den Pfad anpassen. Hat das Auto nur einen USB-Anschluss, müssen iPhone und LAN-Adapter umgesteckt werden.

## Befund: Warum ab Werk nur „CarPlay“ kommt

In der Delphi-Bedienoberfläche H25.14.89 nimmt das Telefon-Steuergerät fürs Kombi (BAP Telephone) bei CarPlay andere Funktionsbausteine (`TelephoneBindingFactoryCarPlay`). Die beiden Bausteine für Anrufstatus (Funktion 22, `CallStateCarPlay`) und Anruferinfo (Funktion 23, `CallInfoCarPlay`) sind dort **leer**: Ihr `process()` tut nichts. Die Funktionsliste meldet beide trotzdem als unterstützt. Das deckt sich mit der Beobachtung im Auto: Mit Bluetooth zeigt das Kombi Anrufe, mit CarPlay nur „CarPlay“. Bei TechniSat H29 gibt es dafür einen echten CarPlay-Pfad (`CallLog.java` in mst2-cluster-nav), bei H25 nicht.

Die Daten liegen trotzdem vor: Das Delphi-Programm `CarPlayServices` meldet Anrufe über `DSICarplay` Attribut 8 (`CallState`: Name, Nummer, Status, Richtung). Die Bedienoberfläche nutzt davon nur „Anruf ja/nein“.

## Was der Mod tut

- Er hört auf Attribut 8 mit.
- Er übersetzt in BAP-Werte: klingelt (1), aktiv (2), wählt (3), gehalten (5). Höchstens 7 Anrufe. Namen werden auf 99 Byte gekürzt, Nummern auf 40 Byte, so wie es das Werk vorgibt.
- Er sendet Anruferinfo und Anrufstatus über genau diese leeren CarPlay-Bausteine. Die Bluetooth-Bausteine fasst er nie an: Sind sie aktiv, sendet er nichts.
- Am Ende eines Anrufs sendet er „kein Anruf“. Beim Abschalten des Mods ebenfalls, aber nur, wenn vorher etwas gesendet wurde.
- Namen und Nummern werden nirgends protokolliert.

## Paket

Der Anruf-Mod steckt **im selben Paket wie der Titel-Mod** (`paket/titel-mod/`, Klassen `kombimod.anruf.*`, gleiches Bundle 57). So wird `bundles.properties` nur einmal geändert, und beide Mods überschatten nichts gemeinsam (Checklisten-Punkt 10). Ein- und ausgeschaltet wird er getrennt:

```sh
cd /sdc2/titel-mod
/bin/sh install.sh anruf        # nur Probestart für "anruf"; ist das Paket schon installiert, werden Klassen nicht angefasst
# Neustart, telefonieren über CarPlay, aufs Kombi schauen, 15 min beobachten
/bin/sh status.sh               # anruf: probe-ok=ok ?
/bin/sh aktivieren.sh anruf     # dauerhaft
/bin/sh aktivieren.sh anruf aus # wieder aus
```

Erst den Titel-Mod erfolgreich testen, dann den Anruf-Mod. Notschalter, Absturz- und Fehlerzähler sowie Rückbau sind gemeinsam, siehe `paket/titel-mod/ANLEITUNG.md` und `paket/NOTFALL.md`.

## Offene Fragen (nur im Auto klärbar)

1. Erledigt: Das Kombi zeigt Anrufe auch bei „Verbindungsart 2“ (CarPlay) an (Test 25.12.2026).
2. Die CarPlay-Bausteine antworten auf eine Nachfrage des Kombis mit einem Fehler (Werksverhalten, unverändert). Fragt das Kombi nach, statt die gesendeten Meldungen zu nehmen, bleibt die Anzeige leer. Im Test trat das nicht auf.
3. Die Bedienoberfläche abonniert Attribut 8 selbst. Das zusätzliche Abo kann dazu führen, dass der aktuelle Stand einmal erneut gemeldet wird. Der Werkscode setzt dabei nur denselben Zustand noch einmal.

## Geprüft am PC

13 Tests gegen den echten Delphi-Bytecode: `CallStateCarPlay`, `CallInfoCarPlay`, `BAPTelephoneDataPool`, `CallState_Status`, `CallInfo_Status` und `BAPString`. Geprüft werden eingehend, aktiv und beendet, abgehend und gehalten, ungültige Daten, mehr als 7 Anrufe, überlange Texte, „nie angerufen → nichts senden“, „Bluetooth-Bausteine → nichts senden“ und die Zuordnung.
