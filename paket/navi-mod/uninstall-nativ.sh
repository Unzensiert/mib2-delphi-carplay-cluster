#!/bin/sh
# kombinav Rueckbau: entfernt Startskript und Bibliothek. Am Radio noch nicht gelaufen (Stand 25.12.2026).
KN_SRC=${0%/*}
[ "$KN_SRC" = "$0" ] && KN_SRC=.
. "$KN_SRC/gemeinsam-nativ.sh" || exit 1
km_hat rm || km_abbruch "rm fehlt"
km_sperre
# Erst Herkunft pruefen, dann aendern. Geloescht werden nur bekannte eigene Dateien.
for km_p in "$KN_START" "$KN_DIR"; do [ -h "$km_p" ] && km_abbruch "$km_p ist ein symbolischer Link"; done
if [ -e "$KN_START" ]; then
  [ "$1" = "erzwingen" ] && [ -f "$KN_START" ] || km_enthaelt "$KN_START" "kombinav-startskript" || km_abbruch "$KN_START stammt nicht von kombinav, bleibt stehen"
fi
km_rw
KN_REST=
if [ -e "$KN_DIR" ] && [ ! -f "$KN_DIR/.kombinav" ]; then
  kn_leer_weg "$KN_DIR" || km_abbruch "$KN_DIR stammt nicht von kombinav, bleibt stehen (wenn doch: rm -r $KN_DIR)"
fi
# Reihenfolge: erst aus, dann Startskript weg (danach gilt sofort wieder das Original), Marke zuletzt
rm -f "$KN_DIR/an" "$KN_DIR/probe" "$KN_START" "$KN_START.neu"
[ -e "$KN_START" ] && KN_REST="$KN_START"
sync
kn_dateien_weg
sync
rm -f "$KN_DIR/.kombinav"
if [ -d "$KN_DIR" ]; then kn_leer_weg "$KN_DIR" || KN_REST="$KN_REST $KN_DIR (enthaelt fremde Dateien)"; fi
sync
[ -z "$KN_REST" ] || { km_meldung "WARNUNG: nicht entfernt: $KN_REST"; km_ro_zurueck; km_frei; exit 1; }
km_meldung "Treiberteil entfernt. Ab dem naechsten Anstecken laeuft mm-ipod wie ab Werk; ein laufendes CarPlay benutzt die Bibliothek noch bis zum Abstecken."
km_ende
