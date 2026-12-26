#!/bin/sh
# kombimod: Navi-Option waehlen oder Testbilder im Stand zeigen. Am Radio benutzt seit 25.12.2026.
#   /bin/sh /<sd>/titel-mod/navi-option.sh 1..7|wechsel     dauerhaft waehlen, wirkt binnen 2 s ohne Neustart
#       7 = neue Anzeige (feine Pfeile, Nebenstrassen, Spuren), 4 = die einfache davor
#   /bin/sh /<sd>/titel-mod/navi-option.sh test            Testbilder im Kombi, ohne iPhone, 7 Minuten.       NUR IM STAND.
#   /bin/sh /<sd>/titel-mod/navi-option.sh bild rechts 2   EIN Bild ausloesen und halten, wahlweise mit Option 1..7
#       (rechts, links, geradeaus, kreisel, wenden, ziel; die Option gilt nur bis test-aus oder Neustart)
#   /bin/sh /<sd>/titel-mod/navi-option.sh schau          Testschau zum Filmen: 76 nummerierte Bilder und 5 Anfahrten, 2 Runden. NUR IM STAND.
#   /bin/sh /<sd>/titel-mod/navi-option.sh schau 12       nur Bild 12 der Testschau halten
#   /bin/sh /<sd>/titel-mod/navi-option.sh mithoeren      protokolliert, was das EINGEBAUTE Navi ans Kombi gibt (nur lesen)
#   /bin/sh /<sd>/titel-mod/navi-option.sh test-aus        Testbilder sofort beenden
KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }
KM_SHM=$KM_ROOT/dev/shmem   # KM_ROOT ist nur im Trockenlauf gesetzt
[ -f "$KM_DATA/.kombimod" ] || km_abbruch "kombimod ist nicht installiert"
[ -f "$KM_CLS/kombimod/navi/Option.class" ] || km_abbruch "Die installierte Version kennt keine Optionen (erst /bin/sh $KM_SRC/aktualisieren.sh)"
km_laeuft() {
  [ -e "$KM_SHM/kombimod-neustart" ] && km_abbruch "Das Update wirkt erst nach einem Radio-Neustart. Erst neu starten, dann noch einmal."
  [ -f "$KM_SHM/kombimod-navi-lief" ] || km_abbruch "navi laeuft in diesem Radiostart nicht. Erst /bin/sh $KM_SRC/install.sh navi, Radio neu starten, 2 Minuten warten."
}
case "$1" in
  1|2|3|4|5|6|7|wechsel)
    km_sperre
    km_rw
    echo "$1" > "$KM_DATA/navi-option" && [ "$(cat "$KM_DATA/navi-option")" = "$1" ] || km_abbruch "navi-option nicht schreibbar"
    rm -f "$KM_SHM/kombimod-navi-option"
    sync
    km_meldung "Navi-Option $1 gewaehlt"
    km_ende ;;
  test)
    km_laeuft
    rm -f "$KM_SHM/kombimod-navi-test"
    # Dem Modul Zeit geben, das Loeschen zu bemerken: Es liest alle 2 s
    [ -n "$KM_ROOT" ] || sleep 3
    : > "$KM_SHM/kombimod-navi-test" || km_abbruch "Testdatei nicht anlegbar"
    km_meldung "Testbilder laufen 7 Minuten. Im Kombi die Ansicht Navigation oeffnen. Nur im Stand benutzen."
    exit 0 ;;
  bild)
    km_laeuft
    case "$2" in
      rechts) km_b=1 ;; links) km_b=2 ;; geradeaus) km_b=3 ;; kreisel) km_b=4 ;; wenden) km_b=5 ;; ziel) km_b=6 ;;
      *) km_abbruch "Bild '$2' unbekannt (rechts, links, geradeaus, kreisel, wenden, ziel)" ;;
    esac
    case "$3" in
      '') ;;
      1|2|3|4|5|6|7) echo "$3" > "$KM_SHM/kombimod-navi-option" || km_abbruch "Option nicht schreibbar" ;;
      *) km_abbruch "Option '$3' unbekannt (1 bis 7)" ;;
    esac
    echo "$km_b" > "$KM_SHM/kombimod-navi-test" || km_abbruch "Testdatei nicht anlegbar"
    km_meldung "Bild $2 ausgeloest${3:+ mit Option $3}, erscheint nach 2 bis 5 Sekunden und bleibt hoechstens 7 Minuten. Nur im Stand."
    exit 0 ;;
  schau)
    km_laeuft
    [ -f "$KM_CLS/kombimod/navi/Schau.class" ] || km_abbruch "Die installierte Version kennt die Testschau nicht (erst /bin/sh $KM_SRC/aktualisieren.sh)"
    case "$2" in
      '') ;;
      [1-9]|[1-7][0-9]|8[01]) ;;
      *) km_abbruch "Bild '$2' gibt es nicht (1 bis 81)" ;;
    esac
    rm -f "$KM_SHM/kombimod-navi-test"
    # Die Anfahrten steuern Zahl und Balken selbst, das passt nur zu Option 4 (gilt bis test-aus oder Neustart)
    echo 4 > "$KM_SHM/kombimod-navi-option" || km_abbruch "Option nicht schreibbar"
    [ -n "$KM_ROOT" ] || sleep 3
    echo "s$2" > "$KM_SHM/kombimod-navi-test" || km_abbruch "Testdatei nicht anlegbar"
    if [ -n "$2" ]; then
      km_meldung "Bild $2 der Testschau erscheint in 2 bis 5 Sekunden und bleibt hoechstens 10 Minuten. Nur im Stand."
    else
      km_meldung "Testschau beginnt in 2 bis 5 Sekunden: 76 Bilder und 5 simulierte Anfahrten, zwei Runden (je knapp 5 Minuten). Kombi filmen, Ansicht Navigation. Nur im Stand."
    fi
    exit 0 ;;
  mithoeren)
    km_laeuft
    [ -f "$KM_CLS/kombimod/navi/Schau.class" ] || km_abbruch "Die installierte Version kann nicht mithoeren (erst /bin/sh $KM_SRC/aktualisieren.sh)"
    echo m > "$KM_SHM/kombimod-navi-test" || km_abbruch "Testdatei nicht anlegbar"
    km_meldung "Mithoeren an, bis test-aus oder Neustart. Jetzt im eingebauten Navi eine Route starten. Protokoll: /dev/shmem/kombimod-navi.log"
    exit 0 ;;
  test-aus)
    rm -f "$KM_SHM/kombimod-navi-test" "$KM_SHM/kombimod-navi-option"
    [ -e "$KM_SHM/kombimod-navi-test" ] && km_abbruch "Testdatei nicht loeschbar"
    km_meldung "Testbilder aus"
    exit 0 ;;
  '')
    km_o=1
    [ -f "$KM_DATA/navi-option" ] && km_o=$(cat "$KM_DATA/navi-option")
    km_meldung "Navi-Option: $km_o"
    exit 0 ;;
  *) km_abbruch "Unbekannte Angabe '$1' (1 bis 7, wechsel, test, bild, schau, mithoeren oder test-aus)" ;;
esac
