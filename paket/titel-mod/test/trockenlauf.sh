#!/bin/sh
# Trockenlauf der Geraeteskripte am PC (Git-Bash sh) gegen eine Kopie der Werksdateien.
# Aufruf: sh paket/titel-mod/test/trockenlauf.sh <Werkzeugordner mit hmi_HMI_runHMI.sh usw.>
PAKET=$(cd "$(dirname "$0")/.." && pwd)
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
lauf() { PATH="$T/shim:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SHP" "$T/sd/$1" $2 $3 > "$T/ausgabe" 2>&1; echo $?; }

for s in gemeinsam.sh install.sh aktivieren.sh uninstall.sh status.sh aktualisieren.sh navi-option.sh; do
  sh -n "$PAKET/$s" && ok "Syntax $s" || nok "Syntax $s"
done

# 1. Normale Installation
aufbauen
RH=$(ck "$T/root/extbin/apps/hmi/HMI/runHMI.sh")
BP=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
[ "$(lauf install.sh)" = 0 ] && ok "install rc 0" || { nok "install rc"; cat "$T/ausgabe"; }
[ "$(ck "$T/root/extbin/apps/hmi/HMI/runHMI.sh")" = "$RH" ] && ok "runHMI.sh unveraendert" || nok "runHMI.sh veraendert"
. "$PAKET/gemeinsam.sh"
[ "$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")" = "$KM_BP_NEU_CK" ] && ok "bundles.properties = erwartet" || nok "bundles.properties"
grep -q '^Bundle.Startup.Lateload = 61,62,75,70,71,57$' "$T/root/extbin/apps/hmi/HMI/config/bundles.properties" && ok "Lateload ,57" || nok "Lateload"
D=$(diff "$WERK/hmi_HMI_config_bundles.properties" "$T/root/extbin/apps/hmi/HMI/config/bundles.properties" | grep -c '^[<>]')
[ "$D" = 7 ] && ok "diff: Lateload ersetzt, letzte Zeile bekommt Zeilenende, 3 angehaengt ($D Diff-Zeilen)" || nok "diff $D"
[ -f "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod/Activator.class" ] && ok "Klassen da" || nok "Klassen"
[ -f "$T/root/extbin/apps/kombimod/titel-probe" ] && ok "Probestart vorgemerkt" || nok "Probe"
[ "$(ck "$T/sd/backup/bundles.properties.orig")" = "$BP" ] && ok "SD-Sicherung" || nok "SD-Sicherung"
[ "$(ck "$T/root/extbin/apps/kombimod/backup/bundles.properties.orig")" = "$BP" ] && ok "Geraete-Sicherung" || nok "Geraete-Sicherung"
ls "$T/root/extbin/apps/hmi/HMI/jar" | grep -q 'kombimod-' && nok "Reste im jar-Ordner" || ok "keine Temp-Reste"

# 2. Zweimal installieren -> verweigert, nichts veraendert
[ "$(lauf install.sh anruf)" = 0 ] && grep -q "bereits installiert" "$T/ausgabe" && [ -f "$T/root/extbin/apps/kombimod/anruf-probe" ] && [ -f "$T/root/extbin/apps/kombimod/titel-probe" ] && ok "zweites Modul (anruf): nur Probestart gesetzt" || { nok "zweites Modul"; cat "$T/ausgabe"; }
[ "$(lauf install.sh navi)" = 0 ] && grep -q "bereits installiert" "$T/ausgabe" && [ -f "$T/root/extbin/apps/kombimod/navi-probe" ] && [ "$(cat "$T/root/extbin/apps/kombimod/navi-option")" = 4 ] && [ -f "$T/root/extbin/apps/kombimod/titel-probe" ] && [ -f "$T/root/extbin/apps/kombimod/anruf-probe" ] && ok "drittes Modul (navi): nur Probestart gesetzt" || { nok "drittes Modul"; cat "$T/ausgabe"; }
printf 'x' >> "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod/Log.class"
[ "$(lauf install.sh)" = 1 ] && grep -q "andere kombimod-Version" "$T/ausgabe" && ok "andere installierte Version verweigert" || { nok "andere Version"; cat "$T/ausgabe"; }
cp "$T/sd/dateien/kombimod/Log.class" "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod/Log.class"
[ "$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")" = "$KM_BP_NEU_CK" ] && ok "bundles.properties weiter erwartet" || nok "bundles doppelt?"
# 2b. Abgebrochener Lauf (Rest .kombimod-neu) wird beim naechsten Install aufgeraeumt
cp -r "$T/root" "$T/root-sich"; lauf uninstall.sh >/dev/null
mkdir -p "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89.kombimod-neu/x"
[ "$(lauf install.sh)" = 0 ] && [ ! -e "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89.kombimod-neu" ] && ok "Rest eines Abbruchs aufgeraeumt" || { nok "Wiederanlauf"; cat "$T/ausgabe"; }
rm -rf "$T/root-sich"

