#!/bin/sh
# kombimod install: CarPlay-Musiktitel (und optional Anrufinfos) im Kombi.
# Geraet: VW MIB2 Standard Delphi, Train MST2_EU_VW_P0231D, HMI H25.14.89 STD2Nav_EU.
# Im Auto benutzt am 25.12.2026 (titel, anruf, navi). Aufruf als root per Telnet: /bin/sh /<sd>/titel-mod/install.sh
#
# Was passiert (sonst nichts):
#  1. Pruefungen: Version, Variante, runHMI.sh und bundles.properties byte-genau Werksstand
#     (Prueffsumme + Laenge), Klassenverzeichnis frei, Paketdateien unversehrt.
#  2. Sicherung von bundles.properties nach /extbin/apps/kombimod/backup und auf die SD-Karte.
#  3. Klassen nach /extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/ (neues Verzeichnis; der
#     Eintrag steht ab Werk im Bootclasspath von runHMI.sh, ohne dass es ihn gibt).
#  4. bundles.properties: Lateload-Zeile um ",57" ergaenzt, 3 Zeilen fuer Bundle 57 angehaengt.
#     Ergebnis wird gegen die am PC berechnete Pruefsumme geprueft, erst dann atomar ersetzt.
#  5. Genau EIN Probestart fuer den naechsten HMI-Start (Datei titel-probe).
# runHMI.sh wird NICHT veraendert.

KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }

KM_MODUL=${1:-titel}
case "$KM_MODUL" in
  titel|anruf|navi) ;;
  *) km_abbruch "Unbekanntes Modul '$KM_MODUL' (titel, anruf oder navi)" ;;
esac

km_werkzeuge
km_sperre

# --- 1. Pruefungen (nur lesen) ---------------------------------------------------------------
[ -f "$KM_RUNHMI" ] || km_abbruch "$KM_RUNHMI fehlt (anderer Aufbau als erwartet)"
[ -e "$KM_APPS/HMI/hmi" ] && ! [ "$KM_APPS/HMI/hmi" -ef "$KM_HMI" ] && km_abbruch "Zweiter HMI-Pfad $KM_APPS/HMI/hmi vorhanden: unbekannter Aufbau"
km_hat_zeile "$KM_RUNHMI" "VERSION=H25.14.89" || km_abbruch "runHMI.sh: VERSION=H25.14.89 nicht gefunden"
km_hat_zeile "$KM_RUNHMI" "# HMI Variant: STD2Nav_EU" || km_abbruch "runHMI.sh: Variante STD2Nav_EU nicht gefunden"
km_enthaelt "$KM_RUNHMI" 'BOOTCLASSPATH="/ifs1/delphi.jxe:/ifs1/MIBHMI.jxe:$MIBJAR/TestInterface-H25.14.89:' ||
  km_abbruch "runHMI.sh: erwarteter Bootclasspath nicht gefunden"
[ "$(km_ck "$KM_RUNHMI")" = "$KM_RUNHMI_CK" ] ||
  km_abbruch "runHMI.sh weicht vom Werksstand ab ($(km_ck "$KM_RUNHMI")): anderer Mod oder anderer Stand"

KM_BP_JETZT=$(km_ck "$KM_BP")
KM_SCHON=
if [ "$KM_BP_JETZT" = "$KM_BP_NEU_CK" ]; then
  KM_SCHON=1
  km_meldung "bundles.properties enthaelt kombimod bereits"
elif [ "$KM_BP_JETZT" != "$KM_BP_CK" ]; then
  km_abbruch "bundles.properties weicht vom Werksstand ab ($KM_BP_JETZT): anderer Mod oder anderer Stand"
fi

if [ -e "$KM_CLS" ] && [ ! -f "$KM_CLS/.kombimod" ]; then
  km_abbruch "$KM_CLS existiert und stammt nicht von kombimod (wenn sicher eigener Rest: rm -rf $KM_CLS)"
fi
[ -f "$KM_SRC/pruefsummen.txt" ] || km_abbruch "pruefsummen.txt fehlt"
# Die Liste selbst ist gegen gemeinsam.sh geprueft (abgeschnitten/veraendert -> Abbruch, Codex R3-1)
# Liste genau einmal von der Karte in den RAM kopieren, dort pruefen und nur daraus lesen (Codex R4-3)
KM_LK="$KM_TMP/kombimod-liste.$$"
km_frei_machen "$KM_LK"
cp "$KM_SRC/pruefsummen.txt" "$KM_LK" || { rm -f "$KM_LK"; km_abbruch "pruefsummen.txt nicht lesbar"; }
if [ -z "$KM_LISTE_CK" ] || [ "$(km_ck "$KM_LK")" != "$KM_LISTE_CK" ]; then
  rm -f "$KM_LK"; km_abbruch "pruefsummen.txt passt nicht zu gemeinsam.sh (Paket unvollstaendig oder veraendert)"
