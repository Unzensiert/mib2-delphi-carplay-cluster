# Kleiner ARM-A32-Interpreter (nur Ganzzahl) zum Pruefen von libkombinav.so gegen den echten Treiber.
# Fuehrt nichts nativ aus. Jeder Zugriff ausserhalb zugeteilter Bereiche ist ein Fehler (wie SIGSEGV).
import struct
M = 0xffffffff
class Fehler(Exception): pass
class Sim:
    def __init__(s):
        s.seg = []; s.r = [0]*16; s.n = s.z = s.c = s.v = 0; s.hook = {}; s.schritte = 0; s.ex = None
    def map(s, a, n, w=True, name=''):
        for b, d, _, m in s.seg: assert a+n <= b or a >= b+len(d), (name, m)
        s.seg.append((a, bytearray(n), w, name)); return a
    def _f(s, a, n, w):
        for b, d, wr, name in s.seg:
            if b <= a and a+n <= b+len(d):
                if w and not wr: raise Fehler('Schreiben in Nur-Lese-Bereich %s %#x pc=%#x' % (name, a, s.r[15]))
                return d, a-b
        raise Fehler('Zugriff ausserhalb %#x (%d) pc=%#x' % (a, n, s.r[15]))
    def rd(s, a, n): d, o = s._f(a, n, 0); return bytes(d[o:o+n])
    def wr(s, a, b, roh=False):
        if not b: return
        d, o = s._f(a, len(b), not roh); d[o:o+len(b)] = b
    def r32(s, a): return struct.unpack('<I', s.rd(a, 4))[0]
    def w32(s, a, v): s.wr(a, struct.pack('<I', v & M))
    def cstr(s, a):
        o = b''
        while 1:
            c = s.rd(a, 1)
            if c == b'\0': return o.decode('latin1')
            o += c; a += 1
    def call(s, f, *args, lr=0xfffffff0, limit=3000000):
        alt = list(s.r); s.r[:4] = (list(args)+[0]*4)[:4]
        sp = s.r[13]
        for i, x in enumerate(args[4:]): s.w32(sp-32+4*i, x)
        if len(args) > 4: s.r[13] = sp-32
        s.r[14] = lr; s.r[15] = f; k = 0
        while s.r[15] != lr:
            s.step(); k += 1
            if k > limit: raise Fehler('Endlosschleife pc=%#x' % s.r[15])
        for i in list(range(4, 12)):
            if s.r[i] != alt[i]: raise Fehler('Register r%d nicht erhalten' % i)
        x = s.r[0]; s.r = alt; return x
    def cond(s, c):
        r = [s.z, s.c, s.n, s.v, s.c and not s.z, s.n == s.v, not s.z and s.n == s.v, 1][c >> 1]
        return bool(r) if c == 14 or not c & 1 else not r
    def shift(s, v, t, n, imm):
        c = s.c
        if imm:
            if t == 0 and n == 0: return v, c
            if t in (1, 2) and n == 0: n = 32
            if t == 3 and n == 0: return (c << 31 | v >> 1) & M, v & 1
        elif n == 0: return v, c
        if t == 0: return ((v << n) & M, v >> (32-n) & 1) if n <= 32 else (0, 0)
        if t == 1: return (v >> n, v >> (n-1) & 1) if n <= 32 else (0, 0)
        if t == 2:
            x = v-(1 << 32) if v >> 31 else v; n = min(n, 32); return (x >> n) & M, (x >> (n-1)) & 1
        n &= 31; y = (v >> n | v << (32-n)) & M if n else v; return y, y >> 31
    def add(s, a, b, c):
        u = a+b+c; r = u & M; return r, u >> 32, (~(a ^ b) & (a ^ r)) >> 31 & 1
    def step(s):
        r = s.r; pc = r[15]
        if pc in s.hook:
            s.hook[pc](); return
        if pc & 3: raise Fehler('Thumb/unausgerichtet %#x' % pc)
        i = s.r32(pc); s.schritte += 1; r[15] = pc+8; nx = pc+4; co = i >> 28
        def bad(): raise Fehler('Befehl %08x bei %#x nicht unterstuetzt' % (i, pc))
        if co == 15:
            if i & 0xfffffff0 in (0xf57ff050, 0xf57ff040, 0xf57ff060): r[15] = nx; return
            if i & 0xfd70f000 == 0xf550f000: r[15] = nx; return  # pld
            bad()
        if not s.cond(co): r[15] = nx; return
        op = i >> 25 & 7; rn, rd, rm = i >> 16 & 15, i >> 12 & 15, i & 15
        def setpc(v):
            nonlocal nx
            if v & 1: raise Fehler('Sprung nach Thumb %#x von %#x' % (v, pc))
            nx = v
        if op == 5:
            o = i & 0xffffff; o -= (1 << 24) if o >> 23 else 0
            if i >> 24 & 1: r[14] = pc+4
            nx = (pc+8+4*o) & M
        elif op == 4:
            rl = [k for k in range(16) if i >> k & 1]; a = r[rn]; n = 4*len(rl); u, p, w, l = i >> 23 & 1, i >> 24 & 1, i >> 21 & 1, i >> 20 & 1
            if i >> 22 & 1: bad()
            st = a+(4 if p else 0) if u else a-n+(0 if p else 4)
            vals = [r[k] if k != 15 else pc+8 for k in rl]
            if w: r[rn] = (a+n if u else a-n) & M
            for j, k in enumerate(rl):
                if l:
                    v = s.r32(st+4*j)
                    if k == 15: setpc(v)
                    else: r[k] = v
                else: s.w32(st+4*j, vals[j])
        elif op in (2, 3) and not (op == 3 and i >> 4 & 1):
            o = i & 0xfff if op == 2 else s.shift(r[rm], i >> 5 & 3, i >> 7 & 31, 1)[0]
            u, p, b, w, l = i >> 23 & 1, i >> 24 & 1, i >> 22 & 1, i >> 21 & 1, i >> 20 & 1
            a = r[rn]; e = (a+o if u else a-o) & M; ad = e if p else a
            v = r[rd] if rd != 15 else pc+8
            if not p or w: r[rn] = e
            if l:
                x = s.rd(ad, 1)[0] if b else s.r32(ad)
                if rd == 15: setpc(x)
                else: r[rd] = x
            elif b: s.wr(ad, bytes([v & 255]))
            else: s.w32(ad, v)
        elif op == 3:
            k = i >> 20 & 31; h = i >> 5 & 7
            if i & 0x0fb003f0 == 0x06a00070 or i & 0x0f8003f0 == 0x06800070:  # sxtb/uxtb/sxth/uxth(+add)
                t = i >> 20 & 7; x = s.shift(r[rm], 3, (i >> 10 & 3)*8, 0)[0]
                x = {2: x & 255, 3: x & 65535, 6: x & 255, 7: x & 65535}[t] if t in (2, 3, 6, 7) else bad()
                if t == 2 and x >> 7: x |= 0xffffff00
                if t == 3 and x >> 15: x |= 0xffff0000
                r[rd] = (x+(r[rn] if rn != 15 else 0)) & M
            elif i & 0x0fff0ff0 == 0x06bf0f30: r[rd] = int.from_bytes(r[rm].to_bytes(4, 'little'), 'big')
            elif i & 0x0fff0ff0 == 0x06bf0fb0: x = r[rm]; r[rd] = (x & 0xff00ff) << 8 | x >> 8 & 0xff00ff
            elif i & 0x0fe00070 == 0x07e00050: r[rd] = r[rm] >> (i >> 7 & 31) & ((1 << (k & 31 and (i >> 16 & 31))+1)-1)
            elif i & 0x0fe00070 == 0x07c00010:
                lsb, msb = i >> 7 & 31, i >> 16 & 31; m = ((1 << (msb-lsb+1))-1) << lsb
                r[rd] = r[rd] & ~m & M | ((r[rm] if rm != 15 else 0) << lsb & m)
            else: bad()
        elif op in (0, 1):
            if op == 0 and i & 0x90 == 0x90:
                sh = i >> 5 & 3
                if sh == 0:
                    k = i >> 21 & 7; rs = i >> 8 & 15
                    if i >> 24 & 15 == 0:
                        if k in (0, 1): r[rn] = (r[rm]*r[rs]+(r[rd] if k == 1 else 0)) & M; x = r[rn]
                        elif k == 3: r[rn] = (r[rd]-r[rm]*r[rs]) & M; x = r[rn]
                        elif k in (4, 5):
                            x = r[rm]*r[rs]+((r[rn] << 32 | r[rd]) if k == 5 else 0); r[rd] = x & M; r[rn] = x >> 32 & M
                        elif k == 6:  # smull
                            vz = lambda v: v-(1 << 32) if v >> 31 else v
                            x = vz(r[rm])*vz(r[rs]); r[rd] = x & M; r[rn] = x >> 32 & M
                        else: bad()
                        if i >> 20 & 1: s.n, s.z = x >> 31 & 1, int(x == 0)
                    elif i >> 23 & 3 == 3:
                        if i >> 20 & 1: r[rd] = s.r32(r[rn]) if i >> 21 & 3 == 0 else s.rd(r[rn], 1)[0] if i >> 21 & 3 == 2 else bad(); s.ex = r[rn]
                        else:
                            ok = s.ex == r[rn]; s.ex = None
                            if ok: s.w32(r[rn], r[rm]) if i >> 21 & 3 == 0 else s.wr(r[rn], bytes([r[rm] & 255]))
                            r[rd] = 0 if ok else 1
                    else: bad()
                else:
                    o = (i >> 4 & 0xf0 | i & 15) if i >> 22 & 1 else r[rm]
                    u, p, w, l = i >> 23 & 1, i >> 24 & 1, i >> 21 & 1, i >> 20 & 1
                    a = r[rn]; e = (a+o if u else a-o) & M; ad = e if p else a
                    v = r[rd]
                    if not p or w: r[rn] = e
                    if l:
                        x = int.from_bytes(s.rd(ad, 1 if sh == 2 else 2), 'little')
                        if sh == 2 and x >> 7: x |= 0xffffff00
                        if sh == 3 and x >> 15: x |= 0xffff0000
                        r[rd] = x
                    elif sh == 1: s.wr(ad, struct.pack('<H', v & 65535))
                    elif sh == 2: r[rd] = s.r32(ad); r[rd+1] = s.r32(ad+4)
                    else: v2 = r[rd+1]; s.w32(ad, v); s.w32(ad+4, v2)
            elif i & 0x0ff000f0 == 0x01200010: setpc(r[rm])
            elif i & 0x0ff000f0 == 0x01200030: t = r[rm]; r[14] = pc+4; setpc(t)
            elif i & 0x0ff000f0 == 0x01600010: r[rd] = 32-r[rm].bit_length()
            elif i & 0x0ff00000 == 0x03000000: r[rd] = i >> 4 & 0xf000 | i & 0xfff
            elif i & 0x0ff00000 == 0x03400000: r[rd] = r[rd] & 0xffff | (i >> 4 & 0xf000 | i & 0xfff) << 16
            elif i & 0x0fffffff == 0x0320f000: pass
            else:
                k = i >> 21 & 15; S = i >> 20 & 1
                if 8 <= k <= 11 and not S: bad()
                if op == 1:
                    rot = (i >> 8 & 15)*2; b = i & 255
                    if rot: b = (b >> rot | b << (32-rot)) & M; sc = b >> 31
                    else: sc = s.c
                elif i >> 4 & 1: b, sc = s.shift(r[rm], i >> 5 & 3, r[i >> 8 & 15] & 255, 0)
                else: b, sc = s.shift(r[rm], i >> 5 & 3, i >> 7 & 31, 1)
                a = r[rn]; ar = None
                if k in (0, 8): x = a & b
                elif k in (1, 9): x = a ^ b
                elif k in (2, 10): ar = s.add(a, ~b & M, 1)
                elif k == 3: ar = s.add(b, ~a & M, 1)
                elif k in (4, 11): ar = s.add(a, b, 0)
                elif k == 5: ar = s.add(a, b, s.c)
                elif k == 6: ar = s.add(a, ~b & M, s.c)
                elif k == 7: ar = s.add(b, ~a & M, s.c)
                elif k == 12: x = a | b
                elif k == 13: x = b
                elif k == 14: x = a & ~b & M
                else: x = ~b & M
                if ar: x, c, v = ar
                if S:
                    if rd == 15 and not 8 <= k <= 11: bad()
                    s.n, s.z = x >> 31, int(x == 0)
                    if ar: s.c, s.v = c, v
                    else: s.c = sc
                if not 8 <= k <= 11:
                    if rd == 15: setpc(x)
                    else: r[rd] = x
        else: bad()
        r[15] = nx

