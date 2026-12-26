#!/bin/sh
# kombimod: vom zuletzt veroeffentlichten Stand (25.12.2026, 32 Klassen) auf den Stand mit Option 7 (feine Pfeile, Spuren).
# Tauscht NUR geaenderte und neue Klassen in kombimod/navi.
# Aufruf als root per Telnet, iPhone abgesteckt: /bin/sh /<sd>/titel-mod/aktualisieren.sh
# Im Testauto lief dieses Skript am 26.12.2026 fehlerfrei, dort von einem Zwischenstand mit 38 Klassen aus.
# Der Weg vom veroeffentlichten Stand mit 32 Klassen ist nur am PC geprueft.
#
# Titel, Anrufe, bundles.properties, runHMI.sh und der Treiberteil werden nicht angefasst. Vorher wird alles geprueft:
# Jede installierte Klasse muss genau der alte oder der neue Stand sein, die gemeinsamen muessen in beiden gleich sein.
# Bricht der Lauf ab (Strom weg), ist navi aus; einfach noch einmal starten.
KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }
KM_ALT_CK="95a4155f 1344"
KM_ALT_ANZAHL=32
km_werkzeuge
km_sperre
[ "$(km_ck "$KM_RUNHMI")" = "$KM_RUNHMI_CK" ] || km_abbruch "runHMI.sh ist nicht der Werksstand"
[ "$(km_ck "$KM_BP")" = "$KM_BP_NEU_CK" ] || km_abbruch "bundles.properties ist nicht der kombimod-Stand (erst install.sh)"
[ -f "$KM_CLS/.kombimod" ] && [ -f "$KM_DATA/.kombimod" ] || km_abbruch "kombimod ist nicht installiert (erst install.sh)"
for km_p in "$KM_CLS" "$KM_CLS/kombimod" "$KM_CLS/kombimod/navi" "$KM_DATA"; do
  [ -h "$km_p" ] && km_abbruch "$km_p ist ein symbolischer Link"
done
# Ein navi, das gerade erst gestartet ist, wuerde seinen Probestart gleich noch als bestanden vermerken
if [ -f "$KM_ROOT/dev/shmem/kombimod-navi-lief" ] && [ ! -f "$KM_ROOT/dev/shmem/kombimod-navi-ok" ]; then
  km_abbruch "navi ist eben erst gestartet. Eine Minute warten, dann noch einmal."
fi
km_lade() { # Datei Pruefsumme -> KM_INHALT
  km_lk="$KM_TMP/kombimod-liste.$$"
  km_frei_machen "$km_lk"
  cp "$1" "$km_lk" || { rm -f "$km_lk"; km_abbruch "$1 nicht lesbar"; }
  [ "$(km_ck "$km_lk")" = "$2" ] || { rm -f "$km_lk"; km_abbruch "$1 passt nicht zum Paket"; }
  KM_INHALT=$(cat "$km_lk")
  rm -f "$km_lk"
  [ -n "$KM_INHALT" ] || km_abbruch "$1 ist leer"
}
km_lade "$KM_SRC/pruefsummen.txt" "$KM_LISTE_CK"; KM_LISTE=$KM_INHALT
km_lade "$KM_SRC/pruefsummen-alt.txt" "$KM_ALT_CK"; KM_LISTE_ALT=$KM_INHALT
# Alten Eintrag "crc laenge" zu einem Pfad suchen -> KM_ALT
km_alt() {
  KM_ALT=
  while read -r km_ac km_al km_ap; do
    [ "$km_ap" = "$1" ] && KM_ALT="$km_ac $km_al"
  done <<KMEOF
$KM_LISTE_ALT
KMEOF
}

