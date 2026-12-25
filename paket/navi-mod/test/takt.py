# Nachstellung des 2-s-Takts: ECHTER Code von ipod-drvr-iap2.so UND ipod-transport-usbdevice.so (Puffer, Weckruf,
# Zusammenfassen, Lesen, Sperren) samt libkombinav.so im Simulator. Nachgebildet sind nur iPhone, USB-Kabel, Uhr, Zeitgeber.
# Fenster 1 wie am Radio (link_setup 0x11744, multipacketack fehlt in iap2.cfg). iPhone: eine Uhr von 2000 ms.
import heapq, os, random, struct
import test_nativ as T
from armsim import lade
BT, BU = T.BT, 0x30000000
USB = os.path.join(T.P, 'work/ex3/lib_ipod-transport-usbdevice.so')
def bau(seq, nutz):
    k = bytes([0xff, 0x5a])+struct.pack('>H', 9+len(nutz)+1)+bytes([0x40, seq & 255, 0, 1])
    return k+bytes([-sum(k) & 255])+nutz+bytes([-sum(nutz) & 255])
def quittung(seq):
    k = bytes([0xff, 0x5a, 0, 9, 0x40, seq & 255, 0, 0]); return k+bytes([-sum(k) & 255])
def tlv(i, b): return struct.pack('>HH', len(b)+4, i)+b
def manoever(i): return T.msg(0x5202, tlv(0, b'\0\x10')+tlv(1, struct.pack('>H', i))+tlv(3, b'\1')+tlv(5, struct.pack('>I', 500)))
def status(m): return T.msg(0x5201, tlv(0, b'\0\x10')+tlv(1, b'\1')+tlv(10, struct.pack('>I', m))+tlv(13, b'\0\0'))
class Strecke:
    def __init__(z, alt=False, annahme=True, saat=1):
        kw = dict(lib=T.H+'/alt/libkombinav-4149014d.so', nm=T.symbole(T.H+'/alt/symbole-4149014d.so')) if alt else {}
        w = z.w = T.Welt(**kw); s = z.s = w.s; s.hook[BT+0x5d74] = lambda: w.ret(0); s.hook[BT+0x101d4] = lambda: w.ret(0)
        w.geraet(); w.ident()
        if annahme: w.empfange(T.msg(0x1d02))
        for h in (0xfe14, 0x1def8, 0x1db60): s.hook.pop(BT+h, None)
        z.rnd = random.Random(saat); z.t = float(w.zeit); z.q = []; z.nr = 0; z.gehalten = set(); z.sperrfehler = []
        l, d = z.l, z.d = w.link, w.dev
        s.wr(l+0x16, struct.pack('<BxHHBBBxHBxH', 1, 2000, 22, 30, 1, 1, 4096, 1, 4096)); s.w32(l+0x30, 0); s.w32(l+0x34, 0); s.w32(l+0x10, 3)
        b = w.halde(4096)
        for o, v in ((0x3c, 77), (0x40, b), (0x44, b+4096), (0x48, b), (0x4c, b), (0x54, 4096)): s.w32(l+o, v)
        null = lambda *a: 0
        w.c_pthread_cond_init = w.c_pthread_mutex_init = w.c_pthread_condattr_init = w.c_pthread_condattr_setclock = null
        w.c_rand = lambda *a: 7; w.c_vsnprintf = lambda b, n, f, a: s.wr(b, b'\0') or 0
        for n in ('ipod_log', 'ipod_log_threadid'): s.hook[w.mm[n]] = lambda: w.ret(0)
        s.hook[w.mm['systime_ms']] = lambda: w.ret(int(z.t)); s.w32(w.host+0x48, 0)
        # Sperren mit Besitzer (es laeuft immer nur ein Faden): doppelt sperren 45, fremd freigeben 1, wie libc 0x1f5ac/0x1f7ac
        def lock():
            a = s.r[0]; doppelt = a in z.gehalten; z.gehalten.add(a); w.ret(45 if doppelt else 0)
        def unlock():
            a = s.r[0]; da = a in z.gehalten; z.gehalten.discard(a); w.ret(0 if da else 1)
        w.c_pthread_sleepon_lock = w.c_pthread_sleepon_unlock = null
        w.c_MsgSendPulse = lambda *a: z.in_(z.rnd.uniform(.2, 2), z.puls) or 0
        w.u, _ = lade(s, USB, BU, w.loese)
        s.hook[w.loese('pthread_mutex_lock')] = lock; s.hook[w.loese('pthread_mutex_unlock')] = unlock
        s.hook[w.loese('TimerSettime')] = lambda: (z.in_(5, z.ack), w.ret(0))
        assert s.call(BT+0x1dbe8, d, 1, 4096, 3, 4096) == 0
        u = z.utp = w.halde(0x200); g = z.usb = w.halde(0x200); z.puffer = w.halde(0x10000)
        s.w32(u+0x0c, w.host); s.w32(u+0x10, g); s.w32(u+0x1c, 0x50f00000); s.w32(u+0x28, 0x50f00004); s.w32(u+0x2c, BU+0x1258)
        s.w32(g, u); s.w32(g+0x74, z.puffer); s.w32(g+0x78, 0x10000); s.w32(w.host+0x40, u); s.w32(w.host+0x38, d)
        s.w32(d+0x20, s.r32(BT+0xa7dc8)); s.hook[0x50f00004] = z.senden
        z.aufrufe = 0; z.folge = []; z.angekommen = []; z.quittungen = []
        def zaehl():     # transport_recv_pkt: zaehlen, Sperren pruefen, dann echt ausfuehren
            z.aufrufe += 1
            if z.gehalten: z.sperrfehler.append(sorted(z.gehalten))
            del s.hook[BT+0x1fe04]; s.step(); s.hook[BT+0x1fe04] = zaehl
        s.hook[BT+0x1fe04] = zaehl
        z.seq = z.nummer(); z.warte = []; z.offen = []; z.uhr = 0; z.wdh = 0; z.frei = 0.0; z.fertig = []
    def nummer(z): return z.s.rd(z.l+0x15, 1)[0]
    def reste(z): return z.s.r32(z.l+0x4c)-z.s.r32(z.l+0x48), z.s.r32(z.usb+0x7c)
    def in_(z, dt, f): z.nr += 1; heapq.heappush(z.q, (z.t+dt, z.nr, f))
    # --- Radio ---
    def rein(z, p):      # wie usbdevice_receive_cb 0x1488..0x1568: anhaengen, dann echtes usbdevice_input
        n = z.s.r32(z.usb+0x7c); assert n+len(p) <= 0x10000; z.s.wr(z.puffer+n, p); z.s.w32(z.usb+0x7c, n+len(p)); z.s.call(BU+0x1fac, z.usb)
    def puls(z):
        if z.t < z.frei: z.in_(z.frei-z.t, z.puls); return
        z.w.zeit = int(z.t); a = z.aufrufe; z.s.call(BU+0x1ce8, 0, 0, 0, z.utp); z.folge.append(z.aufrufe-a); z.frei = z.t+.4*(z.aufrufe-a)
        assert not z.gehalten, 'Sperre bleibt nach dem Weckruf stehen'
    def ack(z): z.s.call(BT+0x10680, 0, 0, 0, z.d)
    def senden(z):
        p = z.s.rd(z.s.r[1], z.s.r[2]); z.quittungen.append(p[6]); z.in_(.3, lambda: z.iphone_ack(p[6])); z.w.ret(len(p))
    # --- iPhone ---
    def neu(z, m): z.warte.append((m, z.t)); z.schub()
    def schub(z):
        if z.warte and not z.offen:
            z.seq = z.seq+1 & 255; m, t = z.warte.pop(0); p = bau(z.seq, m); z.offen = [(z.seq, p, t)]; z.in_(.05, lambda: z.rein(p)); z.stellen()
    def stellen(z):
        z.uhr += 1; k = z.uhr
        def ablauf():
            if k == z.uhr and z.offen: z.wdh += 1; z.rein(z.offen[0][1]); z.stellen()
        z.in_(2000, ablauf)
    def iphone_ack(z, a):
        if z.offen and a == z.offen[0][0]: z.fertig.append((z.t, z.t-z.offen[0][2])); z.offen = []; z.schub()
    def laufe(z, bis, arbeiter=True):
        while True:
            n = min(bis, (z.w.zeit//100+1)*100) if arbeiter else bis
            while z.q and z.q[0][0] <= n: z.t, _, f = heapq.heappop(z.q); f()
            z.t = float(n); z.w.zeit = int(n)
            if arbeiter: z.w.arbeite(1); z.w.zeit = int(n)
            if n >= bis: return
def fahrt(alt, sek=62, saat=1, stoer=1, bild=None):
    """27 Manoever, dann jede Sekunde ein Status. Einmal trifft eine reine Quittung des iPhones mit Daten zusammen."""
    z = Strecke(alt=alt, saat=saat)
    for i in range(3): z.neu(status(900))
    z.laufe(300)
    for i in range(27): z.neu(manoever(i))
    for i in range(stoer): z.rein(quittung(z.seq-1))     # vor dem ersten Manoever abgeschickt, traegt also dessen Vorgaenger
    for k in range(1, sek):
        z.laufe(k*1000); bild and bild(z, 900-(k-1)*10); z.neu(status(900-k*10))
    z.laufe(sek*1000+300); return z
