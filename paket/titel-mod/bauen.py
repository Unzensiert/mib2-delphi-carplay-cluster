"""Baut das kombimod-Paket reproduzierbar (am PC, Python 3, JDK 8).

  python -I bauen.py

- kompiliert src/ mit -source 1.3 -target 1.2 gegen die gewandelten Delphi-Klassen
  (work/delphi.jar enthaelt die J9-Foundation-Bibliothek, work/MIBHMI.jar die VW-HMI),
- legt die .class-Dateien nach dateien/ und schreibt pruefsummen.txt (CRC-32 hex + Laenge, wie gzip -lv am Radio),
- berechnet die Pruefsumme der geaenderten bundles.properties genau so, wie install.sh sie
  erzeugt, und traegt sie in gemeinsam.sh ein.
Nichts davon wird ans Fahrzeug uebertragen.
"""
import os
import re
import shutil
import subprocess
import zlib
import sys

HIER = os.path.dirname(os.path.abspath(__file__))
WURZEL = os.path.normpath(os.path.join(HIER, '..', '..'))
JAVAC = os.path.join(WURZEL, 'tools', 'jdk8', 'jdk8u514-b01', 'bin', 'javac.exe')
BOOT = os.pathsep.join([os.path.join(WURZEL, 'work', 'delphi.jar'), os.path.join(WURZEL, 'work', 'MIBHMI.jar')])
WERK_BP = os.path.join(WURZEL, 'firmware-dump', 'p0231d', 'extbin', 'hmi_HMI_config_bundles.properties')
WERK_RH = os.path.join(WURZEL, 'firmware-dump', 'p0231d', 'extbin', 'hmi_HMI_runHMI.sh')


def cksum(b):
    """CRC-32 (zlib/gzip) als 8 Hexziffern + Laenge, genau wie km_ck am Radio (gzip -lv)."""
    return '%08x %d' % (zlib.crc32(b) & 0xffffffff, len(b))


def wert(name):
    s = open(os.path.join(HIER, 'gemeinsam.sh'), encoding='utf-8').read()
    return re.search(r'^%s="([^"]*)"' % name, s, re.M).group(1)


def bundles_neu(werk):
    """Gleiches Verfahren wie install.sh: jede Zeile + LF, Lateload ersetzt, 3 Zeilen angehaengt."""
    alt, neu = wert('KM_LATE_ALT'), wert('KM_LATE_NEU')
    zeilen = werk.decode('latin-1').split('\n')
    if zeilen and zeilen[-1] == '':
        zeilen.pop()
    if sum(1 for z in zeilen if z == alt) != 1:
        raise SystemExit('Lateload-Zeile nicht genau einmal')
    aus = [neu if z == alt else z for z in zeilen]
    aus += [wert('KM_ZEILE1'), wert('KM_ZEILE2'), wert('KM_ZEILE3')]
    return ('\n'.join(aus) + '\n').encode('latin-1')


def main():
    bau = os.path.join(WURZEL, 'work', 'build-paket')
    shutil.rmtree(bau, ignore_errors=True)
    os.makedirs(bau)
    quellen = []
    for d, _, fs in os.walk(os.path.join(HIER, 'src')):
        quellen += [os.path.join(d, f) for f in fs if f.endswith('.java')]
    for extra in sys.argv[1:]:
        for d, _, fs in os.walk(extra):
            quellen += [os.path.join(d, f) for f in fs if f.endswith('.java')]
    subprocess.check_call([JAVAC, '-source', '1.3', '-target', '1.2', '-nowarn', '-encoding', 'UTF-8',
                           '-bootclasspath', BOOT, '-d', bau] + sorted(quellen))
    ziel = os.path.join(HIER, 'dateien')
    shutil.rmtree(ziel, ignore_errors=True)
    zeilen = []
    for d, _, fs in os.walk(bau):
        for f in sorted(fs):
            q = os.path.join(d, f)
            rel = os.path.relpath(q, bau).replace(os.sep, '/')
            os.makedirs(os.path.dirname(os.path.join(ziel, rel)), exist_ok=True)
            shutil.copyfile(q, os.path.join(ziel, rel))
            zeilen.append('%s %s' % (cksum(open(q, 'rb').read()), rel))
    zeilen.sort(key=lambda z: z.split(' ', 2)[2])
    with open(os.path.join(HIER, 'pruefsummen.txt'), 'w', newline='\n') as f:
        f.write('\n'.join(zeilen) + '\n')
    werk = open(WERK_BP, 'rb').read()
    assert cksum(werk) == wert('KM_BP_CK'), 'Werksdatei bundles.properties unerwartet'
    assert cksum(open(WERK_RH, 'rb').read()) == wert('KM_RUNHMI_CK'), 'Werksdatei runHMI.sh unerwartet'
    assert cksum(b'kombimod-selbsttest\n') == '89a1b0d5 20', 'Selbsttest-Wert in gemeinsam.sh passt nicht'
    neu = bundles_neu(werk)
    ck = cksum(neu)
    g = os.path.join(HIER, 'gemeinsam.sh')
    s = open(g, encoding='utf-8').read()
    liste = open(os.path.join(HIER, 'pruefsummen.txt'), 'rb').read()
    assert any(z.endswith(' kombimod/Activator.class') for z in zeilen)
    s = re.sub(r'^KM_LISTE_CK="[^"]*"', 'KM_LISTE_CK="%s"' % cksum(liste), s, flags=re.M)
    s = re.sub(r'^KM_ANZAHL="[^"]*"', 'KM_ANZAHL="%d"' % len(zeilen), s, flags=re.M)
    s = re.sub(r'^KM_BP_NEU_CK="[^"]*"', 'KM_BP_NEU_CK="%s"' % ck, s, flags=re.M)
    open(g, 'w', encoding='utf-8', newline='\n').write(s)
    print('Klassen:', len(zeilen), '| bundles.properties neu:', ck)


if __name__ == '__main__':
    main()