# --- 1. Nur pruefen ---------------------------------------------------------------------------
KM_N=0
KM_TAUSCH=0
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  case "$km_pfad" in
    /*|*..*|*//*|*' '*) km_abbruch "unzulaessiger Pfad: $km_pfad" ;;
    kombimod/*.class) ;;
    *) km_abbruch "unzulaessiger Pfad: $km_pfad" ;;
  esac
  [ "$(km_ck "$KM_SRC/dateien/$km_pfad")" = "$km_crc $km_len" ] || km_abbruch "Paketdatei beschaedigt: $km_pfad"
  km_alt "$km_pfad"
  km_ist=$(km_ck "$KM_CLS/$km_pfad")
  case "$km_pfad" in
    kombimod/navi/*)
      if [ "$km_ist" != "$km_crc $km_len" ]; then
        # erlaubt: genau der alte Stand, oder die Datei ist neu und fehlt noch
        if [ -n "$KM_ALT" ]; then
          [ "$km_ist" = "$KM_ALT" ] || km_abbruch "Unbekannte Version installiert: $km_pfad ($km_ist)"
        else
          [ ! -e "$KM_CLS/$km_pfad" ] || km_abbruch "Unbekannte Version installiert: $km_pfad ($km_ist)"
        fi
        KM_TAUSCH=$((KM_TAUSCH + 1))
      fi ;;
    *)
      [ "$KM_ALT" = "$km_crc $km_len" ] || km_abbruch "$km_pfad waere anders als bisher: dafuer ist dieses Skript nicht da"
      [ "$km_ist" = "$km_crc $km_len" ] || km_abbruch "Unbekannte Version installiert: $km_pfad ($km_ist)" ;;
  esac
  KM_N=$((KM_N + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ "$KM_N" = "$KM_ANZAHL" ] || km_abbruch "Paket unvollstaendig ($KM_N von $KM_ANZAHL)"
# Keine alte Klasse darf im neuen Stand fehlen (sonst bliebe sie liegen)
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  [ -f "$KM_SRC/dateien/$km_pfad" ] || km_abbruch "Alte Klasse fehlt im neuen Paket: $km_pfad"
done <<KMEOF
$KM_LISTE_ALT
KMEOF
km_meldung "Pruefungen bestanden ($KM_N Dateien, davon $KM_TAUSCH zu tauschen)"

# --- 2. navi aus, dann tauschen -----------------------------------------------------------------
km_rw
KM_W="$KM_DATA/backup/navi-alt"
km_navi_aus() {
  for km_f in an probe probe-ok busy fehlstarts aus-grund zeigt-busy zeigt-fehl; do
    rm -f "$KM_DATA/navi-$km_f"
    [ -e "$KM_DATA/navi-$km_f" ] && km_abbruch "navi-$km_f nicht loeschbar"
  done
}
# Nach einem Fehler: Datei fuer Datei zurueck auf den alten Stand. navi bleibt aus.
km_zurueck() {
  km_meldung "FEHLER: $1"
  while read -r km_c km_l km_p; do
    case "$km_p" in kombimod/navi/*) ;; *) continue ;; esac
    rm -f "$KM_CLS/$km_p.neu"
    km_alt "$km_p"
    if [ -z "$KM_ALT" ]; then
      rm -f "$KM_CLS/$km_p"
    elif [ "$(km_ck "$KM_CLS/$km_p")" != "$KM_ALT" ] && [ "$(km_ck "$KM_W/${km_p##*/}")" = "$KM_ALT" ]; then
      # wie beim Tausch ueber eine Zwischendatei, damit nie eine halbe Klasse liegen bleibt
      cp "$KM_W/${km_p##*/}" "$KM_CLS/$km_p.neu" && [ "$(km_ck "$KM_CLS/$km_p.neu")" = "$KM_ALT" ] && sync &&
        mv -f "$KM_CLS/$km_p.neu" "$KM_CLS/$km_p" || rm -f "$KM_CLS/$km_p.neu"
    fi
  done <<KMEOF
$KM_LISTE
KMEOF
  sync
  km_schlecht=
  KM_N=0
  while read -r km_c km_l km_p; do
    [ -n "$km_p" ] || continue
    [ "$(km_ck "$KM_CLS/$km_p")" = "$km_c $km_l" ] || km_schlecht="$km_schlecht $km_p"
    KM_N=$((KM_N + 1))
  done <<KMEOF
$KM_LISTE_ALT
KMEOF
  while read -r km_c km_l km_p; do
    [ -n "$km_p" ] || continue
    km_alt "$km_p"
    [ -z "$KM_ALT" ] && [ -e "$KM_CLS/$km_p" ] && km_schlecht="$km_schlecht $km_p"
  done <<KMEOF
