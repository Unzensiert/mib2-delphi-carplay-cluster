#!/bin/sh
# Trockenlauf der Geraeteskripte am PC (Git-Bash sh) gegen eine Kopie der Werksdateien.
# Update-Skript und navi-option.sh. Aufruf: sh trockenlauf_update.sh <Werkzeugordner> [normal|cp|mv|abbruch]
# Ohne Teil laufen alle vier gleichzeitig.
PAKET=$(cd "$(dirname "$0")/.." && pwd)
[ -d "$PAKET/test/alt-navi" ] || { echo "UEBERSPRUNGEN: test/alt-navi (Klassen des vorigen Stands) fehlt"; echo "Fehler: 0"; exit 0; }
WERK=$1
T=$(mktemp -d)
FEHLER=0
ok() { echo "OK    $*"; }
nok() { echo "FEHLT $*"; FEHLER=$((FEHLER + 1)); }

aufbauen() {
  rm -rf "$T/root" "$T/sd"
  mkdir -p "$T/root/extbin/apps/hmi/HMI/config" "$T/root/extbin/apps/hmi/HMI/jar" "$T/sd"
  cp "$WERK/hmi_HMI_runHMI.sh" "$T/root/extbin/apps/hmi/HMI/runHMI.sh"
  cp "$WERK/hmi_HMI_config_bundles.properties" "$T/root/extbin/apps/hmi/HMI/config/bundles.properties"
  for j in GEM.jar MIBTestDebug-H25.14.89-STD2Nav_EU.jar TestInterface-H25.14.89.jar; do
    echo platzhalter > "$T/root/extbin/apps/hmi/HMI/jar/$j"
  done
  cp -r "$PAKET/dateien" "$PAKET"/pruefsummen*.txt "$PAKET"/*.sh "$T/sd/"
}
# Unabhaengige Referenz (Python zlib), gleiches Format wie km_ck am Radio: "crc32hex laenge"
ck() { python -I -c 'import sys,zlib;b=open(sys.argv[1],"rb").read();sys.stdout.buffer.write(b"%08x %d\n"%(zlib.crc32(b)&0xffffffff,len(b)))' "$1" 2>/dev/null; }
# Das Radio hat kein cksum: im Trockenlauf ist cksum absichtlich kaputt, damit jede Nutzung auffaellt.
mkdir -p "$T/shim" "$T/tmp"
printf '#!/bin/sh\necho "cksum darf nicht benutzt werden" >&2\nexit 99\n' > "$T/shim/cksum"; chmod +x "$T/shim/cksum"
# Wie am Radio (25.12.2026): Unter /tmp (= /dev/shmem) gibt es keine Ordner, mkdir scheitert dort. "sh" steht nicht im Suchpfad.
SHP=$(command -v sh); MKD=$(command -v mkdir)
printf '#!%s\nfor a in "$@"; do case "$a" in "%s"/*) echo "mkdir: $a: Function not implemented" >&2; exit 1 ;; esac; done\nexec "%s" "$@"\n' /bin/sh "$T/tmp" "$MKD" > "$T/shim/mkdir"
printf '#!/bin/sh\necho "sh: not found" >&2\nexit 127\n' > "$T/shim/sh"; chmod +x "$T/shim/mkdir" "$T/shim/sh"
lauf() { PATH="$T/shim:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SHP" "$T/sd/$1" $2 $3 $4 > "$T/ausgabe" 2>&1; echo $?; }

TEIL=$2
if [ -z "$TEIL" ]; then
  for t in normal cp mv abbruch; do "$SHP" "$0" "$1" $t > "$T/$t.txt" 2>&1 & done; wait
  cat "$T/normal.txt" "$T/cp.txt" "$T/mv.txt" "$T/abbruch.txt" | grep -v '^Fehler: 0$'
  F=0; for t in normal cp mv abbruch; do [ "$(tail -n 1 "$T/$t.txt")" = "Fehler: 0" ] || F=$((F + 1)); done
  rm -rf "$T"; echo "Fehler: $F"; exit $F
fi
# --- Update vom vorigen veroeffentlichten Stand (32 Klassen). test/alt-navi = dessen Navi-Klassen, selbst gebaut ---
K="$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod"; DA="$T/root/extbin/apps/kombimod"
alt() { # alter Stand installiert, titel und anruf dauerhaft an, navi nach Probestart
  aufbauen; cp -r "$T/sd" "$T/sd-neu"; rm "$T/sd/dateien/kombimod/navi/"*.class; cp "$PAKET/test/alt-navi/"*.class "$T/sd/dateien/kombimod/navi/"; cp "$PAKET/pruefsummen-alt.txt" "$T/sd/pruefsummen.txt"
  sed -i 's/^KM_LISTE_CK=.*/KM_LISTE_CK="95a4155f 1344"/; s/^KM_ANZAHL=.*/KM_ANZAHL="32"/' "$T/sd/gemeinsam.sh"
  [ "$(lauf install.sh)" = 0 ] || nok "alter Stand nicht installierbar"
  rm -f "$DA"/*-probe; for m in titel anruf; do echo an > "$DA/$m-an"; echo ok > "$DA/$m-probe-ok"; done; echo ok > "$DA/navi-probe-ok"
  rm -rf "$T/sd"; mv "$T/sd-neu" "$T/sd"; cp -r "$T/root" "$T/vorher"; }
summe() { (cd "$1" && find . -type f ! -path './extbin/apps/kombimod/*' ! -path '*/kombimod/navi/*' | sort | xargs -d '\n' cat | gzip -c -n | wc -c; find . -type f ! -path './extbin/apps/kombimod/*' ! -path '*/kombimod/navi/*' -exec cksum {} + | sort); }
rest() { [ "$(summe "$T/root")" = "$(summe "$T/vorher")" ] && [ "$(cat "$DA/titel-an" "$DA/anruf-an" "$DA/titel-probe-ok" "$DA/anruf-probe-ok" | tr '\n' ' ')" = "an an ok ok " ]; }
navigleich() { for f in "$1"/*.class; do cmp -s "$f" "$K/navi/${f##*/}" || return 1; done; [ "$(ls "$K/navi" | wc -l)" = "$(ls "$1" | wc -l)" ]; }
weg() { rm -rf "$T/vorher"; }
case "$TEIL" in
normal)
alt; mkdir -p "$T/root/dev/shmem"; [ "$(lauf aktualisieren.sh)" = 0 ] && [ -e "$T/root/dev/shmem/kombimod-neustart" ] && rm -r "$T/root/dev" && grep -q "aktivieren.sh navi" "$T/ausgabe" && navigleich "$PAKET/dateien/kombimod/navi" && rest && [ -f "$DA/navi-probe" ] && [ ! -e "$DA/navi-probe-ok" ] && [ "$(cat "$DA/navi-option")" = 7 ] && grep -q "davon 18 zu tauschen" "$T/ausgabe" && ok "Update: nur navi getauscht, Titel und Anrufe unberuehrt und weiter an" || { nok "Update"; cat "$T/ausgabe"; }
mkdir -p "$T/root/dev/shmem"; echo probe > "$T/root/dev/shmem/kombimod-navi-lief"; [ "$(lauf aktivieren.sh navi)" = 1 ] && grep -q "NICHT neu starten" "$T/ausgabe" && [ ! -e "$DA/navi-an" ] && echo "Test: abgeschaltet" > "$DA/navi-aus-grund" && [ "$(lauf aktivieren.sh navi)" = 1 ] && grep -q "hat sich abgeschaltet: Test: abgeschaltet" "$T/ausgabe" && rm "$DA/navi-aus-grund" && rm -r "$T/root/dev" && ok "aktivieren zu frueh: warten statt Neustart; nach Abschaltung der Grund" || nok "aktivieren zu frueh"
[ "$(lauf install.sh navi)" = 0 ] && grep -q "bereits installiert" "$T/ausgabe" && rest && ok "nach dem Update erkennt install.sh den Stand" || { nok "install nach Update"; cat "$T/ausgabe"; }
mkdir -p "$T/root/dev/shmem"; [ "$(lauf aktualisieren.sh)" = 0 ] && [ ! -e "$T/root/dev/shmem/kombimod-neustart" ] && rm -r "$T/root/dev" && grep -q "davon 0 zu tauschen" "$T/ausgabe" && rest && ok "Update zweimal: nichts zu tauschen" || { nok "Update zweimal"; cat "$T/ausgabe"; }
[ "$(lauf navi-option.sh 4)" = 0 ] && [ "$(cat "$DA/navi-option")" = 4 ] && [ "$(lauf navi-option.sh)" = 0 ] && grep -q "Navi-Option: 4" "$T/ausgabe" && [ "$(lauf navi-option.sh 9)" = 1 ] && [ "$(cat "$DA/navi-option")" = 4 ] && ok "Option waehlen, anzeigen, Unsinn verweigern" || nok "navi-option"
[ "$(lauf aktualisieren.sh)" = 0 ] && [ "$(cat "$DA/navi-option")" = 4 ] && { rm -f "$DA/navi-option"; echo 4 > "$DA/navi-option"; cp "$PAKET/test/alt-navi/Route.class" "$K/navi/"; echo ok > "$DA/navi-probe-ok"; [ "$(lauf aktualisieren.sh)" = 0 ] && [ "$(cat "$DA/navi-option")" = 7 ]; } && { echo 6 > "$DA/navi-option"; cp "$PAKET/test/alt-navi/Route.class" "$K/navi/"; [ "$(lauf aktualisieren.sh)" = 0 ] && [ "$(cat "$DA/navi-option")" = 6 ] && : > "$DA/navi-option" && [ "$(lauf aktualisieren.sh)" = 0 ] && [ "$(cat "$DA/navi-option")" = 7 ] && [ "$(lauf navi-option.sh 4)" = 0 ]; } && ok "Update stellt nur Option 4 auf 7, andere Wahl und Zurueckschalten bleiben" || nok "Option nach Update"
mkdir -p "$T/root/dev/shmem"; [ "$(lauf navi-option.sh test)" = 1 ] && [ ! -e "$T/root/dev/shmem/kombimod-navi-test" ] && ok "Testbilder nur, wenn navi laeuft" || nok "test ohne navi"
: > "$T/root/dev/shmem/kombimod-navi-lief"; SM="$T/root/dev/shmem"; [ "$(lauf navi-option.sh test)" = 0 ] && [ -f "$SM/kombimod-navi-test" ] && [ ! -s "$SM/kombimod-navi-test" ] && [ "$(lauf navi-option.sh test-aus)" = 0 ] && [ ! -e "$SM/kombimod-navi-test" ] && ok "Testbilder an und aus" || nok "Testbilder"
: > "$SM/kombimod-neustart"; [ "$(lauf navi-option.sh schau)" = 1 ] && grep -q "erst nach einem Radio-Neustart" "$T/ausgabe" && ok "nach dem Update ohne Neustart: schau verweigert" || nok "schau ohne Neustart"; rm -f "$SM/kombimod-neustart"
[ "$(lauf navi-option.sh bild links 5)" = 0 ] && [ "$(cat "$SM/kombimod-navi-test")" = 2 ] && [ "$(cat "$SM/kombimod-navi-option")" = 5 ] && [ "$(cat "$DA/navi-option")" = 4 ] && [ "$(lauf navi-option.sh bild ziel)" = 0 ] && [ "$(cat "$SM/kombimod-navi-test")" = 6 ] && [ "$(lauf navi-option.sh bild quatsch)" = 1 ] && [ "$(lauf navi-option.sh bild links 8)" = 1 ] && [ "$(lauf navi-option.sh schau)" = 0 ] && [ "$(cat "$SM/kombimod-navi-test")" = s ] && [ "$(cat "$SM/kombimod-navi-option")" = 4 ] && [ "$(lauf navi-option.sh schau 81)" = 0 ] && [ "$(cat "$SM/kombimod-navi-test")" = s81 ] && [ "$(lauf navi-option.sh schau 82)" = 1 ] && [ "$(lauf navi-option.sh schau 0)" = 1 ] && [ "$(lauf navi-option.sh mithoeren)" = 0 ] && [ "$(cat "$SM/kombimod-navi-test")" = m ] && [ "$(lauf navi-option.sh test-aus)" = 0 ] && [ ! -e "$SM/kombimod-navi-option" ] && [ ! -e "$SM/kombimod-navi-test" ] && ok "einzelnes Bild mit Option ausloesen, danach alles weg" || { nok "bild"; cat "$T/ausgabe"; }
printf '     12       3       0\n' > "$T/root/dev/shmem/kombinav.pakete"; printf 'Zeile 1\nZeile 2\n' > "$T/root/dev/shmem/kombimod-navi.stand"; [ "$(lauf status.sh)" = 0 ] && grep -q "Navi-Option:        4" "$T/ausgabe" && grep -q "^  Zeile 2" "$T/ausgabe" && grep -q "Nachgeholt:       12 Pakete, hoechstens 3 je Weckruf, Grenze 0-mal" "$T/ausgabe" && ok "status zeigt Option und Navi-Protokoll" || { nok "status Navi"; cat "$T/ausgabe"; }
rm -rf "$T/root/dev"; [ "$(lauf uninstall.sh)" = 0 ] && [ ! -e "$DA" ] && [ ! -e "$K" ] && cmp -s "$WERK/hmi_HMI_config_bundles.properties" "$T/root/extbin/apps/hmi/HMI/config/bundles.properties" && ok "Rueckbau nach Update: Werksstand" || { nok "Rueckbau nach Update"; cat "$T/ausgabe"; }; weg
;;
cp|mv)
# Stoerungen
for z in Anzeige Option Route; do w=$TEIL; alt; mkdir -p "$T/kaputt"; W=$(command -v $w)
  printf '#!/bin/sh\nfor a in "$@"; do l=$a; done\ncase "$l" in *TestInterface-H25.14.89/kombimod/navi/%s.class*) [ -f "%s/an" ] && exit 1 ;; esac\nexec "%s" "$@"\n' $z "$T/kaputt" "$W" > "$T/shim/$w"; chmod +x "$T/shim/$w"; : > "$T/kaputt/an"
  R=$(lauf aktualisieren.sh); rm "$T/shim/$w"
  [ "$R" = 1 ] && navigleich "$PAKET/test/alt-navi" && rest && [ ! -e "$DA/navi-probe" ] && [ ! -e "$DA/navi-an" ] && [ ! -e "$T/tmp/kombimod.sperre" ] && grep -q "vollstaendig wiederhergestellt" "$T/ausgabe" && ok "Stoerung ($w bei $z): alter Stand zurueck, navi aus, Rest unberuehrt" || { nok "Stoerung $w $z rc=$R"; cat "$T/ausgabe"; ls "$K/navi"; }
  [ "$(lauf aktualisieren.sh)" = 0 ] && navigleich "$PAKET/dateien/kombimod/navi" && rest && ok "danach klappt das Update" || { nok "Update nach Stoerung"; cat "$T/ausgabe"; }; weg; rm -rf "$T/kaputt"; done
