import sys,os
sys.path.insert(0,sys.argv[1]); import dumpifs
q=dumpifs.qifs(sys.argv[2],quiet=True)
d=q.decomp_image; out=sys.argv[3]; os.makedirs(out,exist_ok=True)
print(type(q.ifs['image']), list(q.ifs['image'].keys()) if isinstance(q.ifs['image'],dict) else '')
import json
open(out+'.json','w').write(json.dumps(q.ifs['image'],default=str,indent=0)[:2000000])
open(out+'.raw','wb').write(d); print(len(d))
