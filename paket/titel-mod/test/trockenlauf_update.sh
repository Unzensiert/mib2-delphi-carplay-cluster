#!/bin/sh
# Trockenlauf von aktualisieren.sh am PC (Git-Bash sh oder mksh) gegen eine Kopie der Werksdateien.
# aktualisieren.sh fuehrt vom vorigen veroeffentlichten Stand (Option 7) auf diesen und tauscht dabei NUR
# kombimod/Waechter.class. Alle Zustaende der Module bleiben, es gibt keinen Probestart.
#
# Aufruf: sh trockenlauf_update.sh <Werkzeugordner> [Teil]
#   Werkzeugordner: mit hmi_HMI_runHMI.sh und hmi_HMI_config_bundles.properties
#   Teile: normal danach zustand heilen abbruch abbruch2 paket sicher cp cp2 mv mv2 doppelt rest pfad link
#   Ohne Teil laufen alle gleichzeitig. Ausgabe "OK    ..." oder "FEHLT ...", letzte Zeile "Fehler: N".
#
# Alter Stand: test/alt-stand/Waechter.class (c3e0cb70 6298), liegt nicht im Repository. Mehr braucht es nicht: Die uebrigen
# 38 Klassen sind in beiden Staenden gleich (dateien/), die alte Liste ist pruefsummen-alt.txt, und die alte
# gemeinsam.sh unterscheidet sich nur in der Zeile KM_LISTE_CK (dort stand die Summe der alten Liste).
# Mit KM_ALTSTAND=<Ordner eines vollstaendigen alten Pakets mit dateien/ und Skripten> wird stattdessen genau
# dieses Paket installiert und zusaetzlich mit seinen Skripten verglichen.
PAKET=$(cd "$(dirname "$0")/.." && pwd)
TEILE="normal danach zustand heilen abbruch abbruch2 paket sicher cp cp2 mv mv2 doppelt rest pfad link"
ALT=${KM_ALTSTAND:-$PAKET/test/alt-stand}
ALTVOLL=
if [ -f "$ALT/dateien/kombimod/Waechter.class" ] && [ -f "$ALT/install.sh" ] && [ -f "$ALT/pruefsummen.txt" ]; then
  ALTKL=$ALT/dateien/kombimod/Waechter.class; ALTVOLL=1
elif [ -f "$ALT/Waechter.class" ]; then
  ALTKL=$ALT/Waechter.class
else
  echo "UEBERSPRUNGEN: test/alt-stand/Waechter.class (alter Stand) fehlt"; echo "Fehler: 0"; exit 0
fi
WERK=$(cd "$1" 2>/dev/null && pwd)
[ -n "$1" ] && [ -f "$WERK/hmi_HMI_runHMI.sh" ] || { echo "FEHLT Werkzeugordner '$1' ohne hmi_HMI_runHMI.sh"; echo "Fehler: 1"; exit 1; }
T=$(mktemp -d)
FEHLER=0
ok() { echo "OK    $*"; }
nok() { echo "FEHLT $*"; FEHLER=$((FEHLER + 1)); }
SHP=$(command -v sh); case "$SHP" in /*) ;; *) SHP=$(pwd)/$SHP ;; esac

TEIL=$2
if [ -z "$TEIL" ]; then
  for t in $TEILE; do "$SHP" "$0" "$WERK" $t > "$T/$t.txt" 2>&1 & done; wait
  F=0
  for t in $TEILE; do
    grep -v '^Fehler: 0$' "$T/$t.txt"
    [ "$(tail -n 1 "$T/$t.txt")" = "Fehler: 0" ] || F=$((F + 1))
  done
  rm -rf "$T"; echo "Fehler: $F"; exit $F
fi
case " $TEILE " in *" $TEIL "*) ;; *) echo "FEHLT unbekannter Teil '$TEIL' (moeglich: $TEILE)"; rm -rf "$T"; echo "Fehler: 1"; exit 1 ;; esac

# --- Nachbau des Radios -------------------------------------------------------------------------------------------
HMI="$T/root/extbin/apps/hmi/HMI"
CL="$HMI/jar/TestInterface-H25.14.89"   # Klassenverzeichnis
DA="$T/root/extbin/apps/kombimod"        # Datenordner mit den Zustandsdateien
WK="$CL/kombimod/Waechter.class"         # die eine Klasse, die getauscht wird
SI="$DA/backup/Waechter.class.alt"       # Sicherung der alten Klasse, die aktualisieren.sh anlegt
SD="$T/sd"                               # Karte mit dem neuen Paket
RWK=./extbin/apps/hmi/HMI/jar/TestInterface-H25.14.89/kombimod/Waechter.class
RSI=./extbin/apps/kombimod/backup/Waechter.class.alt
ALTW="c3e0cb70 6298"                     # Waechter.class des alten Standes
ALTLISTE="7d64b346 1661"                 # pruefsummen.txt des alten Standes
# Unabhaengige Referenz (Python zlib), gleiches Format wie km_ck am Radio: "crc32hex laenge"
PY=$(command -v python || command -v python3)
ck() { "$PY" -I -c 'import sys,zlib;b=open(sys.argv[1],"rb").read();sys.stdout.buffer.write(b"%08x %d\n"%(zlib.crc32(b)&0xffffffff,len(b)))' "$1" 2>/dev/null; }
NEUW=$(ck "$PAKET/dateien/kombimod/Waechter.class")

werk() { # Radio im Werksstand
  rm -rf "$T/root"; mkdir -p "$HMI/config" "$HMI/jar"
  cp "$WERK/hmi_HMI_runHMI.sh" "$HMI/runHMI.sh"
  cp "$WERK/hmi_HMI_config_bundles.properties" "$HMI/config/bundles.properties"
  for j in GEM.jar MIBTestDebug-H25.14.89-STD2Nav_EU.jar TestInterface-H25.14.89.jar; do echo platzhalter > "$HMI/jar/$j"; done
}
sdneu() { rm -rf "$SD"; mkdir -p "$SD"; cp -r "$PAKET/dateien" "$PAKET"/pruefsummen*.txt "$PAKET"/*.sh "$SD/"; }
sdalt() { # Karte mit dem Paket, das im Auto installiert ist
  rm -rf "$T/sd-alt"; mkdir -p "$T/sd-alt"
  if [ -n "$ALTVOLL" ]; then
    cp -r "$ALT/dateien" "$ALT"/*.sh "$ALT"/pruefsummen*.txt "$T/sd-alt/"
  else
    cp -r "$PAKET/dateien" "$PAKET"/*.sh "$T/sd-alt/"; rm -f "$T/sd-alt/aktualisieren.sh"
    cp "$ALTKL" "$T/sd-alt/dateien/kombimod/Waechter.class"
    cp "$PAKET/pruefsummen-alt.txt" "$T/sd-alt/pruefsummen.txt"
    sed "s/^KM_LISTE_CK=.*/KM_LISTE_CK=\"$ALTLISTE\"/" "$PAKET/gemeinsam.sh" > "$T/sd-alt/gemeinsam.sh"
  fi
}

