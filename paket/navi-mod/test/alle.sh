#!/bin/sh
# Alle Simulatortests, je 4 gleichzeitig (N=8 sh alle.sh: je 8). Aufruf: sh alle.sh > ergebnis.txt   (dauert einige Minuten)
# Rueckgabe 0 nur, wenn jeder Test OK meldet.
cd "$(dirname "$0")" || exit 1
L=$(python -c "
import re;print('\n'.join(re.findall(r'@test\ndef (\w+)',open('test_nativ.py',encoding='utf-8').read())))" | tr -d '\r')
A=$(echo "$L" | xargs -P ${N:-4} -I{} sh -c 'python test_nativ.py {} 2>&1 | grep -E "^OK|^FEHLER|Fehler:|Error" | grep -v "^Fehler: 0"')
echo "$A"; S=$(echo "$L" | sort -u | grep -c .); K=$(echo "$A" | grep '^OK' | sort -u | grep -c .)
echo "Ergebnis: $K von $S Tests OK"
[ "$K" = "$S" ] && ! echo "$A" | grep -q '^FEHLER'
