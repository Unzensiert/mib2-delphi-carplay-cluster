#!/bin/sh
# kombimod: Modul dauerhaft einschalten, NUR nach erfolgreichem Probestart. Im Auto benutzt am 25.12.2026.
# Aufruf: /bin/sh /<sd>/titel-mod/aktivieren.sh titel   (oder: anruf, navi)
# Ausschalten ohne Rueckbau: /bin/sh /<sd>/titel-mod/aktivieren.sh titel aus
KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }
KM_MODUL=${1:-titel}
case "$KM_MODUL" in titel|anruf|navi) ;; *) km_abbruch "Modul titel, anruf oder navi" ;; esac
[ -d "$KM_DATA" ] || km_abbruch "kombimod ist nicht installiert"
km_sperre
km_rw
if [ "$2" = "aus" ]; then
  rm -f "$KM_DATA/$KM_MODUL-an" "$KM_DATA/$KM_MODUL-probe"
  sync
  [ -e "$KM_DATA/$KM_MODUL-an" ] || [ -e "$KM_DATA/$KM_MODUL-probe" ] &&
    km_abbruch "Schalterdatei nicht loeschbar, $KM_MODUL ist NICHT aus. Notschalter kombimod-aus auf SD nutzen."
  km_meldung "$KM_MODUL ist ab dem naechsten HMI-Start aus"
  km_ende
fi
[ -f "$KM_DATA/$KM_MODUL-probe-ok" ] ||
  km_abbruch "Kein erfolgreicher Probestart von $KM_MODUL (Datei $KM_MODUL-probe-ok fehlt). Erst install.sh, Neustart, 2 min warten."
echo an > "$KM_DATA/$KM_MODUL-an" && [ -f "$KM_DATA/$KM_MODUL-an" ] || km_abbruch "Schalterdatei $KM_MODUL-an nicht schreibbar"
sync
km_meldung "$KM_MODUL dauerhaft an (ab dem naechsten HMI-Start). Schaltet sich nach 3 Fehlstarts selbst ab."
km_ende