# Wie am Radio: Unter /tmp (= /dev/shmem) gibt es keine Ordner, "sh" steht nicht im Suchpfad. Programme, die am
# Radio fehlen oder die die Skripte nicht benutzen sollen, sind absichtlich kaputt und hinterlassen eine Zeile in
# verboten.log. Erlaubt bleiben gzip, cp, mv, rm, mkdir, sync, cat. mount darf im Trockenlauf nie laufen.
mkdir -p "$T/shim" "$T/tmp"
CPP=$(command -v cp); MVP=$(command -v mv); RMP=$(command -v rm); MKD=$(command -v mkdir); HEADP=$(command -v head)
VERBOTEN="awk grep egrep fgrep sed cksum find tr wc head tail cut sort uniq expr basename dirname printf ls chmod touch ln dd od tee xargs cmp diff mount umount"
for w in $VERBOTEN; do
  printf '#!/bin/sh\necho "%s: fehlt am Radio oder ist dort nicht erlaubt" >&2\necho "%s $*" >> "%s"\nexit 99\n' $w $w "$T/verboten.log" > "$T/shim/$w"
done
printf '#!/bin/sh\nfor a in "$@"; do case "$a" in "%s"/*) echo "mkdir: $a: Function not implemented" >&2; exit 1 ;; esac; done\nexec "%s" "$@"\n' "$T/tmp" "$MKD" > "$T/shim/mkdir"
printf '#!/bin/sh\necho "sh: not found" >&2\nexit 127\n' > "$T/shim/sh"
chmod +x "$T/shim"/*
lauf() { PATH="$T/shim:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SHP" "$SD/$1" $2 $3 > "$T/ausgabe" 2>&1; echo $?; }
laufalt() { PATH="$T/shim:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SHP" "$T/sd-alt/$1" $2 $3 > "$T/ausgabe" 2>&1; echo $?; }
zeig() { cat "$T/ausgabe"; }

# Stoerung: cp bzw. mv verhaelt sich nur bei einem Ziel nach dem Muster falsch und nur, solange $T/stoer existiert
stoer() { # Programm Zielmuster Schalenbefehle
  { echo '#!/bin/sh'; echo 'for a in "$@"; do l=$a; done'
    echo "case \"\$l\" in $2) if [ -f \"$T/stoer\" ]; then $3; fi ;; esac"
    echo "exec \"$(command -v $1)\" \"\$@\""; } > "$T/shim/$1"
  chmod +x "$T/shim/$1"; : > "$T/stoer"
}
stoer_aus() { rm -f "$T/shim/cp" "$T/shim/mv" "$T/shim/gzip" "$T/stoer"; }

# Abbild eines Ordners: jede Datei mit Pruefsumme und Laenge, dazu alle Ordner und Links mit Namen
bild() { (cd "$1" && { find . -type f -exec cksum {} +; find . ! -type f; } | LC_ALL=C sort); }
merken() { bild "$T/root" > "$T/vorher.txt"; bild "$SD" > "$T/sd-vorher.txt"; : > "$T/marke"; }
# Namen aller Dateien und Ordner, die seit merken anders, neu oder weg sind (in einer Zeile)
geaendert() {
  bild "$T/root" > "$T/nachher.txt"
  cat "$T/vorher.txt" "$T/nachher.txt" | LC_ALL=C sort | uniq -u | sed 's/^[0-9][0-9]* [0-9][0-9]* //' | LC_ALL=C sort -u | tr '\n' ' '
}
# Namen aller Dateien, die seit merken geschrieben wurden, auch mit gleichem Inhalt
geschrieben() { (cd "$T/root" && find . -type f -newer "$T/marke" | LC_ALL=C sort | tr '\n' ' '); }
sdgleich() { bild "$SD" > "$T/sd-nachher.txt"; cmp -s "$T/sd-vorher.txt" "$T/sd-nachher.txt"; }
sauber() { [ ! -e "$T/tmp/kombimod.sperre" ] && [ -z "$(ls -A "$T/tmp")" ]; }
# Gar nichts geaendert und nichts auch nur angefasst, weder am Radio noch auf der Karte
unberuehrt() { [ -z "$(geaendert)" ] && [ -z "$(find "$T/root" -newer "$T/marke")" ] && sdgleich; }
NUR="$RWK $RSI "
# Genau die eine Klasse getauscht und ihre Sicherung angelegt; sonst ist nichts anders und nichts neu geschrieben
getauscht() {
  [ "$(geaendert)" = "$NUR" ] && [ "$(geschrieben)" = "$NUR" ] && sdgleich && [ "$(ck "$WK")" = "$NEUW" ] &&
    cmp -s "$WK" "$PAKET/dateien/kombimod/Waechter.class" && [ "$(ck "$SI")" = "$ALTW" ] && cmp -s "$SI" "$ALTKL" && [ ! -e "$WK.neu" ] && sauber
}
# Die alte Klasse liegt vollstaendig da; hoechstens ihre Sicherung ist dazugekommen
altda() {
  g=$(geaendert)
  { [ -z "$g" ] || [ "$g" = "$RSI " ]; } && sdgleich && [ "$(ck "$WK")" = "$ALTW" ] && cmp -s "$WK" "$ALTKL" && [ ! -e "$WK.neu" ] && sauber
}
# Nach einem Fehlversuch: nur noch die Klasse aendert sich, die Sicherung liegt schon richtig da
nachgeholt() { [ "$(geaendert)" = "$RWK " ] && [ "$(geschrieben)" = "$RWK " ] && [ "$(ck "$WK")" = "$NEUW" ] && [ "$(ck "$SI")" = "$ALTW" ] && [ ! -e "$WK.neu" ] && sauber; }
# Zustand wie im Auto: alle drei Module dauerhaft an, Navi-Option 7
wie_auto() {
  rm -f "$DA"/*-probe
  for m in titel anruf navi; do echo an > "$DA/$m-an"; echo ok > "$DA/$m-probe-ok"; done
  echo 7 > "$DA/navi-option"
}
# Einmal je Teil: Werksstand, altes Paket installieren, Zustand wie im Auto
basis() {
  werk; bild "$T/root" > "$T/werk.txt"; sdalt; sdneu
  [ "$(laufalt install.sh)" = 0 ] || { nok "alter Stand nicht installierbar"; zeig; }
  [ "$(ck "$WK")" = "$ALTW" ] || nok "installierter alter Waechter ist nicht $ALTW"
  wie_auto
  rm -rf "$T/basis"; cp -r "$T/root" "$T/basis"
}
frisch() { stoer_aus; rm -rf "$T/root"; cp -r "$T/basis" "$T/root"; rm -rf "$T/tmp"; mkdir "$T/tmp"; merken; }
# Erwarteter Abbruch, bevor irgendetwas geschrieben wurde
abbr() { # Name, Text in der Ausgabe
  R=$(lauf aktualisieren.sh)
  if [ "$R" = 1 ] && grep -q "ABBRUCH: $2" "$T/ausgabe" && grep -q "nichts (weiter) veraendert" "$T/ausgabe" && unberuehrt && sauber; then
    ok "Abbruch ohne jede Aenderung: $1"
  else nok "Abbruch $1 rc=$R geaendert=$(geaendert) Reste=$(ls -A "$T/tmp")"; zeig; fi
}
# Neue Liste umschreiben und gemeinsam.sh dazu passend machen (ein anderes, in sich stimmiges Paket)
liste_passend() {
  sed "s/^KM_LISTE_CK=.*/KM_LISTE_CK=\"$(ck "$SD/pruefsummen.txt")\"/; s/^KM_ANZAHL=.*/KM_ANZAHL=\"$1\"/" "$SD/gemeinsam.sh" > "$T/g.neu" && mv "$T/g.neu" "$SD/gemeinsam.sh"
}
link() { # Ziel Name: echter Link, sonst unter Windows ein Link nach Cygwin-Art; gelingt beides nicht: 1
  ln -s "$1" "$2" 2>/dev/null; [ -h "$2" ] && return 0
  rm -rf "$2"; MSYS=winsymlinks:sys ln -s "$1" "$2" 2>/dev/null; [ -h "$2" ]
}

