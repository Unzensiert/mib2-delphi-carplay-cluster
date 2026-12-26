# kombinav: Definitionen fuer install-nativ.sh / uninstall-nativ.sh. Im Auto benutzt am 25.12.2026.
# Benutzt die geprueften Hilfen aus titel-mod/gemeinsam.sh (muss daneben auf der Karte liegen).
KN_SRC=${0%/*}
[ "$KN_SRC" = "$0" ] && KN_SRC=.
[ -f "$KN_SRC/../titel-mod/gemeinsam.sh" ] || { echo "kombinav: ABBRUCH: Ordner titel-mod fehlt neben navi-mod"; exit 1; }
. "$KN_SRC/../titel-mod/gemeinsam.sh"
KN_DIR=$KM_APPS/kombinav
KN_EIGENE="an probe probiert libkombinav.so libkombinav.so.neu"
kn_dateien_weg() { for kn_f in $KN_EIGENE; do rm -f "$KN_DIR/$kn_f"; done; }
# Ordner nur loeschen, wenn er leer ist (rmdir gibt es auf dem Radio nicht)
kn_leer_weg() {
  [ -d "$1" ] || return 1
  for kn_x in "$1"/* "$1"/.[!.]* "$1"/..?*; do
    [ -e "$kn_x" ] || [ -h "$kn_x" ] && return 1
  done
  rm -r "$1" 2>/dev/null
  [ ! -e "$1" ]
}
KN_START=$KM_APPS/bin/mm-ipod
KN_ORIG=$KM_APPS/usr/bin/mm-ipod
KN_TREIBER=$KM_APPS/lib/ipod-drvr-iap2.so
# Werksstand P0231D (crc32 laenge)
KN_ORIG_CK="e0135437 40269"
KN_TREIBER_CK="5cd6589e 731311"
KN_MH_CK="b03bd1c0 428575"
# Paket, von bauen_nativ.py eingetragen
KN_LIB_CK="aae77805 10364"
KN_START_CK="65b918b1 1096"