# 3. Aktivieren ohne Probe-ok -> verweigert
[ "$(lauf aktivieren.sh titel)" = 1 ] && ok "aktivieren ohne Probe verweigert" || nok "aktivieren ohne Probe"
echo ok > "$T/root/extbin/apps/kombimod/titel-probe-ok"
[ "$(lauf aktivieren.sh titel)" = 0 ] && [ -f "$T/root/extbin/apps/kombimod/titel-an" ] && ok "aktivieren nach Probe" || nok "aktivieren"
[ "$(lauf aktivieren.sh titel aus)" = 0 ] && [ ! -f "$T/root/extbin/apps/kombimod/titel-an" ] && ok "ausschalten" || nok "ausschalten"
[ "$(lauf aktivieren.sh navi)" = 1 ] && [ ! -e "$T/root/extbin/apps/kombimod/navi-an" ] && ok "navi: aktivieren ohne Probe verweigert" || nok "navi aktivieren ohne Probe"
echo ok > "$T/root/extbin/apps/kombimod/navi-probe-ok"
echo probe > "$T/root/extbin/apps/kombimod/anruf-probe"
[ "$(lauf aktivieren.sh navi)" = 0 ] && [ -f "$T/root/extbin/apps/kombimod/navi-an" ] && ok "navi: aktivieren nach Probe" || nok "navi aktivieren"
[ "$(lauf status.sh)" = 0 ] && grep -q '^navi: .*an=an' "$T/ausgabe" && ok "status zeigt navi" || nok "status navi"
[ "$(lauf aktivieren.sh navi aus)" = 0 ] && [ ! -e "$T/root/extbin/apps/kombimod/navi-an" ] && [ ! -e "$T/root/extbin/apps/kombimod/navi-probe" ] && [ -f "$T/root/extbin/apps/kombimod/anruf-probe" ] && ok "navi: ausschalten, anruf unberuehrt" || nok "navi ausschalten"
[ "$(lauf status.sh)" = 0 ] && ok "status" || nok "status"

# 4. Rueckbau byteweise
[ "$(lauf uninstall.sh)" = 0 ] && ok "uninstall rc 0" || { nok "uninstall"; cat "$T/ausgabe"; }
cmp -s "$WERK/hmi_HMI_config_bundles.properties" "$T/root/extbin/apps/hmi/HMI/config/bundles.properties" && ok "bundles.properties byteweise Werk" || nok "Rueckbau bundles"
[ ! -e "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89" ] && ok "Klassen entfernt" || nok "Klassen bleiben"
[ ! -e "$T/root/extbin/apps/kombimod" ] && ok "Datenordner entfernt" || nok "Datenordner"
[ "$(ck "$T/root/extbin/apps/hmi/HMI/runHMI.sh")" = "$RH" ] && ok "runHMI.sh weiter Werk" || nok "runHMI"
[ "$(lauf uninstall.sh)" = 0 ] && ok "uninstall zweimal ok" || nok "uninstall zweimal"

