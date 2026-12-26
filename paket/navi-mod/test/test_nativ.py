# Prueft dateien/libkombinav.so zusammen mit dem ECHTEN Treiber und mm-ipod der Firmware P0231D im Simulator.
# Aufruf: python -I test_nativ.py   (ca. einige Minuten)
import os, random, struct, sys, zlib
H = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, H)
from armsim import Sim, lade, Fehler, M
P = os.path.dirname(os.path.dirname(os.path.dirname(H)))
TR = os.path.join(P, 'firmware-dump/p0231d/extbin/lib_ipod-drvr-iap2.so'); MM = os.path.join(P, 'work/ex2/usr_bin_mm-ipod')
LIB = os.path.join(P, 'paket/navi-mod/dateien/libkombinav.so'); ALT = H+'/alt/libkombinav-83cb47a7.so'; CFG = os.path.join(P, 'firmware-dump/p0231d/extbin/cfg_iap2.cfg')
BT, BK = 0x10000000, 0x20000000
import subprocess
def symbole(d): return {l.split()[2]: int(l.split()[0], 16) for l in subprocess.run([P+'/tools/armgcc/bin/arm-none-eabi-nm.exe', d], capture_output=True, text=True).stdout.splitlines() if len(l.split()) == 3}
NM = symbole(H+'/kombinav-symbole.so')
ENOENT, EISDIR = 2, 21
class Ende(Exception): pass
class Welt:
    def __init__(w, mod=True, treiber=None, env='1', echt_crc=False, lib=LIB, nm=NM, eigener_prozess=True):
        s = w.s = Sim(); w.dateien = {'/extbin/apps/lib/ipod-drvr-iap2.so': treiber or open(TR, 'rb').read(), '/extbin/apps/cfg/iap2.cfg': open(CFG, 'rb').read()}
        w.fd = {}; w.nfd = 3; w.heap = 0x40000000; w.zeit = 0; w.logs = []; w.threads = []; w.gesendet = []; w.raw = []; w.sendrc = 0; w.env = env; w.eigener_prozess = eigener_prozess; w.ipod_fehler = []
        w.geoeffnet = 0; w.schlaf = None; w.pthread_rc = 0; w.schreibfehler = False; w.ablage = {}
        s.map(0x70000000, 0x40000, name='Stapel'); s.r[13] = 0x7003ff00
        s.map(0x40000000, 0x400000, name='Halde'); s.map(0x60000000, 0x1000, name='libc-Daten')
        w.stub = {}; w.naechste = 0x50000000; w.errno = 0x60000000
        fl = []
        for c in range(256):
            f = 0
            if chr(c).isalpha() and c < 128: f |= 0x10 if chr(c).islower() else 2
            if 48 <= c < 58: f |= 0x20
            if c == 32: f |= 4
            if 9 <= c <= 13: f |= 0x40 | 0x80
            elif c < 32 or c == 127: f |= 0x80
            if 33 <= c < 127 and not f: f |= 8
            fl.append(f)
        for c in range(-128, 256): s.wr(0x60000200+2*c, struct.pack('<H', fl[c & 255]))
        s.w32(0x60000010, 0x60000200)
        w.mm, _ = lade(s, MM, 0, w.loese)
        w.haupt = 1; w.t = w.k = None
        host = w.host = w.halde(0x200); w.s.call(w.mm['ipod_cfg_load'], host, w.text('/extbin/apps/cfg/iap2.cfg'))
        if mod:
            w.k, ia = lade(s, lib, BK, w.loese)
            def crc():  # Abkuerzung; die echte Routine prueft test pruefsumme_ohne_abkuerzung und jede Ringpruefung dort
                w.ret(zlib.crc32(s.rd(BK+nm['slotpuffer'], s.r[1]), s.r[0]))
            if not echt_crc: s.hook[BK+nm['crc.constprop.0']] = crc
            for i in range(ia[1]): s.call(s.r32(ia[0]+4*i), limit=10**8)
        if not w.t: w.lade_treiber()
        s.hook[BT+0xfe14] = w.sende      # link_send_packet: nicht senden, nur aufzeichnen
        s.hook[BT+0x1def8] = w.hole      # Sendepaket holen
        s.hook[BT+0x1db60] = lambda: w.ret(0)  # zurueckgeben
    def lade_treiber(w): w.t, _ = lade(w.s, TR, BT, w.loese); return w.t
    def text(w, t): a = w.halde(len(t)+1); w.s.wr(a, t.encode()+b'\0'); return a
    def halde(w, n): a = w.heap; w.heap += (n+15) & ~7; w.s.wr(a, bytes(n)); return a
    def ret(w, v=0): w.s.r[0] = (v or 0) & M; w.s.r[15] = w.s.r[14]
    def loese(w, n):
        if n in ('_Ctype',): return 0x60000010
        if n.startswith(('_Jv', '__cxa', '__reg', '__dereg', '__gnu_Unwind_Find')): return None
        if n in w.mm if hasattr(w, 'mm') else False: return w.mm[n]
        if n not in w.stub:
            a = w.naechste; w.naechste += 4; w.stub[n] = a
            def f(n=n):
                s = w.s; g = getattr(w, 'c_'+n, None)
                if n in ('pthread_mutex_lock', 'pthread_mutex_unlock', 'pthread_cond_signal', 'free', 'setlinebuf', 'pthread_detach', 'TimerSettime', 'vprintf', 'iofunc_attr_init'): v = 0
                elif g is None: raise Fehler('libc-Funktion %s nicht nachgebildet (lr=%#x)' % (n, s.r[14]))
                else: v = g(*s.r[:4])
                # wie eine echte Funktion: Scratch-Register zerstoeren
                lr = s.r[14]; s.r[1] = 0xdead0001; s.r[2] = 0xdead0002; s.r[3] = 0xdead0003; s.r[12] = 0xdead000c
                s.r[0] = (v or 0) & M; s.r[15] = lr
            w.s.hook[a] = f
        return w.stub[n]
    # --- libc ---
    def c___get_errno_ptr(w, *a): return w.errno
    def c_open(w, p, f, *a):
        p = w.s.cstr(p)
        if w.schreibfehler and f & 3: w.s.w32(w.errno, 13); return -1
        if p == '/dev/ipod0':
            # Am Radio ein ORDNER (dr--r--r--): Schreiben -> EISDIR (Test im Auto 25.12.2026, aus der Shell).
            # Aus mm-ipod selbst loest der Pfad gar nicht auf, auch nicht zum Lesen: procnto 0xfe031a68 laesst den
            # Anbieter aus, wenn er selbst fragt und ohne _RESMGR_FLAG_SELF angemeldet ist (mm-ipod 0x103c70).
            # ENOENT folgt aus procnto 0xfe031478/0xfe030b28, im Auto nicht gemessen.
            if w.eigener_prozess: w.ipod_fehler.append(ENOENT); w.s.w32(w.errno, ENOENT); return -1
            if f & 3: w.ipod_fehler.append(EISDIR); w.s.w32(w.errno, EISDIR); return -1
            w.geoeffnet += 1
        elif p not in w.dateien:
            if not f & 0x100: w.s.w32(w.errno, 2); return -1
            w.dateien[p] = b''
        w.nfd += 1; w.fd[w.nfd] = [p, 0]; assert len(w.fd) < 4, 'Dateien nicht geschlossen'; return w.nfd
    def c_close(w, f, *a): del w.fd[f]; return 0
    def c_fstat(w, f, b, *a): w.s.w32(b+8, len(w.dateien[w.fd[f][0]])); return 0
    def c_read(w, f, b, n, *a): x = w.fd[f]; d = w.dateien[x[0]][x[1]:x[1]+n]; w.s.wr(b, d); x[1] += len(d); return len(d)
    def c_pwrite(w, f, b, n, o):
        p = w.fd[f][0]; d = bytearray(w.dateien[p]); d.extend(b'\0'*(o-len(d))) if len(d) < o else None; d[o:o+n] = w.s.rd(b, n); w.dateien[p] = bytes(d); return n
    def c_ftruncate(w, f, n, *a): p = w.fd[f][0]; w.dateien[p] = w.dateien[p][:n].ljust(n, b'\0'); return 0
    def c_unlink(w, p, *a): return 0 if w.dateien.pop(w.s.cstr(p), None) is not None else -1
    def c_getpid(w, *a): return 4711
    def c_clock_gettime(w, c, t, *a): assert c == 2; w.s.w32(t, w.zeit//1000); w.s.w32(t+4, w.zeit % 1000*1000000); return 0
    def c_usleep(w, n, *a):
        w.zeit += n//1000
        if w.schlaf: w.schlaf()
        return 0
    def c_MsgSend(w, c, b, n, rb, rn=0):
        assert w.fd[c][0] == '/dev/ipod0'; w.raw.append((w.zeit, w.s.rd(b, n)[20:])); return w.sendrc
    def c_memcpy(w, d, q, n, *a): w.s.wr(d, w.s.rd(q, n) if n else b''); return d
    c_memmove = c_memcpy
    def c_memset(w, d, v, n, *a): w.s.wr(d, bytes([v & 255])*n); return d
    def c_getenv(w, n, *a): return w.text(w.env) if w.s.cstr(n) == 'KOMBINAV' and w.env is not None else 0
    def c_dlopen(w, p, f, *a):
        if not p: return 1
        assert w.s.cstr(p) == '/extbin/apps/lib/ipod-drvr-iap2.so' and f == 0x101; w.t or w.lade_treiber(); return 2
    def c_dlsym(w, h, n, *a): return (w.mm if h == 1 else w.t).get(w.s.cstr(n), 0)
    def c_pthread_create(w, t, a, f, x): w.threads.append(f); return w.pthread_rc
    def c_calloc(w, a, b, *c): return w.halde(a*b)
    def c_malloc(w, a, *c): return w.halde(a)
    def c___stackavail(w, *a): return 0x20000
    def c_memcmp(w, a, b, n, *c): a, b = w.s.rd(a, n), w.s.rd(b, n); return (a > b)-(a < b)
    c_ipod_print_bytes = c_vprintf = lambda w, *a: 0
    def c_strlen(w, a, *b): return len(w.s.cstr(a))
    def c_strcmp(w, a, b, *c): a, b = w.s.cstr(a), w.s.cstr(b); return (a > b)-(a < b)
    def c_stricmp(w, a, b, *c): a, b = w.s.cstr(a).lower(), w.s.cstr(b).lower(); return (a > b)-(a < b)
    def c_strnicmp(w, a, b, n, *c): a, b = w.s.cstr(a).lower()[:n], w.s.cstr(b).lower()[:n]; return (a > b)-(a < b)
    def c_strncmp(w, a, b, n, *c): a, b = w.s.cstr(a)[:n], w.s.cstr(b)[:n]; return (a > b)-(a < b)
    def c_strchr(w, a, c, *b): i = w.s.cstr(a).find(chr(c)); return a+i if i >= 0 else 0
    def c_strdup(w, a, *b): return w.text(w.s.cstr(a))
    def c_strcpy(w, d, q, *b): w.s.wr(d, w.s.cstr(q).encode('latin1')+b'\0'); return d
    def c_strtoul(w, a, e, b, *c):
        import re
        m = re.match(r'\s*(0[xX][0-9a-fA-F]+|\d+)', w.s.cstr(a)); 
        if e: w.s.w32(e, a+(m.end() if m else 0))
        return int(m.group(1), 0 if not m or m.group(1)[:2].lower() == '0x' else 10) if m else 0
    c_strtol = c_strtoul
    def c_strtok(w, a, d, *c):
        a = a or w.ablage.get('tok', 0); D = w.s.cstr(d)
        if not a: return 0
        while w.s.rd(a, 1) != b'\0' and chr(w.s.rd(a, 1)[0]) in D: a += 1
        if w.s.rd(a, 1) == b'\0': w.ablage['tok'] = 0; return 0
        e = a
        while w.s.rd(e, 1) != b'\0' and chr(w.s.rd(e, 1)[0]) not in D: e += 1
        if w.s.rd(e, 1) == b'\0': w.ablage['tok'] = 0
        else: w.s.wr(e, b'\0'); w.ablage['tok'] = e+1
        return a
    def c_getsubopt(w, pp, toks, val, *c):
        a = w.s.r32(pp); t = w.s.cstr(a)
        if not t: return -1
        x = t.split(',')[0]; w.s.wr(a+len(x), b'\0'); w.s.w32(pp, a+len(x)+(1 if len(t) > len(x) else 0)); k = x.split('=')[0]
        w.s.w32(val, a+len(k)+1 if '=' in x else 0); i = 0
        while w.s.r32(toks+4*i):
            if w.s.cstr(w.s.r32(toks+4*i)) == k: return i
            i += 1
        w.s.w32(val, a); return -1
    def c_vfprintf(w, *a): return 0
    def c_exit(w, *a): raise Ende()
    # --- Treiberumgebung ---
    def geraet(w, merkmale=0xffffffff, ausf=6):
        s = w.s; d = w.dev = w.halde(0x600); l = w.link = w.halde(0x200)
        tr = w.halde(0x40); s.w32(w.host+0x40, tr); s.w32(tr+0x1c, 0x50f00000)
        def art(): s.wr(s.r[1], b'\1'); w.ret(0)      # Transport: USB-Device wie -tusbdevice
        s.hook[0x50f00000] = art
        s.w32(d+0x14, w.host); s.w32(d+0x78, l); s.w32(d+0xa0, merkmale); s.w32(w.host+0x48, ausf)
        s.wr(l+0x26, bytes([1, 0])); s.wr(l+0x2f, b'\1'); s.w32(d+0x5c, 1)   # Bit 0: Bestaetigung 0xaa05 schon da
        return d
    def hole(w):
        a = w.halde(0x40); w.kap = getattr(w, 'kap', 2048); b = w.halde(w.kap); w.s.w32(a+0x18, b); w.s.w32(a+0x20, w.kap); w.ret(a)
    def sende(w):
        p = w.s.r[1]; n = w.s.r32(p+0x1c)
        if not w.s.r32(p+0x24): return w.ret(0)      # reine Bestaetigung (ACK)
        w.gesendet.append(w.s.rd(w.s.r32(p+0x24), n)); assert struct.unpack('<H', w.s.rd(p+0x28, 2))[0] == n
        if w.gesendet[-1][4:6] == b'\x52\0': assert w.gesendet[-1][-1] == -sum(w.gesendet[-1][:-1]) & 255; w.raw.append((w.zeit, w.gesendet.pop()[:-1])); return w.ret(w.sendrc)
        w.ret(0)
    def ident(w): return w.s.call(BT+0xd1d0, w.dev)
    def empfange(w, msg, gesamt=None, einstieg=0x12100):
        """Nachricht durch den Treiber schicken. Rueckgabe wie link_handle_iap2pkt."""
        s = w.s; n = 9+len(msg)+1; raw = w.halde(n); s.wr(raw, bytes([0xff, 0x5a])+struct.pack('>H', n)+bytes([0x40, (s.rd(w.link+0x15, 1)[0]+1) & 255, 0, 1, 0])+msg+b'\0')
        p = w.halde(0x40); s.w32(p+0x18, raw); s.w32(p+0x1c, n if gesamt is None else gesamt); s.w32(p+0x20, 4096)
        return s.call(BT+0x11b74, w.dev, p)
    def arbeite(w, takte):
        """Arbeiterthread um `takte` Durchlaeufe (je 100 ms) weiterlaufen lassen, Zustand bleibt erhalten."""
        s = w.s; alt = list(s.r); k = [0]; fl = (s.n, s.z, s.c, s.v)
        def z(): k[0] += 1
        w.schlaf = z
        if not getattr(w, 'faden', None): s.r = [0]*13+[0x70010000, 0xfffffff0, w.threads[-1]]
        else: s.r = w.faden
        n = 0
        while k[0] < takte:
            s.step(); n += 1
            if n > 3*10**7: raise Fehler('Arbeiter haengt')
        w.faden = s.r; s.r = alt; s.n, s.z, s.c, s.v = fl; w.schlaf = None
    def ring(w):
        d = w.dateien['/dev/shmem/kombinav.ring']; k = struct.unpack('>4s8I', d[:36]); o = []
        for sq in range(max(1, k[2]-k[5]+1), k[2]+1):
            x = d[4096+(sq-1) % k[5]*2048:][:2048]; a, g, z, i, n = struct.unpack('>IIIHH', x[:16])
            assert a == sq == struct.unpack('>I', x[2044:])[0] and struct.unpack('>I', x[2040:2044])[0] == zlib.crc32(x[:16+n]); o.append((g, i, x[16:16+n]))
        return dict(zip(('m', 'gen', 'seq', 'schlag', 'zustand', 'slots', 'groesse', 'verworfen', 'pid'), k)), o
def msg(i, b=b''): return struct.pack('>HHH', 0x4040, 6+len(b), i)+b
def tlv(b):
    o = []
    while b: n, i = struct.unpack('>HH', b[:4]); assert 4 <= n <= len(b); o.append((i, b[4:n])); b = b[n:]
    return o
def pruefe(m, nachricht):
    assert m[:2] == b'@@' and struct.unpack('>H', m[2:4])[0] == len(m)-1 and sum(m) & 255 == 0, 'Kopf/Pruefsumme'
    assert struct.unpack('>H', m[4:6])[0] == nachricht; return tlv(m[6:-1])

ST = '/dev/shmem/kombinav.start'
T = []
VOLL = bytes.fromhex('404000185200000600000010000400010004000200040003'); EINFACH = bytes.fromhex('4040000c5200000600000010')   # Start: mit App-Name/Ausfahrten, bewaehrte Fassung
def test(f): T.append(f); return f
class Uebersprungen(Exception): pass
def braucht(*pfade):   # aeltere Fassungen der eigenen Bibliothek liegen nicht im oeffentlichen Repository
    for p in pfade:
        if not os.path.exists(H+'/alt/'+p): raise Uebersprungen('test/alt/%s fehlt' % p)
@test
def anmeldung_ergaenzt_nur_drei_dinge():
    for mk in (0xffffffff, 0xffff7fff, 0x7fffffff, 0x3fff):
        a = Welt(mod=False); a.geraet(mk); a.ident(); b = Welt(); b.geraet(mk); b.ident()
        A, B = pruefe(a.gesendet[0], 0x1d01), pruefe(b.gesendet[0], 0x1d01)
        assert [i for i, _ in B if i != 30] == [i for i, _ in A] and len([1 for i, _ in B if i == 30]) == 1
        for i, v in A:
            u = [x for j, x in B if j == i]
            if i == 6: assert v+bytes.fromhex('52005203') in u
            elif i == 7: assert v+bytes.fromhex('520152025204') in u
            else: assert v in u
        g = dict(tlv(dict(B)[30])); assert g[0] == b'\0\x10' and g[1] == b'Instrument Cluster\0' and len(g) == 9
        print('   Merkmale %08x: Werk %d Byte, mit Mod %d Byte, Parameter %s' % (mk, len(a.gesendet[0]), len(b.gesendet[0]), sorted({i for i, _ in B})))
@test
def ohne_schalter_oder_falscher_treiber_bleibt_alles_wie_ab_werk():
    r = open(TR, 'rb').read(); x = bytearray(r); x[0x12345] ^= 1
    for kw in (dict(env=None), dict(env='0'), dict(env='11'), dict(treiber=bytes(x)), dict(treiber=r[:-1]), dict(treiber=r+b'a')):
        w = Welt(**kw); w.geraet(); w.ident(); assert 30 not in dict(pruefe(w.gesendet[0], 0x1d01)) and not w.threads
        assert w.s.r32(BT+0xab070+0x52*12+8) == 0
@test
def pruefsumme_ohne_abkuerzung():
    w = Welt(echt_crc=True); w.geraet(); w.ident(); assert 30 in dict(pruefe(w.gesendet[0], 0x1d01)); w.empfange(msg(0x5202, bytes(range(200)))); w.arbeite(2); assert w.ring()[1][0][2] == bytes(range(200))
@test
def ablauf_annahme_start_und_daten():
    w = Welt(); w.geraet(); assert not w.threads; w.ident(); assert len(w.threads) == 1
    w.arbeite(40); assert not w.raw and w.ring()[0]['zustand'] == 1
    w.s.hook[BT+0x5d74] = lambda: w.ret(0)
    assert w.empfange(msg(0x1d02)) <= 0; w.arbeite(15); assert not w.raw
    w.arbeite(20); assert len(w.raw) == 1; k, _ = w.ring(); assert k['zustand'] == 3
    b = w.raw[0][1]; assert b == VOLL, b.hex(); assert w.dateien[ST] == b'4   0  1\n' and not w.geoeffnet and not w.ipod_fehler
    n = [bytes([i])*(i*37 % 900) for i in range(20)]
    for i, x in enumerate(n): assert w.empfange(msg(0x5201+i % 2, x)) <= 0
    w.arbeite(12); k, o = w.ring(); assert k['zustand'] == 4 and k['seq'] == 20 and [x[2] for x in o] == n and k['verworfen'] == 0
    v = len(w.raw); w.arbeite(700); assert len(w.raw) == v, 'Start trotz Daten wiederholt'
@test
def roher_start_geht_durch_den_echten_treiber():
    w = Welt(); w.geraet(); w.ident(); w.s.w32(w.dev+0x5c, 3); s = w.s; roh = bytes.fromhex('4040000c5200000600000010')
    q = w.halde(64); s.wr(q, struct.pack('<HHHHIII', 0x113, 0x14, 0x13, 0x3000, 0, 12, 0)+roh); antw = []
    w.c_MsgReply = lambda a, b, c, d: antw.append(b) or 0; w.gesendet.clear(); w.raw.clear(); ctp = w.halde(64)
    s.call(BT+0xe480, w.dev, ctp, q, 32, 0, 0, 0); assert antw == [0] and [x for _, x in w.raw] == [roh]
@test
def alter_stand_faellt_durch():
    # 83cb47a7 (im Auto am 25.12.2026): open(ipod0, O_RDWR). Muss wie im Auto bei Zustand 2 stehen bleiben.
    # Gegenprobe O_RDONLY (0x1228: mov r1,#2 -> #0): hilft nur aus einem fremden Prozess, nicht aus mm-ipod.
    braucht('libkombinav-83cb47a7.so', 'kombinav-symbole-83cb47a7.so'); nm = symbole(H+'/alt/kombinav-symbole-83cb47a7.so')
    for nur_lesen, eigen, klappt in ((0, 1, 0), (0, 0, 0), (1, 1, 0), (1, 0, 1)):
        w = Welt(lib=ALT, nm=nm, eigener_prozess=bool(eigen)); s = w.s
        assert s.r32(BK+0x1228) == 0xe3a01002
        if nur_lesen: s.wr(BK+0x1228, struct.pack('<I', 0xe3a01000), True)
        s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.empfange(msg(0x1d02)); w.arbeite(2600)
        assert bool(w.raw) == bool(klappt) and w.dateien['/dev/shmem/kombinav.zustand'] == (b'3\n' if klappt else b'2\n')
        if not klappt: assert w.ipod_fehler == [ENOENT if eigen else EISDIR]*40
        print('   alt, %s, %s: %s' % ('O_RDONLY' if nur_lesen else 'O_RDWR', 'aus mm-ipod' if eigen else 'aus fremdem Prozess', 'gesendet' if klappt else 'nie gesendet, Zustand 2'))
@test
def start_erst_wenn_verbindung_bestaetigt():
    w = Welt(); w.s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.s.w32(w.dev+0x5c, 0); w.ident(); w.arbeite(40); assert ST not in w.dateien
    w.empfange(msg(0x1d02)); assert w.s.r32(w.dev+0x5c) == 2; w.arbeite(30); assert not w.raw and w.dateien[ST] == b'1   0  1\n'
    w.s.hook[BT+0x1e904] = lambda: w.ret(0)   # PPS-Meldung
    w.empfange(msg(0xaa05)); assert w.s.r32(w.dev+0x5c) == 3; w.arbeite(60); assert len(w.raw) == 1 and w.dateien[ST] == b'4   0  2\n'
@test
def start_fehler_werden_sichtbar():
    for rc, text in ((12, b'3  12  1\n'), (22, b'3  22  1\n'), (260, b'3 260  1\n'), (5000, b'3 999  1\n'), (0xffffffff, b'5   5  1\n')):
        w = Welt(); w.s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.empfange(msg(0x1d02))
        def senden(): w.s.w32(w.errno, 5); assert w.dateien[ST] == b'2   0  1\n'; w.ret(rc)
        w.s.hook[BT+0x101d4] = senden; w.arbeite(35); assert w.dateien[ST] == text, w.dateien[ST]; assert w.ring()[0]['zustand'] == 2
@test
def start_durch_die_ganze_sendekette():
    # Nichts abgekuerzt ausser dem USB-Transport: link_send_raw_message, link_send_pkt, Warteschlange, Quittung
    for quittung in (True, False):
        w = Welt(); s = w.s; s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.empfange(msg(0x1d02))
        del s.hook[BT+0xfe14]; draht = []; l = w.link; w.zurueck = 0; sperren = []
        s.w32(l+0x34, 0); s.w32(l+0x30, 0); s.wr(l+0x22, b'\4'); s.wr(l+0x1d, b'\4'); s.wr(l+0x1c, b'\3'); s.wr(l+0x18, struct.pack('<H', 1000)); s.w32(l+0x10, 0)
        s.w32(s.r32(w.host+0x40)+0x28, 0x50f00004)
        def draht_raus():
            assert not sperren, 'Sperre waehrend des Sendens'
            draht.append(s.rd(s.r[1], s.r[2])); w.ret(s.r[2])
        s.hook[0x50f00004] = draht_raus
        def lock(): assert s.r[0] not in sperren, 'doppelt gesperrt'; sperren.append(s.r[0]); w.ret(0)
        def unlock(): sperren.remove(s.r[0]); w.ret(0)
        s.hook[w.loese('pthread_mutex_lock')] = lock; s.hook[w.loese('pthread_mutex_unlock')] = unlock
        def warten(c, m, t, *a):
            if quittung: s.w32(m-4, 3); return 0     # Empfangsthread: Paket quittiert
            return 260
        w.c_pthread_cond_timedwait = warten; w.c_vsnprintf = lambda b, n, f, a: s.wr(b, b'\0') or 0
        s.hook[w.mm['ipod_log_threadid']] = lambda: w.ret(0); s.hook[w.mm['systime_ms']] = lambda: w.ret(w.zeit); w.c_rand = lambda *a: 7
        def zurueck(): w.zurueck += 1; w.ret(0)
        s.hook[BT+0x1db60] = zurueck
        w.arbeite(35); assert not sperren and s.r32(l+0x34) == 0 and s.r32(l+0x30) == 0 and w.zurueck == 1, 'Paket nicht zurueckgegeben'
        assert len(draht) == (1 if quittung else 3), len(draht)
        for d in draht:
            assert d[:2] == b'\xff\x5a' and struct.unpack('>H', d[2:4])[0] == len(d) == 34 and d[4] == 0x40 and d[7] == 1 and sum(d[:9]) & 255 == 0 and sum(d[9:]) & 255 == 0
            assert d[9:33] == VOLL
        assert w.dateien[ST] == (b'4   0  1\n' if quittung else b'3 260  1\n') and w.ring()[0]['zustand'] == (3 if quittung else 2)
@test
def ablehnung_fuehrt_zur_werksanmeldung():
    w = Welt(); w.geraet(); w.ident(); w.gesendet.clear()
    for k in range(5):
        assert w.empfange(msg(0x1d03, bytes.fromhex('0004001e'))) <= 0
        assert 30 not in dict(pruefe(w.gesendet[-1], 0x1d01))
    w.arbeite(5); assert '/dev/shmem/kombinav.abgelehnt' in w.dateien and w.ring()[0]['zustand'] == 5
    w.geraet(); w.ident(); assert 30 not in dict(pruefe(w.gesendet[-1], 0x1d01)); w.arbeite(100); assert not w.raw
@test
def neu_anstecken_zaehlt_generation():
    w = Welt(); w.s.hook[BT+0x5d74] = lambda: w.ret(0)
    for g in (1, 2, 3):
        w.geraet(); w.ident(); w.empfange(msg(0x1d02)); w.arbeite(40); assert len(w.raw) == g; w.empfange(msg(0x5201, b'x'*g)); w.arbeite(2)
        k, o = w.ring(); assert k['gen'] == g and o[-1] == (g, 0x5201, b'x'*g)
    assert len(w.threads) == 1
@test
def schreibfehler_werden_gezaehlt():
    w = Welt(); w.geraet(); w.ident(); w.arbeite(2); alt = w.c_pwrite
    w.c_pwrite = lambda f, b, n, o: -1 if n == 2048 else alt(f, b, n, o)
    for i in range(3): w.empfange(msg(0x5201, b'a'))
    w.arbeite(2); w.c_pwrite = alt; w.empfange(msg(0x5201, b'b')); w.arbeite(2); k, o = w.ring(); assert k['verworfen'] == 3 and k['seq'] == 1 and o[0][2] == b'b'
@test
def regulaeres_ende_loescht_strichliste():
    w = Welt(); w.dateien['/dev/shmem/kombinav.neu'] = b'x'; w.s.call(BK+NM['abbau']); assert '/dev/shmem/kombinav.neu' not in w.dateien
    w = Welt(env=None); w.dateien['/dev/shmem/kombinav.neu'] = b'x'; w.s.call(BK+NM['abbau']); assert '/dev/shmem/kombinav.neu' in w.dateien
@test
def in_fremdem_programm_wirkungslos():
    w = Welt(mod=False); w.mm = {k: v for k, v in w.mm.items() if k != 'ipod_log'}; k, ia = lade(w.s, LIB, BK, w.loese); w.s.call(w.s.r32(ia[0])); assert not w.threads and w.s.r32(BT+0xab070+0x52*12+8) == 0
@test
def ueberlauf_und_uebergroesse():
    w = Welt(); w.geraet(); w.ident()
    for i in range(146): assert w.empfange(msg(0x5202, bytes([i]))) <= 0
    assert w.empfange(msg(0x5202, b'z'*2017)) <= 0; w.arbeite(2); k, o = w.ring(); assert len(o) == 128 and k['verworfen'] == 19
    for r in range(5):
        for i in range(30): w.empfange(msg(0x5202, bytes([r, i])))
        w.arbeite(2)
    k, o = w.ring(); assert k['seq'] == 278 and o[-1][2] == b'\4\x1d' and len(o) == 128
@test
def dateifehler_und_threadfehler():
    w = Welt(); w.schreibfehler = True; w.s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.empfange(msg(0x1d02))
    for i in range(100): w.empfange(msg(0x5201, b'a')); w.arbeite(1)
    w.arbeite(100)
    w = Welt(); w.pthread_rc = 11; w.geraet(); w.ident(); assert 30 not in dict(pruefe(w.gesendet[0], 0x1d01))
@test
def strichliste_wird_nach_20_s_geloescht():
    w = Welt(); w.dateien['/dev/shmem/kombinav.neu'] = b'xx\n'; w.geraet(); w.ident(); w.arbeite(195); assert '/dev/shmem/kombinav.neu' in w.dateien; w.arbeite(10); assert '/dev/shmem/kombinav.neu' not in w.dateien
@test
def ausfuehrliches_protokoll_des_treibers():
    # MediaHandler startet mm-ipod mit -vvvvvv: print_packet schlaegt jede Nachricht in der Tabelle nach
    w = Welt(); w.geraet(); w.ident(); z = random.Random(3); basis = w.heap
    w.c_vsnprintf = lambda b, n, f, a: w.s.wr(b, b'\0') or 0
    for i in range(300):
        w.heap = basis; b = z.randbytes(z.choice((0, 3, 4, 50, 700))) if i % 2 else struct.pack('>HHH', 6, 0, 16)*z.randrange(1, 40)
        m = msg(z.choice((0x5200, 0x5201, 0x5202, 0x5203, 0x5204, 0x5205, 0x52ff)), b); n = 10+len(m); raw = w.halde(n)
        w.s.wr(raw, bytes([0xff, 0x5a])+struct.pack('>H', n)+bytes([0x40, 1, 0, 1, 0])+m+b'\0'); p = w.halde(0x40)
        w.s.w32(p+0x18, raw); w.s.w32(p+0x1c, n); w.s.w32(p+0x20, 4096); w.s.w32(p+0x24, raw+9); w.s.wr(p+0x28, struct.pack('<H', n-10))
        w.s.call(BT+0x1eaf8, w.dev, p)
@test
def sd_notschalter_im_laufenden_betrieb():
    for sd in ('/sdc1', '/sdc2'):
        w = Welt(); w.geraet(); w.ident(); w.arbeite(25); assert w.ring()[0]['zustand'] == 1; w.dateien[sd+'/kombimod-aus'] = b''; w.arbeite(35)
        assert '/dev/shmem/kombinav.abgelehnt' in w.dateien and w.ring()[0]['zustand'] == 5
        s = w.ring()[0]['seq']; assert w.empfange(msg(0x5201, b'a')) <= 0; w.arbeite(12); assert w.ring()[0]['seq'] == s; w.geraet(); w.ident(); assert 30 not in dict(pruefe(w.gesendet[-1], 0x1d01))
@test
def zustand_als_text():
    Z = '/dev/shmem/kombinav.zustand'; w = Welt(); w.s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.arbeite(12); assert w.dateien[Z] == b'1\n'
    w.empfange(msg(0x1d02)); w.arbeite(12); assert w.dateien[Z] == b'2\n'; w.arbeite(25); assert w.dateien[Z] == b'3\n'
    w.empfange(msg(0x5201, b'a')); w.arbeite(12); assert w.dateien[Z] == b'4\n'; w.dateien['/sdc1/kombimod-aus'] = b''; w.arbeite(35); assert w.dateien[Z] == b'5\n'
    w.empfange(msg(0x5201, b'a')); w.arbeite(12); assert w.dateien[Z] == b'5\n' and w.ring()[0]['zustand'] == 5
@test
def start_wird_begrenzt_wiederholt():
    w = Welt(); w.s.hook[BT+0x5d74] = lambda: w.ret(0); w.geraet(); w.ident(); w.empfange(msg(0x1d02)); w.sendrc = 260; w.arbeite(4000); assert len(w.raw) == 40, len(w.raw); assert [x for _, x in w.raw] == ([VOLL]*2+[EINFACH])*13+[VOLL]; assert w.dateien[ST] == b'3 260 40\n' and w.ring()[0]['zustand'] == 2
@test
def kleiner_paketpuffer():
    a = Welt(mod=False); a.geraet(); a.ident(); g = len(a.gesendet[0])
    for kap in list(range(g+20, g+150, 13)):
        w = Welt(); w.kap = kap; w.geraet(); w.ident(); p = dict(pruefe(w.gesendet[0], 0x1d01)) if w.gesendet else None
        if p and 30 not in p: assert w.gesendet[0] == a.gesendet[0]
@test
def zufallsnachrichten():
    z = random.Random(5); w = Welt(); w.geraet(); w.ident(); w.s.hook[BT+0x5d74] = lambda: w.ret(0); basis = w.heap; n = 0
    for i in range(6000):
        w.heap = basis; m = bytearray(msg(z.choice((0x5201, 0x5202, 0x5204, 0x5200, 0x5203, 0x5205, 0x52ff)), z.randbytes(z.choice((0, 1, 5, 40, 300, 1200, 2016, 2100)))))
        if z.random() < .4: m[2:4] = z.randbytes(2)
        if z.random() < .1: m[:2] = z.randbytes(2)
        rc = w.empfange(bytes(m)); rc -= (1 << 32) if rc >> 31 else 0
        # echte Fehler waeren Zugriffsfehler (Ausnahme). Positiv = Puffer ginge verloren: nur bei unbekannten IDs erlaubt
        if rc > 0: assert m[5] not in (1, 2, 4), (rc, m[:8].hex())
        if i % 20 == 19: w.arbeite(1)
    w.arbeite(2); w.ring()
@test
def takt_alter_stand_zeigt_rueckstand():
    # Stand im Auto (4149014d): Ein einziges Zusammentreffen, danach kommt jede Nachricht einzeln im 2-s-Takt.
    braucht('libkombinav-4149014d.so', 'symbole-4149014d.so'); import takt
    z = takt.fahrt(alt=True); ab = [b[0]-a[0] for a, b in zip(z.fertig[4:], z.fertig[5:])]
    print('   alt: %d Nachrichten in 62 s, Abstand %.0f bis %.0f ms, Alter zuletzt %.0f s, Wiederholungen %d' % (len(z.fertig), min(ab), max(ab), z.fertig[-1][1]/1000, z.wdh))
    assert len(ab) > 20 and all(2000 < x < 2020 for x in ab) and z.fertig[-1][1] > 25000 and len(z.warte) > 25 and set(z.folge) == {1}
@test
def takt_neuer_stand_ohne_rueckstand():
    import takt
    for saat, stoer in ((1, 1), (2, 3), (3, 0)):
        z = takt.fahrt(alt=False, saat=saat, stoer=stoer); m = [t for t, a in z.fertig[3:30]]
        print('   neu: %d Nachrichten, 27 Manoever nach %.2f s, groesstes Alter %.2f s, Wiederholungen %d, Aufrufe je Weckruf hoechstens %d' % (len(z.fertig), (m[-1]-300)/1000, max(a for t, a in z.fertig)/1000, z.wdh, max(z.folge)))
        assert len(z.fertig) == 3+27+61 and m[-1] < 1000 and max(a for t, a in z.fertig) < 500 and not z.wdh and z.reste() == (0, 0) and not z.sperrfehler
        k, o = z.w.ring(); assert k['verworfen'] == 0 and [x[1] for x in o].count(0x5202) == 27 and k['seq'] == 91
        d = z.w.dateien['/dev/shmem/kombinav.ring']; n, h, g = struct.unpack('>3I', d[36:48]); assert (n > 0) == (stoer > 0) and g == 0
        if stoer: assert z.w.dateien['/dev/shmem/kombinav.pakete'] == b'%7d %7d %7d\n' % (n, h, g)
@test
def nachlesen_nur_nach_annahme():
    # Verbindungsaufbau, Ablehnung, Notschalter, fremder Transport, halb aufgebaute Verbindung: genau ein Aufruf wie ab Werk
    import takt
    def zwei(vor=None, annahme=True):
        z = takt.Strecke(annahme=annahme); vor and vor(z); n = z.nummer(); z.rein(takt.bau(n+1, takt.status(1))+takt.bau(n+2, takt.status(2)))
        while z.q and z.folge == []: z.t, _, f = takt.heapq.heappop(z.q); f()
        return z.folge, z.nummer()-n & 255, z
    a = zwei(); assert a[0] == [2] and a[1] == 2, a[:2]
    def notschalter(z): z.w.dateien['/sdc2/kombimod-aus'] = b''; z.w.arbeite(25)
    def abgelehnt(z): z.s.w32(BK+NM['aus'], 2)
    def fremd(z): z.s.hook[0x50f00258] = lambda: z.w.ret(z.w.c_memcpy(z.s.r[1], z.puffer, z.s.r32(z.usb+0x7c)) and z.s.r32(z.usb+0x7c)); z.s.map(0x50f00000, 0x1000, name='fremd'); z.s.w32(z.utp+0x2c, 0x50f00258)
    for name, vor, an in (('nicht angenommen', None, False), ('Bit 0 fehlt', lambda z: z.s.w32(z.l+0x10, 2), True), ('Notschalter', notschalter, True), ('abgelehnt', abgelehnt, True), ('fremder Transport', fremd, True), ('Werksanmeldung', lambda z: z.s.w32(BK+NM['akzeptiert'], 0), True)):
        f, n, z = zwei(vor, an); assert f == [1] and n == 1, (name, f, n)
    # neue Anmeldung laeuft, 0x1d02 steht noch aus: nicht nachlesen
    def neu_angemeldet(z): g = z.s.r32(BK+NM['generation']); z.s.w32(BK+NM['generation'], g+1)
    f, n, z = zwei(neu_angemeldet); assert f == [1] and n == 1, (f, n)
    # Ablehnung oder Notschalter mitten im Nachlesen: sofort Schluss
    z = takt.Strecke(); n = z.nummer(); echt = z.s.hook[BT+0x1fe04]
    def mitten():
        echt()
        if z.aufrufe == 2: z.s.w32(BK+NM['aus'], 2)
        z.s.hook[BT+0x1fe04] = mitten
    z.s.hook[BT+0x1fe04] = mitten; z.rein(b''.join(takt.bau(n+i, takt.status(i)) for i in range(1, 6))); z.laufe(z.t+20, False); assert z.folge == [2] and z.nummer() == n+2 & 255, z.folge
    z = takt.Strecke(); z.s.w32(z.usb+0x88, 1); n = z.nummer(); z.rein(takt.bau(n+1, takt.status(1))+takt.bau(n+2, takt.status(2))); z.laufe(z.t+20, False); assert z.folge == [1]   # wird gerade beendet
@test
def nachlesen_einzelfaelle():
    import takt
    b, st = takt.bau, takt.status
    def los(z, ms=20): z.folge.clear(); z.laufe(z.t+ms, False); assert not z.gehalten and not z.sperrfehler, z.sperrfehler; return z.folge
    # P2 liegt noch im Linkpuffer, P3 im USB-Puffer, ein Weckruf: alle drei
    z = takt.Strecke(); n = z.nummer(); z.s.w32(BK+NM['aus'], 1); z.rein(b(n+1, st(1))+b(n+2, st(2))); assert los(z) == [1]; z.s.w32(BK+NM['aus'], 0)
    z.rein(b(n+3, st(3))); assert los(z) == [2] and z.nummer() == n+3 & 255 and z.reste() == (0, 0)
    # halbes Paket: bleibt liegen, Rest kommt spaeter. Zuerst ein leeres Lesen, dann Schluss
    p = b(n+4, st(4)); z.rein(p[:40]); assert los(z) == [2] and z.nummer() == n+3 & 255; z.rein(p[40:]); los(z); assert z.nummer() == n+4 & 255 and z.reste() == (0, 0)
    # kaputtes Paket, dahinter ein gutes: das gute kommt an
    k = bytearray(b(n+5, st(5))); k[-1] ^= 1; z.rein(bytes(k)+b(n+5, st(5))); los(z); assert z.nummer() == n+5 & 255, (z.nummer(), n, z.folge)
    # nur eine Quittung und einzelne Pakete: kein zusaetzlicher Aufruf
    z.rein(takt.quittung(n+5)); assert los(z) == [1]; z.rein(b(n+6, st(6))); assert los(z) == [1]
    # 60 Pakete auf einmal: Grenze 32 je Weckruf, keines geht verloren
    m = z.nummer(); z.rein(b''.join(b(m+i, st(i)) for i in range(1, 61))); assert los(z) == [32] and z.nummer() == m+32 & 255
    z.rein(b(m+61, st(61))); assert los(z) == [29] and z.nummer() == m+61 & 255 and z.reste() == (0, 0)
    z.w.arbeite(1); d = z.w.dateien['/dev/shmem/kombinav.ring']; assert struct.unpack('>I', d[44:48])[0] == 1
    # errno und Rueckgabewert bleiben die des ersten Werksaufrufs, auch wenn danach nachgelesen wird
    s = z.s; echt = s.hook.pop(BT+0x1fe04); folge = [(77, M), (5, 0), (6, 0)]; s.w32(z.usb+0x7c, 30)
    def werk(): e, rc = folge.pop(0); s.w32(z.w.errno, e); s.w32(z.usb+0x7c, len(folge)*10-10 if folge else 0); z.w.ret(rc)
    s.hook[BT+0x1fe04] = werk; rc = s.call(s.r32(z.d+0x20), z.d); assert rc == M and s.r32(z.w.errno) == 77 and len(folge) == 1, (rc, folge)
@test
def nachlesen_haelt_nie_eine_sperre():
    # Zufallsstrom: zerstueckelt, doppelt, kaputt, Quittungen. Vor jedem Werksaufruf und nach jedem Weckruf ist keine Sperre gehalten.
    import takt
    z = takt.Strecke(); r = random.Random(9); basis = None
    for i in range(400):
        n = z.nummer(); d = b''
        for k in range(r.randrange(1, 5)):
            p = takt.bau(n+r.choice((1, 1, 1, 0, 2))+k, takt.status(i)); x = r.random()
            if x < .1: p = p[:r.randrange(len(p))]
            elif x < .2: p = bytearray(p); p[r.randrange(len(p))] ^= 1 << r.randrange(8); p = bytes(p)
            elif x < .3: p = takt.quittung(n)
            d += p
        z.rein(d); z.laufe(z.t+15, False); assert not z.sperrfehler and not z.gehalten, i
        if z.s.r32(z.usb+0x7c): assert z.folge[-1] == 32 or z.reste()[0], (i, z.reste())
        if i % 40 == 39: z.w.arbeite(1); z.w.heap = max(z.w.heap, 0)
    print('   %d Weckrufe, %d Aufrufe' % (len(z.folge), sum(z.folge)))
if __name__ == '__main__':
    f = 0; n = 0
    for t in T:
        if len(sys.argv) > 1 and sys.argv[1] not in t.__name__: continue
        n += 1
        try: t(); print('OK    ', t.__name__)
        except Uebersprungen as e: print('OK     ', t.__name__, '(uebersprungen: %s)' % e)
        except Exception as e:
            import traceback; f += 1; print('FEHLER', t.__name__, type(e).__name__, e); traceback.print_exc(limit=-3)
    if not n: print('FEHLER kein passender Test'); f = 1
    print('Fehler:', f); sys.exit(bool(f))
