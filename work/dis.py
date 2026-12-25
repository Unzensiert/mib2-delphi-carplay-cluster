import sys
sys.argv=[sys.argv[0]]+sys.argv[1:]
exec(open('work/xref.py').read().split("if __name__=='__main__':")[0])
PLT={int(l.split()[0],16):l.split()[1] for l in open('work/plt.txt')}
fn=sys.argv[1]
for v,sz,n in funcs:
    if n==fn:
        r=dict(refs(v&~1,sz))
        for ins in md.disasm(D[off(v&~1):off(v&~1)+sz],v&~1):
            x=''
            if ins.address in r:
                t=r[ins.address]; s=cstr(t); x='   ; '+(names.get(t) or names.get(t&~1) or (repr(s) if s else hex(t)))
            if ins.mnemonic in('bl','blx') and ins.op_str.startswith('#'):
                t=int(ins.op_str[1:],16); x='   ; -> '+names.get(t, PLT.get(t,'?'))
            print(hex(ins.address),ins.mnemonic,ins.op_str+x)