fi
KM_LISTE=$(cat "$KM_LK") || { rm -f "$KM_LK"; km_abbruch "pruefsummen.txt nicht lesbar"; }
rm -f "$KM_LK"
KM_SOLL=0
KM_ACT=
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  # nur eigene Klassendateien unterhalb kombimod/, keine absoluten Pfade, kein .. (Codex R3-2)
  case "$km_pfad" in
    /*|*..*|*//*|*' '*) km_abbruch "unzulaessiger Pfad in pruefsummen.txt: $km_pfad" ;;
    kombimod/*.class) ;;
    *) km_abbruch "unzulaessiger Pfad in pruefsummen.txt: $km_pfad" ;;
  esac
  [ "$km_pfad" = "kombimod/Activator.class" ] && KM_ACT=1
  KM_SOLL=$((KM_SOLL + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ "$KM_SOLL" = "$KM_ANZAHL" ] || km_abbruch "pruefsummen.txt: $KM_SOLL statt $KM_ANZAHL Eintraege"
[ -n "$KM_ACT" ] || km_abbruch "pruefsummen.txt: kombimod/Activator.class fehlt"
for km_p in "$KM_CLS" "$KM_DATA"; do
  [ -h "$km_p" ] && km_abbruch "$km_p ist ein symbolischer Link"
done
if [ -e "$KM_DATA" ] && [ ! -f "$KM_DATA/.kombimod" ]; then
  km_abbruch "$KM_DATA existiert und stammt nicht von kombimod (wenn sicher eigener Rest: rm -rf $KM_DATA)"
fi
KM_KLASSEN_DA=
if [ -e "$KM_CLS" ]; then
  # Gleiche Version schon da (z. B. zweites Modul einschalten): Klassen nicht anfassen.
  KM_DA=0
  while read -r km_crc km_len km_pfad; do
    [ -n "$km_pfad" ] || continue
    [ "$(km_ck "$KM_CLS/$km_pfad")" = "$km_crc $km_len" ] ||
      km_abbruch "Eine andere kombimod-Version ist installiert ($km_pfad). Vom vorigen veroeffentlichten Stand aus: /bin/sh $KM_SRC/aktualisieren.sh. Sonst erst /bin/sh $KM_SRC/uninstall.sh, Neustart, dann install.sh."
    KM_DA=$((KM_DA + 1))
  done <<KMEOF
$KM_LISTE
KMEOF
  [ $KM_DA -eq $KM_SOLL ] || km_abbruch "Pruefung der installierten Klassen unvollstaendig ($KM_DA von $KM_SOLL)"
  KM_KLASSEN_DA=1
  km_meldung "Klassen dieser Version sind bereits installiert"
fi
for km_f in "$KM_JAR"/*; do
  case "${km_f##*/}" in
    GEM.jar|MIBTestDebug-H25.14.89-STD2Nav_EU.jar|TestInterface-H25.14.89.jar) ;;
    TestInterface-H25.14.89.kombimod-neu) ;;  # Rest eines abgebrochenen Laufs, wird unten ersetzt
    TestInterface-H25.14.89) [ -f "$km_f/.kombimod" ] || km_abbruch "$km_f stammt nicht von kombimod" ;;
    '*') ;;
    *) km_abbruch "Fremde Datei im jar-Verzeichnis: ${km_f##*/} (anderer Mod?)" ;;
  esac
done

# Paketdateien gegen pruefsummen.txt ("CRC LAENGE pfad")
KM_N=0
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  [ "$(km_ck "$KM_SRC/dateien/$km_pfad")" = "$km_crc $km_len" ] || km_abbruch "Paketdatei beschaedigt: $km_pfad"
  KM_N=$((KM_N + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ $KM_N -eq $KM_SOLL ] || km_abbruch "Paketpruefung unvollstaendig ($KM_N von $KM_SOLL)"
case "$KM_MODUL" in
  anruf) [ -f "$KM_SRC/dateien/kombimod/anruf/Kern.class" ] || km_abbruch "Paket enthaelt das Anruf-Modul nicht" ;;
  navi) [ -f "$KM_SRC/dateien/kombimod/navi/Kern.class" ] || km_abbruch "Paket enthaelt das Navi-Modul nicht" ;;
esac
km_meldung "Pruefungen bestanden ($KM_N Paketdateien)"

