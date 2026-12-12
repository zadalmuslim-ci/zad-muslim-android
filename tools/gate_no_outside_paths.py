#!/usr/bin/env python3
"""بوابة المسارات: أي سكربت **في مسار البناء** بيقرا أو بيكتب برّه الشجرة = مرحلة مش موجودة.

ليه: `tools/corpus_patch.py` كان بيقرا `/tmp/stage` ويكتب `/downloads`، فقاعدة `ms\\d+` عمرها ما
لمست الشجرة المشحونة، والختم كان بيقول «الخط اشتغل». البوابة دي بتقيس المسار مش النية.

النطاق: السكربتات اللي بيتشغّلوا فعلًا في `tools/content_pipeline/runall.sh` أو في `.github/workflows/ci.yml`.
الباقي (سكربتات تحليل/كاناري لمرة واحدة) بيتطبع عدده بس، ومش بيفشّل البناء.

الاستثناءات: `tools/PATH_EXEMPT.tsv` — سطر لكل مسار: `<file>\\t<السبب>`. استثناء بلا سبب = FAIL.

Usage: gate_no_outside_paths.py [ROOT]   Exit: 0 PASS · 1 FAIL · 2 مش مقروء
"""
import os, re, sys

NET = re.compile(r"""\b(?:import\s+urllib|from\s+urllib|urllib\.request|import\s+requests|from\s+requests|requests\.(?:get|post|put|head)|import\s+httpx|from\s+httpx|httpx\.|http\.client|socket\.socket|socket\.create_connection|urlopen|curl\s|wget\s|git\s+clone|pip\s+install|npm\s+(?:i|install)|gradlew?\s+.*download)\b""")
RX = re.compile(r"""['"](/(?:tmp|downloads|home|root|opt|var)/[^'"]*)['"]""")

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    ci_p = os.path.join(root, '.github/workflows/ci.yml')
    ru_p = os.path.join(root, 'tools/content_pipeline/runall.sh')
    if not (os.path.exists(ci_p) and os.path.exists(ru_p)):
        print('G_NO_OUTSIDE_PATHS: ملفات البناء مش موجودة'); return 2
    ci = open(ci_p, encoding='utf-8').read()
    ru = open(ru_p, encoding='utf-8').read()
    build = set(re.findall(r'tools/[A-Za-z0-9_./-]+\.py', ci))
    build |= {'tools/content_pipeline/' + x for x in re.findall(r'\$P/([A-Za-z0-9_]+\.py)', ru)}

    exempt = {}
    ex_p = os.path.join(root, 'tools/PATH_EXEMPT.tsv')
    if os.path.exists(ex_p):
        for ln in open(ex_p, encoding='utf-8'):
            ln = ln.rstrip('\n')
            if not ln or ln.startswith('#'):
                continue
            parts = ln.split('\t')
            if len(parts) >= 2 and parts[1].strip():
                exempt[parts[0].strip()] = parts[1].strip()

    bad, excused = [], []
    me = os.path.abspath(__file__)
    for f in sorted(build):
        p = os.path.join(root, f)
        if not os.path.exists(p):
            continue
        if os.path.abspath(p) == me:
            continue  # البوابة نفسها: نصها فيه أسماء الدوال اللي بتدوّر عليها
        body = open(p, encoding='utf-8', errors='replace').read()
        hits = RX.findall(body) + ['شبكة:' + x for x in NET.findall(body)]
        if not hits:
            continue
        (excused if f in exempt else bad).append((f, sorted(set(hits))))

    others = 0
    for dirpath, _, files in os.walk(os.path.join(root, 'tools')):
        for fn in files:
            if not fn.endswith(('.py', '.sh')):
                continue
            p = os.path.join(dirpath, fn)
            rel = os.path.relpath(p, root)
            if rel in build:
                continue
            _b = open(p, encoding='utf-8', errors='replace').read()
            if RX.search(_b) or NET.search(_b):
                others += 1

    print(f'G_NO_OUTSIDE_PATHS: مسار البناء {len(build)} سكربت · مخالف {len(bad)} · مستثنى بسبب {len(excused)} · برّه مسار البناء {others}')
    for f, hits in excused:
        print(f'  مستثنى: {f} — {exempt[f]}')
    for f, hits in bad:
        print(f'  FAIL: {f} ⇒ {" · ".join(hits)}')
    if bad:
        return 1
    print('  PASS'); return 0

if __name__ == '__main__':
    sys.exit(main())