basis
case "$TEIL" in
normal)
  [ "$(ck "$ALTKL")" = "$ALTW" ] && [ -n "$NEUW" ] && [ "$NEUW" != "$ALTW" ] && ok "alter Waechter ist der des Autos ($ALTW), der neue ein anderer ($NEUW)" || nok "Waechter alt/neu: $(ck "$ALTKL") / $NEUW"
  [ "$(ck "$PAKET/pruefsummen-alt.txt")" = "$ALTLISTE" ] && ok "pruefsummen-alt.txt ist die Liste des Autos ($ALTLISTE)" || nok "pruefsummen-alt.txt: $(ck "$PAKET/pruefsummen-alt.txt")"
  D=$(diff "$PAKET/pruefsummen-alt.txt" "$PAKET/pruefsummen.txt" | grep '^[<>]')
  [ "$(echo "$D" | grep -c .)" = 2 ] && [ "$(echo "$D" | grep -c ' kombimod/Waechter.class$')" = 2 ] && [ "$(grep -c . "$PAKET/pruefsummen.txt")" = 39 ] &&
    ok "alte und neue Liste (39 Klassen) unterscheiden sich nur in der Zeile kombimod/Waechter.class" || nok "Listen: $D"
  grep -q "^$ALTW kombimod/Waechter.class\$" "$PAKET/pruefsummen-alt.txt" && grep -q "^$NEUW kombimod/Waechter.class\$" "$PAKET/pruefsummen.txt" && ok "beide Listen nennen den jeweiligen Waechter" || nok "Waechter-Zeilen der Listen"
  if [ -n "$ALTVOLL" ]; then
    A=; for f in $(cd "$PAKET/dateien" && find . -type f); do [ "$f" = ./kombimod/Waechter.class ] || cmp -s "$PAKET/dateien/$f" "$ALT/dateien/$f" || A="$A $f"; done
    [ -z "$A" ] && [ "$(cd "$ALT/dateien" && find . -type f | grep -c .)" = 39 ] && ok "vollstaendiges altes Paket: alle 38 uebrigen Klassen byte-gleich" || nok "Klassen anders als im alten Paket:$A"
    cmp -s "$ALT/pruefsummen.txt" "$PAKET/pruefsummen-alt.txt" && ok "vollstaendiges altes Paket: seine Liste ist pruefsummen-alt.txt" || nok "pruefsummen-alt.txt ist nicht die Liste des alten Pakets"
    sed "s/^KM_LISTE_CK=.*/KM_LISTE_CK=\"$ALTLISTE\"/" "$PAKET/gemeinsam.sh" | cmp -s - "$ALT/gemeinsam.sh" && ok "vollstaendiges altes Paket: gemeinsam.sh unterscheidet sich nur in der Zeile KM_LISTE_CK" || nok "gemeinsam.sh weicht vom alten Paket in mehr als KM_LISTE_CK ab"
    A=; for s in navi-option.sh status.sh uninstall.sh; do cmp -s "$ALT/$s" "$PAKET/$s" || A="$A $s"; done
    [ -z "$A" ] && ok "vollstaendiges altes Paket: navi-option.sh, status.sh, uninstall.sh byte-gleich" || nok "nicht mehr byte-gleich mit dem alten Paket:$A"
  fi
  "$SHP" -n "$PAKET/aktualisieren.sh" && ok "Syntax aktualisieren.sh" || nok "Syntax aktualisieren.sh"
  # Radio laeuft, titel eingeschwungen, navi eben erst gestartet (das alte Update-Skript wartete dann; dieses braucht das nicht)
  frisch; mkdir -p "$T/root/dev/shmem"; SM="$T/root/dev/shmem"
  echo an > "$SM/kombimod-titel-lief"; echo ok > "$SM/kombimod-titel-ok"; echo an > "$SM/kombimod-navi-lief"; echo "titel: gestartet" > "$SM/kombimod.status"; echo 1422774000000 > "$DA/navi-busy"; merken
  R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && grep -q "39 Dateien, davon 1 zu tauschen" "$T/ausgabe" && grep -q "FERTIG. Waechter.class getauscht" "$T/ausgabe" && getauscht &&
    ok "Update: genau eine Datei getauscht (Waechter.class), Sicherung der alten angelegt, sonst nichts anders und nichts neu geschrieben" || { nok "Update rc=$R geaendert=$(geaendert) geschrieben=$(geschrieben)"; zeig; }
  [ "$(cat "$DA/titel-an" "$DA/anruf-an" "$DA/navi-an" "$DA/titel-probe-ok" "$DA/anruf-probe-ok" "$DA/navi-probe-ok" "$DA/navi-option" | tr '\n' ' ')" = "an an an ok ok ok 7 " ] &&
    ok "Zustand aller drei Module unveraendert: an, probe-ok, navi-option" || nok "Zustandsdateien: $(ls "$DA")"
  [ -z "$(ls "$DA" | grep -e '-probe$')" ] && [ ! -e "$SM/kombimod-neustart" ] && [ "$(LC_ALL=C ls "$SM" | tr '\n' ' ')" = "kombimod-navi-lief kombimod-titel-lief kombimod-titel-ok kombimod.status " ] && [ -f "$DA/navi-busy" ] &&
    ok "kein Probestart vorgemerkt, keine Neustart-Marke, /dev/shmem und Startmarken unberuehrt" || nok "Probestart oder Marke: $(ls "$DA") / $(ls "$SM")"
  grep -q "Kein Probestart und kein aktivieren" "$T/ausgabe" && ! grep -q -e ABBRUCH -e FEHLER -e WARNUNG -e ACHTUNG -e "not found" "$T/ausgabe" && ok "Schlussmeldung: kein Probestart noetig, keine Warnung" || { nok "Schlussmeldung"; zeig; }
  merken; R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && grep -q "davon 0 zu tauschen" "$T/ausgabe" && grep -q "nichts zu tun" "$T/ausgabe" && unberuehrt && sauber &&
    ok "zweiter Lauf: nichts zu tauschen, nichts angefasst" || { nok "zweiter Lauf rc=$R geaendert=$(geaendert)"; zeig; }
  R=$(lauf status.sh)
  [ "$R" = 0 ] && grep -q '^Klassen:            installiert$' "$T/ausgabe" && grep -q '^titel: an=an probe-ok=ok$' "$T/ausgabe" && grep -q '^anruf: an=an probe-ok=ok$' "$T/ausgabe" && grep -q '^navi: an=an probe-ok=ok busy=1422774000000$' "$T/ausgabe" && grep -q '^Navi-Option:        7$' "$T/ausgabe" && unberuehrt &&
    ok "status.sh nach dem Update: laeuft, zeigt alle Module an, aendert nichts" || { nok "status nach Update rc=$R"; zeig; }
  ;;
