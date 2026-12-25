# Baut dateien/libkombinav.so (ARMv7, QNX 6.5) und prueft das Ergebnis. Aufruf: python -I bauen_nativ.py
import os, re, struct, subprocess, sys, tempfile, zlib
H = os.path.dirname(os.path.abspath(__file__)); P = os.path.dirname(os.path.dirname(H))
B = os.path.join(P, 'tools', 'armgcc', 'bin', 'arm-none-eabi-')
def lauf(w, *a):
    r = subprocess.run([B + w + '.exe', *a], capture_output=True, text=True)
    if r.returncode or (w == 'gcc' and r.stderr.strip()): sys.exit(w + ': ' + r.stderr + r.stdout)
    return r.stdout
TREIBER = os.path.join(P, 'firmware-dump', 'p0231d', 'extbin', 'lib_ipod-drvr-iap2.so')
t = open(TREIBER, 'rb').read()
assert zlib.crc32(t) == 0x5cd6589e and len(t) == 731311
assert t[0x10954:0x10958] == struct.pack('<I', 0xebffd025)
assert struct.unpack('<I', t[0xa7dc8-0xa7c80+0xa6c80:][:4])[0] == 0x1fe04
u = open(os.path.join(P, 'work', 'ex3', 'lib_ipod-transport-usbdevice.so'), 'rb').read(); x = 0
for i in range(0x1258, 0x136c, 4): x = ((x << 5 | x >> 27)+struct.unpack_from('<I', u, i)[0]) & 0xffffffff
assert '#define TRANSPORT_SUMME 0x%08xu' % x in open(os.path.join(H, 'native', 'kombinav.c'), encoding='utf-8').read()
os.makedirs(os.path.join(H, 'dateien'), exist_ok=True)
Z = os.path.join(H, 'dateien', 'libkombinav.so')
C = ['-std=gnu11', '-O2', '-marm', '-march=armv7-a', '-mfloat-abi=soft', '-mno-unaligned-access', '-fPIC',
     '-fvisibility=hidden', '-ffreestanding', '-fno-builtin', '-fno-stack-protector', '-fno-unwind-tables',
     '-fno-asynchronous-unwind-tables', '-fno-strict-aliasing', '-Wall', '-Wextra', '-Werror']
q = open(os.path.join(H, 'native', 'kombinav.c'), encoding='utf-8').read()
ext = re.findall(r'^extern [^;(]*?\*?(\w+)\((?!\*)', q, re.M)
with tempfile.TemporaryDirectory() as d:
    j = lambda n: os.path.join(d, n)
    open(j('stub.c'), 'w').write(''.join('void %s(void){}\n' % n for n in ext))
    lauf('gcc', '-marm', '-march=armv7-a', '-fPIC', '-ffreestanding', '-fno-builtin', '-shared', '-nostdlib',
         '-Wl,-soname,libc.so.3,--hash-style=sysv', j('stub.c'), '-o', j('libc.so'))
    lauf('gcc', *C, '-c', os.path.join(H, 'native', 'kombinav.c'), '-o', j('k.o'))
    for s, ziel in (('', os.path.join(H, 'test', 'kombinav-symbole.so')), ('-s,', Z)): lauf('gcc', '-marm', '-march=armv7-a', '-mfloat-abi=soft', '-shared', '-nostdlib',
         '-Wl,'+s+'-z,defs,-z,text,-z,max-page-size=0x1000,--hash-style=sysv,--build-id=none,-soname,libkombinav.so',
         j('k.o'), j('libc.so'), '-o', ziel)
print(lauf('readelf', '-lWd', Z)); print(lauf('readelf', '-rW', Z))
d = open(Z, 'rb').read(); print('libkombinav.so', '%08x %d' % (zlib.crc32(d), len(d)))

ck = lambda p: '%08x %d' % (lambda b: (zlib.crc32(b), len(b)))(open(p, 'rb').read())
g = os.path.join(H, 'gemeinsam-nativ.sh'); s = open(g, newline='').read()
for n, p in (('KN_MH_CK', os.path.join(P, 'work', 'ex2', 'bin_MediaHandler')), ('KN_LIB_CK', Z), ('KN_START_CK', os.path.join(H, 'dateien', 'mm-ipod'))):
    s = re.sub(n+'="[^"]*"', '%s="%s"' % (n, ck(p)), s)
open(g, 'w', newline='').write(s)
