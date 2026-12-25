import sys,re
d=open(sys.argv[1],'rb').read()
names={}
for m in re.finditer(rb'\x08\x00\x00(.)(.)\x00(.)\x00([\x21-\x7e]{1,60})\x00\xff*\x14\x00(.)(.)', d, re.S):
    nm=m.group(4).decode(); mode=m.group(6)[0]
    kind={0x81:'F',0x41:'D',0xa1:'L'}.get(mode,'?%02x'%mode)
    names.setdefault(nm,set()).add(kind)
for n in sorted(names): print(''.join(sorted(names[n])), n)