danach)
  frisch; [ "$(lauf aktualisieren.sh)" = 0 ] && getauscht || { nok "Update (Vorbereitung)"; zeig; }
  # aktivieren.sh (neue Schlussmeldung) schreibt nur die eine Schalterdatei
  merken; R=$(lauf aktivieren.sh titel)
  [ "$R" = 0 ] && grep -q "titel dauerhaft an .*SD-Karte mit leerer Datei kombimod-aus" "$T/ausgabe" && ! grep -q "Fehlstarts" "$T/ausgabe" && [ -z "$(geaendert)" ] && [ "$(geschrieben)" = "./extbin/apps/kombimod/titel-an " ] && sauber &&
    ok "aktivieren.sh nach dem Update: neue Schlussmeldung nennt den Notschalter, nichts sonst geaendert" || { nok "aktivieren nach Update rc=$R geaendert=$(geaendert)"; zeig; }
  # install.sh <modul> erkennt den neuen Stand: Klassen und andere Module bleiben, nur dieses Modul geht in die Probe
  merken; R=$(lauf install.sh navi)
  [ "$R" = 0 ] && grep -q "Klassen dieser Version sind bereits installiert" "$T/ausgabe" &&
    [ "$(geaendert)" = "./extbin/apps/kombimod/navi-an ./extbin/apps/kombimod/navi-probe ./extbin/apps/kombimod/navi-probe-ok " ] && [ -f "$DA/navi-probe" ] && [ "$(cat "$DA/navi-option")" = 7 ] && [ "$(ck "$WK")" = "$NEUW" ] && sauber &&
    ok "nach dem Update erkennt install.sh den Stand (install.sh navi: nur navi geht in die Probe, Klassen und andere Module bleiben)" || { nok "install nach Update rc=$R geaendert=$(geaendert)"; zeig; }
  R=$(lauf status.sh); [ "$R" = 0 ] && grep -q '^navi: probe=probe$' "$T/ausgabe" && grep -q '^titel: an=an probe-ok=ok$' "$T/ausgabe" && ok "status.sh danach" || { nok "status danach rc=$R"; zeig; }
  if [ -n "$ALTVOLL" ]; then # Versehen: die Skripte der alten Karte gegen den neuen Stand
    merken; R=$(laufalt install.sh); [ "$R" = 1 ] && grep -q "andere kombimod-Version" "$T/ausgabe" && [ -z "$(geaendert)" ] && ok "altes install.sh gegen den neuen Stand: Abbruch ohne Aenderung" || { nok "altes install.sh rc=$R geaendert=$(geaendert)"; zeig; }
    R=$(laufalt aktualisieren.sh); [ "$R" = 1 ] && [ -z "$(geaendert)" ] && ok "altes aktualisieren.sh gegen den neuen Stand: Abbruch ohne Aenderung" || { nok "altes aktualisieren.sh rc=$R geaendert=$(geaendert)"; zeig; }
  fi
  R=$(lauf uninstall.sh); bild "$T/root" > "$T/nachher.txt"
  [ "$R" = 0 ] && cmp -s "$T/werk.txt" "$T/nachher.txt" && cmp -s "$WERK/hmi_HMI_config_bundles.properties" "$HMI/config/bundles.properties" && cmp -s "$WERK/hmi_HMI_runHMI.sh" "$HMI/runHMI.sh" && [ ! -e "$DA" ] && [ ! -e "$CL" ] && sauber &&
    ok "Rueckbau mit uninstall.sh nach dem Update: Werksstand (Dateien und Ordner genau wie vor der Installation)" || { nok "Rueckbau nach Update rc=$R"; zeig; diff "$T/werk.txt" "$T/nachher.txt"; }
  ;;