# --- 2. Schreibrecht und Sicherung -----------------------------------------------------------
km_rw
mkdir -p "$KM_DATA" || km_abbruch "$KM_DATA nicht anlegbar"
echo kombimod > "$KM_DATA/.kombimod" || km_abbruch "Marke in $KM_DATA nicht schreibbar"
mkdir -p "$KM_DATA/backup" || km_abbruch "$KM_DATA/backup nicht anlegbar"
if [ -n "$KM_SCHON" ]; then
  # Schon umgestellt: trotzdem muss eine unversehrte Werkssicherung existieren (Codex R3-9),
  # sonst waere spaeter kein Rueckbau moeglich.
  KM_B=
  for km_k in "$KM_DATA/backup/bundles.properties.orig" "$KM_SRC/backup/bundles.properties.orig"; do
    [ -z "$KM_B" ] && [ "$(km_ck "$km_k")" = "$KM_BP_CK" ] && KM_B=$km_k
  done
  [ -n "$KM_B" ] || km_abbruch "bundles.properties ist schon umgestellt, aber keine unversehrte Werkssicherung gefunden. Erst RECOVERY.md, level 2."
  for km_k in "$KM_DATA/backup/bundles.properties.orig" "$KM_SRC/backup/bundles.properties.orig"; do
    if [ "$(km_ck "$km_k")" != "$KM_BP_CK" ]; then
      mkdir -p "${km_k%/*}" && cp -p "$KM_B" "$km_k.neu" && [ "$(km_ck "$km_k.neu")" = "$KM_BP_CK" ] &&
        mv -f "$km_k.neu" "$km_k" && km_meldung "Sicherung ergaenzt: $km_k" ||
        { rm -f "$km_k.neu"; km_meldung "WARNUNG: zweite Sicherung $km_k nicht anlegbar"; }
    fi
  done
else
  if [ ! -f "$KM_DATA/backup/bundles.properties.orig" ]; then
    cp -p "$KM_BP" "$KM_DATA/backup/bundles.properties.orig" || km_abbruch "Sicherung fehlgeschlagen"
  fi
  [ "$(km_ck "$KM_DATA/backup/bundles.properties.orig")" = "$KM_BP_CK" ] || km_abbruch "Sicherung auf dem Geraet fehlerhaft"
  mkdir -p "$KM_SRC/backup" && cp -p "$KM_BP" "$KM_SRC/backup/bundles.properties.orig" &&
    [ "$(km_ck "$KM_SRC/backup/bundles.properties.orig")" = "$KM_BP_CK" ] ||
    km_abbruch "Sicherung auf die SD-Karte fehlgeschlagen (Karte schreibgeschuetzt?)"
  km_meldung "Sicherung: $KM_DATA/backup und $KM_SRC/backup"
fi

# --- 3. Klassen ------------------------------------------------------------------------------
KM_NEU="$KM_CLS.kombimod-neu"
if [ -n "$KM_KLASSEN_DA" ]; then
  rm -rf "$KM_NEU"
else
rm -rf "$KM_NEU"
mkdir -p "$KM_NEU" || km_abbruch "Verzeichnis $KM_NEU nicht anlegbar"
KM_KOPIERT=0
while read -r km_crc km_len km_pfad; do
  [ -n "$km_pfad" ] || continue
  mkdir -p "$KM_NEU/${km_pfad%/*}" && cp "$KM_SRC/dateien/$km_pfad" "$KM_NEU/$km_pfad" &&
    [ "$(km_ck "$KM_NEU/$km_pfad")" = "$km_crc $km_len" ] ||
    { rm -rf "$KM_NEU"; km_abbruch "Kopieren von $km_pfad fehlgeschlagen"; }
  KM_KOPIERT=$((KM_KOPIERT + 1))
done <<KMEOF
$KM_LISTE
KMEOF
[ $KM_KOPIERT -eq $KM_SOLL ] || { rm -rf "$KM_NEU"; km_abbruch "nur $KM_KOPIERT von $KM_SOLL Dateien kopiert"; }
echo "kombimod" > "$KM_NEU/.kombimod" || { rm -rf "$KM_NEU"; km_abbruch "Marke nicht schreibbar"; }
sync
mv "$KM_NEU" "$KM_CLS" || { rm -rf "$KM_NEU"; km_abbruch "Klassenverzeichnis nicht umbenennbar"; }
km_meldung "Klassen installiert: $KM_CLS"
fi

# --- 4. Probestart vormerken, BEVOR Bundle 57 eingetragen wird (Codex R3-5) --------------------
# Ohne "-an" oder "-probe" startet der Activator das Modul nicht. Bricht der Lauf nach dem
# Umstellen ab, ist der Zustand also schon fertig vorbereitet.
rm -f "$KM_DATA/$KM_MODUL-an" "$KM_DATA/$KM_MODUL-probe-ok" "$KM_DATA/$KM_MODUL-busy" \
  "$KM_DATA/$KM_MODUL-fehlstarts" "$KM_DATA/$KM_MODUL-aus-grund" \
  "$KM_DATA/$KM_MODUL-zeigt-busy" "$KM_DATA/$KM_MODUL-zeigt-fehl"