# 5. Abbrueche ohne Aenderung
abbruch() {
  B1=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
  R=$(lauf install.sh)
  B2=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
  if [ "$R" = 1 ] && [ "$B1" = "$B2" ] && grep -q "ABBRUCH: $2" "$T/ausgabe" && [ ! -e "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod" ]; then
    ok "Abbruch ohne Aenderung: $1 ($(grep ABBRUCH "$T/ausgabe" | head -1))"
  else
    nok "Abbruch $1 rc=$R"; cat "$T/ausgabe"
  fi
}
aufbauen; echo "# fremd" >> "$T/root/extbin/apps/hmi/HMI/runHMI.sh"; abbruch "runHMI.sh geaendert" "runHMI.sh weicht"
aufbauen; sed -i 's/VERSION=H25.14.89/VERSION=H25.14.90/' "$T/root/extbin/apps/hmi/HMI/runHMI.sh"; abbruch "andere Version" "runHMI.sh: VERSION"
aufbauen; echo "x" >> "$T/root/extbin/apps/hmi/HMI/config/bundles.properties"; abbruch "bundles.properties geaendert" "bundles.properties weicht"
aufbauen; echo x > "$T/root/extbin/apps/hmi/HMI/jar/fremd.jar"; abbruch "fremder Mod im jar-Ordner" "Fremde Datei"
aufbauen; mkdir "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89"; abbruch "fremdes Klassenverzeichnis" ".*stammt nicht von kombimod"
aufbauen; mkdir -p "$T/root/extbin/apps/kombimod"; echo fremd > "$T/root/extbin/apps/kombimod/x"; abbruch "fremder Datenordner" ".*kombimod existiert und stammt nicht"
aufbauen; printf 'x' >> "$T/sd/dateien/kombimod/titel/Kern.class"; abbruch "Paketdatei beschaedigt" "Paketdatei beschaedigt"
aufbauen; rm "$T/sd/pruefsummen.txt"; abbruch "pruefsummen.txt fehlt" "pruefsummen.txt fehlt"
if [ -e "$T/root/extbin/apps/HMI/hmi" ] || { mkdir -p "$T/x/A"; [ -e "$T/x/a" ]; }; then
  echo "SKIP  zweiter HMI-Pfad (Dateisystem ohne Gross/Klein-Unterscheidung)"
else
  aufbauen; mkdir -p "$T/root/extbin/apps/HMI/hmi"; abbruch "zweiter HMI-Pfad" "Zweiter HMI-Pfad"
