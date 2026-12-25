import sys,json,os
for f in ('vwjxe','delphibin'):
    j=json.load(open(f'work/{f}.json')); d=open(f'work/{f}.raw','rb').read(); os.makedirs(f'work/{f}',exist_ok=True)
    for e in j['entries']:
        if 'offset' in e and e.get('size'):
            p=os.path.join('work',f,os.path.basename(e['name'])); open(p,'wb').write(d[e['offset']:e['offset']+e['size']])
