> **Überholt (22.12.2026):** Der Navi-Mod ist inzwischen gebaut, siehe `ANLEITUNG.md`. Drei Punkte unten haben sich geändert:
> 1. **Toolchain:** `arm-none-eabi-gcc` (frei verfügbar) genügt, eine QNX-Lizenz ist nicht nötig.
> 2. **Pufferverlust:** Mit einem Eintrag in Zeile 0x52 der Nachrichtentabelle gibt der Treiber den Puffer selbst zurück (am echten Treibercode im Simulator geprüft).
> 3. **Einbauweg:** ein Startskript im Suchpfad vor `mm-ipod`, ohne Änderung an `iap2.cfg`, `procman_core.cfg` oder dem Treiber.
>
> Die Befunde zum Treiber selbst gelten weiter.

# Navi-Mod (CarPlay-Abbiegepfeile im Kombi): Analyse und Bewertung

**Ergebnis: HOHES RISIKO, nur mit Prüfstand oder Notzugang. In dieser Nacht wurde kein installierbarer Navi-Mod gebaut.** Begründung siehe unten. Es gibt deshalb kein `install.sh` in diesem Ordner. Das ist Absicht.

Stand 21./22.12.2026, Firmware `MST2_EU_VW_P0231D`, iPhone-Treiber `lib/ipod-drvr-iap2.so` (731.311 Byte, mit vollständiger Symboltabelle). Untersucht mit Python und Capstone. Ghidra 12.2 ließ sich nicht starten: Es verlangt JDK 25, freigegeben war nur JDK 21. Die Disassemblate liegen in `work/dis-*.txt`, das Werkzeug in `work/xref.py` und `work/dis.py`.

## Was nötig wäre

Damit ein iPhone CarPlay-Abbiegedaten schickt, muss das Radio drei Dinge tun (Vorbild mst2-cluster-nav auf TechniSat, tetesh/mst2-delphi-mod auf Delphi 08xx):

1. In der iAP2-Identifikation eine **Routenführungs-Komponente (Gruppe 30)** melden und die Nachrichten 0x5200/0x5203 (senden) sowie 0x5201/0x5202/0x5204 (empfangen) anmelden.
2. Nach der Verbindung **0x5200 StartRouteGuidanceUpdates** senden.
3. Die eingehenden 0x5201/0x5202 **empfangen, ohne den Treiber zu beschädigen**, auswerten und ins Kombi schreiben.

## Befunde im Delphi-Treiber (belegt am Binärcode)

