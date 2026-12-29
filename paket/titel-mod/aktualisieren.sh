#!/bin/sh
# kombimod: vom vorigen veroeffentlichten Stand (26.12.2026, Option 7, 39 Klassen) auf diesen. Tauscht NUR kombimod/Waechter.class.
# Grund: Der Waechter zaehlt zu kurze Starts nicht mehr und schaltet deshalb kein Modul mehr ab, auch wenn die
# Systemzeit des Radios bei jedem Start wieder 2015 beginnt. Gegen eine Absturzschleife: SD-Karte mit kombimod-aus.
# Aufruf als root per Telnet: /bin/sh /<sd>/titel-mod/aktualisieren.sh     Wirkt ab dem naechsten Radiostart.
# Kein Probestart, kein aktivieren: Alle Module bleiben, wie sie sind. Ausnahme: Ein Modul, das der alte Zaehler
# abgeschaltet hat, wird wieder dauerhaft eingeschaltet. Im Testauto lief dieses Skript am 29.12.2026 fehlerfrei
# (dort mit den Navi-Klassen des Autos, die Pruefsummenlisten sind deshalb andere).
#
# Vorher wird alles geprueft: Jede installierte Klasse muss genau dem Paket entsprechen, Waechter.class dem alten
# oder dem neuen Stand. Bricht der Lauf ab (Strom weg), liegt die alte oder die neue Klasse vollstaendig da,
# nie eine halbe; einfach noch einmal starten.
KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }
KM_ALT_CK="7d64b346 1661"
KM_ALT_ANZAHL=39
KM_EINE=kombimod/Waechter.class
km_werkzeuge
km_sperre
[ "$(km_ck "$KM_RUNHMI")" = "$KM_RUNHMI_CK" ] || km_abbruch "runHMI.sh ist nicht der Werksstand"
[ "$(km_ck "$KM_BP")" = "$KM_BP_NEU_CK" ] || km_abbruch "bundles.properties ist nicht der kombimod-Stand (erst install.sh)"
[ -f "$KM_CLS/.kombimod" ] && [ -f "$KM_DATA/.kombimod" ] || km_abbruch "kombimod ist nicht installiert (erst install.sh)"
for km_p in "$KM_CLS" "$KM_CLS/kombimod" "$KM_DATA" "$KM_DATA/backup" "$KM_CLS/$KM_EINE" "$KM_CLS/$KM_EINE.neu"; do
  [ -h "$km_p" ] && km_abbruch "$km_p ist ein symbolischer Link"
done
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
# Hat der alte Zaehler ein Modul abgeschaltet (genau diese zwei Gruende), war das der Fehler, den dieses Update
# behebt. Dann wird es wieder dauerhaft eingeschaltet, wie es vorher war. Jeder andere Grund bleibt unangetastet.
km_heilen() {
  for km_m in titel anruf navi; do
    [ -f "$KM_DATA/$km_m-aus-grund" ] || continue
    km_g=$(cat "$KM_DATA/$km_m-aus-grund") || continue
    case "$km_g" in
      [0-9]*" Starts in Folge nicht eingeschwungen"|[0-9]*" Abstuerze in Folge beim Anzeigen") ;;
      *) continue ;;
    esac
    km_rw
    if echo an > "$KM_DATA/$km_m-an" && [ "$(cat "$KM_DATA/$km_m-an")" = an ] &&
       echo ok > "$KM_DATA/$km_m-probe-ok" && [ "$(cat "$KM_DATA/$km_m-probe-ok")" = ok ]; then
      rm -f "$KM_DATA/$km_m-aus-grund" "$KM_DATA/$km_m-fehlstarts" "$KM_DATA/$km_m-busy" \
        "$KM_DATA/$km_m-zeigt-busy" "$KM_DATA/$km_m-zeigt-fehl"
    fi
    if [ -e "$KM_DATA/$km_m-aus-grund" ]; then
      km_meldung "ACHTUNG: $km_m liess sich nicht wieder einschalten (Zustandsdatei nicht aenderbar)."
    else
      km_meldung "$km_m war durch den alten Zaehler abgeschaltet ($km_g) und ist wieder dauerhaft an."
    fi
  done
  sync
}
# Zustand der Module nennen (nur lesen). Ein schon abgeschaltetes Modul bleibt aus: Namen in KM_AUS
km_zustand() {
  KM_AUS=
  for km_m in titel anruf navi; do
    if [ -f "$KM_DATA/$km_m-aus-grund" ]; then
      KM_AUS="$KM_AUS $km_m"
      km_meldung "ACHTUNG: $km_m ist abgeschaltet ($(cat "$KM_DATA/$km_m-aus-grund")) und bleibt es."
      km_meldung "  Wieder einschalten: /bin/sh $KM_SRC/install.sh $km_m, Radio neu starten, 2 min warten, /bin/sh $KM_SRC/aktivieren.sh $km_m"
    elif [ -f "$KM_DATA/$km_m-an" ]; then
      km_meldung "$km_m: dauerhaft an"
    elif [ -f "$KM_DATA/$km_m-probe" ]; then
      km_meldung "$km_m: Probestart vorgemerkt, danach /bin/sh $KM_SRC/aktivieren.sh $km_m"
    else
      km_meldung "$km_m: aus"
    fi
  done
}

