# Dynamische Symbole ueber PT_DYNAMIC (auch bei gestrippten IFS-Dateien): dyn.py DATEI [FUNKTION N_INSN]...
import sys,struct,capstone
d=open(sys.argv[1],'rb').read()
phoff,=struct.unpack_from('<I',d,0x1c); n,=struct.unpack_from('<H',d,0x2c)
ph=[struct.unpack_from('<IIIIIIII',d,phoff+32*i) for i in range(n)]
def off(a):
    for p in ph:
        if p[0]==1 and p[2]<=a<p[2]+p[4]: return a-p[2]+p[1]
dy=[p for p in ph if p[0]==2][0]; T={}
for i in range(0,dy[4],8):
    t,v=struct.unpack_from('<II',d,dy[1]+i)
    if t==0: break
    T.setdefault(t,[]).append(v)
st=off(T[5][0]); sy=off(T[6][0]); ha=off(T[4][0]); cnt=struct.unpack_from('<I',d,ha+4)[0]
def s(o): return d[st+o:d.index(b'\0',st+o)].decode('latin1')
S=[(lambda x:(s(x[0]),)+x[1:])(struct.unpack_from('<IIIBBH',d,sy+16*i)) for i in range(cnt)]
B={x[0]:x for x in S if x[5]}
N={x[1]:x[0] for x in S if x[5]}
if len(sys.argv)==2:
    print('NEEDED',[s(v) for v in T.get(1,[])],'SONAME',[s(v) for v in T.get(14,[])],'phdr',[(hex(p[0]),hex(p[2]),hex(p[5]),p[6]) for p in ph])
    for x in S: print(x[0],hex(x[1]),x[2],'def' if x[5] else 'UND')
md=capstone.Cs(capstone.CS_ARCH_ARM,capstone.CS_MODE_ARM)
for i in range(2,len(sys.argv),2):
    a=B[sys.argv[i]][1]; print('==',sys.argv[i],hex(a),B[sys.argv[i]][2])
    for k in range(int(sys.argv[i+1])):
        l=list(md.disasm(d[off(a):off(a)+4],a))
        if l:
            x=l[0]; t=''
            if x.op_str.startswith('#0x') and x.mnemonic.startswith('b'): t=' ; '+N.get(int(x.op_str[1:],16),'')
            print(hex(a),x.mnemonic,x.op_str+t)
        else: print(hex(a),'.word',hex(struct.unpack_from('<I',d,off(a))[0]))
        a+=4