zustand)
  # titel an mit liegengebliebenen Marken und Zaehlern, anruf aus anderem Grund abgeschaltet (bleibt aus), navi in der Probe mit eigener Option
  frisch
  echo 1422774000000 > "$DA/titel-busy"; echo 2 > "$DA/titel-fehlstarts"; echo 1422774000000 > "$DA/titel-zeigt-busy"; echo 1 > "$DA/titel-zeigt-fehl"
  rm -f "$DA/anruf-an" "$DA/anruf-probe-ok"; echo "Modul hat sich selbst abgeschaltet" > "$DA/anruf-aus-grund"; echo 3 > "$DA/anruf-fehlstarts"
  rm -f "$DA/navi-an" "$DA/navi-probe-ok"; echo probe > "$DA/navi-probe"; echo 4 > "$DA/navi-option"
  merken; R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && getauscht && [ ! -e "$DA/anruf-an" ] && [ ! -e "$DA/anruf-probe-ok" ] && [ -f "$DA/anruf-aus-grund" ] && [ -f "$DA/navi-probe" ] && [ ! -e "$DA/navi-probe-ok" ] && [ ! -e "$DA/navi-an" ] && [ "$(cat "$DA/navi-option")" = 4 ] && [ "$(cat "$DA/titel-fehlstarts")" = 2 ] &&
    ok "Module in verschiedenen Zustaenden (an mit Marken, abgeschaltet, in der Probe, eigene Option): jede Zustandsdatei bleibt, wie sie ist" || { nok "Zustaende rc=$R geaendert=$(geaendert) geschrieben=$(geschrieben)"; zeig; }
  grep -qi "anruf.*abgeschaltet" "$T/ausgabe" && ok "Update nennt das abgeschaltete Modul anruf" ||
    echo "HINWEIS anruf ist abgeschaltet (anruf-aus-grund) und bleibt es; aktualisieren.sh sagt dazu nichts und meldet: $(grep 'Kein Probestart' "$T/ausgabe")"
  merken; R=$(lauf status.sh)
  [ "$R" = 0 ] && grep -q '^titel: an=an probe-ok=ok busy=1422774000000 fehlstarts=2 zeigt-busy=1422774000000 zeigt-fehl=1$' "$T/ausgabe" && grep -q '^anruf: fehlstarts=3 aus-grund=Modul hat sich selbst abgeschaltet$' "$T/ausgabe" &&
    grep -q '^navi: probe=probe$' "$T/ausgabe" && grep -q '^Navi-Option:        4$' "$T/ausgabe" && unberuehrt &&
    ok "status.sh zeigt danach Marken, Zaehler, Grund und Option" || { nok "status Zustaende rc=$R"; zeig; }
  # Das abgeschaltete Modul wieder einschalten: aktivieren allein reicht nicht, install.sh <modul> merkt einen Probestart vor
  R=$(lauf aktivieren.sh anruf); [ "$R" = 1 ] && grep -q "Kein erfolgreicher Probestart von anruf" "$T/ausgabe" && [ -z "$(geaendert)" ] && ok "abgeschaltetes Modul: aktivieren.sh allein reicht nicht (probe-ok fehlt), aendert nichts" || { nok "aktivieren bei abgeschaltetem Modul rc=$R geaendert=$(geaendert)"; zeig; }
  R=$(lauf install.sh anruf)
  [ "$R" = 0 ] && [ "$(geaendert)" = "./extbin/apps/kombimod/anruf-aus-grund ./extbin/apps/kombimod/anruf-fehlstarts ./extbin/apps/kombimod/anruf-probe " ] && [ -f "$DA/anruf-probe" ] &&
    ok "abgeschaltetes Modul wieder einschalten: install.sh anruf loescht Grund und Zaehler, merkt einen Probestart vor, alles andere bleibt" || { nok "install bei abgeschaltetem Modul rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
heilen)
  # Der alte Zaehler hat titel und navi abgeschaltet (der Fehler, den das Update behebt): Sie laufen danach wieder dauerhaft
  frisch
  rm -f "$DA/titel-an" "$DA/titel-probe-ok"; echo "3 Starts in Folge nicht eingeschwungen" > "$DA/titel-aus-grund"; echo 3 > "$DA/titel-fehlstarts"
  rm -f "$DA/navi-an" "$DA/navi-probe-ok"; echo "3 Abstuerze in Folge beim Anzeigen" > "$DA/navi-aus-grund"; echo 3 > "$DA/navi-zeigt-fehl"; echo 1422774000000 > "$DA/navi-zeigt-busy"
  merken; R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && [ "$(ck "$WK")" = "$NEUW" ] && [ "$(ck "$SI")" = "$ALTW" ] && sdgleich && sauber &&
    [ "$(cat "$DA/titel-an")" = an ] && [ "$(cat "$DA/titel-probe-ok")" = ok ] && [ ! -e "$DA/titel-aus-grund" ] && [ ! -e "$DA/titel-fehlstarts" ] &&
    [ "$(cat "$DA/navi-an")" = an ] && [ "$(cat "$DA/navi-probe-ok")" = ok ] && [ ! -e "$DA/navi-aus-grund" ] && [ ! -e "$DA/navi-zeigt-fehl" ] && [ ! -e "$DA/navi-zeigt-busy" ] &&
    [ "$(cat "$DA/anruf-an")" = an ] && [ "$(cat "$DA/navi-option")" = 7 ] && [ ! -e "$DA/titel-probe" ] && [ ! -e "$DA/navi-probe" ] &&
    grep -q "titel war durch den alten Zaehler abgeschaltet" "$T/ausgabe" && grep -q "navi war durch den alten Zaehler abgeschaltet" "$T/ausgabe" &&
    grep -q "Kein Probestart und kein aktivieren noetig" "$T/ausgabe" && ! grep -q "ACHTUNG" "$T/ausgabe" &&
    ok "vom alten Zaehler abgeschaltete Module sind nach dem Update wieder dauerhaft an, ohne Probestart" || { nok "heilen rc=$R geaendert=$(geaendert)"; zeig; }
  merken; R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && unberuehrt && sauber && ok "zweiter Lauf danach aendert nichts" || { nok "heilen zweimal rc=$R geaendert=$(geaendert)"; zeig; }
  # Neuer Waechter ist schon drauf, ein Modul traegt noch den alten Grund: auch dann wieder einschalten
  rm -f "$DA/anruf-an" "$DA/anruf-probe-ok"; echo "4 Starts in Folge nicht eingeschwungen" > "$DA/anruf-aus-grund"
  merken; R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && [ "$(cat "$DA/anruf-an")" = an ] && [ "$(cat "$DA/anruf-probe-ok")" = ok ] && [ ! -e "$DA/anruf-aus-grund" ] && [ "$(ck "$WK")" = "$NEUW" ] && sdgleich && sauber &&
    ok "auch ohne Tausch: alter Zaehler-Grund wird geheilt" || { nok "heilen ohne Tausch rc=$R geaendert=$(geaendert)"; zeig; }
  # Aehnlich aussehende, aber andere Gruende bleiben unangetastet
  frisch
  rm -f "$DA/titel-an" "$DA/titel-probe-ok"; echo "HMI-Neustart vor dem Einschwingen" > "$DA/titel-aus-grund"
  rm -f "$DA/navi-an" "$DA/navi-probe-ok"; echo "zu viele Fehler (20)" > "$DA/navi-aus-grund"
  merken; R=$(lauf aktualisieren.sh)
  [ "$R" = 0 ] && getauscht && [ ! -e "$DA/titel-an" ] && [ -f "$DA/titel-aus-grund" ] && [ ! -e "$DA/navi-an" ] && [ -f "$DA/navi-aus-grund" ] &&
    grep -q "ACHTUNG: titel ist abgeschaltet" "$T/ausgabe" && grep -q "ACHTUNG: navi ist abgeschaltet" "$T/ausgabe" && ! grep -q "Kein Probestart und kein aktivieren noetig" "$T/ausgabe" &&
    ok "andere Abschaltgruende bleiben, das Update nennt sie" || { nok "andere Gruende rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
abbruch)
  frisch; echo "# fremd" >> "$HMI/runHMI.sh"; merken; abbr "runHMI.sh veraendert" "runHMI.sh ist nicht der Werksstand"
  frisch; echo x >> "$HMI/config/bundles.properties"; merken; abbr "bundles.properties veraendert" "bundles.properties ist nicht der kombimod-Stand"
  frisch; cp "$WERK/hmi_HMI_config_bundles.properties" "$HMI/config/bundles.properties"; merken; abbr "bundles.properties ist Werksstand (Bundle 57 fehlt)" "bundles.properties ist nicht der kombimod-Stand"
  frisch; rm -f "$CL/.kombimod"; merken; abbr "Marke im Klassenverzeichnis fehlt" "kombimod ist nicht installiert"
  frisch; rm -f "$DA/.kombimod"; merken; abbr "Marke im Datenordner fehlt" "kombimod ist nicht installiert"
  stoer_aus; werk; merken; abbr "nicht installiert (Radio im Werksstand)" "bundles.properties ist nicht der kombimod-Stand"; [ ! -e "$DA" ] && [ ! -e "$CL" ] || nok "Werksstand: Ordner angelegt"
  frisch; printf x >> "$SD/pruefsummen.txt"; merken; abbr "pruefsummen.txt veraendert" ".*pruefsummen.txt passt nicht zum Paket"; sdneu
  frisch; rm "$SD/pruefsummen.txt"; merken; abbr "pruefsummen.txt fehlt" ".*pruefsummen.txt nicht lesbar"; sdneu
  frisch; printf x >> "$SD/pruefsummen-alt.txt"; merken; abbr "pruefsummen-alt.txt veraendert" ".*pruefsummen-alt.txt passt nicht zum Paket"; sdneu
  frisch; rm "$SD/pruefsummen-alt.txt"; merken; abbr "pruefsummen-alt.txt fehlt" ".*pruefsummen-alt.txt nicht lesbar"; sdneu
  frisch; cp "$T/sd-alt/pruefsummen.txt" "$SD/pruefsummen.txt"; merken; abbr "alte Liste als neue untergeschoben" ".*pruefsummen.txt passt nicht zum Paket"; sdneu
  frisch; cp "$SD/pruefsummen.txt" "$SD/pruefsummen-alt.txt"; merken; abbr "neue Liste als alte untergeschoben" ".*pruefsummen-alt.txt passt nicht zum Paket"; sdneu
  frisch; : > "$T/tmp/kombimod.sperre"; R=$(lauf aktualisieren.sh)
  [ "$R" = 1 ] && grep -q "ein anderes kombimod-Skript" "$T/ausgabe" && unberuehrt && [ -f "$T/tmp/kombimod.sperre" ] && [ "$(ls -A "$T/tmp")" = kombimod.sperre ] && ok "Abbruch ohne jede Aenderung: Sperre (anderes Skript laeuft), die fremde Sperre bleibt stehen" || { nok "Sperre rc=$R"; zeig; }
  rm -f "$T/tmp/kombimod.sperre"
  # gzip liefert ein anderes Format: Selbsttest bricht ab
  frisch; G=$(command -v gzip); printf '#!/bin/sh\ncase "$1" in -lv) echo kaputt ;; *) exec "%s" "$@" ;; esac\n' "$G" > "$T/shim/gzip"; chmod +x "$T/shim/gzip"
  abbr "falsches gzip-Format (Selbsttest)" "Pruefsummen-Selbsttest fehlgeschlagen"; rm -f "$T/shim/gzip"
  # Versehen: install.sh des neuen Pakets statt aktualisieren.sh (geaenderte Fehlermeldung)
  frisch; R=$(lauf install.sh); [ "$R" = 1 ] && grep -q "andere kombimod-Version ist installiert (kombimod/Waechter.class). Vom vorigen veroeffentlichten Stand aus: /bin/sh .*aktualisieren.sh" "$T/ausgabe" && unberuehrt && sauber && ok "neues install.sh gegen den Stand im Auto: verweist aufs Update, aendert nichts" || { nok "install statt Update rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
abbruch2)
  # Die Pruefung laeuft ueber alle 39 Dateien, bevor etwas geschrieben wird
  frisch; printf x >> "$WK"; merken; abbr "unbekannte Waechter.class installiert" "Unbekannte Version installiert: kombimod/Waechter.class"
  frisch; rm "$WK"; merken; abbr "installierte Waechter.class fehlt" "Unbekannte Version installiert: kombimod/Waechter.class"
  frisch; printf x >> "$SD/dateien/kombimod/Waechter.class"; merken; abbr "Waechter.class im Paket beschaedigt" "Paketdatei beschaedigt: kombimod/Waechter.class"; sdneu
  frisch; rm "$SD/dateien/kombimod/Waechter.class"; merken; abbr "Waechter.class fehlt im Paket" "Paketdatei beschaedigt: kombimod/Waechter.class"; sdneu
  frisch; printf x >> "$CL/kombimod/titel/Text.class"; merken; abbr "unbekannte Klasse installiert (letzte der Liste, titel/Text.class)" "Unbekannte Version installiert: kombimod/titel/Text.class"
  frisch; rm "$CL/kombimod/anruf/Kern.class"; merken; abbr "installierte Klasse fehlt (anruf/Kern.class)" "Unbekannte Version installiert: kombimod/anruf/Kern.class"
  frisch; printf x >> "$SD/dateien/kombimod/navi/Kern.class"; merken; abbr "beschaedigte Paketdatei (navi/Kern.class)" "Paketdatei beschaedigt: kombimod/navi/Kern.class"; sdneu
  ;;
