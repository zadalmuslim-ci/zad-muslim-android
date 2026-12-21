#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G328: تقسيم أقسام oi مطابق للمصدر (الرقم كان G181 — وهو محجوز لبوابة «شاشات UDSpec موصولة»، فالبوابة دي عمرها ما اشتغلت) — بوابة عناوين وبوابة نسبة تقسيم.

**ليه:** `olr01` كان ٢٠٤٬٦٨٣ قسم مقابل ٣٣٬٨٦٥ عنوان في المصدر (٣×)، وعناوينه المطابقة للمصدر
**٠٫٠٪** — كل سطر متن اتحوّل قسمًا ونصه دخل خانة العنوان، فالقارئ كان بيشوف صفحات فاضية.
البوابتين دول بيمنعوا رجوع ده على أي كتاب.

  · بوابة العناوين: بصمة قائمة عناوين المشحون = بصمة الأساس (المولّدة من عناوين المصدر) — ١٠٠٪.
  · بوابة التقسيم: الأقسام ÷ عناوين المصدر بين ٠٫٩ و١٫١.

الأساس في `tools/OI_SPLIT_BASELINE.tsv` (بيتولّد مع البناء).

usage: python3 tools/gate/gate_oi_split.py <tree> [--canary|--selftest]

كود الخروج: ٠ = البوابة خضرا (والكاناري مسك) · ١ = عدم تطابق أو كاناري فوّت.

2026-12-21: الكاناري القديم كان بيشترط إن الشجرة **الحقيقية** تكون خضرا الأول، فكان بيسقط
على عيب محتوى حقيقي (olr) ويقول «الكاناري فشل» بدل ما يقول «البوابة مسكت». بقى بيبني شجرته.
"""
import hashlib
import json
import lzma
import os
import re
import shutil
import sys
import tempfile

BASE = os.path.join('tools', 'OI_SPLIT_BASELINE.tsv')
PARTS = ('app/src/main/assets/vol/data/oi_lz', 'app/src/main/assets/data/oi_lz')
LO, HI = 0.9, 1.1
GID = 'G328'


def load_part(path):
    d = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["[^"]+"\]=', d)
    if not m:
        return None
    i = d.index('[', m.end())
    return json.JSONDecoder().raw_decode(d[i:])[0]


def load_base(root):
    out = {}
    with open(os.path.join(root, BASE), encoding='utf-8') as f:
        head = [h.lstrip('# ').strip() for h in f.readline().rstrip('\n').split('\t')]
        idx = {n: k for k, n in enumerate(head)}
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            q = line.rstrip('\n').split('\t')
            out[q[idx['book']]] = q
    return out, idx


def check(root, mutate=None):
    base, idx = load_base(root)
    fails, checked = [], 0
    for book, q in base.items():
        path = None
        for p in PARTS:
            c = os.path.join(root, p, book + '01.lzma')
            if os.path.isfile(c):
                path = c
                break
        if path is None:
            fails.append('%s: مفيش جزء مشحون' % book)
            continue
        secs = load_part(path)
        if not secs:
            fails.append('%s: الجزء مش مقروء' % book)
            continue
        titles = [s[0] or '' for s in secs]
        if mutate == book:
            titles[0] = 'عنوان مزروع'
        h = hashlib.sha256('\n'.join(titles).encode('utf-8')).hexdigest()
        checked += 1
        if h != q[idx['titles_sha256']]:
            fails.append('%s: عناوين المشحون ≠ عناوين المصدر' % book)
        src = int(q[idx['source_headings']])
        ratio = len(secs) / float(src) if src else 0
        if not (LO <= ratio <= HI):
            fails.append('%s: نسبة التقسيم %.3f برّه %.1f–%.1f' % (book, ratio, LO, HI))
    return fails, checked


def canary():
    """شجرة مصنوعة: جزء مشحون واحد + أساسه، وأربع حالات لازم البوابة تفرّق بينها."""
    sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    from canary_harness import run
    base_dir = tempfile.mkdtemp(prefix='oi-split-canary-')

    def mk(name, titles, source_headings, baseline_titles=None):
        d = os.path.join(base_dir, name)
        part_dir = os.path.join(d, PARTS[0])
        os.makedirs(part_dir)
        os.makedirs(os.path.join(d, 'tools'))
        raw = 'DB.oi["k01"]=%s;' % json.dumps([[t, 'متن %d' % i] for i, t in enumerate(titles)],
                                              ensure_ascii=False)
        open(os.path.join(part_dir, 'k0101.lzma'), 'wb').write(
            lzma.compress(raw.encode('utf-8'), format=lzma.FORMAT_ALONE))
        good = hashlib.sha256('\n'.join(baseline_titles if baseline_titles is not None else titles)
                              .encode('utf-8')).hexdigest()
        with open(os.path.join(d, BASE), 'w', encoding='utf-8') as f:
            f.write('book\tsource_headings\tsections\tratio\ttitles_sha256\tsource_sha256\n')
            f.write('k01\t%d\t%d\t%.3f\t%s\t%s\n'
                    % (source_headings, len(titles), len(titles) / float(source_headings), good, good))
        return d

    clean = mk('clean', ['باب الطهارة', 'باب الصلاة'], 2)
    drifted = mk('drifted', ['باب مزروع', 'باب الصلاة'], 2, baseline_titles=['باب الطهارة', 'باب الصلاة'])
    bad_ratio = mk('bad_ratio', ['باب الطهارة', 'باب الصلاة'], 5)
    missing = mk('missing', ['باب الطهارة', 'باب الصلاة'], 2)
    os.remove(os.path.join(missing, PARTS[0], 'k0101.lzma'))
    try:
        return run(GID, [
            ("عناوين ونسبة مطابقة ⇒ PASS", True, lambda: (not check(clean)[0], check(clean)[0])),
            ("عنوان مزروع في المشحون ⇒ FAIL", False, lambda: (not check(drifted)[0], check(drifted)[0])),
            ("نسبة تقسيم برّه ٠٫٩–١٫١ ⇒ FAIL", False, lambda: (not check(bad_ratio)[0], check(bad_ratio)[0])),
            ("جزء مشحون مش موجود ⇒ FAIL", False, lambda: (not check(missing)[0], check(missing)[0])),
        ])
    finally:
        shutil.rmtree(base_dir, ignore_errors=True)


def main():
    flags = [a for a in sys.argv[1:] if a.startswith('--')]
    pos = [a for a in sys.argv[1:] if not a.startswith('--')]
    root = pos[0] if pos else '.'
    if '--canary' in flags or '--selftest' in flags:
        print('== كاناري %s' % GID)
        return canary()
    fails, n = check(root)
    head = 'G181 — كتب=%d · بوابة عناوين + نسبة تقسيم' % n
    if fails:
        print('FAIL — ' + head + ' || ' + ' · '.join(fails[:5]))
        return 1
    print('PASS — ' + head)
    return 0


if __name__ == '__main__':
    sys.exit(main())