| Befund | Adresse / Beleg | Bedeutung |
|---|---|---|
| Nachrichtentabelle `iap2_ctrl_msg_table`, 256 Zeilen × 12 Byte: {Name, Untertabelle, Anzahl} | 0xab070 (`.data`) | wie TechniSat |
| Zeile **0x52 ist leer** (0/0/0). Belegt sind nur 0x1d, 0x41, 0x4c, 0x4e, 0x50, 0x68, 0xa1, 0xaa, 0xae, 0xda, 0xea, 0xff | `work/tab.py` | Der Treiber kennt Routenführung nicht |
| `link_handle_reply`: Bei Anzahl 0 wird „Invalid packet“ protokolliert, Rückgabe 0x16 | 0x10854, Sprung bei 0x108f4 → 0x1091c | |
| `transport_recv_pkt` gibt den Empfangspuffer nur zurück (`packet_recvlist_push`, 0x1dad8), wenn die Verarbeitung ≤ 0 liefert | 0x20050–0x20064 | **Jede empfangene 0x52xx-Nachricht verliert einen Empfangspuffer.** Ist die Liste leer, steht iAP2 still („Device timed out“ bei mst2-cluster-nav). |
| `ident_info_recvmsgs` / `ident_info_sendmsgs` lesen `[ident] recvmsgs/sendmsgs` aus `iap2.cfg` (strtok, strtoul) und nehmen beliebige IDs an | 0xbf4c, 0xc5dc; Konfig-Abfrage bei 0xc4dc | Anmelden geht per Konfiguration |
| Eine Routenführungs-Komponente (Gruppe 30) kennt der Treiber nicht, kein passender String | Stringsuche | **Nur per Code-Eingriff** in den Identifikations-Aufbau möglich |
| „Exhausted Identify attempts - terminate.“ | `link_handle_iap2pkt`, 0x12414 | Nach wiederholter Ablehnung beendet sich der Treiber (Absturzursache 6) |
| Diagnose-Log mit Nutzdaten (`print_packet`, „--?-- [msgid=…]“, „ CTRL[“) nur bei Ausführlichkeit > 3 | 0x1eaf8; Bedingung `[link+0x48] > 3` bei 0x1ffe0 | Der Leseweg von mst2-cluster-nav (Log mitlesen) bräuchte eine höhere Log-Stufe |
| Java-Seite: `ASLNavBAPAPI` weicht von TechniSat H29 ab, z. B. `updateBapDistanceToDestination(int,int)` statt drei Parametern. Datenpool-Listen 751 und 838 in `HsmTargetBap` | dekompiliert | Der `Datapool.java` von mst2-cluster-nav ließe sich so nicht übersetzen (Absturzursache 4) |

## Bewertung der Wege

### Weg 1: nur Konfiguration (Kopie von `iap2.cfg` mit `[ident]`) und ein eigener Prozess

Prüfung laut Auftrag: **nicht sicher machbar.**

- Ohne Gruppe 30 lehnt das iPhone eine Identifikation mit Routennachrichten ab. So beschreibt es Apple. Die Projekte mst2-cluster-nav und Matze89x behandeln es ebenso. Nach mehreren Ablehnungen beendet sich der Treiber, und CarPlay fällt aus. Bei Matze89x (Delphi 08xx, genau dieser Konfig-Weg) kam etwa 90 Sekunden nach dem Verbinden der blaue „Emergency Update“-Bildschirm. Die Ursache ist dort nicht bewiesen.
- Würde das iPhone trotzdem senden, verliert der Treiber je Nachricht einen Puffer (siehe oben). Routenführung sendet laufend, der Ausfall käme also in Minuten.
- `iap2.cfg` steht in `hashes.txt`. Ob H25 sie zur Laufzeit prüft, ist unbekannt.

### Weg 2: Code-Eingriff in den Treiberprozess (`mm-ipod` lädt `ipod-drvr-iap2.so`)

Nötig wären (a) eine Zeile 0x52 in der Tabelle mit eigener Untertabelle oder ein Abfangen in `link_handle_reply`, damit Puffer zurückgegeben werden; (b) ein Zusatz in der Identifikation (Gruppe 30, mit Abschaltung nach der ersten Ablehnung); (c) ein Weg nach außen (Datei in `/dev/shmem`).

- **Kein Bau möglich:** Dafür braucht es einen ARM-Cross-Compiler für QNX 6.5 (`arm-unknown-nto-qnx6.5.0eabi-gcc`). Der ist nicht frei verfügbar (QNX SDP mit Lizenz) und war nicht freigegeben. Ein Host-Build mit ASan/UBSan prüft nur die Logik, nicht den Einbau.
- **Unbekannte Folgen eines Absturzes:** In welcher Startgruppe `mm-ipod` läuft und ob ein Absturz das ganze Gerät neu startet, steht in `procman_core.cfg` bzw. den System-Abbildern EMB/STDB. Die sind in diesem Paket komprimiert und konnten nicht ausgewertet werden. `procman_core.cfg` steht auf der belegten AP-Schutzliste: Änderung → „EMB“.
- tetesh (Delphi 08xx) macht genau das per Preload in `mm-ipod`, im Auto bestätigt. Adressen, Treiberstand und HMI unterscheiden sich von H25.

### Weg 3: Java allein

Nicht möglich: Ohne Treiberänderung kommen keine Routendaten im Gerät an.

## Was fertig ist und was fehlt

| Baustein | Stand |
|---|---|
| Manövertabelle CarPlay → Kombi (Weg B, 54 Typen, nur Richtungen 0/64/192 auf dem Mono-Kombi) | vorhanden in `offline-test/carplay_to_aakombi.py`, 33 Tests grün (Vornacht) |
| Lage aller nötigen Stellen im Delphi-Treiber | belegt (Tabelle oben) |
| Java-Schreibweg ins Kombi für H25 | nicht gebaut. Der Werks-Pfad ist kartiert (`HsmTargetBap`, Listen 751/838, `ASLNavBAPAPI` mit H25-Signaturen). |
| Nativer Treiberteil | nicht gebaut: keine Toolchain |
| Schutzmechanismen (Prüfsummen, Probestart, Notschalter, Boot-Loop-Brecher) | Muster vorhanden im Titel-Mod (Wächter, install.sh), wiederverwendbar |

## Empfehlung

1. Erst den Titel-Mod im Auto prüfen. Er zeigt, ob der Einbringweg (Klassenverzeichnis, Bundle 57) auf H25 überhaupt trägt.
2. Navi nur mit **zweitem Radio als Prüfstand** angehen, oder nach einem Update auf P0883D. Dort gibt es mit tetesh/mst2-delphi-mod ein im Auto bestätigtes Projekt. Laut mib-helper ist P0883D das letzte mögliche Update für dein Gerät. Das Update selbst birgt eigenes Risiko (Bricks bei PLUS-02xx berichtet, nur Suchergebnis).
3. Am Alltagsauto **keinen** Konfig-Eingriff in `iap2.cfg` (Weg 1).
