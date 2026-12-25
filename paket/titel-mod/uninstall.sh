#!/bin/sh
# kombimod Rueckbau: stellt bundles.properties byteweise aus der Sicherung wieder her und entfernt
# das Klassenverzeichnis und den Datenordner. Am Radio noch nicht gelaufen (Stand 25.12.2026).
# Aufruf als root per Telnet: /bin/sh /<sd>/titel-mod/uninstall.sh
KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }
km_werkzeuge
km_sperre
km_rw
KM_REST=
# Zuerst den nativen Navi-Teil abschalten (nie ein Grund zum Abbruch): Danach startet mm-ipod wie ab Werk.
KM_NAVI=$KM_APPS/kombinav
KM_NSTART=$KM_APPS/bin/mm-ipod
rm -f "$KM_NAVI/an" "$KM_NAVI/probe" "$KM_NAVI/probiert"
if [ -f "$KM_NSTART" ] && km_enthaelt "$KM_NSTART" "kombinav-startskript"; then
  rm -f "$KM_NSTART"
  if [ -e "$KM_NSTART" ]; then KM_REST="$KM_REST $KM_NSTART"; else km_meldung "Nativer Navi-Teil abgeschaltet (Startskript entfernt)"; fi
elif [ -e "$KM_NSTART" ]; then
  km_meldung "Hinweis: $KM_NSTART stammt nicht von kombinav und bleibt unberuehrt"
fi
sync
for km_p in "$KM_NAVI/an" "$KM_NAVI/probe"; do [ -e "$km_p" ] && KM_REST="$KM_REST $km_p"; done
[ -d "$KM_NAVI" ] && km_meldung "Hinweis: Rest $KM_NAVI ist wirkungslos, Aufraeumen mit navi-mod/uninstall-nativ.sh"

KM_JETZT=$(km_ck "$KM_BP")
if [ "$KM_JETZT" = "$KM_BP_CK" ]; then
  km_meldung "bundles.properties ist bereits Werksstand"
else
  KM_B=
  for km_k in "$KM_DATA/backup/bundles.properties.orig" "$KM_SRC/backup/bundles.properties.orig"; do
    if [ -z "$KM_B" ] && [ "$(km_ck "$km_k")" = "$KM_BP_CK" ]; then
      KM_B=$km_k
    fi
  done
  [ -n "$KM_B" ] || km_abbruch "Keine unversehrte Sicherung gefunden. bundles.properties bleibt wie sie ist ($KM_JETZT)."
  if [ "$KM_JETZT" != "$KM_BP_NEU_CK" ] && [ "$1" != "erzwingen" ]; then
    km_abbruch "bundles.properties ist weder Werksstand noch kombimod-Stand ($KM_JETZT), z. B. nach einem Update. Nichts geaendert. Nur wenn sicher: /bin/sh $KM_SRC/uninstall.sh erzwingen"
  fi
  km_frei_machen "$KM_BP.kombimod-rueck"
  cp -p "$KM_B" "$KM_BP.kombimod-rueck" && [ "$(km_ck "$KM_BP.kombimod-rueck")" = "$KM_BP_CK" ] ||
    { rm -f "$KM_BP.kombimod-rueck"; km_abbruch "Kopie der Sicherung fehlerhaft"; }
  sync
  mv -f "$KM_BP.kombimod-rueck" "$KM_BP" || km_abbruch "Zurueckschreiben fehlgeschlagen"
  sync
  [ "$(km_ck "$KM_BP")" = "$KM_BP_CK" ] || km_abbruch "bundles.properties nach dem Zurueckschreiben nicht Werksstand!"
  km_meldung "bundles.properties byteweise auf Werksstand zurueckgesetzt"
fi

if [ -d "$KM_CLS" ]; then
  if [ -f "$KM_CLS/.kombimod" ]; then
    # Marke zuletzt: Nach einem Abbruch mittendrin laeuft der Rueckbau beim zweiten Mal durch
    rm -rf "$KM_CLS/kombimod"
    sync
    rm -rf "$KM_CLS"
    [ -e "$KM_CLS" ] && KM_REST="$KM_REST $KM_CLS" || km_meldung "Klassenverzeichnis entfernt"
  else
    km_meldung "WARNUNG: $KM_CLS stammt nicht von kombimod, bleibt stehen (wenn sicher eigener Rest: rm -rf $KM_CLS)"
  fi
fi
rm -rf "$KM_CLS.kombimod-neu" "$KM_BP.kombimod-neu" "$KM_BP.kombimod-rueck"
if [ -f "$KM_DATA/.kombimod" ]; then
  rm -rf "$KM_DATA/backup"
  rm -f "$KM_DATA"/*
  sync
  rm -rf "$KM_DATA"
  if [ -e "$KM_DATA" ]; then
    KM_REST="$KM_REST $KM_DATA"
  elif [ "$(km_ck "$KM_SRC/backup/bundles.properties.orig")" = "$KM_BP_CK" ]; then
    km_meldung "Datenordner entfernt (Sicherung liegt weiter auf der SD-Karte)"
  else
    km_meldung "Datenordner entfernt (bundles.properties ist Werksstand, eine Sicherung wird nicht mehr gebraucht)"
  fi
elif [ -d "$KM_DATA" ]; then
  km_meldung "WARNUNG: $KM_DATA ohne kombimod-Marke, bleibt stehen (wenn sicher eigener Rest: rm -rf $KM_DATA)"
fi
sync
if [ -n "$KM_REST" ]; then
  km_meldung "WARNUNG: nicht entfernt:$KM_REST (bundles.properties ist Werksstand, Bundle 57 wird also nicht mehr geladen; Reste von Hand mit rm -f loeschen)"
  km_ro_zurueck; km_frei; exit 1
fi
km_meldung "Rueckbau fertig. runHMI.sh wurde nie veraendert. Nach dem naechsten Neustart ist alles Werksstand."
km_ende
