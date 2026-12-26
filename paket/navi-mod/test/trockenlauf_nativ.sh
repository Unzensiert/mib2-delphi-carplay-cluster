#!/bin/sh
# Trockenlauf Startskript + Installation am PC. Aufruf: sh trockenlauf_nativ.sh   (SH=dash moeglich)
H=$(cd "$(dirname "$0")/.." && pwd); P=$(cd "$H/../.." && pwd); SH=${SH:-sh}; T=$(mktemp -d); F=0
ok() { echo "OK    $*"; }; nok() { echo "FEHLT $*"; F=$((F+1)); }; pr() { if eval "$2"; then ok "$1"; else nok "$1"; cat "$T/aus" 2>/dev/null; fi; }
A=$T/root/extbin/apps
auf() { rm -rf "$T/root" "$T/sd"; mkdir -p "$A/bin" "$A/usr/bin" "$A/lib" "$A/hmi/HMI" "$A/kombimod" "$T/sd/navi-mod" "$T/sd/titel-mod" "$T/tmp"
  cp "$P/work/ex2/bin_MediaHandler" "$A/bin/MediaHandler"; cp "$P/work/ex2/usr_bin_mm-ipod" "$A/usr/bin/mm-ipod"
  cp "$P/firmware-dump/p0231d/extbin/lib_ipod-drvr-iap2.so" "$A/lib/ipod-drvr-iap2.so"; cp "$P/firmware-dump/p0231d/extbin/hmi_HMI_runHMI.sh" "$A/hmi/HMI/runHMI.sh"
  echo kombimod > "$A/kombimod/.kombimod"; cp -r "$H/dateien" "$H"/*.sh "$T/sd/navi-mod/"; cp "$P/paket/titel-mod/gemeinsam.sh" "$T/sd/titel-mod/"
  (cd "$A" && find . -type f | sort | xargs md5sum) > "$T/werk"; }
export KN_TEST_LADEN; mkdir -p "$T/shim"
# Auf dem Radio nicht vorhanden (work/STDB-dir.txt, STDF-names.txt): Nutzung soll auffallen
for x in rmdir cksum md5sum sha1sum install realpath mktemp; do printf '#!/bin/sh\necho "$0 gibt es auf dem Radio nicht" >&2\nexit 99\n' > "$T/shim/$x"; chmod +x "$T/shim/$x"; done
# Wie am Radio (25.12.2026): Unter /tmp (= /dev/shmem) gibt es keine Ordner, mkdir scheitert dort. "sh" steht nicht im Suchpfad.
SH=$(command -v "$SH"); MKD=$(command -v mkdir)
printf '#!%s\nfor a in "$@"; do case "$a" in "%s"/*) echo "mkdir: $a: Function not implemented" >&2; exit 1 ;; esac; done\nexec "%s" "$@"\n' /bin/sh "$T/tmp" "$MKD" > "$T/shim/mkdir"
printf '#!/bin/sh\necho "sh: not found" >&2\nexit 127\n' > "$T/shim/sh"; chmod +x "$T/shim/mkdir" "$T/shim/sh"
lauf() { PATH="$T/shim:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SH" "$T/sd/navi-mod/$1" $2 > "$T/aus" 2>&1; }
gleich() { (cd "$A" && find . -type f | sort | xargs md5sum) | cmp -s - "$T/werk"; }
for s in "$H"/*.sh "$H/dateien/mm-ipod"; do $SH -n "$s" && ok "Syntax ${s##*/}" || nok "Syntax $s"; grep -q "$(printf '\r')" "$s" && nok "CR in $s"; done
auf; lauf install-nativ.sh; pr "install rc 0" "[ $? = 0 ]"; pr "aus nach install" "[ ! -e $A/kombinav/an ] && [ ! -e $A/kombinav/probe ] && [ -f $A/bin/mm-ipod ]"
lauf install-nativ.sh an; pr "an ohne Probestart verweigert" "[ $? = 1 ] && [ ! -e $A/kombinav/an ]"
lauf install-nativ.sh probe; pr "Probestart vorgemerkt" "[ $? = 0 ] && [ -f $A/kombinav/probe ]"
mv "$A/kombinav/probe" "$A/kombinav/probiert"; cp "$A/kombinav/probiert" "$T/pb"; echo "00000000 1" > "$A/kombinav/probiert"; lauf install-nativ.sh an; pr "an nach Probestart mit anderer Bibliothek verweigert" "[ $? = 1 ] && [ ! -e $A/kombinav/an ]"
cp "$T/pb" "$A/kombinav/probiert"; printf x >> "$A/kombinav/libkombinav.so"; lauf install-nativ.sh an; pr "an bei veraenderter installierter Bibliothek verweigert" "[ $? = 1 ]"
cp "$T/sd/navi-mod/dateien/libkombinav.so" "$A/kombinav/libkombinav.so"; lauf install-nativ.sh an; pr "an nach Probestart" "[ $? = 0 ] && [ -f $A/kombinav/an ]"
lauf uninstall-nativ.sh; pr "uninstall rc 0" "[ $? = 0 ]"; pr "danach byteweise Werksstand" gleich
for f in bin/MediaHandler usr/bin/mm-ipod lib/ipod-drvr-iap2.so hmi/HMI/runHMI.sh; do auf; printf x >> "$A/$f"; (cd "$A" && find . -type f | sort | xargs md5sum) > "$T/werk"; lauf install-nativ.sh probe; r=$?; pr "verweigert bei geaendertem $f" "[ $r = 1 ] && gleich"; done
auf; printf x >> "$T/sd/navi-mod/dateien/libkombinav.so"; lauf install-nativ.sh; r=$?; pr "beschaedigte Bibliothek verweigert" "[ $r = 1 ] && gleich"
auf; printf x >> "$T/sd/navi-mod/dateien/mm-ipod"; lauf install-nativ.sh; r=$?; pr "beschaedigtes Startskript verweigert" "[ $r = 1 ] && gleich"
auf; rm "$A/kombimod/.kombimod"; lauf install-nativ.sh; r=$?; pr "ohne Titel-Mod verweigert" "[ $r = 1 ] && [ ! -e $A/bin/mm-ipod ]"
auf; echo fremd > "$A/bin/mm-ipod"; lauf install-nativ.sh; r=$?; pr "fremdes mm-ipod bleibt (install)" "[ $r = 1 ] && grep -q fremd $A/bin/mm-ipod"; lauf uninstall-nativ.sh; pr "fremdes mm-ipod bleibt (uninstall)" "grep -q fremd $A/bin/mm-ipod"
auf; KN_TEST_LADEN="ldd:FATAL" lauf install-nativ.sh probe; pr "Ladetest scheitert: nichts eingebaut" "gleich"
auf; lauf install-nativ.sh probe; echo x > "$A/kombinav/fremd"; lauf uninstall-nativ.sh; r=$?; pr "fremde Datei im Ordner bleibt, Startskript weg" "[ $r = 1 ] && [ -f $A/kombinav/fremd ] && [ ! -e $A/bin/mm-ipod ]"
auf; lauf install-nativ.sh probe; lauf install-nativ.sh; pr "erneute Installation schaltet aus" "[ ! -e $A/kombinav/an ] && [ ! -e $A/kombinav/probe ] && [ ! -e $A/kombinav/probiert ]"
auf; mkdir "$A/kombinav"; lauf install-nativ.sh; pr "leerer Restordner stoert Installation nicht" "[ $? = 0 ]"
auf; mkdir "$A/kombinav"; lauf uninstall-nativ.sh; pr "leerer Restordner wird entfernt" "[ $? = 0 ] && gleich"
auf; (cd "$T/sd/navi-mod" && TMPDIR="$T/tmp" KM_ROOT="$T/root" $SH install-nativ.sh probe && TMPDIR="$T/tmp" KM_ROOT="$T/root" $SH uninstall-nativ.sh) > "$T/aus" 2>&1; pr "Aufruf ohne Pfad" "[ $? = 0 ] && gleich"
auf; echo wichtig > "$A/kombinav"; lauf install-nativ.sh; r=$?; lauf uninstall-nativ.sh; pr "normale Datei namens kombinav bleibt" "[ $r = 1 ] && grep -q wichtig $A/kombinav"
auf; cp "$T/sd/titel-mod/gemeinsam.sh" "$T/gem"; sed 's/^  if ! ( set -C.*then$/  if ! mkdir "$KM_SPERRE" 2>\/dev\/null; then/' "$T/gem" > "$T/sd/titel-mod/gemeinsam.sh"; grep -q 'if ! mkdir "$KM_SPERRE"' "$T/sd/titel-mod/gemeinsam.sh" || nok "alte Sperre nicht nachgestellt"; lauf install-nativ.sh; r=$?; pr "alte Sperre per mkdir faellt durch" "[ $r = 1 ] && grep -q 'anderes kombimod-Skript' $T/aus && gleich"
auf; : > "$T/tmp/kombimod.sperre"; lauf install-nativ.sh; r=$?; lauf uninstall-nativ.sh; r2=$?; pr "Sperre haelt install und uninstall auf" "[ $r$r2 = 11 ] && gleich && [ -f $T/tmp/kombimod.sperre ]"; rm -f "$T/tmp/kombimod.sperre"
auf; lauf install-nativ.sh; pr "Sperre danach frei" "[ $? = 0 ] && [ ! -e $T/tmp/kombimod.sperre ]"
if [ -d "$H/test/alt" ]; then   # aeltere eigene Bibliotheken, nicht im oeffentlichen Repository
# Umstieg vom Stand im Auto (83cb47a7) auf den neuen: ohne Rueckbau verlangt "an" einen neuen Probestart
auf; lauf install-nativ.sh; cp "$H/test/alt/libkombinav-83cb47a7.so" "$A/kombinav/libkombinav.so"; echo "83cb47a7 8464" > "$A/kombinav/probiert"; lauf install-nativ.sh an; pr "an mit Probestart der alten Bibliothek verweigert" "[ $? = 1 ] && [ ! -e $A/kombinav/an ]"
lauf uninstall-nativ.sh; pr "alter Stand laesst sich zurueckbauen" "[ $? = 0 ] && gleich"
# Umstieg vom Stand im Auto (a80c4b9a, dauerhaft an) ohne Rueckbau: erst genau ein Probestart, dann an
auf; lauf install-nativ.sh; cp "$H/test/alt/libkombinav-a80c4b9a.so" "$A/kombinav/libkombinav.so"; echo "a80c4b9a 10144" > "$A/kombinav/probiert"; echo an > "$A/kombinav/an"
lauf install-nativ.sh probe; pr "neue Bibliothek ueber den Stand im Auto: ein Probestart, nicht mehr dauerhaft an" "[ $? = 0 ] && [ ! -e $A/kombinav/an ] && [ ! -e $A/kombinav/probiert ] && [ -f $A/kombinav/probe ] && cmp -s $A/kombinav/libkombinav.so $T/sd/navi-mod/dateien/libkombinav.so"
lauf install-nativ.sh an; pr "an vor dem Probestart verweigert" "[ $? = 1 ] && [ ! -e $A/kombinav/an ]"
mv "$A/kombinav/probe" "$A/kombinav/probiert"; mkdir -p "$T/root/dev/shmem"; : > "$T/root/dev/shmem/kombinav.abgelehnt"; lauf install-nativ.sh an; pr "vom iPhone abgelehnt: an verweigert" "[ $? = 1 ] && [ ! -e $A/kombinav/an ]"; rm -r "$T/root/dev"
lauf install-nativ.sh an; pr "an nach dem Probestart" "[ $? = 0 ] && [ -f $A/kombinav/an ]"; lauf uninstall-nativ.sh; pr "danach Rueckbau auf Werk" "[ $? = 0 ] && gleich"
else echo "UEBERSPRUNGEN: test/alt fehlt"; fi
# Startskript: Pfade auf Testordner umbiegen, Original durch Anzeige ersetzen
S=$T/start; mkdir -p "$S/e" "$S/shm" "$S/sdc1" "$S/sdc2"; printf '#!/bin/sh\necho "[$KOMBINAV][$T_PRELOAD]"; for a in "$@"; do echo "<$a>"; done\n' > "$S/orig"; chmod +x "$S/orig"
sed -e "s#^O=.*#O=$S/orig#; s#^D=.*#D=$S/e#; s#^R=.*#R=$S/shm#; s#/sdc#$S/sdc#g; s#LD_PRELOAD#T_PRELOAD#g" "$H/dateien/mm-ipod" > "$S/mm"
st() { rm -rf "$S/shm"/*; rm -f "$S"/sdc*/k*; rm -f "$S/e/probe" "$S/e/probiert"; echo > "$S/e/an"; echo > "$S/e/libkombinav.so"; }
g() { $SH "$S/mm" -diap2,config=/a,probe "b c" '*' > "$T/aus" 2>&1; }
arg() { [ "$(sed 1d "$T/aus" | tr '\n' ' ')" = "<-diap2,config=/a,probe> <b c> <*> " ]; }
an() { head -1 "$T/aus" | grep -q "^\[1\]\[.*libkombinav.so\]"; }; ab() { [ "$(head -1 "$T/aus")" = "[][]" ]; }
st; g; pr "Start 1 mit Mod, Argumente erhalten" "an && arg"; g; pr "Start 2 mit Mod" an; g; pr "Start 3 mit Mod" an; g; pr "Start 4 nach 3 Kurzlaeufen: Werk" "ab && arg"
rm "$S/shm/kombinav.neu"; g; pr "nach stabilem Lauf wieder mit Mod" an
st; rm "$S/e/an"; echo > "$S/e/probe"; g; pr "Probestart: genau einmal mit Mod" "an && arg && [ -f $S/e/probiert ] && [ ! -e $S/e/probe ]"; g; pr "danach Werk" "ab && arg"
st; rm "$S/e/an"; echo > "$S/e/probe"; sed "s#^  *mv .*#    false#" "$S/mm" > "$S/mm2"; $SH "$S/mm2" -diap2,config=/a,probe "b c" '*' > "$T/aus" 2>&1; pr "Probe nicht verbrauchbar (schreibgeschuetzt): Werk" "ab && arg"
st; rm "$S/e/an"; g; pr "Schalter aus: Werk" "ab && arg"; st; rm "$S/e/libkombinav.so"; g; pr "Bibliothek fehlt: Werk" "ab && arg"
st; rm "$S/e/an"; echo > "$S/e/probe"; echo xxx > "$S/shm/kombinav.neu"; g; pr "volle Strichliste verbraucht keine Probe" "ab && arg && [ -f $S/e/probe ]"
st; : > "$S/shm/kombinav.abgelehnt"; g; pr "iPhone lehnte ab: Werk" "ab && arg"; for d in 1 2; do st; : > "$S/sdc$d/kombimod-aus"; g; pr "Notschalter SD$d: Werk" "ab && arg"; done
st; rmdir "$S/shm"; g; pr "RAM-Ordner fehlt: Original startet trotzdem" "tail -4 $T/aus | grep -q 'b c'"; rm -rf "$S/e"; mkdir -p "$S/shm"; g; pr "alles entfernt: Werk" "ab && arg"
echo "Fehler: $F"; rm -rf "$T"; exit $F
