import struct,sys
from capstone import *
from capstone.arm import *
D=open('firmware-dump/p0231d/extbin/lib_ipod-drvr-iap2.so','rb').read()
funcs=[]; names={}
for l in open('work/drv-syms.txt'):
    p=l.split()
    if len(p)>=6:
        v=int(p[0],16); sz=int(p[1]); typ=int(p[2])
        names.setdefault(v&~1,p[5])
        if typ==2 and sz>0: funcs.append((v,sz,p[5]))
funcs=sorted(set(funcs))
def off(v):
    for a,o,s in [(0x46bc,0x46bc,0x1c1ec),(0x208a8,0x208a8,0x47c8),(0x26098,0x25098,0x81964),(0xa79fc,0xa69fc,0x2a0),(0xa7c80,0xa6c80,0x55e0)]:
        if a<=v<a+s: return v-a+o
def u32(v):
    o=off(v); return struct.unpack_from('<I',D,o)[0] if o is not None else None
def cstr(v):
    o=off(v)
    if o is None: return None
    try: e=D.index(b'\0',o)
    except: return None
    s=D[o:e]
    return s.decode('latin1') if 2<len(s)<120 and all(32<=c<127 or c in(9,10) for c in s) else None
GOT=0xa7adc
md=Cs(CS_ARCH_ARM,CS_MODE_ARM); md.detail=True
def refs(v,sz):
    code=D[off(v):off(v)+sz]; lit={}; ab={}; out=[]
    for ins in md.disasm(code,v):
        ops=ins.operands; m=ins.mnemonic
        dst=ops[0].reg if ops and ops[0].type==ARM_OP_REG else None
        if m=='ldr' and len(ops)==2 and ops[1].type==ARM_OP_MEM and ops[1].mem.base==ARM_REG_PC and ops[1].mem.index==0:
            lit[dst]=u32(ins.address+8+ops[1].mem.disp); ab.pop(dst,None); continue
        if m=='add' and len(ops)==3 and ops[2].type==ARM_OP_REG:
            a,b=ops[1].reg,ops[2].reg
            t=None
            if a==ARM_REG_PC and b in lit and lit[b] is not None: t=(ins.address+8+lit[b])&0xffffffff
            elif b==ARM_REG_PC and a in lit and lit[a] is not None: t=(ins.address+8+lit[a])&0xffffffff
            elif a in ab and b in lit and lit[b] is not None: t=(ab[a]+lit[b])&0xffffffff
            elif b in ab and a in lit and lit[a] is not None: t=(ab[b]+lit[a])&0xffffffff
            lit.pop(dst,None)
            if t is not None:
                ab[dst]=t; out.append((ins.address,t)); continue
            ab.pop(dst,None); continue
        if m=='ldr' and len(ops)==2 and ops[1].type==ARM_OP_MEM and ops[1].mem.index!=0:
            a,b=ops[1].mem.base,ops[1].mem.index
            if a in ab and b in lit and lit[b] is not None:
                g=(ab[a]+lit[b])&0xffffffff; val=u32(g); out.append((ins.address,val if val else g))
        if dst is not None and m not in('cmp','cmn','tst','teq','str','strb','strh','push','stm','stmdb','b','bl','bx','blx') and not m.startswith('str') and not m.startswith('b'):
            lit.pop(dst,None)
            if m!='add': ab.pop(dst,None)
    return out
gotbase=None
if __name__=='__main__':
    want=sys.argv[1:]
    for v,sz,n in funcs:
        for a,t in refs(v&~1,sz):
            s=cstr(t); lab=names.get(t) or names.get(t&~1) or (repr(s) if s else hex(t))
            if any(w in lab for w in want): print(n,hex(a),lab)
