# kombimod: gemeinsame Definitionen fuer install.sh, aktivieren.sh, uninstall.sh, status.sh
# Wird per "." eingebunden. Nur POSIX-sh/ksh-Mittel; externe Programme werden vorher geprueft.
# Im Auto benutzt seit 25.12.2026.
#
# KM_ROOT ist nur fuer den Trockenlauf am PC gesetzt (Verzeichnis mit nachgebauter Struktur).
# Am Radio ist KM_ROOT leer.

# Neue Dateien fuer alle lesbar, nur fuer root schreibbar (Codex R3-3).
umask 022
KM_TMP=${TMPDIR:-/tmp}
# Hinten anhaengen ueberdeckt nichts: mkdir/sync/cat/chmod liegen irgendwo unter /ffs (Unterordner nicht belegt)
PATH=$PATH:/ffs/bin:/ffs/sbin
export PATH

KM_ROOT=${KM_ROOT:-}
KM_APPS=$KM_ROOT/extbin/apps
KM_HMI=$KM_APPS/hmi/HMI
KM_RUNHMI=$KM_HMI/runHMI.sh
KM_BP=$KM_HMI/config/bundles.properties
KM_JAR=$KM_HMI/jar
KM_CLS=$KM_JAR/TestInterface-H25.14.89
KM_DATA=$KM_APPS/kombimod

# Werksstand P0231D / H25.14.89 STD2Nav_EU (aus MST2_EU_VW_P0231D.7z).
# Pruefsumme = CRC-32 (wie gzip/zip, 8 Hexziffern klein) + Laenge in Bytes. Das Radio hat kein
# "cksum" (nicht in /proc/boot, /ffs/bin, /extbin; Nachweis NACHTLAUF.md 22.12. 03:05), deshalb
# wird die CRC per "gzip -c" + "gzip -lv" (GNU gzip 1.3.12 in /proc/boot) ermittelt.
KM_RUNHMI_CK="a0645886 12815"
KM_BP_CK="c18faf62 8685"
KM_LATE_ALT="Bundle.Startup.Lateload = 61,62,75,70,71"
KM_LATE_NEU="Bundle.Startup.Lateload = 61,62,75,70,71,57"
KM_ZEILE1="# kombimod (Bundle 57, siehe /extbin/apps/kombimod)"
KM_ZEILE2="Bundle.Name.57 = KombiMod"
KM_ZEILE3="Bundle.Activator.57 = kombimod.Activator"
# Pruefsumme der geaenderten bundles.properties (am PC aus der Werksdatei mit demselben Verfahren berechnet)
KM_BP_NEU_CK="ea0a28f9 8808"
# pruefsummen.txt selbst (Pruefsumme, Anzahl Klassen), von bauen.py eingetragen (Codex R3-1)
KM_LISTE_CK="95a4155f 1344"
KM_ANZAHL="32"

km_meldung() { echo "kombimod: $*"; }
km_abbruch() {
  echo "kombimod: ABBRUCH: $*"
  echo "kombimod: Es wurde an dieser Stelle nichts (weiter) veraendert."
  km_ro_zurueck
  km_frei
  exit 1
}

# Nur ein schreibendes kombimod-Skript gleichzeitig (Codex R3-7). Sperre im RAM (/tmp ->
# /dev/shmem), verschwindet also mit jedem Neustart von selbst.
# Fester Pfad am Radio, unabhaengig von TMPDIR (Codex R4-2); nur im Trockenlauf (KM_ROOT) im Testordner.
if [ -n "$KM_ROOT" ]; then KM_SPERRE="$KM_TMP/kombimod.sperre"; else KM_SPERRE=/tmp/kombimod.sperre; fi
KM_GESPERRT=
km_sperre() {
  if ! ( set -C; : > "$KM_SPERRE" ) 2>/dev/null; then
    echo "kombimod: ABBRUCH: ein anderes kombimod-Skript laeuft gerade ($KM_SPERRE)."
    echo "kombimod: Wenn sicher keins laeuft: rm -r $KM_SPERRE  (verschwindet auch bei jedem Neustart)"
    exit 1
  fi
  KM_GESPERRT=1
}
km_frei() {
  if [ -n "$KM_GESPERRT" ]; then
    rm -r "$KM_SPERRE" 2>/dev/null
    [ -e "$KM_SPERRE" ] && echo "kombimod: WARNUNG: Sperre $KM_SPERRE nicht loeschbar (rm -r $KM_SPERRE oder Neustart)"
    KM_GESPERRT=
  fi
}
# Fester Hilfsdateiname frei machen; bleibt dort etwas (auch ein Link), Abbruch (Codex R4-1)
km_frei_machen() {
  rm -f "$1"
  [ -e "$1" ] || [ -h "$1" ] && km_abbruch "$1 ist belegt und nicht loeschbar"
  return 0
}
km_ende() {
  km_ro_zurueck
  km_frei
  exit 0
}

# Zeile unveraendert ausgeben. ksh-Builtin print nur, wenn es sich nachweislich richtig verhaelt
# (unter Windows waere "print" ein fremdes Programm). Stdin immer abgetrennt, damit nichts die
# gerade gelesene Datei mitliest.
if [ "$(print -r -- 'a\b -n' 2>/dev/null </dev/null)" = 'a\b -n' ]; then
  km_zeile() { print -r -- "$1" </dev/null; }
