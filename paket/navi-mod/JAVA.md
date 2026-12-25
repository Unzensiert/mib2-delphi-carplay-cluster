# Navi-Mod, Java-Teil (`kombimod.navi`)

**Läuft im Testauto dauerhaft (Stand 25.12.2026).** Der native Teil (Ring, Treiber) gehört nicht hierher, siehe `SCHNITTSTELLE.md`.

Quellen: `paket/titel-mod/src/kombimod/navi/`, gemeinsames Bundle 57 mit Titel und Anruf. Eigener Schalter `navi`, **standardmäßig aus**. Einschalten wie bei den anderen Modulen: `install.sh navi` (ein Probestart), danach `aktivieren.sh navi`. Fehlt der Ring, sendet das Modul nichts.

## Wie die Werksnavigation das Kombi speist (belegt, dekompiliert)

| BAP LSG 50 | Klasse in `de.vw.mib.bap.mqbab2.navsd.functions` | liest |
|---|---|---|
| 17 RGStatus | `RGStatus` | 732 (0 aus, 1 Führung, 2 Berechnung), 733 (Störung → 0) |
| 18 DistanceToNextManeuver | `DistanceToNextManeuver` | 732, Liste 741, Liste 751, Einheit 1584 |
| 20 TurnToInfo | `TurnToInfo` | nur Liste 744 |
| 21 / 22 Ziel | `DistanceToDestination`, `TimeToDestination` | 732, Listen 749 bzw. 750 / 1110060, Zeitart 1110059 |
| 23 ManeuverDescriptor | `ManeuverDescriptor` | 732, Liste 751 |
| 24 LaneGuidance | `LaneGuidance` | 732, 731, Liste 742 |
| 38 InfoStates | `InfoStates.anN()` | **6, sobald 3010002 (CarPlay-Navi) oder 3110002 (Android Auto) gesetzt ist** |
| 39 ActiveRgType | `ActiveRgType` | 1110044 ≠ 0 → 3 (Kartenbild), sonst Vorgabe des Kombis (255) |

- Quelle der Listen: `asl.internal.navigation.bap.HsmTargetBap` und `navbap.api.impl.ASLNavBAPAPIImpl`. 732 setzen die Zustände in `navigation.guidance.main` (`StateGuidanceActiveIdle`, `StateCalculationPrepare` usw.).
- Übernimmt CarPlay die Führung, setzt `asl.internal.carplay.common.CarPlayModeHandling` 3010002 auf true und ruft `stopGuidance(6)` für die Werksnavigation auf. InfoStates meldet dann 6, „Navigation auf mobilem Gerät aktiv“.

## Schreibweg

Vorbild ist der Titel-Mod: keine Werksklasse überschattet, **der HMI-Datenpool wird nicht beschrieben**. Andere Nutzer von 732/741/751 merken nichts.

1. `RGStatus` beobachtet 732. Über `ServiceManager.serviceManager.dataPool` → `BAPStageObserver` → Stage → Kontext findet der Mod die Datenbasis `BAPNavSDDataPool` (LSG 50 geprüft). Alle Funktionen kommen dann aus dem öffentlichen `getStage(n)`. TurnToInfo hängt nur an einer Liste und wäre anders nicht auffindbar.
2. Nur während eine CarPlay-Route angezeigt wird, steht in acht Stages (17, 18, 20–23, 38, 39) ein durchreichender `Kontext` vor dem Werkskontext. Er ersetzt Werte in Statusmeldungen. So überschreibt die Serie die Pfeile nicht, und InfoStates 6 wird zu 0.
3. Gesendet wird wie in der Serie über `getPropertyListener(stage).statusProperty(...)`. `AbstractBAPDataPool` vergleicht dort mit dem letzten Wert und schickt nur Änderungen. RGStatus kommt zuletzt.
4. Alles läuft auf dem BAP-Thread (`threadSwitchingTarget`, `BAPActivator` Zeile 134). Es ist höchstens ein Auftrag unterwegs (dazu beim Abschalten ein eigener Rückbau-Auftrag), Mindestabstand 500 ms (Zurücknehmen sofort).

**Vorrang der Werksnavigation:** Bei jeder Meldung wird 732 geprüft. Ist es ≠ 0 (auch Berechnung), gehen Werkswerte durch, der Arbeitsthread baut danach alles zurück. Endet die Werksführung, kommt CarPlay nach gut 2 s zurück.

**Zurücknehmen** (Route zu Ende, Neuberechnung, Herzschlag > 5 s, neue Generation, Ablehnung, 120 s Stille, Modul aus): Werkskontexte zurück, dann `process(-1)` jeder Werksfunktion. Wirft eine davon, wird ihr leerer Grundwert gesendet.

**Abschaltung:** 20 Fehler schalten das Modul für diese Laufzeit ab. Der Wächter legt dann wie bei Titel und Anruf `navi-aus-grund` an, das Modul **bleibt also auch nach dem Neustart aus**, bis `install.sh navi` erneut läuft.

