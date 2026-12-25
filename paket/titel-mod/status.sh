#!/bin/sh
# kombimod: Zustand anzeigen (nur lesen). Im Auto benutzt am 25.12.2026; die Anzeige "Start-Anfrage" ist neu.
KM_SRC=${0%/*}
[ "$KM_SRC" = "$0" ] && KM_SRC=.
. "$KM_SRC/gemeinsam.sh" || { echo "kombimod: gemeinsam.sh fehlt"; exit 1; }
echo "runHMI.sh:          $(km_ck "$KM_RUNHMI")  (Werksstand: $KM_RUNHMI_CK)"
echo "bundles.properties: $(km_ck "$KM_BP")  (Werk: $KM_BP_CK, kombimod: $KM_BP_NEU_CK)"
[ -f "$KM_CLS/.kombimod" ] && echo "Klassen:            installiert" || echo "Klassen:            nicht installiert"
for km_m in titel anruf navi; do
  km_s=
  for km_f in an probe probe-ok busy fehlstarts zeigt-busy zeigt-fehl aus-grund; do
    [ -f "$KM_DATA/$km_m-$km_f" ] && km_s="$km_s $km_f=$(cat "$KM_DATA/$km_m-$km_f" 2>/dev/null)"
  done
  echo "$km_m:$km_s"
done
KM_SHM=$KM_ROOT/dev/shmem   # KM_ROOT ist nur im Trockenlauf gesetzt
for km_f in kombimod.status kombimod-titel-aus kombimod-anruf-aus; do
  [ -f "$KM_SHM/$km_f" ] || continue
  km_l=$(cat "$KM_SHM/$km_f")
  echo "/dev/shmem/$km_f: $km_l"
  [ "$km_l" = "navi: Treiberzustand -1" ] && echo "  (-1 ist normal, wenn das iPhone abgesteckt ist)"
done
km_s=
for km_f in an probe probiert libkombinav.so; do [ -f "$KM_APPS/kombinav/$km_f" ] && km_s="$km_s $km_f"; done
if [ -f "$KM_APPS/bin/mm-ipod" ]; then
  if km_enthaelt "$KM_APPS/bin/mm-ipod" "kombinav-startskript"; then km_s="$km_s Startskript"; else km_s="$km_s fremdes-bin/mm-ipod"; fi
fi
echo "Navi nativ:        ${km_s:- nicht installiert}"
[ -f "$KM_APPS/kombinav/probe" ] && echo "  Probestart noch nicht verbraucht: iPhone noch nicht angesteckt, oder /extbin war beim Anstecken schreibgeschuetzt"
if [ -f "$KM_SHM/kombinav.zustand" ]; then
  read -r km_z < "$KM_SHM/kombinav.zustand"
  case "$km_z" in
    0) km_z="0 (geladen)" ;;
    1) km_z="1 (dem iPhone angeboten)" ;;
    2) km_z="2 (iPhone hat angenommen)" ;;
    3) km_z="3 (um Routendaten gebeten)" ;;
    4) km_z="4 (Routendaten kommen an)" ;;
    5) km_z="5 (iPhone hat abgelehnt oder SD-Notschalter)" ;;
    6) km_z="6 (passte nicht in die Anmeldung)" ;;
  esac
  echo "  Treiberzustand:   $km_z  (letzter Stand seit dem Radiostart)"
fi
if [ -f "$KM_SHM/kombinav.start" ]; then
  # "Schritt Fehlernummer Versuche", geschrieben von libkombinav.so
  read -r km_a km_b km_c < "$KM_SHM/kombinav.start"
  case "$km_a" in
    1) km_a="Verbindung zum iPhone noch nicht bereit" ;;
    2) km_a="Senden laeuft gerade (bleibt das stehen: haengt)" ;;
    3) km_a="Senden fehlgeschlagen, Fehler $km_b" ;;
    4) km_a="gesendet, iPhone hat den Empfang bestaetigt" ;;
    5) km_a="Senden fehlgeschlagen, USB-Verbindung gestoert (Hinweis: Fehler $km_b)" ;;
  esac
  case "$km_a" in
    *"Fehler 260") km_a="$km_a (iPhone hat nicht rechtzeitig geantwortet)" ;;
    *"Fehler 12") km_a="$km_a (kein Sendepuffer frei)" ;;
    *"Fehler 22") km_a="$km_a (Nachricht zu gross)" ;;
  esac
  echo "  Start-Anfrage:    $km_a  (Versuch $km_c)"
fi
if [ -f "$KM_SHM/kombinav.pakete" ]; then
  read -r km_a km_b km_c < "$KM_SHM/kombinav.pakete"
  echo "  Nachgeholt:       $km_a Pakete, hoechstens $km_b je Weckruf, Grenze $km_c-mal  (letztes Anstecken)"
fi
[ -f "$KM_SHM/kombinav.neu" ] && echo "  Kurzlaeufe:       $(cat "$KM_SHM/kombinav.neu") (xxx = bis zum Neustart aus)"
[ -f "$KM_SHM/kombinav.abgelehnt" ] && echo "  Bis zum Neustart aus: iPhone hat abgelehnt oder SD-Notschalter"
if [ -f "$KM_CLS/kombimod/navi/Option.class" ]; then
  km_o="1 (nicht gewaehlt)"
  [ -f "$KM_DATA/navi-option" ] && km_o=$(cat "$KM_DATA/navi-option")
  echo "Navi-Option:        $km_o"
fi
if [ -f "$KM_SHM/kombimod-navi.stand" ]; then
  echo "Navi-Protokoll (Einzelheiten: cat /dev/shmem/kombimod-navi.log):"
  while IFS= read -r km_l; do echo "  $km_l"; done < "$KM_SHM/kombimod-navi.stand"
fi
[ -f "$KM_SHM/kombinav.ring" ] && echo "Navi-Ring:          vorhanden (nativer Teil geladen)"
exit 0