paket)
  # Das Skript ist nur fuer genau diesen Schritt da: ein anderes, in sich stimmiges Paket wird abgelehnt
  frisch; printf x >> "$SD/dateien/kombimod/Log.class"; sed "s|^.* kombimod/Log.class\$|$(ck "$SD/dateien/kombimod/Log.class") kombimod/Log.class|" "$PAKET/pruefsummen.txt" > "$SD/pruefsummen.txt"; liste_passend 39
  merken; abbr "Paket mit einer weiteren geaenderten Klasse" "kombimod/Log.class waere anders als bisher"; sdneu
  frisch; cp "$SD/dateien/kombimod/Log.class" "$SD/dateien/kombimod/Neu.class"; { echo "$(ck "$SD/dateien/kombimod/Neu.class") kombimod/Neu.class"; cat "$PAKET/pruefsummen.txt"; } > "$SD/pruefsummen.txt"; liste_passend 40
  merken; abbr "Paket mit einer zusaetzlichen Klasse" "kombimod/Neu.class gibt es im bisherigen Stand nicht"; sdneu
  frisch; grep -v ' kombimod/titel/Text.class$' "$PAKET/pruefsummen.txt" > "$SD/pruefsummen.txt"; liste_passend 38
  merken; abbr "Paket, dem eine Klasse fehlt" "Paket unvollstaendig"; sdneu
  frisch; cp "$T/sd-alt/pruefsummen.txt" "$SD/pruefsummen.txt"; cp "$ALTKL" "$SD/dateien/kombimod/Waechter.class"; liste_passend 39
  merken; abbr "Paket ohne neuen Waechter" "Paket enthaelt keinen neuen Waechter"; sdneu
  frisch; echo "00000000 1 kombimod/../../../runHMI.class" >> "$SD/pruefsummen.txt"; liste_passend 40
  merken; abbr "Liste mit einem Pfad nach draussen" "unzulaessiger Pfad"; sdneu
  ;;
