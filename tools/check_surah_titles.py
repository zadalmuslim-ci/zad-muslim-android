#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة عناوين السور: كل سورة ١..١١٤ لها عنوان **لفظ حرفي** من آياتها.
التشغيل:  python3 tools/check_surah_titles.py [--canary]
خروج ٠ = كل الفحوص عدّت · خروج ١ = فيه فشل.
"""
import json, os, re, sys, unicodedata

ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
QURAN = os.path.join(ROOT, 'app/src/main/assets/quran.js')
TSV = os.path.join(ROOT, 'tools/surah_titles.tsv')

FOLD = {"آ": "ا", "أ": "ا", "إ": "ا", "ٱ": "ا", "ى": "ا", "ة": "ه", "ؤ": "و", "ئ": "ي", "ء": ""}
WAQF = set("ۖۗۘۙۚۛ۝۞۩ۣۤ")


def norm(s):
    out = []
    for ch in s:
        if ch in WAQF or ch == '\u0640':
            continue
        if unicodedata.category(ch) in ('Mn', 'Cf', 'Cc'):
            continue
        out.append(FOLD.get(ch, ch))
    t = ''.join(out)
    t = re.sub(r'[^\w\s]', ' ', t)
    return re.sub(r'\s+', ' ', t).strip()


def load_quran():
    src = open(QURAN, encoding='utf-8').read()
    arr = json.loads(src[src.index('['):src.rindex(']') + 1])
    return {s['n']: s['v'] for s in arr}


def load_rows():
    rows = []
    with open(TSV, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        for line in f:
            if not line.strip():
                continue
            rows.append(dict(zip(head, line.rstrip('\n').split('\t'))))
    return rows


def check(rows, quran, say=print):
    fails = []
    seen = {}
    for r in rows:
        try:
            n = int(r['surah']); a = int(r['ayah'])
        except Exception:
            fails.append(('bad-row', r)); continue
        seen[n] = seen.get(n, 0) + 1
        title = (r.get('title') or '').strip()
        if not title:
            fails.append(('empty-title', n)); continue
        if n not in quran:
            fails.append(('no-surah', n)); continue
        ayahs = quran[n]
        if not (1 <= a <= len(ayahs)):
            fails.append(('ayah-out-of-range', n, a)); continue
        hay = ' ' + norm(ayahs[a - 1]) + ' '
        if (' ' + norm(title) + ' ') not in hay:
            # العنوان لازم يكون حرفيًا في السورة كلها كمان — مش في الآية بس
            whole = ' ' + ' '.join(norm(x) for x in ayahs) + ' '
            kind = 'title-not-in-ayah' if (' ' + norm(title) + ' ') in whole else 'title-not-in-surah'
            fails.append((kind, n, a, title[:30]))
    missing = [n for n in range(1, 115) if n not in seen]
    dup = [n for n, c in seen.items() if c > 1]
    if missing:
        fails.append(('missing-surahs', missing[:10], len(missing)))
    if dup:
        fails.append(('duplicate-surah', dup[:10]))
    say('surahs=%d rows=%d titles=%d failures=%d' % (len(seen), len(rows), len(rows) - len([f for f in fails if f[0] == 'empty-title']), len(fails)))
    for f in fails[:10]:
        say(' FAIL', f)
    return fails


def canary(rows, quran, say=print):
    """٣ أعطال مزروعة — كل واحد لازم يتحمر."""
    import copy
    cases = []
    r = copy.deepcopy(rows)
    r[0]['title'] = 'قصة يوسف وأحلامه'          # عنوان مؤلَّف مش من النص
    cases.append(('invented-title', r))
    r2 = copy.deepcopy(rows)
    r2[5]['title'] = ''                          # عنوان فاضي
    cases.append(('empty-title', r2))
    r3 = copy.deepcopy(rows)
    r3[9]['title'] = r3[10]['title']             # عنوان سورة على سورة تانية
    cases.append(('wrong-surah', r3))
    r4 = copy.deepcopy(rows)
    # كلمتين من مكانين متباعدين في نفس السورة ملزوقين — لازم يتحمر (شرط التقطع)
    ay = quran[2]
    w1 = norm(ay[1]).split()[:3]
    w2 = norm(ay[len(ay) - 1]).split()[-3:]
    r4[1]['title'] = ' '.join(w1 + w2)
    cases.append(('glued-words', r4))
    ok = True
    for name, case in cases:
        f = check(case, quran, say=lambda *a, **k: None)
        hit = any(name.split('-')[0] in x[0] or x[0] in ('title-not-in-surah', 'title-not-in-ayah')
                  for x in f)
        say(' canary %-14s => %s' % (name, 'RED (صحيح)' if hit else 'GREEN (عيب! البوابة ما مسكتش)'))
        ok = ok and hit
    return ok


def main():
    quran = load_quran()
    rows = load_rows()
    fails = check(rows, quran)
    if '--canary' in sys.argv:
        ok = canary(rows, quran)
        sys.exit(0 if (not fails and ok) else 1)
    sys.exit(0 if not fails else 1)


if __name__ == '__main__':
    main()