else
  km_zeile() { printf '%s\n' "$1" </dev/null; }
fi

km_hat() { type "$1" >/dev/null 2>&1; }

# Abbruch per Signal (Telnet getrennt, Strg+C): Schreibschutz wiederherstellen, dann Ende.
trap 'echo "kombimod: unterbrochen"; km_ro_zurueck; km_frei; exit 2' INT TERM HUP

km_werkzeuge() {
  for km_w in gzip cp mv rm mkdir sync cat; do
    km_hat $km_w || km_abbruch "Programm '$km_w' fehlt auf dem Geraet"
  done
  # Selbsttest der Pruefsumme mit bekanntem Inhalt (am PC berechnet). Liefert gzip ein
  # anderes Format, bricht alles ab, bevor irgendetwas veraendert wird.
  km_st="$KM_TMP/kombimod-selbsttest.$$"
  rm -f "$km_st"
  km_zeile "kombimod-selbsttest" > "$km_st" 2>/dev/null || km_abbruch "Temporaerverzeichnis $KM_TMP nicht beschreibbar"
  km_st_ck=$(km_ck "$km_st")
  rm -f "$km_st"
  [ "$km_st_ck" = "89a1b0d5 20" ] || km_abbruch "Pruefsummen-Selbsttest fehlgeschlagen ('$km_st_ck' statt '89a1b0d5 20')"
}

# "CRC LAENGE" einer Datei, leer wenn nicht lesbar
# Pruefsumme "crc32hex laenge" einer Datei, leer wenn nicht lesbar oder Ausgabe unerwartet.
# Ohne awk (awk ist auf MIB2 schon abgestuerzt, siehe ABSTURZ-CHECKLISTE.md, und
# codex-delphi-recherche.md Nr. 11): gzip-Ausgabe in eine Temp-Datei, Zeilen per read zerlegen.
km_ck() {
  [ -f "$1" ] || { echo ""; return; }
  km_gz="$KM_TMP/kombimod-ck.$$.gz"
  km_ls="$KM_TMP/kombimod-ck.$$.txt"
  rm -f "$km_gz" "$km_ls"
  if ! gzip -c -n < "$1" > "$km_gz" 2>/dev/null; then
    rm -f "$km_gz"; echo ""; return
  fi
  if ! gzip -lv "$km_gz" > "$km_ls" 2>/dev/null </dev/null; then
    rm -f "$km_gz" "$km_ls"; echo ""; return
  fi
  rm -f "$km_gz"
  # gzip -lv: Kopfzeile, dann "methode crc datum zeit komprimiert unkomprimiert quote name".
  # CRC = 2. Feld (genau 8 Hexziffern), Laenge = drittletztes Feld (nur Ziffern).
  km_ck_e=
  km_ck_n=0
  while IFS= read -r km_l || [ -n "$km_l" ]; do
    set -f
    set -- $km_l
    set +f
    [ $# -ge 7 ] || continue
    km_c=$2
    eval "km_n=\${$(($# - 2))}"
    case "$km_c" in
      [0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f][0-9a-f]) ;;
      *) continue ;;
    esac
    case "$km_n" in
      ''|*[!0-9]*) continue ;;
    esac
    km_ck_e="$km_c $km_n"
    km_ck_n=$((km_ck_n + 1))
  done < "$km_ls"
  rm -f "$km_ls"
  [ $km_ck_n -eq 1 ] || { echo ""; return; }
  echo "$km_ck_e"
}

# Zeile genau so vorhanden?
km_hat_zeile() {
  km_gef=1
  while IFS= read -r km_l || [ -n "$km_l" ]; do
    [ "$km_l" = "$2" ] && km_gef=0
  done < "$1"
  return $km_gef
}

# Teiltext in irgendeiner Zeile?
km_enthaelt() {
  km_gef=1
  while IFS= read -r km_l || [ -n "$km_l" ]; do
    case "$km_l" in *"$2"*) km_gef=0 ;; esac
  done < "$1"
  return $km_gef
}

KM_WAR_RO=
km_rw() {
  km_t="$KM_APPS/.kombimod-schreibtest"
  if ( : > "$km_t" ) 2>/dev/null; then
    rm -f "$km_t"
    return 0
  fi
  [ -n "$KM_ROOT" ] && km_abbruch "Testverzeichnis nicht beschreibbar"
  km_meldung "/extbin ist schreibgeschuetzt, versuche mount -uw /extbin"
  KM_WAR_RO=1   # vor dem mount setzen: Signal direkt danach stellt trotzdem zurueck (Codex R3-12)
  mount -uw /extbin || km_abbruch "mount -uw /extbin fehlgeschlagen"
  ( : > "$km_t" ) 2>/dev/null || km_abbruch "/extbin auch nach mount -uw nicht beschreibbar"
  rm -f "$km_t"
}

km_ro_zurueck() {
  if [ -n "$KM_WAR_RO" ] && [ -z "$KM_ROOT" ]; then
    sync
    mount -ur /extbin 2>/dev/null || km_meldung "Hinweis: /extbin bleibt beschreibbar bis zum Neustart"
    KM_WAR_RO=
  fi
}