**Abschalten bei stehendem Arbeitsthread:** `stop()` reiht bei Navi und Anruf zusätzlich selbst einen Rückbau auf dem BAP-Thread ein. Ab `stop()` ersetzt der Kontext nichts mehr.

**Absturzschutz beim Anzeigen:** Das Einschwingen (60 s nach dem Start) ist meist vorbei, bevor die erste Route kommt. Deshalb gibt es einen zweiten, dauerhaften Zähler im Datenordner:

- Direkt vor dem ersten Einbau schreibt der Arbeitsthread `navi-zeigt-busy` (mit `sync`). Klappt das nicht, wird nichts angezeigt. Vorher prüft ein Auftrag nur lesend, ob überhaupt gezeigt werden kann (`Ausgabe.BEREIT`). Führt die Werksnavigation, entsteht keine Marke.
- Nach insgesamt 60 s Anzeige verschwinden `navi-zeigt-busy` und `navi-zeigt-fehl`, in diesem Start kommt keine neue Marke. Wird die Route vorher regulär zurückgenommen, verschwinden sie 5 s danach; die nächste Route setzt dann eine neue.
- Liegt die Marke beim nächsten Start noch da und ist sie jünger als 10 min, zählt `navi-zeigt-fehl` hoch. Beim dritten Mal in Folge schaltet der Wächter `navi` ab (`navi-aus-grund`). Einzelnes Zündung-aus während einer Route schaltet nichts ab.

**Uhrsprung:** `laeuft()` glaubt in allen drei Modulen einem Stillstand erst beim dritten Mal. Das Einschwingen zählt 30 Durchläufe zu 2 s statt der Systemuhr.

**Protokoll:** Die Statuszeile nennt zusätzlich den Werkswert 3010002 (CarPlay-Navigation) mit „an“ oder „aus“, neu bei jedem Wechsel. Er wird nur gelesen und beeinflusst nichts. Gelesen wird er nur, während eine Route ansteht.

## Was angezeigt wird

- Pfeil ab 1000 m vor dem Manöver (bei 130 km/h rund 28 s), vorher „Straße folgen“. Fehlt nach einem Schrittwechsel die Entfernung, zählt bis zu 5 s die Anfangsentfernung des Schritts; ist auch die unbekannt, kommt der Pfeil sofort. Dazu Entfernung, nächste Straße (sonst Anweisung), Zielentfernung, Rest- oder Ankunftszeit nach Werkseinstellung.
- Richtungen nur 0 / 64 / 192, alles andere wird darauf gerundet. Leicht, normal und scharf rechts sehen also gleich aus. Eine Kreiselausfahrt bei 45° zeigt zur Seite. „Zurück“ (128) wird zum Wendesymbol, auch ab der 4. Kreiselausfahrt ohne Winkel (bei Kreiseln mit fünf oder mehr Armen nur eine Näherung).
- Die Kreiseltypen 28 bis 46 werden mit bekanntem Winkel ungleich 0 als Kreisel mit Winkelrichtung gezeigt. Typ 6 („in den Kreisel“) erscheint als normaler Abbiegepfeil.
- 120 s ohne Status: ausgeblendet. Die Schritte bleiben gespeichert, der nächste Status bringt die Anzeige zurück.
- Kein Balken: Bei H25 gilt die Entfernung als ungültig, sobald er an ist (`DistanceToNextManeuver.a`).
- Keine Spurpfeile (0x5204 wird ignoriert).
- Unbekannter Schritt oder Typ: „keine Information“, kein geratener Pfeil.
- Nach einer Lücke, einer unstimmigen Nachricht oder vom Treiber verworfenen Nachrichten wird nichts angezeigt, bis ein neuer Status kommt. Fehlt darin der Schritt-Index, bleibt der Pfeil bis zum nächsten Schrittwechsel weg.

## Emoji-Filter (`kombimod.titel.Text`, gilt für alle drei Module)

Entfernt werden Zeichen außerhalb der BMP und die vorgegebenen Symbolbereiche, dazu U+2300–23FF (⌚ ⏰ ⏩), die in der Vorgabe fehlten. Sie zählen als Leerraum. Nicht erfasst sind einzelne ältere Symbole wie ▶ (U+25B6) und ™. Bleibt nichts übrig: Titel → „Apple CarPlay“, Anrufer → leerer Name mit Nummer, Straße → leere Zeile, Pfeil bleibt.

## Neu am 25.12.2026: Optionen, Testbilder, Protokoll

- `Option`: sechs Sendevarianten (Tabelle in `ANLEITUNG.md`). Gelesen alle 2 s aus `/dev/shmem/kombimod-navi-option` (bis zum Neustart), sonst `/extbin/apps/kombimod/navi-option`. Fehlt beides oder steht Unsinn darin: 1. Beim Wechsel geht erst alles auf Werk zurück, dann beginnt die neue Variante.
- Testbilder: Datei `/dev/shmem/kombimod-navi-test`, leer = alle reihum, 1 bis 6 = ein Bild. Höchstens 6 Minuten. Echte Route und Werksnavigation gehen vor.
- `Bericht`: `/dev/shmem/kombimod-navi.log` (höchstens 48 KiB je Radiostart) und `.stand`, immer an. Nur Zustände, Nummern, Meter und Zähler, keine Namen. „T…“ ist die Empfangszeit im Treiber in ms: Damit lässt sich sehen, ob Nachrichten verspätet ankommen.
- Zustand 6 oder 1 ohne brauchbaren Schritt: „Straße folgen“ statt nichts bzw. „keine Information“.
- Warum bisher anders: Vorbild war die Werksnavigation. Sie überlässt dem Kombi die Anzeigeart (39), und bei H25 gilt die Meterzahl als ungültig, sobald der Balken an ist.