;;
abbruch)
alt; for f in Anzeige Bericht; do cp "$PAKET/dateien/kombimod/navi/$f.class" "$K/navi/"; done; rm -f "$DA/navi-probe-ok"; echo halb > "$K/navi/Route.class.neu"
[ "$(lauf aktualisieren.sh)" = 0 ] && navigleich "$PAKET/dateien/kombimod/navi" && rest && [ ! -e "$DA/navi-update-offen" ] && { echo 4 > "$DA/navi-option"; : > "$DA/navi-update-offen"; [ "$(lauf aktualisieren.sh)" = 0 ] && [ "$(cat "$DA/navi-option")" = 7 ] && [ ! -e "$DA/navi-update-offen" ]; } && ok "Strom mittendrin weg: zweiter Lauf stellt fertig, auch die Option" || { nok "Wiederanlauf"; cat "$T/ausgabe"; ls "$K/navi"; }; weg
alt; mkdir -p "$T/root/dev/shmem"; : > "$T/root/dev/shmem/kombimod-navi-lief"; [ "$(lauf aktualisieren.sh)" = 1 ] && grep -q 'Eine Minute warten' "$T/ausgabe" && [ -f "$DA/navi-probe-ok" ] && : > "$T/root/dev/shmem/kombimod-navi-ok" && [ "$(lauf aktualisieren.sh)" = 0 ] && ok "navi eben gestartet: erst warten, dann klappt es" || nok "Einschwingen"; weg
alt; printf x >> "$K/titel/Kern.class"; [ "$(lauf aktualisieren.sh)" = 1 ] && navigleich "$PAKET/test/alt-navi" && [ -f "$DA/navi-probe-ok" ] && ok "fremde Titel-Klasse: nichts angefasst" || nok "fremde Titel-Klasse"; weg
alt; printf x >> "$K/navi/Kern.class"; [ "$(lauf aktualisieren.sh)" = 1 ] && [ -f "$DA/navi-probe-ok" ] && ok "unbekannte Navi-Klasse: nichts angefasst" || nok "unbekannte Navi-Klasse"; weg
alt; printf x >> "$T/sd/dateien/kombimod/navi/Kern.class"; [ "$(lauf aktualisieren.sh)" = 1 ] && navigleich "$PAKET/test/alt-navi" && rest && [ -f "$DA/navi-probe-ok" ] && ok "beschaedigtes Paket: nichts angefasst" || nok "beschaedigtes Paket"; weg
alt; printf x >> "$T/sd/pruefsummen-alt.txt"; [ "$(lauf aktualisieren.sh)" = 1 ] && navigleich "$PAKET/test/alt-navi" && ok "veraenderte alte Liste: nichts angefasst" || nok "alte Liste"; weg
alt; echo x >> "$T/root/extbin/apps/hmi/HMI/runHMI.sh"; [ "$(lauf aktualisieren.sh)" = 1 ] && navigleich "$PAKET/test/alt-navi" && ok "runHMI.sh veraendert: nichts angefasst" || nok "runHMI Update"; weg
alt; [ "$(lauf install.sh navi)" = 1 ] && grep -q "aktualisieren.sh" "$T/ausgabe" && ok "alter Stand: install verweist aufs Update" || nok "Verweis aufs Update"; weg
aufbauen; [ "$(lauf aktualisieren.sh)" = 1 ] && [ ! -e "$DA" ] && ok "Update ohne Installation verweigert" || nok "Update ohne Installation"
;;
esac
[ -z "$(ls "$T/tmp")" ] && ok "keine Temp-Reste ($TEIL)" || nok "Temp-Reste: $(ls "$T/tmp")"
rm -rf "$T"
echo "Fehler: $FEHLER"
exit $FEHLER
