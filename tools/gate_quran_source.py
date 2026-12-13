#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Gate G329 — النص القرآني المشحون = مصدر مجمع الملك فهد بالبايت (مقيس، مش معلن).

**التحول الموثّق (من هيدر quran.js نفسه):** الآيات نُقلت كما هي، وحُذفت (١) بسملة أوائل السور
لأنها تُخزَّن خارج الآية، و(٢) سلاسل أرقام الاستخراج `\\u00a0\\u06dd<أرقام>`.

**اللي البوابة بتعمله:**
 ١. تفك `tools/quran_source/hafs-3.0.zip` وتتحقق من بصمته `db6329e4…` (الأصل مثبّت في الشجرة).
 ٢. تطلع نص `word/document.xml` (٣٤٢ فقرة) — صفر موديل، صفر شبكة.
 ٣. تقسم على علامة نهاية الآية، وتشيل عنوان السورة والبسملة.
 ٤. تقارن كل آية **بايت ببايت** مع المشحون: لازم ٦٢٣٦ من ٦٢٣٦، وإلا FAIL بالاسم.

**مفيش رقم مكتوب بالإيد:** كل الأرقام (الآيات، الأجزاء، البصمة) بتتحسب من الملفات نفسها.
صفر مدخلات (مفيش مصدر أو مفيش مصحف) ⇒ MISSING (exit 2)، مش نجاح.

  python3 tools/gate_quran_source.py --root .
"""
import argparse
import hashlib
import io
import json
import os
import re
import sys
import zipfile

SRC_ZIP = os.path.join('tools', 'quran_source', 'hafs-3.0.zip')
SRC_SHA = 'db6329e457b912e012160ec1eaa5cf15bd2116f47ea0f466a6c8951ea5f95c29'
QURAN = os.path.join('app', 'src', 'main', 'assets', 'quran.js')
AYAH_MARK = '\u00a0?\u06dd[\u0660-\u0669]*'
HEADING = 'سُورَةُ'


SKEL = re.compile('[\u0640\u064b-\u0652\u0670\u06d6-\u06ed]')


def skeleton(t):
    return SKEL.sub('', t or '')


def is_basmala_line(line, base_skel):
    t = (line or '').strip()
    return len(t) < 46 and skeleton(t) == base_skel


def shipped_ayahs(root):
    t = open(os.path.join(root, QURAN), encoding='utf-8').read()
    i = t.index('DB.quran=')
    arr = json.loads(t[i + len('DB.quran='):].strip().rstrip(';'))
    return [s for a in arr for s in a['v']], len(arr)


def source_ayahs(root):
    """الآيات المتوقعة من المصدر الرسمي بعد التحول الموثّق."""
    p = os.path.join(root, SRC_ZIP)
    raw = open(p, 'rb').read()
    sha = hashlib.sha256(raw).hexdigest()
    if sha != SRC_SHA:
        raise SystemExit('FAIL: بصمة المصدر مش مطابقة — %s' % sha)
    z = zipfile.ZipFile(io.BytesIO(raw))
    docx = [n for n in z.namelist() if n.lower().endswith('.docx')]
    if len(docx) != 1:
        raise SystemExit('FAIL: المتوقع ملف docx واحد في المصدر، اتلقى %d' % len(docx))
    d = zipfile.ZipFile(io.BytesIO(z.read(docx[0])))
    xml = d.read('word/document.xml').decode('utf-8')
    paras = [''.join(re.findall(r'<w:t[^>]*>(.*?)</w:t>', p, re.S))
             for p in re.findall(r'<w:p[ >].*?</w:p>', xml, re.S)]
    segs = re.split(AYAH_MARK, '\n'.join(paras))
    base_skel = None
    for seg in segs:
        t = seg.strip('\n ')
        if not t:
            continue
        if t.startswith(HEADING) and '\n' in t:
            t = t.split('\n', 1)[1].strip('\n ')
        base_skel = skeleton(t)
        break
    out = []
    for seg in segs:
        seg = seg.strip('\n ')
        if seg == '':
            continue
        lines = seg.split('\n')
        if lines and lines[0].startswith(HEADING):
            lines = lines[1:]
        # سطر البسملة المستقل: قصير، فيه «سۡمِ ٱللَّهِ»، وينتهي بـ«ٱلرَّحِيمِ».
        # بيتشال **بس** لو في نص آية بعده — عشان بسملة الفاتحة هي الآية الأولى نفسها.
        if len(lines) >= 2 and base_skel and is_basmala_line(lines[0], base_skel):
            lines = lines[1:]
        seg = '\n'.join(lines).strip('\n ')
        if seg == '':
            continue
        out.append(seg)
    return out, len(paras), sha


def gate(root='.'):
    if not os.path.isfile(os.path.join(root, SRC_ZIP)):
        return None, 'MISSING — المصدر الرسمي مش في الشجرة: %s' % SRC_ZIP
    if not os.path.isfile(os.path.join(root, QURAN)):
        return None, 'MISSING — quran.js مش موجود'
    ship, suras = shipped_ayahs(root)
    src, paras, sha = source_ayahs(root)
    if len(src) != len(ship):
        return False, 'عدد الآيات: المصدر %d · المشحون %d' % (len(src), len(ship))
    bad = [(i + 1, a, b) for i, (a, b) in enumerate(zip(src, ship)) if a != b]
    nbsp_src = sum(a.count('\u00a0') for a in src)
    nbsp_ship = sum(a.count('\u00a0') for a in ship)
    head = ('سور=%d · آيات=%d/%d · فقرات_المصدر=%d · بصمة_المصدر=%s… · U+00A0 في المصدر=%d · في المشحون=%d'
            % (suras, len(ship) - len(bad), len(ship), paras, sha[:12], nbsp_src, nbsp_ship))
    if bad:
        i, a, b = bad[0]
        return False, head + ' || أول اختلاف آية %d: المصدر %r · المشحون %r (+%d)' % (
            i, a[:40], b[:40], len(bad) - 1)
    return True, head + ' · صفر فرق بايت'


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default='.')
    a = ap.parse_args()
    ok, msg = gate(a.root)
    print(('PASS ' if ok else ('MISSING ' if ok is None else 'FAIL ')) + msg)
    return 0 if ok else (2 if ok is None else 1)


if __name__ == '__main__':
    sys.exit(main())