$KM_LISTE
KMEOF
  if [ -z "$km_schlecht" ] && [ "$KM_N" = "$KM_ALT_ANZAHL" ]; then
    rm -f "$KM_ROOT/dev/shmem/kombimod-neustart" "$KM_DATA/navi-update-offen"
    km_meldung "Alter Stand vollstaendig wiederhergestellt. navi ist aus, Titel und Anrufe unveraendert."
  else
    km_meldung "Nicht zurueckgestellt:$km_schlecht. navi ist aus und laedt sie nicht, Titel und Anrufe unveraendert. Skript erneut starten."
  fi
  km_ro_zurueck
  km_frei
  exit 1
}
km_navi_aus
sync
if [ "$KM_TAUSCH" -gt 0 ]; then
  # Marke im RAM bis zum Neustart: So lange laeuft noch das alte Modul (navi-option.sh fragt danach).
  [ -d "$KM_ROOT/dev/shmem" ] && : > "$KM_ROOT/dev/shmem/kombimod-neustart"
  # Bricht der Lauf danach ab, weiss der naechste, dass die Option noch umzustellen ist
  : > "$KM_DATA/navi-update-offen" || km_abbruch "$KM_DATA nicht beschreibbar (navi ist aus)"
  mkdir -p "$KM_W" || km_abbruch "$KM_W nicht anlegbar"
  # Sicherung der alten Klassen (nur was noch alt ist; eine fruehere gute Sicherung bleibt)
  while read -r km_crc km_len km_pfad; do
    case "$km_pfad" in kombimod/navi/*) ;; *) continue ;; esac
    km_z="$KM_W/${km_pfad##*/}"
    [ "$(km_ck "$km_z")" = "$km_crc $km_len" ] && continue
    # schon getauscht (zweiter Lauf nach einem Abbruch): nichts mehr zu sichern
    km_ist=$(km_ck "$KM_CLS/$km_pfad")
    [ -n "$km_ist" ] && [ "$km_ist" = "$(km_ck "$KM_SRC/dateien/$km_pfad")" ] && continue
    cp "$KM_CLS/$km_pfad" "$km_z" && [ "$(km_ck "$km_z")" = "$km_crc $km_len" ] ||
      { rm -f "$km_z"; km_abbruch "Sicherung von $km_pfad fehlgeschlagen (navi ist aus, sonst alles unveraendert)"; }
  done <<KMEOF
$KM_LISTE_ALT
KMEOF
  sync
  while read -r km_crc km_len km_pfad; do
    case "$km_pfad" in kombimod/navi/*) ;; *) continue ;; esac
    km_z="$KM_CLS/$km_pfad"
    [ "$(km_ck "$km_z")" = "$km_crc $km_len" ] && continue
    rm -f "$km_z.neu"
    cp "$KM_SRC/dateien/$km_pfad" "$km_z.neu" && [ "$(km_ck "$km_z.neu")" = "$km_crc $km_len" ] &&
      sync && mv -f "$km_z.neu" "$km_z" && [ "$(km_ck "$km_z")" = "$km_crc $km_len" ] ||
      km_zurueck "Tausch von $km_pfad fehlgeschlagen"
  done <<KMEOF
$KM_LISTE
KMEOF
  sync
fi
KM_N=0
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  [ "$(km_ck "$KM_CLS/$km_pfad")" = "$km_crc $km_len" ] || km_zurueck "Schlusspruefung: $km_pfad"
  KM_N=$((KM_N + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ "$KM_N" = "$KM_ANZAHL" ] || km_zurueck "Schlusspruefung unvollstaendig ($KM_N von $KM_ANZAHL)"
km_meldung "Klassen aktualisiert. Titel und Anrufe wurden nicht angefasst."

# --- 3. Option und Probestart -------------------------------------------------------------------
# Nur beim eigentlichen Update auf die neue Anzeige umstellen; eine andere eigene Wahl und ein spaeteres Zurueckschalten bleiben
km_o=
if [ -f "$KM_DATA/navi-option" ]; then
  km_o=$(cat "$KM_DATA/navi-option") || km_abbruch "navi-option nicht lesbar (navi ist aus, die neuen Klassen sind vollstaendig). Noch einmal starten."
fi
if [ -z "$km_o" ] || { [ "$km_o" = 4 ] && [ -e "$KM_DATA/navi-update-offen" ]; }; then
  echo 7 > "$KM_DATA/navi-option" && [ "$(cat "$KM_DATA/navi-option")" = 7 ] || km_abbruch "navi-option nicht schreibbar (navi ist aus)"
fi
rm -f "$KM_DATA/navi-update-offen"
[ -e "$KM_DATA/navi-update-offen" ] && km_abbruch "Marke navi-update-offen nicht loeschbar (navi ist aus). Noch einmal starten."
echo probe > "$KM_DATA/navi-probe" && [ "$(cat "$KM_DATA/navi-probe")" = probe ] ||
  { rm -f "$KM_DATA/navi-probe"; km_abbruch "Probestart nicht schreibbar (navi ist aus, die neuen Klassen sind vollstaendig)"; }
sync
km_meldung "FERTIG. Jetzt das Radio neu starten, BEVOR das iPhone angesteckt wird. Dann laeuft ein Probestart von 'navi'."
km_meldung "Laeuft er gut (2 Minuten), dauerhaft einschalten: /bin/sh $KM_SRC/aktivieren.sh navi. Sonst ist navi nach dem uebernaechsten Start aus."
km_meldung "Option: $(cat "$KM_DATA/navi-option") (aendern mit /bin/sh $KM_SRC/navi-option.sh)"
km_ende
