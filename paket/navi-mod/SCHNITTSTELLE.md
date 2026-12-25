# Schnittstelle Treiberteil (C, in mm-ipod) → Java (kombimod.navi)

Datei `/dev/shmem/kombinav.ring` (RAM). Der Treiberteil schreibt, Java liest nur. Alle Zahlen **Big Endian**, ohne Vorzeichen.

## Kopf (Offset 0, 64 Byte)

| Offset | Typ | Inhalt |
|---|---|---|
| 0 | 4 Byte | `KNV1` |
| 4 | u32 | generation: +1 bei jeder neuen Identifikation (iPhone neu angesteckt) |
| 8 | u32 | lastSeq: höchste geschriebene Folgenummer, 0 = noch nichts |
| 12 | u32 | herzschlag: +1 pro Sekunde, solange der Treiberprozess lebt |
| 16 | u32 | zustand: 0 geladen, 1 Gruppe 30 angemeldet, 2 vom iPhone akzeptiert, 3 Start (0x5200) gesendet, 4 Routendaten kommen, 5 vom iPhone abgelehnt oder SD-Notschalter (Zusatz aus), 6 Fehler |
| 20 | u32 | slots = 128 (Stände bis 4149014d: 48; Java nimmt beide) |
| 24 | u32 | slotgroesse = 2048 |
| 28 | u32 | verworfene Nachrichten |
| 32 | u32 | pid |
| 36 | u32 | nachgeholt: Pakete, die nur durch das Nachlesen verarbeitet wurden |
| 40 | u32 | meiste zusätzliche Aufrufe bei einem Weckruf |
| 44 | u32 | wie oft die Grenze von 32 Aufrufen erreicht wurde |

Dateigröße 4096 + slots × 2048 Byte.

## Slot für Folgenummer s (s ≥ 1): Offset 4096 + ((s-1) % slots) × 2048

| Offset | Typ | Inhalt |
|---|---|---|
| 0 | u32 | seq |
| 4 | u32 | generation |
| 8 | u32 | Zeit in ms (monoton, untere 32 Bit) |
| 12 | u16 | msgid: 0x5201, 0x5202 (oder 0x5204) |
| 14 | u16 | len: Länge der Nutzdaten (0..2016) |
| 16 | len Byte | Nutzdaten: iAP2-Parameter ab dem ersten TLV, ohne die 6 Byte Nachrichtenkopf. TLV = u16 Länge (inkl. 4), u16 ID, Daten |
| 2040 | u32 | CRC-32 (zlib) über Offset 0 .. 16+len |
| 2044 | u32 | seq (Kopie) |

## Leseregeln für Java

- Alle ~250 ms den Kopf lesen, dann jede neue Folgenummer der Reihe nach. Slot nur werten, wenn beide seq stimmen und die CRC passt.
- Liegt lastSeq mehr als slots - 1 voraus: Lücke. Älteste noch vorhandene Slots lesen, Manöver-Zwischenspeicher behalten, aber nur frische Daten anzeigen.
- generation geändert, herzschlag > 5 s unverändert, Datei fehlt oder Kopf ungültig: Routenzustand verwerfen und Kombi-Anzeige zurücknehmen.
- Der Treiberteil prüft den Inhalt der Nutzdaten NICHT. Java muss jede Länge selbst prüfen.

Zusätzlich schreibt der Treiberteil den Zustand bei jeder Änderung als Textzeile nach `/dev/shmem/kombinav.zustand` (nur für `status.sh`). Ebenso `/dev/shmem/kombinav.start`: eine Zeile „Schritt Fehlernummer Versuche“ zur Start-Anfrage (Schritt 1 nicht bereit, 2 läuft, 3 Fehler, 4 gesendet und quittiert, 5 USB- oder Sperrfehler). Und `/dev/shmem/kombinav.pakete`: die drei Zahlen aus Offset 36 bis 44 (nur bei Änderung, höchstens alle 5 s).
