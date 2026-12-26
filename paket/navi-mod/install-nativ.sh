#!/bin/sh
# kombinav install: Treiberteil fuer CarPlay-Abbiegepfeile. HOHES RISIKO. Laeuft seit 26.12.2026 im Testauto
# (aae77805, fragt zusaetzlich nach Spuren und Ausfahrten), der Vorgaenger a80c4b9a seit 25.12.2026.
# Erst wenn der Titel-Mod im Auto laeuft. Aufruf als root: /bin/sh /<sd>/navi-mod/install-nativ.sh
# Legt nur NEUE Dateien an: /extbin/apps/kombinav/ und /extbin/apps/bin/mm-ipod (Startskript).
# Keine Werksdatei wird geaendert. Rueckbau: uninstall-nativ.sh
KN_SRC=${0%/*}
[ "$KN_SRC" = "$0" ] && KN_SRC=.
. "$KN_SRC/gemeinsam-nativ.sh" || exit 1
km_werkzeuge
km_hat chmod || km_abbruch "Programm 'chmod' fehlt"
km_sperre
[ "$(km_ck "$KM_RUNHMI")" = "$KM_RUNHMI_CK" ] || km_abbruch "runHMI.sh ist nicht der Werksstand P0231D"
[ "$(km_ck "$KN_ORIG")" = "$KN_ORIG_CK" ] || km_abbruch "mm-ipod ist nicht der Werksstand P0231D"
[ "$(km_ck "$KN_TREIBER")" = "$KN_TREIBER_CK" ] || km_abbruch "ipod-drvr-iap2.so ist nicht der Werksstand P0231D"
[ "$(km_ck "$KM_APPS/bin/MediaHandler")" = "$KN_MH_CK" ] || km_abbruch "MediaHandler ist nicht der Werksstand P0231D"
[ -f "$KM_DATA/.kombimod" ] || km_abbruch "Zuerst den Titel-Mod installieren und im Auto pruefen"
[ "$(km_ck "$KN_SRC/dateien/libkombinav.so")" = "$KN_LIB_CK" ] || km_abbruch "libkombinav.so auf der Karte ist beschaedigt"
[ "$(km_ck "$KN_SRC/dateien/mm-ipod")" = "$KN_START_CK" ] || km_abbruch "Startskript auf der Karte ist beschaedigt"
for km_p in "$KN_START" "$KN_DIR"; do [ -h "$km_p" ] && km_abbruch "$km_p ist ein symbolischer Link"; done
if [ -e "$KN_START" ] && [ "$(km_ck "$KN_START")" != "$KN_START_CK" ]; then
  km_abbruch "$KN_START existiert und stammt nicht von dieser Version (erst /bin/sh $KN_SRC/uninstall-nativ.sh)"
fi
case "$1" in
  '') ;;
  probe) ;;
  an)
    [ -f "$KN_DIR/probiert" ] || km_abbruch "Noch kein Probestart gelaufen. Erst: /bin/sh $KN_SRC/install-nativ.sh probe, iPhone anstecken, pruefen"
    # Der Probestart gilt nur fuer genau diese Bibliothek
    [ "$(cat "$KN_DIR/probiert" 2>/dev/null)" = "$KN_LIB_CK" ] && [ "$(km_ck "$KN_DIR/libkombinav.so")" = "$KN_LIB_CK" ] ||
      km_abbruch "Der Probestart lief mit einer anderen Bibliothek. Erst erneut: /bin/sh $KN_SRC/install-nativ.sh probe"
    # Abgelehnt: dauerhaft an hiesse dauerhaft keine Pfeile. Steht nur bis zum Radio-Neustart im RAM.
    [ -e "$KM_ROOT/dev/shmem/kombinav.abgelehnt" ] &&
      km_abbruch "Das iPhone hat diese Fassung in diesem Radiostart ABGELEHNT. Nicht einschalten, zurueck zur alten: /bin/sh ${KN_SRC%/*}/navi-mod-alt/install-nativ.sh probe" ;;
  *) km_abbruch "Unbekannte Angabe '$1' (nichts, probe oder an)" ;;
esac
km_meldung "Pruefungen bestanden"
km_rw
if [ -e "$KN_DIR" ] && [ ! -f "$KN_DIR/.kombinav" ]; then
  # leerer Ordner = Rest eines unterbrochenen Laufs
  kn_leer_weg "$KN_DIR" || km_abbruch "$KN_DIR stammt nicht von kombinav (wenn doch: rm -r $KN_DIR)"
fi
mkdir -p "$KN_DIR" && echo kombinav > "$KN_DIR/.kombinav" || km_abbruch "$KN_DIR nicht anlegbar"
[ "$1" = "an" ] || rm -f "$KN_DIR/probiert"
rm -f "$KN_DIR/an" "$KN_DIR/probe"
[ -e "$KN_DIR/an" ] || [ -e "$KN_DIR/probe" ] && km_abbruch "Schalter in $KN_DIR nicht loeschbar"
km_kopie() { # Quelle Ziel Pruefsumme
  km_frei_machen "$2.neu"
  cp "$1" "$2.neu" && chmod 755 "$2.neu" && [ "$(km_ck "$2.neu")" = "$3" ] && sync && mv -f "$2.neu" "$2" &&
    [ "$(km_ck "$2")" = "$3" ] || { rm -f "$2.neu" "$2"; sync; km_abbruch "Kopie nach $2 fehlgeschlagen, Datei wieder entfernt"; }
}
km_kopie "$KN_SRC/dateien/libkombinav.so" "$KN_DIR/libkombinav.so" "$KN_LIB_CK"
# Selbsttest auf dem Geraet: Laesst sich die Bibliothek laden? In "cat" tut sie nichts (kein ipod_log).
# Scheitert das, wuerde auch mm-ipod nicht starten: dann gar nicht erst einbauen.
if [ -z "$KM_ROOT" ]; then
  km_t=$(KOMBINAV=1 LD_PRELOAD="$KN_DIR/libkombinav.so" cat "$KN_DIR/.kombinav" 2>&1)
else
  km_t=${KN_TEST_LADEN:-kombinav}
fi
if [ "$km_t" != "kombinav" ]; then
  kn_dateien_weg; rm -f "$KN_START" "$KN_DIR/.kombinav"; kn_leer_weg "$KN_DIR"
  km_abbruch "Die Bibliothek laesst sich auf diesem Geraet nicht laden ($km_t). Nichts eingebaut."
fi
km_meldung "Ladetest der Bibliothek bestanden"
# Das Startskript kommt zuletzt. Ohne "an" oder "probe" startet es nur das Original.
km_kopie "$KN_SRC/dateien/mm-ipod" "$KN_START" "$KN_START_CK"
[ -x "$KN_START" ] || { rm -f "$KN_START"; km_abbruch "Startskript nicht ausfuehrbar, wieder entfernt"; }
KN_WANN="Wirkt ab dem naechsten Anstecken des iPhones (nach einer Ablehnung oder drei Kurzlaeufen erst nach einem Neustart)."
case "$1" in
  probe)
    echo "$KN_LIB_CK" > "$KN_DIR/probe" || km_abbruch "Schalter nicht schreibbar"
    km_meldung "Treiberteil installiert, EIN Probestart vorgemerkt. $KN_WANN"
    km_meldung "Laeuft alles, danach dauerhaft: /bin/sh $KN_SRC/install-nativ.sh an" ;;
  an)
    echo an > "$KN_DIR/an" || km_abbruch "Schalter nicht schreibbar"
    km_meldung "Treiberteil dauerhaft EINGESCHALTET. $KN_WANN" ;;
  *)
    km_meldung "Treiberteil installiert, noch AUS. Erst pruefen, dass CarPlay normal laeuft, dann: /bin/sh $KN_SRC/install-nativ.sh probe" ;;
esac
sync
km_ende