fi
aufbauen; rm "$T/root/extbin/apps/hmi/HMI/runHMI.sh"; abbruch "runHMI.sh fehlt" ".*runHMI.sh fehlt"
aufbauen; rm "$T/sd/dateien/kombimod/anruf/Kern.class"; sed -i '/anruf\/Kern.class/d' "$T/sd/pruefsummen.txt"; [ "$(lauf install.sh anruf)" = 1 ] && ok "anruf ohne Modul im Paket verweigert" || nok "anruf"
aufbauen; [ "$(lauf install.sh)" = 0 ] && [ ! -e "$T/root/extbin/apps/kombimod/navi-probe" ] && [ ! -e "$T/root/extbin/apps/kombimod/navi-an" ] && ok "navi ist ohne ausdruecklichen Aufruf aus" || nok "navi Standard"
aufbauen; rm "$T/sd/dateien/kombimod/navi/Kern.class"; [ "$(lauf install.sh navi)" = 1 ] && ok "navi ohne Modul im Paket verweigert" || nok "navi ohne Modul"
aufbauen; [ "$(lauf install.sh quatsch)" = 1 ] && ok "unbekanntes Modul verweigert" || nok "Modulname"
# Review 3: Manifest, Pfade, Sperre, Sicherung bei schon umgestelltem Stand
aufbauen; head -n 1 "$T/sd/pruefsummen.txt" > "$T/x1"; mv "$T/x1" "$T/sd/pruefsummen.txt"; abbruch "pruefsummen.txt abgeschnitten" "pruefsummen.txt passt nicht"
aufbauen; echo "00000000 1 ../../../runHMI.sh" >> "$T/sd/pruefsummen.txt"
NEUCK=$(ck "$T/sd/pruefsummen.txt"); sed -i "s/^KM_LISTE_CK=.*/KM_LISTE_CK=\"$NEUCK\"/" "$T/sd/gemeinsam.sh"
abbruch "Pfad mit .. in passender Liste" "unzulaessiger Pfad"
aufbauen; grep -v 'kombimod/Activator.class' "$T/sd/pruefsummen.txt" > "$T/x1"; echo "$(ck "$T/sd/dateien/kombimod/Log.class") kombimod/Log2.class" >> "$T/x1"; mv "$T/x1" "$T/sd/pruefsummen.txt"
NEUCK=$(ck "$T/sd/pruefsummen.txt"); sed -i "s/^KM_LISTE_CK=.*/KM_LISTE_CK=\"$NEUCK\"/" "$T/sd/gemeinsam.sh"
abbruch "Liste ohne Activator" ".*Activator.class fehlt"
aufbauen; : > "$T/tmp/kombimod.sperre"; abbruch "anderes Skript laeuft (Sperre)" "ein anderes kombimod-Skript"
[ -f "$T/tmp/kombimod.sperre" ] && ok "fremde Sperre bleibt stehen" || nok "fremde Sperre geloescht"; rm -r "$T/tmp/kombimod.sperre"
aufbauen; lauf install.sh > /dev/null; rm -rf "$T/root/extbin/apps/kombimod/backup" "$T/sd/backup"
B1=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
[ "$(lauf install.sh)" = 1 ] && grep -q "keine unversehrte Werkssicherung" "$T/ausgabe" && [ "$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")" = "$B1" ] && ok "Neuinstallation ohne Werkssicherung verweigert" || { nok "R3-9"; cat "$T/ausgabe"; }
aufbauen; lauf install.sh > /dev/null; rm -rf "$T/sd/backup"
[ "$(lauf install.sh anruf)" = 0 ] && [ "$(ck "$T/sd/backup/bundles.properties.orig")" = "$(ck "$WERK/hmi_HMI_config_bundles.properties")" ] && ok "fehlende SD-Sicherung beim zweiten Lauf ergaenzt" || { nok "SD-Sicherung ergaenzen"; cat "$T/ausgabe"; }
aufbauen; lauf install.sh > /dev/null; echo an > "$T/root/extbin/apps/kombimod/titel-an"; echo ok > "$T/root/extbin/apps/kombimod/titel-probe-ok"; echo 1 > "$T/root/extbin/apps/kombimod/titel-zeigt-busy"; echo 2 > "$T/root/extbin/apps/kombimod/titel-zeigt-fehl"
lauf install.sh > /dev/null; [ ! -e "$T/root/extbin/apps/kombimod/titel-an" ] && [ ! -e "$T/root/extbin/apps/kombimod/titel-probe-ok" ] && [ ! -e "$T/root/extbin/apps/kombimod/titel-zeigt-busy" ] && [ ! -e "$T/root/extbin/apps/kombimod/titel-zeigt-fehl" ] && [ -f "$T/root/extbin/apps/kombimod/titel-probe" ] && ok "Neuinstallation setzt an/probe-ok zurueck, nur Probestart" || nok "Zustand zuruecksetzen"
# Pruefsummen-Selbsttest: liefert gzip ein anderes Format, bricht alles ohne Aenderung ab
printf '#!/bin/sh\necho "method  crc     date  time  compressed  uncompressed  ratio uncompressed_name"\necho "defla 1234567 ??? ?? ??:?? 1 1 0.0%% x"\n' > "$T/shim/gzip-falsch"
aufbauen; mkdir -p "$T/shim2"; cp "$T/shim/cksum" "$T/shim/mkdir" "$T/shim/sh" "$T/shim2/"
printf '#!/bin/sh\ncase "$1" in -lv) echo kaputt ;; *) cat ;; esac\n' > "$T/shim2/gzip"; chmod +x "$T/shim2/gzip"
B1=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
R=$(PATH="$T/shim2:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SHP" "$T/sd/install.sh" > "$T/ausgabe" 2>&1; echo $?)
[ "$R" = 1 ] && grep -q "Selbsttest fehlgeschlagen" "$T/ausgabe" && [ "$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")" = "$B1" ] && [ ! -e "$T/root/extbin/apps/kombimod" ] && ok "falsches gzip-Format -> Selbsttest bricht ohne Aenderung ab" || { nok "Selbsttest"; cat "$T/ausgabe"; }
# Sperre ohne Ordner: Der alte Stand (mkdir) muss mit diesem Trockenlauf durchfallen, der neue bestehen
PATH="$T/shim:$PATH" mkdir "$T/tmp/x" 2>/dev/null; [ ! -e "$T/tmp/x" ] && ok "Nachbildung: mkdir im Temp-Ordner scheitert" || nok "mkdir-Nachbildung wirkt nicht"
aufbauen; sed -i 's/^  if ! ( set -C.*then$/  if ! mkdir "$KM_SPERRE" 2>\/dev\/null; then/' "$T/sd/gemeinsam.sh"; grep -q 'if ! mkdir "$KM_SPERRE"' "$T/sd/gemeinsam.sh" || nok "alte Sperre nicht nachgestellt"; abbruch "alte Sperre per mkdir faellt durch" "ein anderes kombimod-Skript"
aufbauen; [ "$(lauf install.sh)" = 0 ] && [ ! -e "$T/tmp/kombimod.sperre" ] && [ "$(lauf uninstall.sh)" = 0 ] && [ ! -e "$T/tmp/kombimod.sperre" ] && ok "Sperre wird nach install und uninstall freigegeben" || { nok "Sperre bleibt stehen"; cat "$T/ausgabe"; }
aufbauen; lauf install.sh >/dev/null; echo ok > "$T/root/extbin/apps/kombimod/titel-probe-ok"; : > "$T/tmp/kombimod.sperre"
[ "$(lauf uninstall.sh)" = 1 ] && [ "$(lauf aktivieren.sh titel)" = 1 ] && [ ! -e "$T/root/extbin/apps/kombimod/titel-an" ] && [ -f "$T/tmp/kombimod.sperre" ] && ok "uninstall und aktivieren achten auf die Sperre" || nok "Sperre uninstall/aktivieren"; rm -f "$T/tmp/kombimod.sperre"
# Kein weiterer Ordner unter /tmp oder /dev/shmem, kein Aufruf von "sh" ohne Pfad
grep -nE 'mkdir[^#]*(/tmp|/dev/shmem|KM_TMP|KM_SPERRE|KM_SHM)' "$PAKET"/*.sh "$PAKET"/../navi-mod/*.sh "$PAKET"/../navi-mod/dateien/mm-ipod | grep -q . && nok "mkdir im RAM-Ordner" || ok "kein Skript legt Ordner unter /tmp oder /dev/shmem an"
grep -nE '(^|[^/A-Za-z0-9_.-])sh [^ ]*(\.sh|/)' "$PAKET"/*.sh "$PAKET"/../navi-mod/*.sh | grep -q . && nok "Aufruf mit sh statt /bin/sh" || ok "alle Aufrufe mit /bin/sh"
# status.sh: Anzeige der Start-Anfrage
aufbauen; lauf install.sh >/dev/null; mkdir -p "$T/root/dev/shmem"; echo 2 > "$T/root/dev/shmem/kombinav.zustand"; echo "navi: Treiberzustand -1" > "$T/root/dev/shmem/kombimod.status"
zeigt() { printf '%s\n' "$1" > "$T/root/dev/shmem/kombinav.start"; lauf status.sh >/dev/null; grep -qF "Start-Anfrage:    $2" "$T/ausgabe" && ok "status: $2" || { nok "status '$1'"; cat "$T/ausgabe"; }; }
zeigt "1   0  1" "Verbindung zum iPhone noch nicht bereit  (Versuch 1)"; zeigt "2   0  1" "Senden laeuft gerade"; zeigt "3 260 40" "Senden fehlgeschlagen, Fehler 260 (iPhone hat nicht rechtzeitig geantwortet)  (Versuch 40)"
zeigt "3  12  2" "Senden fehlgeschlagen, Fehler 12 (kein"; zeigt "3  22  2" "Senden fehlgeschlagen, Fehler 22 (Nach"; zeigt "5   5  1" "Senden fehlgeschlagen, USB-Verbindung gestoert (Hinweis: Fehler 5)  (Versuch 1)"; zeigt "4   0  1" "gesendet, iPhone hat den Empfang bestaetigt  (Versuch 1)"
grep -q "iPhone hat angenommen" "$T/ausgabe" && grep -q "normal, wenn das iPhone abgesteckt" "$T/ausgabe" && ok "status: Treiberzustand und Hinweis zu -1" || nok "status Treiberzustand"
# Keine Temp-Reste
[ -z "$(ls "$T/tmp")" ] && ok "keine Temp-Reste in TMPDIR" || nok "Temp-Reste: $(ls "$T/tmp")"
# Kein Skript ruft cksum auf
grep -n 'cksum' "$PAKET"/*.sh | grep -v '^[^:]*:[0-9]*:[[:space:]]*#' | grep -q . && nok "cksum in Geraeteskripten" || ok "kein cksum-Aufruf in Geraeteskripten"

# 5b. Rueckbau bei fremdem Stand nur mit "erzwingen"
aufbauen; lauf install.sh > /dev/null
echo "x" >> "$T/root/extbin/apps/hmi/HMI/config/bundles.properties"
B1=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
[ "$(lauf uninstall.sh)" = 1 ] && [ "$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")" = "$B1" ] && ok "uninstall bei fremdem Stand bricht ab" || nok "uninstall fremd"
[ "$(lauf uninstall.sh erzwingen)" = 0 ] && cmp -s "$WERK/hmi_HMI_config_bundles.properties" "$T/root/extbin/apps/hmi/HMI/config/bundles.properties" && ok "uninstall erzwingen -> Werk" || nok "erzwingen"

# 6. Rueckbau ohne Sicherung -> keine Aenderung
aufbauen; lauf install.sh > /dev/null
rm -rf "$T/root/extbin/apps/kombimod/backup" "$T/sd/backup"
B1=$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")
[ "$(lauf uninstall.sh)" = 1 ] && [ "$(ck "$T/root/extbin/apps/hmi/HMI/config/bundles.properties")" = "$B1" ] && ok "uninstall ohne Sicherung bricht ab, aendert nichts" || nok "uninstall ohne Sicherung"

# Rueckbau des Titel-Mods schaltet den nativen Navi-Teil mit ab, fremdes mm-ipod bleibt
aufbauen; [ "$(lauf install.sh)" = 0 ] || nok "Vorbereitung install"; mkdir -p "$T/root/extbin/apps/bin" "$T/root/extbin/apps/kombinav"
cp "$PAKET/../navi-mod/dateien/mm-ipod" "$T/root/extbin/apps/bin/mm-ipod"; echo an > "$T/root/extbin/apps/kombinav/an"; echo x > "$T/root/extbin/apps/kombinav/libkombinav.so"; echo p > "$T/root/extbin/apps/kombinav/probe"; echo p > "$T/root/extbin/apps/kombinav/probiert"
[ "$(lauf status.sh)" = 0 ] && grep -q '^Navi nativ: *an probe probiert libkombinav.so Startskript$' "$T/ausgabe" && grep -q "Probestart noch nicht verbraucht" "$T/ausgabe" && ok "status zeigt nativen Teil" || { nok "status nativ"; cat "$T/ausgabe"; }
[ "$(lauf uninstall.sh)" = 0 ] && [ ! -e "$T/root/extbin/apps/bin/mm-ipod" ] && [ -z "$(ls "$T/root/extbin/apps/kombinav" | grep -v libkombinav.so)" ] && ok "uninstall schaltet nativen Navi-Teil ab" || { nok "uninstall mit nativem Teil"; cat "$T/ausgabe"; }
aufbauen; [ "$(lauf install.sh)" = 0 ] || nok "Vorbereitung install"; mkdir -p "$T/root/extbin/apps/bin"; echo fremd > "$T/root/extbin/apps/bin/mm-ipod"
lauf status.sh >/dev/null; grep -q "fremdes-bin/mm-ipod" "$T/ausgabe" && ok "status nennt fremdes mm-ipod" || nok "status fremd"
[ "$(lauf uninstall.sh)" = 0 ] && grep -q fremd "$T/root/extbin/apps/bin/mm-ipod" && grep -q "stammt nicht von kombinav und bleibt" "$T/ausgabe" && [ ! -e "$T/root/extbin/apps/kombimod" ] && ok "fremdes mm-ipod bleibt unberuehrt" || { nok "fremdes mm-ipod"; cat "$T/ausgabe"; }
# Abgebrochener Rueckbau: Marke noch da, Inhalt schon weg -> zweiter Lauf raeumt auf
aufbauen; lauf install.sh >/dev/null; rm -rf "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod" "$T/root/extbin/apps/kombimod/backup"
[ "$(lauf uninstall.sh)" = 0 ] && [ ! -e "$T/root/extbin/apps/kombimod" ] && [ ! -e "$T/root/extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89" ] && ok "abgebrochener Rueckbau laeuft beim zweiten Mal durch" || { nok "zweiter Rueckbau"; cat "$T/ausgabe"; }
rm -rf "$T"
echo "Fehler: $FEHLER"
exit $FEHLER