## ANNAHMEN und was der Test im Auto ergab

1. Bestätigt: Bedeutung der TLV-Felder in 0x5201/0x5202 wie bei tetesh.
2. Bestätigt für Option 4: Das Mono-Kombi zeichnet die Elemente 3, 11, 13, 21 und 25 mit 0 / 64 / 192 richtig.
3. Beides geht: Pfeile erschienen mit ActiveRgType 0 (Optionen 2 und 4) und auch mit 255 (Option 3).
4. Bestätigt: Das Kombi nimmt RGStatus 1 ohne Zutun der Werksnavigation an.
5. Schaltet das Kombi die Zielführung selbst ab (RG_ActDeact, Funktion 34), wirkt das nicht auf die CarPlay-Anzeige.
6. Wie flüssig der Wechsel aussieht: Bei einer Neuberechnung (Zustand 3, 4, 5) kann kurz „Navigation auf mobilem Gerät aktiv“ erscheinen. Dasselbe gilt im Zustand 6, wenn nach einem Schrittwechsel die Entfernung noch fehlt. Beides ist bis zur ersten Fahrt absichtlich so belassen.

## Tests (PC, HotSpot JDK 8 mit `-Xverify:all`)

Aufruf: `bash work/test-navi.sh`, Protokoll `work/test-navi-ergebnis.txt`. Skripte: `bash work/trocken-navi.sh`.

| Test | Ergebnis (wörtlich) |
|---|---|
| `TextTest` | `OK (9 tests)` |
| `titel.EinbauTest` | `OK (11 tests)` |
| `WaechterTest` | `OK (15 tests)` |
| `AnrufTest` | `OK (13 tests)` |
| `navi.RouteTest`, darin Fuzzing Dekoder 60.000 und Ringleser 25.000 Eingaben | `OK (33 tests)` |
| `navi.NaviEinbauTest` | `OK (30 tests)` |
| Trockenlauf bash | 82 OK, Update-Skript 35 OK, `Fehler: 0` |
| Trockenlauf mksh | 82 OK, Update-Skript 35 OK, `Fehler: 0` |

Stand 25.12.2026 mit 32 Klassen. mksh ist mit der pdksh des Radios eng verwandt, aber nicht dieselbe Shell. Tests nacheinander laufen lassen: Auf einem ausgelasteten PC kommt der Arbeitsthread sekundenlang nicht dran.

Gegenprobe (`work/mutation-navi.py`, Protokoll `work/mutation-navi.txt`): neun Stellen einzeln kaputt gemacht (Vorrang zweimal, Rückbau zweimal, Sendebremse, Rückbau in `stop()`, Ersetzen nach `stop()`, Absturzmarke nicht geschrieben, Marke nach 60 s nicht gelöscht). `NaviEinbauTest` schlägt jedes Mal an.

`NaviEinbauTest` nutzt die echten Klassen `BAPNavSDDataPool`, `AbstractBAPDataPool`, alle acht Funktionen, `BAPStageObserver`, `ASLDatapoolImpl`, die Statusklassen samt `serialize()` und `FixFormatImpl`. **Nachgebildet** sind Dispatcher, Thread-Umschalter, Konfiguration und der Inhalt der Werkslisten. Die Ankunftszeit ließ sich nur im Ausweichfall prüfen (Systemdienst fehlt am PC).

## Lizenzen

Dekodierlogik nach tetesh/mst2-delphi-mod (PolyForm Noncommercial), Manövertabelle nach mst2-cluster-nav (CC BY-NC-SA 4.0), Näherungsregel nach AAtoKombi (CC BY-NC 4.0). Nur nicht-kommerziell, siehe `LICENSE.md`.

## Änderungen vom 25.12.2026 (navi-mod-neu-3)

- `Ringleser` nimmt Ringe mit 48 (Treiberteil bis 4149014d) und 128 Plätzen.
- `Route.stau()`: Drei Abstände nacheinander von 2004 bis 2030 ms oder dem 2- bis 5-Fachen davon (Uhr des Treibers) heißen Rückstau. Dann „Straße folgen“ ohne Meter und Text, bis der erste andere Abstand kommt. Stille oder gleich bleibende Meter (Ampel) lösen nichts aus.
- Wenden (Typ 4, 18, 19, 26) richtet sich nur nach der Verkehrsseite, nie nach dem Winkel.
- `Bericht`: Beginn und Ende eines Rückstaus, nachgeholte und verworfene Pakete, Verkehrsseite je Manöver.
