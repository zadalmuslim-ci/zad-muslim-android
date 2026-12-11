#!/usr/bin/env python3
"""Run the mechanical tashkeel audit over every text asset the app ships and sum the findings."""
import glob, json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from tashkeel_audit import audit

rows = []
for f in sorted(glob.glob('app/src/main/assets/*')):
    if not os.path.isfile(f) or not f.endswith(('.js', '.json', '.txt')): continue
    if f.endswith(('.pack', '.manifest')): continue
    try:
        a = audit(f)
    except Exception as e:
        rows.append(dict(file=os.path.basename(f), error=str(e)[:80])); continue
    rows.append(dict(file=os.path.basename(f), chars=a['chars'], words=a['words'],
                     **{k: v['count'] for k, v in a['rules'].items()}))
tot = {k: sum(r.get(k, 0) for r in rows) for k in ('orphan', 'double', 'sukun', 'tatweel')}
print(f"files={len(rows)} chars={sum(r.get('chars',0) for r in rows)} words={sum(r.get('words',0) for r in rows)}")
for k, v in tot.items(): print(f'  {k}={v}')
bad = [r for r in rows if any(r.get(k, 0) for k in tot)]
print('files_with_findings=' + str(len(bad)))
for r in sorted(bad, key=lambda x: -sum(x.get(k, 0) for k in tot))[:15]:
    print('  ', r['file'], {k: r.get(k, 0) for k in tot if r.get(k, 0)})
json.dump(dict(rows=rows, totals=tot), open('/downloads/tashkeel_audit_20261205.json', 'w', encoding='utf-8'),
          ensure_ascii=False, indent=1)