def lade(s, pfad, basis, loese, eager=True):
    """ELF laden, Relokationen anwenden. loese(name) -> Adresse oder None. Rueckgabe: Symbole."""
    d = open(pfad, 'rb').read(); ph = [struct.unpack_from('<8I', d, struct.unpack_from('<I', d, 28)[0]+32*i) for i in range(struct.unpack_from('<H', d, 44)[0])]
    off = lambda a: next(p[1]+a-p[2] for p in ph if p[0] == 1 and p[2] <= a < p[2]+p[4])
    for p in ph:
        if p[0] == 1:
            s.map(basis+p[2], p[5], bool(p[6] & 2), pfad[-20:]+(' RW' if p[6] & 2 else ' RX'))
            s.wr(basis+p[2], d[p[1]:p[1]+p[4]], True)
    dy = next(p for p in ph if p[0] == 2); T = {}
    for i in range(0, dy[4], 8):
        t, v = struct.unpack_from('<2I', d, dy[1]+i)
        if not t: break
        T[t] = v
    st, sy = off(T[5]), off(T[6]); sym = []
    for i in range(struct.unpack_from('<I', d, off(T[4])+4)[0]):
        n, v, sz, info, o, sh = struct.unpack_from('<IIIBBH', d, sy+16*i)
        sym.append((d[st+n:d.index(b'\0', st+n)].decode(), v, sh, info >> 4))
    S = {n: basis+v for n, v, sh, b in sym if sh}
    for ta, ts in ((17, 18), (23, 2)):
        for k in range(0, T.get(ts, 0), 8):
            o, inf = struct.unpack_from('<2I', d, off(T[ta])+k); t = inf & 255; n, v, sh, bind = sym[inf >> 8]; a = basis+o
            if t == 23: s.w32(a, s.r32(a)+basis); continue
            if t == 20:  # COPY
                if n == '_Ctype': s.w32(a, s.r32(loese(n)))
                continue
            z = basis+v if sh else loese(n)
            if z is None:
                assert bind == 2, 'unaufgeloest: '+n; z = 0
            if t in (21, 22): s.w32(a, z)
            elif t == 2: s.w32(a, s.r32(a)+z)
            else: raise AssertionError(t)
    return S, (basis+T[25], T[27]//4) if 25 in T else None