sicher)
  # Schon das Sichern der alten Klasse scheitert (halbe Datei und Fehler): Abbruch, die Klasse wurde nicht angefasst
  frisch; stoer cp '*/kombimod/backup/Waechter.class.alt' "\"$HEADP\" -c 3000 \"\$1\" > \"\$l\"; echo 'cp: Stoerung' >&2; exit 1"
  R=$(lauf aktualisieren.sh); stoer_aus
  [ "$R" = 1 ] && grep -q "ABBRUCH: Sicherung der alten Klasse fehlgeschlagen" "$T/ausgabe" && [ -z "$(geaendert)" ] && [ ! -e "$SI" ] && [ "$(ck "$WK")" = "$ALTW" ] && [ -z "$(geschrieben)" ] && sdgleich && sauber &&
    ok "Stoerung (cp beim Sichern): Abbruch, keine halbe Sicherung bleibt, Klasse nicht angefasst" || { nok "Stoerung beim Sichern rc=$R geaendert=$(geaendert)"; zeig; }
  merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && getauscht && ok "danach klappt das Update (zweiter Lauf)" || { nok "Update nach Stoerung beim Sichern rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
cp)
  # cp der neuen Klasse bricht mittendrin ab: halbe Zwischendatei und Fehler
  frisch; stoer cp '*/TestInterface-H25.14.89/kombimod/Waechter.class.neu' "\"$HEADP\" -c 3000 \"\$1\" > \"\$l\"; echo 'cp: Stoerung' >&2; exit 1"
  R=$(lauf aktualisieren.sh); stoer_aus
  [ "$R" = 1 ] && grep -q "alte Klasse liegt vollstaendig da" "$T/ausgabe" && altda && [ "$(ck "$SI")" = "$ALTW" ] && ok "Stoerung (cp bricht mittendrin ab): alte Klasse liegt vollstaendig da, keine halbe Datei bleibt, sonst nichts geaendert" || { nok "Stoerung cp rc=$R geaendert=$(geaendert)"; zeig; }
  merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && nachgeholt && ok "danach klappt das Update (zweiter Lauf tauscht nur noch die Klasse)" || { nok "Update nach Stoerung cp rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
cp2)
  # cp schreibt nur die halbe Klasse und meldet Erfolg: Die Pruefsumme der Zwischendatei faengt das ab
  frisch; stoer cp '*/TestInterface-H25.14.89/kombimod/Waechter.class.neu' "\"$HEADP\" -c 3000 \"\$1\" > \"\$l\"; exit 0"
  R=$(lauf aktualisieren.sh); stoer_aus
  [ "$R" = 1 ] && grep -q "alte Klasse liegt vollstaendig da" "$T/ausgabe" && altda && ok "Stoerung (cp schreibt die halbe Klasse, meldet Erfolg): erkannt, alte Klasse liegt vollstaendig da" || { nok "Stoerung cp halb rc=$R geaendert=$(geaendert)"; zeig; }
  merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && nachgeholt && ok "danach klappt das Update (zweiter Lauf)" || { nok "Update nach Stoerung cp halb rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
mv)
  frisch; stoer mv '*/TestInterface-H25.14.89/kombimod/Waechter.class' 'echo "mv: Stoerung" >&2; exit 1'
  R=$(lauf aktualisieren.sh); stoer_aus
  [ "$R" = 1 ] && grep -q "alte Klasse liegt vollstaendig da" "$T/ausgabe" && altda && ok "Stoerung (mv scheitert): alte Klasse liegt vollstaendig da, Zwischendatei weg, sonst nichts geaendert" || { nok "Stoerung mv rc=$R geaendert=$(geaendert)"; zeig; }
  merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && nachgeholt && ok "danach klappt das Update (zweiter Lauf)" || { nok "Update nach Stoerung mv rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
mv2)
  # mv meldet Erfolg, aber am Ziel liegt Muell (einmal): Das Skript holt die alte Klasse aus seiner Sicherung zurueck
  frisch; stoer mv '*/TestInterface-H25.14.89/kombimod/Waechter.class' "\"$MVP\" \"\$@\"; echo kaputt > \"\$l\"; \"$RMP\" -f \"$T/stoer\"; exit 0"
  R=$(lauf aktualisieren.sh); stoer_aus
  [ "$R" = 1 ] && grep -q "alte Klasse liegt vollstaendig da" "$T/ausgabe" && altda && ok "Stoerung (nach mv liegt Muell am Ziel): alte Klasse aus der Sicherung zurueckgeholt" || { nok "Stoerung mv Muell rc=$R geaendert=$(geaendert)"; zeig; }
  merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && nachgeholt && ok "danach klappt das Update (zweiter Lauf)" || { nok "Update nach Stoerung mv Muell rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
doppelt)
  # Doppelte Stoerung: Muell am Ziel UND das Zurueckholen scheitert genauso. Dann liegt keine gueltige Klasse da
  # (kein Modul startet, das Radio selbst ist nicht betroffen). Die Sicherung muss unversehrt bleiben.
  frisch; stoer mv '*/TestInterface-H25.14.89/kombimod/Waechter.class' "\"$MVP\" \"\$@\"; echo kaputt > \"\$l\"; exit 0"
  R=$(lauf aktualisieren.sh); stoer_aus
  [ "$R" = 1 ] && grep -q "NICHT wiederherstellen" "$T/ausgabe" && grep -q "kombimod-aus" "$T/ausgabe" && [ "$(ck "$SI")" = "$ALTW" ] && [ ! -e "$WK.neu" ] && sauber && [ "$(geaendert)" = "$NUR" ] &&
    ok "doppelte Stoerung: deutlich gemeldet, Sicherung der alten Klasse unversehrt, Sperre frei, sonst nichts geaendert" || { nok "doppelte Stoerung rc=$R geaendert=$(geaendert)"; zeig; }
  M=; grep -q "cp .*backup/Waechter.class.alt" "$T/ausgabe" && M=1
  merken; R=$(lauf aktualisieren.sh)
  if [ "$R" = 0 ] && nachgeholt; then ok "danach: zweiter Lauf repariert von selbst"
  elif [ "$R" = 1 ] && unberuehrt && sauber; then
    [ -n "$M" ] && ok "doppelte Stoerung: die Meldung nennt den Handgriff (cp der Sicherung); bis dahin bricht ein zweiter Lauf ohne Aenderung ab" ||
      echo "HINWEIS zweiter Lauf nach doppelter Stoerung bricht ab ($(grep ABBRUCH "$T/ausgabe" | head -n 1)); die Meldung riet nur 'Skript erneut starten'. Von Hand: cp backup/Waechter.class.alt ueber Waechter.class"
    cp "$SI" "$WK"; merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && nachgeholt &&
      ok "nach doppelter Stoerung: Sicherung von Hand zurueckkopiert, dann klappt das Update" || { nok "Update nach doppelter Stoerung rc=$R"; zeig; }
  else nok "zweiter Lauf nach doppelter Stoerung rc=$R geaendert=$(geaendert)"; zeig; fi
  ;;
