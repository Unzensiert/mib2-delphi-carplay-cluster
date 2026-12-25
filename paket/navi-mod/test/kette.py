# Ganze Kette Teil 1: iAP2-Nachrichten -> echter Treiber + libkombinav.so (Simulator) -> Ringdateien. Aufruf: python kette.py ZIEL
import sys, os, struct; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from test_nativ import Welt, msg, BT
ziel = sys.argv[1]
t = lambda i, d: struct.pack('>HH', len(d)+4, i)+d
u = lambda i, n, v: t(i, (v & (1 << 8*n)-1).to_bytes(n, 'big'))
s = lambda i, x: t(i, x.encode()+b'\0')
def status(ix, m, zielm=12000, sek=900): return msg(0x5201, u(0, 2, 16)+u(1, 1, 1)+s(3, 'Startstraße')+u(6, 8, sek)+u(7, 4, zielm)+u(10, 4, m)+u(13, 2, ix))
def man(ix, typ, winkel, strasse): return msg(0x5202, u(0, 2, 16)+u(1, 2, ix)+s(2, 'Anweisung')+u(3, 1, typ)+s(4, strasse)+u(5, 4, 800)+u(8, 1, 0)+u(11, 2, winkel))
w = Welt(); w.s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.empfange(msg(0x1d02)); w.arbeite(30); n = 0
def bild(erwartet, *m):
    global n
    for x in m: assert w.empfange(x) <= 0
    w.arbeite(11); n += 1; open('%s/%02d.ring' % (ziel, n), 'wb').write(w.dateien['/dev/shmem/kombinav.ring']); aus.append(erwartet)
aus = []; bild('null')   # Java laeuft schon, noch keine Route
bild('11,0,2900,Müller-Öhm-Straße', *[man(i, *x) for i, x in enumerate([(1, -90, 'Müller-Öhm-Straße'), (2, 90, 'Größte Straße 🚗'), (28+1, 0, 'B999'), (28, 90, 'Ring'), (4, 180, 'Zurück'), (12, 0, 'Ziel')])], status(0, 2940))
bild('13,64,940,Müller-Öhm-Straße', status(0, 947))
bild('13,64,150,Müller-Öhm-Straße', status(0, 157))
bild('13,192,80,Größte Straße', status(1, 85))
bild('21,0,120,B999', status(2, 120)); bild('21,192,60,Ring', status(3, 66)); bild('25,64,50,Zurück', status(4, 50))
bild('3,0,20,Ziel', status(5, 20)); bild('3,0,-1,', msg(0x5201, u(0, 2, 16)+u(1, 1, 2))); bild('null', msg(0x5201, u(0, 2, 16)+u(1, 1, 0)))
open(ziel+'/erwartet.txt', 'w', encoding='utf-8', newline='\n').write('\n'.join(aus)+'\n')