for km_f in an probe-ok busy fehlstarts aus-grund zeigt-busy zeigt-fehl; do
  [ -e "$KM_DATA/$KM_MODUL-$km_f" ] && km_abbruch "alte Zustandsdatei $KM_MODUL-$km_f nicht loeschbar"
done
# Ohne eigene Wahl die im Auto bestaetigte Option 4; eine schon getroffene Wahl bleibt
if [ "$KM_MODUL" = navi ] && [ ! -f "$KM_DATA/navi-option" ]; then
  echo 7 > "$KM_DATA/navi-option" && [ "$(cat "$KM_DATA/navi-option")" = 7 ] || km_abbruch "navi-option nicht schreibbar"
fi
echo probe > "$KM_DATA/$KM_MODUL-probe" && [ -f "$KM_DATA/$KM_MODUL-probe" ] ||
  km_abbruch "Probestart-Datei nicht schreibbar"
sync

# --- 5. bundles.properties --------------------------------------------------------------------
if [ -z "$KM_SCHON" ]; then
  KM_T="$KM_BP.kombimod-neu"
  km_frei_machen "$KM_T"
  # Vorlage mit Rechten/Eigentuemer der Werksdatei; die Umleitung unten kuerzt sie nur (Codex R3-3)
  cp -p "$KM_BP" "$KM_T" || { rm -f "$KM_T"; km_abbruch "Vorlage $KM_T nicht anlegbar"; }
  KM_LATE=0
  while IFS= read -r km_l || [ -n "$km_l" ]; do
    if [ "$km_l" = "$KM_LATE_ALT" ]; then
      km_zeile "$KM_LATE_NEU"
      KM_LATE=$((KM_LATE + 1))
    else
      km_zeile "$km_l"
    fi
  done < "$KM_BP" > "$KM_T"
  { km_zeile "$KM_ZEILE1"; km_zeile "$KM_ZEILE2"; km_zeile "$KM_ZEILE3"; } >> "$KM_T"
  [ $KM_LATE -eq 1 ] || { rm -f "$KM_T"; km_abbruch "Lateload-Zeile nicht genau einmal gefunden"; }
  KM_T_CK=$(km_ck "$KM_T")
  [ "$KM_T_CK" = "$KM_BP_NEU_CK" ] ||
    { rm -f "$KM_T"; km_abbruch "neue bundles.properties hat nicht die erwartete Pruefsumme ($KM_T_CK)"; }
  sync
  mv -f "$KM_T" "$KM_BP" || { rm -f "$KM_T"; km_abbruch "bundles.properties nicht ersetzbar"; }
  sync
  if [ "$(km_ck "$KM_BP")" != "$KM_BP_NEU_CK" ]; then
    # Rueckkopie erst nach bestaetigter Pruefsumme einsetzen (Codex R3-4)
    rm -f "$KM_BP.kombimod-rueck"
    if ! [ -e "$KM_BP.kombimod-rueck" ] && ! [ -h "$KM_BP.kombimod-rueck" ] &&
       cp -p "$KM_DATA/backup/bundles.properties.orig" "$KM_BP.kombimod-rueck" &&
       [ "$(km_ck "$KM_BP.kombimod-rueck")" = "$KM_BP_CK" ]; then
      mv -f "$KM_BP.kombimod-rueck" "$KM_BP"
    else
      rm -f "$KM_BP.kombimod-rueck"
    fi
    sync
    if [ "$(km_ck "$KM_BP")" = "$KM_BP_CK" ]; then
      rm -rf "$KM_CLS"
      km_abbruch "bundles.properties nach dem Ersetzen unerwartet; Werksstand wiederhergestellt"
    fi
    km_abbruch "bundles.properties unerwartet UND Wiederherstellung nicht bestaetigt ($(km_ck "$KM_BP")). Klassen und Sicherungen bleiben. Sofort /bin/sh $KM_SRC/uninstall.sh erzwingen oder RECOVERY.md, level 2."
  fi
  km_meldung "bundles.properties ergaenzt (Bundle 57)"
fi

sync
km_meldung "FERTIG. Beim naechsten Start der HMI laeuft genau EIN Probestart von '$KM_MODUL'."
km_meldung "Danach: /bin/sh $KM_SRC/status.sh; wenn 'probe-ok': /bin/sh $KM_SRC/aktivieren.sh $KM_MODUL"
km_meldung "Rueckbau jederzeit: /bin/sh $KM_SRC/uninstall.sh"
km_ende
