# Ganze Kette mit 2-s-Takt: Fahrt (27 Manoever, jede Sekunde 10 m weniger) -> echter Treiber -> Ringdateien je Sekunde.
# Aufruf: python -I kette_takt.py ZIEL alt|neu     Danach liest Kette.java. erwartet.txt haelt nur die wahre Entfernung fest.
import os, sys; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import takt
ziel, alt = sys.argv[1], sys.argv[2] == 'alt'; aus = []; os.makedirs(ziel, exist_ok=True)
def bild(z, wahr):
    aus.append('13,64,%d,' % wahr if aus else 'null');   # erster Blick: Vorrat unbekannten Alters
    open('%s/%02d.ring' % (ziel, len(aus)), 'wb').write(z.w.dateien['/dev/shmem/kombinav.ring'])
takt.fahrt(alt, bild=bild)
open(ziel+'/erwartet.txt', 'w', encoding='utf-8', newline='\n').write('\n'.join(aus)+'\n')
