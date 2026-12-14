#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""pin_sync.py — يزامن بصمات `Integrity.kt` مع الملفات اللي على القرص.

العيب اللي اتولدت منه الأداة (2026-12-11): ١٠١ بصمة من ٢٠٧ كانت مش مطابقة، لأن الملفات
اتغيّرت والبصمات فضلت قديمة. فحص النزاهة الداخلي في التطبيق كان هيرفض نص الكتب.

    python3 tools/pin_sync.py .            # يكتب البصمات من القرص (بنفس ترتيب الملف)
    python3 tools/pin_sync.py . --check    # يقيس بس: كود خروج ١ لو فيه فرق، وميطبعش كتابة

قواعد:
  * الترتيب ثابت: نفس ترتيب الصفوف في الملف (مفيش إعادة ترتيب أبجدي، عشان الديف يبقى مقروء).
  * الصيغة زي ما هي: `"path" to Pair("sha256", NNL),`.
  * المسار المكرّر بيتشال (بنسيب أول صف) — التكرار معناه بصمة ميتة مش بتتقاس.
  * مفيش بصمة بتتكتب من غير قراءة الملف: أي مسار مش موجود على القرص = فشل، مش صفر.
"""
import hashlib
import os
import re
import sys

ENTRY = re.compile(r'^(?P<ind>\s*)"(?P<path>[^"]+)" to Pair\("(?P<sha>[0-9a-f]{64})", (?P<size>\d+)L\),?\s*$')
ROOTS = ('app/src/main/assets', 'app/src/main', 'app/src/main/assets/vol')


def resolve(root, rel):
    for r in ROOTS:
        p = os.path.join(root, r, rel)
        if os.path.isfile(p):
            return p
    return None


def actual(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest(), os.path.getsize(p)


def read_entries(path):
    out = []
    for i, ln in enumerate(open(path, encoding='utf-8').read().split('\n'), 1):
        m = ENTRY.match(ln)
        if m:
            out.append((i, m.group('ind'), m.group('path'), m.group('sha'), int(m.group('size')), ln))
    return out


def main(argv):
    root = argv[1] if len(argv) > 1 else '.'
    check = '--check' in argv
    # 2026-12-14 (رن 49266360098): `--skip NAME` — البصمة دي اتثبتت من مخرج بناء مش من القرص،
    # فإعادة القراءة من القرص بتمسحها. الأداة كانت بتكتب قيمة القرص فوق الـoverride وتقول PASS،
    # والـAPK بيطلع ببصمة مش بتاعة الملف اللي جوّاه. الاسم بيتخطّى بالاسم، مش بنمط.
    skip = {argv[i + 1] for i, a in enumerate(argv) if a == '--skip' and i + 1 < len(argv)}
    kt = os.path.join(root, 'app/src/main/java/com/zadmuslim/app2/Integrity.kt')
    if not os.path.isfile(kt):
        print('pin_sync: مفيش Integrity.kt')
        return 2
    entries = read_entries(kt)
    if not entries:
        print('pin_sync: مفيش صفوف بصمات في Integrity.kt — الأداة عمياء')
        return 2

    seen, dups, missing, mismatch, skipped = {}, [], [], [], []
    rows = []
    for line_no, ind, rel, sha, size, ln in entries:
        if rel in seen:
            dups.append(rel)
            continue
        seen[rel] = line_no
        if rel in skip:
            skipped.append(rel)
            rows.append((ind, rel, sha, size, None, None, ln))
            continue
        p = resolve(root, rel)
        if p is None:
            missing.append(rel)
            rows.append((ind, rel, sha, size, None, None, ln))
            continue
        a_sha, a_size = actual(p)
        if (a_sha, a_size) != (sha, size):
            mismatch.append((rel, sha, a_sha, size, a_size))
        rows.append((ind, rel, sha, size, a_sha, a_size, ln))

    print('صفوف=%d · مسارات_فريدة=%d · مكرر=%d · مفقود=%d · مش_مطابق=%d · متخطّى=%d'
          % (len(entries), len(seen), len(dups), len(missing), len(mismatch), len(skipped)))
    if skipped:
        print('  متخطّى (بصمته من مخرج بناء، مش من القرص): ' + ' '.join(sorted(skipped)[:6]))
    for rel, sha, a_sha, size, a_size in mismatch[:10]:
        print('  مش مطابق: %s (مثبّت %s/%d · فعلى %s/%d)' % (rel, sha[:12], size, a_sha[:12], a_size))
    for rel in missing[:10]:
        print('  مفقود: %s' % rel)
    for rel in dups[:10]:
        print('  مكرر: %s' % rel)

    bad = bool(missing or mismatch or dups)
    if check:
        return 1 if bad else 0

    text = open(kt, encoding='utf-8').read()
    for ind, rel, sha, size, a_sha, a_size, ln in rows:
        if a_sha is None:
            continue
        new = '%s"%s" to Pair("%s", %dL),' % (ind, rel, a_sha, a_size)
        text = text.replace(ln, new, 1)
    # المكرر: شيل السطر بالكامل (بنسيب أول صف)
    if dups:
        keep = set()
        lines = []
        for ln in text.split('\n'):
            m = ENTRY.match(ln)
            if m:
                if m.group('path') in keep:
                    continue
                keep.add(m.group('path'))
            lines.append(ln)
        text = '\n'.join(lines)
    open(kt, 'w', encoding='utf-8').write(text)
    print('كتبت %d بصمة من القرص · شلت %d مكرر' % (sum(1 for r in rows if r[4]), len(dups)))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
