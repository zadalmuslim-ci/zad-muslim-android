# -*- coding: utf-8 -*-
"""يقرا results_*.jsonl ويكتب جدول SUMMARY. الأرقام من الملف نفسه، مفيش رقم مكتوب بالإيد."""
import glob, json, sys

def row(f):
    rows = [json.loads(l) for l in open(f, encoding='utf-8') if l.strip()]
    meta = [r for r in rows if r.get('kind') == 'meta']
    name = (meta[0].get('model') if meta else f) or f
    name = name.replace('results_', '').replace('.jsonl', '')
    if meta and meta[0].get('status') == 'LOAD_FAILED':
        return "| %s | LOAD_FAILED | - | - | - | - |" % name
    load = meta[0].get('loaded_in_s') if meta else ''
    rss = meta[0].get('rss_mb') if meta else ''
    tps = [r.get('tok_per_s') for r in rows if r.get('tok_per_s')]
    q = [r for r in rows if r.get('kind') == 'quran']
    exact = sum(1 for r in q if r.get('exact'))
    dmg = (sum(r.get('char_damage', 0) for r in q) / len(q)) if q else 0
    avg = round(sum(tps) / len(tps), 1) if tps else '-'
    return "| %s | %s | %s | %s | %s/%s | %s |" % (name, load, rss, avg, exact, len(q), round(dmg * 100, 1))

def main():
    files = sorted(glob.glob('results_*.jsonl'))
    out = ["# نتايج benchmark الموديلات المحلية", "",
           "| موديل | تحميل (ث) | رام ذروة (ميجا) | توكن/ث | آيات حرف-بحرف | ضرر٪ |",
           "|---|---|---|---|---|---|"]
    if not files:
        out.append("| — | مفيش نتايج | - | - | - | - |")
    for f in files:
        try:
            out.append(row(f))
        except Exception as e:
            out.append("| %s | قراءة فشلت: %s | - | - | - | - |" % (f, e))
    text = "\n".join(out) + "\n"
    open(sys.argv[1] if len(sys.argv) > 1 else 'BENCH_SUMMARY.md', 'w', encoding='utf-8').write(text)
    sys.stdout.write(text)

main()