rest)
  # Abbruch (Strom weg) mitten im ersten Lauf: halbe Zwischendatei und halbe Sicherung bleiben liegen
  frisch; echo halb > "$WK.neu"; echo halb > "$SI"; merken
  R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && [ "$(geaendert)" = "$RWK $RWK.neu $RSI " ] && [ "$(geschrieben)" = "$NUR" ] && [ "$(ck "$WK")" = "$NEUW" ] && [ "$(ck "$SI")" = "$ALTW" ] && [ ! -e "$WK.neu" ] && sauber &&
    ok "liegengebliebene Waechter.class.neu und halbe Sicherung von einem Abbruch: zweiter Lauf stellt fertig" || { nok "Reste eines Abbruchs rc=$R geaendert=$(geaendert)"; zeig; }
  # Strom weg zwischen mv und Ende: neue Klasse liegt schon da, Sicherung auch
  merken; R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && grep -q "nichts zu tun" "$T/ausgabe" && unberuehrt && sauber && ok "Abbruch nach dem Tausch: naechster Lauf findet den neuen Stand, nichts zu tun" || { nok "Lauf nach fertigem Tausch rc=$R"; zeig; }
  # Zwischendatei schon vollstaendig, Ordner backup fehlt ganz
  frisch; rm -rf "$DA/backup"; cp "$PAKET/dateien/kombimod/Waechter.class" "$WK.neu"; merken
  R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && [ "$(ck "$WK")" = "$NEUW" ] && [ "$(ck "$SI")" = "$ALTW" ] && [ ! -e "$WK.neu" ] && [ "$(geaendert)" = "$RWK $RWK.neu ./extbin/apps/kombimod/backup $RSI " ] && sauber &&
    ok "fertige Zwischendatei, Ordner backup fehlt: Lauf legt die Sicherung an und stellt fertig" || { nok "fertige Zwischendatei rc=$R geaendert=$(geaendert)"; zeig; }
  # Der Name der Sicherung ist durch einen Ordner belegt: Abbruch vor dem Tausch
  frisch; mkdir "$SI"; merken
  R=$(lauf aktualisieren.sh); [ "$R" = 1 ] && grep -q "ABBRUCH: Sicherung der alten Klasse fehlgeschlagen" "$T/ausgabe" && [ "$(ck "$WK")" = "$ALTW" ] && [ ! -e "$WK.neu" ] && sauber &&
    ok "Name der Sicherung durch einen Ordner belegt: Abbruch, alte Klasse unberuehrt" || { nok "Sicherung ist Ordner rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
pfad)
  # Karte unter einem Pfad mit Leerzeichen, Aufruf mit vollem Pfad
  frisch; SD="$T/karte mit leer/titel mod"; mkdir -p "$T/karte mit leer"; mv "$T/sd" "$SD"; merken
  R=$(lauf aktualisieren.sh); [ "$R" = 0 ] && getauscht && ok "Karte unter einem Pfad mit Leerzeichen: Update klappt" || { nok "Pfad mit Leerzeichen rc=$R geaendert=$(geaendert)"; zeig; }
  # Aufruf ohne Pfad aus dem Ordner der Karte (KM_SRC = .)
  frisch
  R=$(cd "$SD" && PATH="$T/shim:$PATH" TMPDIR="$T/tmp" KM_ROOT="$T/root" "$SHP" aktualisieren.sh > "$T/ausgabe" 2>&1; echo $?)
  [ "$R" = 0 ] && getauscht && ok "Aufruf ohne Pfad aus dem Ordner der Karte: Update klappt" || { nok "Aufruf ohne Pfad rc=$R geaendert=$(geaendert)"; zeig; }
  ;;
link)
  mkdir -p "$T/l"; echo x > "$T/l/a"
  if ! link "$T/l/a" "$T/l/b"; then echo "SKIP  symbolische Links lassen sich hier nicht anlegen"; else
    linkfall() { # Name; der Link ist schon gelegt
      merken; R=$(lauf aktualisieren.sh)
      [ "$R" = 1 ] && grep -q "ABBRUCH: .*ist ein symbolischer Link" "$T/ausgabe" && [ -z "$(geaendert)" ] && sdgleich && sauber && cmp -s "$HMI/runHMI.sh" "$WERK/hmi_HMI_runHMI.sh" && [ "$(ck "$HMI/config/bundles.properties")" = "$BPN" ] &&
        ok "symbolischer Link ($1): Abbruch, nichts veraendert" || { nok "Link $1 rc=$R geaendert=$(geaendert)"; zeig; }
    }
    frisch; BPN=$(ck "$HMI/config/bundles.properties")
    mv "$CL" "$T/root/extbin/cls-echt"; link "$T/root/extbin/cls-echt" "$CL" || nok "Link anlegen"; linkfall "Klassenverzeichnis"
    frisch; mv "$CL/kombimod" "$T/root/extbin/k-echt"; link "$T/root/extbin/k-echt" "$CL/kombimod" || nok "Link anlegen"; linkfall "Ordner kombimod darin"
    frisch; mv "$DA" "$T/root/extbin/da-echt"; link "$T/root/extbin/da-echt" "$DA" || nok "Link anlegen"; linkfall "Datenordner"
    frisch; mv "$DA/backup" "$T/root/extbin/b-echt"; link "$T/root/extbin/b-echt" "$DA/backup" || nok "Link anlegen"; linkfall "Ordner backup"
    frisch; mv "$WK" "$T/root/extbin/w-echt"; link "$T/root/extbin/w-echt" "$WK" || nok "Link anlegen"; linkfall "Waechter.class selbst"
    frisch; link "$HMI/runHMI.sh" "$WK.neu" || nok "Link anlegen"; linkfall "Zwischendatei Waechter.class.neu zeigt auf runHMI.sh"
    frisch; link "$T/root/extbin/gibtsnicht" "$WK.neu" || nok "Link anlegen"; linkfall "Zwischendatei Waechter.class.neu zeigt ins Leere"
    frisch; link "$HMI/config/bundles.properties" "$SI" || nok "Link anlegen"; linkfall "Sicherung Waechter.class.alt zeigt auf bundles.properties"
  fi
  rm -rf "$T/l"
  ;;
esac
stoer_aus
[ -z "$(ls -A "$T/tmp")" ] && ok "keine Temp-Reste ($TEIL)" || nok "Temp-Reste ($TEIL): $(ls -A "$T/tmp")"
[ ! -s "$T/verboten.log" ] && ok "kein Aufruf von awk, grep, sed, cksum, mount und anderen am Radio fehlenden Programmen ($TEIL)" || { nok "verbotene Programme ($TEIL):"; sort -u "$T/verboten.log"; }
rm -rf "$T"
echo "Fehler: $FEHLER"
exit $FEHLER
