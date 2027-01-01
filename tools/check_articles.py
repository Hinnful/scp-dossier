#!/usr/bin/env python3
"""Opens articles in the debug app on an emulator and lists the ones that look broken.

  pick   prints ids of 100 popular articles
  run    starts the check: check_articles.py run id,id,id
  report reads the result

The debug app takes articles one by one with pauses. Do not raise the number of articles without need."""
import collections, json, subprocess, sys, urllib.request
APP = 'app.scpdossier.debug'
adb = lambda *a: subprocess.run(['adb', *a], capture_output=True, text=True, encoding='utf8', errors='replace').stdout

def pick():
    req = urllib.request.Request('https://scpfoundation.net/api/articles', headers={'User-Agent': 'SCPDossier (article check)'})
    d = json.load(open(sys.argv[2])) if len(sys.argv) > 2 else json.load(urllib.request.urlopen(req))
    a = d if isinstance(d, list) else next(v for v in d.values() if isinstance(v, list))
    up = json.load(open('model/src/main/assets/en-ratings.json'))
    a = [x for x in a if ':' not in x['pageId']]
    has = lambda x, *t: all(i in x['tags'] for i in t)
    stars = lambda x: ((x.get('rating') or {}).get('value') or 0) * min(1, ((x.get('rating') or {}).get('votes') or 0) / 40)
    obj = [x for x in a if has(x, 'структура:объект')]; tale = [x for x in a if has(x, 'структура:рассказ') and not has(x, 'структура:объект')]
    ids = []
    def add(l, n):
        for x in l:
            if n and x['pageId'] not in ids: ids.append(x['pageId']); n -= 1
    add(sorted(obj, key=lambda x: -up.get(x['pageId'], 0)), 60)
    add(sorted([x for x in obj if has(x, 'филиал:ru')], key=lambda x: -stars(x)), 15)
    add(sorted(tale, key=lambda x: -up.get(x['pageId'], 0)), 15)
    add(sorted([x for x in obj if has(x, 'тип:001')], key=lambda x: -up.get(x['pageId'], 0)), 10)
    print(','.join(ids))

def report():
    rows = [json.loads(l) for l in adb('exec-out', 'run-as', APP, 'cat', 'files/check.jsonl').splitlines() if l.startswith('{')]
    print('done' if any('done' in r for r in rows) else 'running', len([r for r in rows if 'id' in r]))
    for r in rows:
        if 'failed' in r: print(r['id'], 'FAILED', r['failed']); continue
        if 'id' not in r: continue
        p = []
        if not r['inTime']: p.append('slow')
        if r['text'] < 200: p.append(f"text {r['text']}")
        for k in ('bad', 'wide', 'markup'):
            if r[k]: p.append(f'{k} {len(r[k])}: {r[k][0]}')
        for k in ('thin', 'errors', 'siteOnly'):
            if r[k]: p.append(f'{k} {r[k]}')
        if r['faint']: p.append(f"faint {len(r['faint'])}: {r['faint'][0]['contrast']} \"{r['faint'][0]['text'][:40]}\" screen {r['faint'][0]['screen']}")
        if p: print(r['id'], 'dark' if r['dark'] else 'site', '|', '; '.join(p))

if __name__ == '__main__':
    c = sys.argv[1] if len(sys.argv) > 1 else ''
    if c == 'pick': pick()
    elif c == 'run': print(adb('shell', 'am', 'start', '-S', '-n', f'{APP}/app.scpdossier.CheckActivity', '--es', 'ids', sys.argv[2]))
    elif c == 'report': report()
    else: print(__doc__)