# --- 1. Nur pruefen ---------------------------------------------------------------------------
KM_N=0
KM_TAUSCH=0
KM_NEU=
KM_ALTW=
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  case "$km_pfad" in
    /*|*..*|*//*|*' '*) km_abbruch "unzulaessiger Pfad: $km_pfad" ;;
    kombimod/*.class) ;;
    *) km_abbruch "unzulaessiger Pfad: $km_pfad" ;;
  esac
  [ "$(km_ck "$KM_SRC/dateien/$km_pfad")" = "$km_crc $km_len" ] || km_abbruch "Paketdatei beschaedigt: $km_pfad"
  km_alt "$km_pfad"
  [ -n "$KM_ALT" ] || km_abbruch "$km_pfad gibt es im bisherigen Stand nicht: dafuer ist dieses Skript nicht da"
  km_ist=$(km_ck "$KM_CLS/$km_pfad")
  if [ "$km_pfad" = "$KM_EINE" ]; then
    KM_NEU="$km_crc $km_len"
    KM_ALTW=$KM_ALT
    if [ "$km_ist" != "$KM_NEU" ]; then
      [ "$km_ist" = "$KM_ALTW" ] || km_abbruch "Unbekannte Version installiert: $km_pfad ($km_ist)"
      KM_TAUSCH=1
    fi
  else
    [ "$KM_ALT" = "$km_crc $km_len" ] || km_abbruch "$km_pfad waere anders als bisher: dafuer ist dieses Skript nicht da"
    [ "$km_ist" = "$km_crc $km_len" ] || km_abbruch "Unbekannte Version installiert: $km_pfad ($km_ist)"
  fi
  KM_N=$((KM_N + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ "$KM_N" = "$KM_ANZAHL" ] && [ "$KM_N" = "$KM_ALT_ANZAHL" ] || km_abbruch "Paket unvollstaendig ($KM_N von $KM_ANZAHL)"
[ -n "$KM_NEU" ] && [ -n "$KM_ALTW" ] && [ "$KM_NEU" != "$KM_ALTW" ] || km_abbruch "Paket enthaelt keinen neuen Waechter"
# Keine alte Klasse darf im neuen Stand fehlen
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  [ -f "$KM_SRC/dateien/$km_pfad" ] || km_abbruch "Alte Klasse fehlt im neuen Paket: $km_pfad"
done <<KMEOF
$KM_LISTE_ALT
KMEOF
km_meldung "Pruefungen bestanden ($KM_N Dateien, davon $KM_TAUSCH zu tauschen)"
if [ "$KM_TAUSCH" = 0 ]; then
  km_meldung "FERTIG. Der neue Waechter ist schon installiert, nichts zu tun."
  km_heilen
  km_zustand
  km_ende
fi

# --- 2. Sichern, dann die eine Klasse tauschen -------------------------------------------------
km_rw
KM_W="$KM_DATA/backup"
mkdir -p "$KM_W" || km_abbruch "$KM_W nicht anlegbar"
km_s="$KM_W/Waechter.class.alt"
[ -h "$km_s" ] && km_abbruch "$km_s ist ein symbolischer Link"
if [ "$(km_ck "$km_s")" != "$KM_ALTW" ]; then
  rm -f "$km_s"
  cp "$KM_CLS/$KM_EINE" "$km_s" && [ "$(km_ck "$km_s")" = "$KM_ALTW" ] ||
    { rm -f "$km_s"; km_abbruch "Sicherung der alten Klasse fehlgeschlagen"; }
fi
sync
km_z="$KM_CLS/$KM_EINE"
rm -f "$km_z.neu"
[ -e "$km_z.neu" ] && km_abbruch "$km_z.neu nicht loeschbar"
# Ueber eine Zwischendatei, damit nie eine halbe Klasse liegen bleibt
if cp "$KM_SRC/dateien/$KM_EINE" "$km_z.neu" && [ "$(km_ck "$km_z.neu")" = "$KM_NEU" ] && sync &&
   mv -f "$km_z.neu" "$km_z" && [ "$(km_ck "$km_z")" = "$KM_NEU" ]; then
  sync
else
  km_meldung "FEHLER: Tausch von $KM_EINE fehlgeschlagen"
  rm -f "$km_z.neu"
  if [ "$(km_ck "$km_z")" != "$KM_ALTW" ]; then
    cp "$km_s" "$km_z.neu" && [ "$(km_ck "$km_z.neu")" = "$KM_ALTW" ] && sync && mv -f "$km_z.neu" "$km_z" || rm -f "$km_z.neu"
  fi
  sync
  if [ "$(km_ck "$km_z")" = "$KM_ALTW" ]; then
    km_meldung "Die alte Klasse liegt vollstaendig da, alles ist wie vorher. Skript erneut starten."
  else
    km_meldung "Die alte Klasse liess sich NICHT wiederherstellen ($(km_ck "$km_z")). Von Hand: cp $km_s $km_z"
    km_meldung "Danach dieses Skript erneut starten."
    km_meldung "Hilft das nicht: SD-Karte mit leerer Datei kombimod-aus einstecken, dann startet kein Modul."
  fi
  km_ro_zurueck
  km_frei
  exit 1
fi
# Schlusspruefung: alles muss jetzt genau dem Paket entsprechen
KM_N=0
km_schlecht=
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  [ "$(km_ck "$KM_CLS/$km_pfad")" = "$km_crc $km_len" ] || km_schlecht="$km_schlecht $km_pfad"
  KM_N=$((KM_N + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ -z "$km_schlecht" ] && [ "$KM_N" = "$KM_ANZAHL" ] || km_abbruch "Schlusspruefung:$km_schlecht ($KM_N von $KM_ANZAHL). Skript erneut starten."
km_meldung "FERTIG. Waechter.class getauscht, alles andere unveraendert (Titel, Anrufe, Navi, Optionen, Treiberteil)."
km_heilen
km_zustand
if [ -z "$KM_AUS" ]; then
  km_meldung "Wirkt ab dem naechsten Radiostart. Kein Probestart und kein aktivieren noetig."
else
  km_meldung "Wirkt ab dem naechsten Radiostart. Abgeschaltet bleibt:$KM_AUS (siehe ACHTUNG oben)."
fi
km_ende
