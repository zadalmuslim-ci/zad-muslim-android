#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""strip_preface.py — تعريف واحد لمقدمة الناشر/المحقق، وأداة الشيل، ودالة الفحص.

**العيب المقيس (2026-12-13):** ٧ متون من ٥١١ بتبدأ ببلوك ببليوغرافي (`المؤلف:` · `المحقق:` · `الناشر:` ·
`الطبعة:` · `عدد الأجزاء:` · `[ترقيم الكتاب…]`) — المستخدم بيقراه على إنه كلام المؤلف. و٨ متون بتبدأ
بوسم بنية (`#` · `|` · `[`) ظاهر. و`buld` فيه بلوك `#META#` جوّه المتن.

**القاعدة (قرار main 2026-12-13):**
  · **يتشال**: البلوك المنظّم بس — أي حقل بصيغة `<label>:` أو `[…]` في أول المتن، ووسم `#META#`، ووسم بنية بادئ.
  · **يتسيب**: النثر اللي بعد البلوك (ترجمة المؤلف، مقدمة المحقق النصية) — **شيل بيانات ≠ شيل محتوى**.

**أشكال مقيسة لازم تتغطى (وكل واحد له كاناري في G213):**
  ١. سطور منفصلة (`bk168101`): كل حقل في سطر.
  ٢. سطر واحد متلاصق (`bagh01` · `ojc01`): الحقول ورا بعض بمسافة.
  ٣. بلوك مقطوع وموزّع على أقسام (`x03701` · `olr01`): أول قسم `[` لوحده أو حقل ناقص.
  ٤. `#META#` في أول المتن (`buld`).

**الاستخدام:**
  python3 tools/strip_preface.py --dry tree        # يعرض اللي هيتشال، صفر كتابة
  python3 tools/strip_preface.py --check tree      # نفس فحص G213 (rc=1 لو فيه متن ملوّث)
"""
import argparse
import glob
import json
import lzma
import os
import re
import sys

LABELS = ("الكتاب", "المؤلف", "المحقق", "الناشر", "الطبعة", "عدد الأجزاء", "عدد الصفحات",
          "المصدر", "الجزء", "تحقيق", "الناشرون")
# 2026-12-13: البديل الأطول الأول — نفس عطل build_oi_part.py (G345).
LABEL_ALT = "|".join(sorted(LABELS, key=len, reverse=True))
LABEL_AT = re.compile(r'^\s*(?:' + LABEL_ALT + r')\s*:')
NEXT_LABEL = re.compile(r'(?:^|\n)\s*(?:' + LABEL_ALT + r')\s*:')
BRACKET_AT = re.compile(r'^\s*\[[^\]]*\]')
META_AT = re.compile(r'^\s*#+\s*META#.*$', re.M)
MARK_AT = re.compile(r'^\s*[#|@]')
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
# حارس: البلوك ببليوغرافي — لو الشيل عدّى الحد ده يبقى بنأكل متنًا ونرفض.
MAX_STRIP_CHARS = 1200


class PrefаceTooLong(Exception):
    pass


def _cut_one(s):
    """يقصّ حقلًا واحدًا من أول النص، أو يرجّع None لو مفيش حقل."""
    m = LABEL_AT.match(s)
    if m:
        rest = s[m.end():]
        stops = [len(rest)]
        for rx in (NEXT_LABEL, BRACKET_AT):
            mm = rx.search(rest)
            if mm:
                stops.append(mm.start())
        nn = re.search(r'\n\s*\n', rest)
        if nn:
            stops.append(nn.start())
        # 2026-12-13 (عيب مقيس): القص كان بيقف على أقرب LABEL تالي في أي مكان في الكتاب ⇒ ياكل نثرًا
        # (oja01: عدّى ١٢٠٠ حرف). الحقل في السطور المنفصلة بينتهي بنهاية سطره.
        # الحقل ممكن يمتد على أكتر من سطر (oja01) فالقص بينتهي عند أول سطر جديد بيبدأ بحقل أو قوس أو سطر فاضي
        mline = re.search(r'\n(?=\s*(?:(?:' + LABEL_ALT + r')\s*:|\[|\n))', rest)
        if mline:
            stops.append(mline.start())
        # 2026-12-13: كان rest[:cut] — بيحتفظ بالقيمة ويقرمش العلامة (مقلوب). الصح: نرمي القيمة كلها.
        return rest[min(stops):]
    m = BRACKET_AT.match(s)
    if m:
        return s[m.end():]
    m = re.match(r'^\s*(?:#+\s*META#\S*.*)$', s, re.M)
    if m:
        return s[m.end():]
    # وسم بنية حقيقي فقط: عنوان #/##… في أول السطر، أو سطر | لوحده، أو @XXXX (كود OpenITI).
    # 2026-12-13: كان [#|@]+ بيمسك QE@ و : [ ويهيّئهم كوسم — قاس كتبًا كاذبة.
    m = re.match(r'^\s*(?:#{1,6}\s+|\|\s*$|@[A-Za-z]{2,8}\b)\s*', s, re.M)
    if m:
        return s[m.end():]
    return None


def strip_preface(secs):
    """(عنوان, متن)… ⇒ نفس الأقسام بعد شيل البلوك الببليوغرافي البادئ فقط.

    بيرجّع (secs_جديدة, عدد_الأحرف_المشالة).
    """
    out = [list(x) for x in secs]
    removed = 0
    for i in range(len(out)):
        body = out[i][1] or ''
        while True:
            nxt = _cut_one(body)
            if nxt is None:
                break
            removed += len(body) - len(nxt)
            body = nxt
            if removed > MAX_STRIP_CHARS:
                raise PrefаceTooLong('الشيل عدّى %d حرف — ده مش بلوك مقدمة' % MAX_STRIP_CHARS)
        out[i][1] = body
        if body.strip():
            break
    return [tuple(x) for x in out], removed


def leads_with_preface(secs):
    """True لو أول متن فعلي لسه بادي ببلوك مقدمة أو وسم بنية."""
    for _t, b in secs:
        b = b or ''
        if not b.strip():
            continue
        # 2026-12-13: الفحص بيتقيس على **الأشكال القاطعة** بس: حقل ببليوغرافي · #META# · عنوان #.
        # `[` أو `@` أو `#` لوحدهم ملتبسين (قاس ٦ كتب كاذبة: QE@ · : [ · # مفردة) ⇒ بيتطبّعوا للمراجعة
        # مش بيتشالوا تلقائيًا. قاعدة: الشيل التلقائي للأشكال القاطعة بس.
        return bool(LABEL_AT.match(b) or META_AT.match(b) or re.match(r'^\s*#{2,}\s', b))
    return False


def _load(path):
    raw = lzma.open(path, 'rt', encoding='utf-8').read()
    m = HEAD.match(raw)
    if not m:
        return None
    arr, _ = json.JSONDecoder().raw_decode(raw[m.end():])
    return raw[:m.end()], arr


def _dump(path, head, arr):
    blob = (head + json.dumps(arr, ensure_ascii=False) + ';').encode('utf-8')
    filters = [{'id': lzma.FILTER_LZMA1, 'preset': 6, 'dict_size': 1 << 23}]
    open(path, 'wb').write(lzma.compress(blob, format=lzma.FORMAT_ALONE, filters=filters))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--dry', action='store_true')
    ap.add_argument('--check', action='store_true')
    a = ap.parse_args()
    d = os.path.join(a.tree, 'app/src/main/assets/vol/data/oi_lz')
    files = sorted(glob.glob(os.path.join(d, '*.lzma')))
    dirty, scanned = [], 0
    for f in files:
        base = os.path.basename(f)[:-5]
        if base.endswith('_idx'):
            continue
        try:
            loaded = _load(f)
        except Exception as e:
            print('UNREADABLE %s %s' % (base, e))
            continue
        if not loaded:
            continue
        head, arr = loaded
        secs = [(x[0] or '', x[1] or '') for x in arr]
        if not any(s[1].strip() for s in secs):
            continue
        scanned += 1
        if leads_with_preface(secs):
            try:
                new, removed = strip_preface(secs)
            except PrefаceTooLong as e:
                print('REFUSED %s — %s' % (base, e))
                dirty.append(base)
                continue
            dirty.append(base)
            print('DIRTY %-10s مشال=%d حرف · أول المتن بعد الشيل: %r' % (base, removed, (new[0][1] or '')[:60]))
            if not a.dry:
                _dump(f, head, [[t, b] for t, b in new])
    print('scanned=%d dirty=%d' % (scanned, len(dirty)))
    if a.check:
        print('verdict=' + ('FAIL' if dirty else 'PASS'))
        return 1 if dirty else 0
    return 0


if __name__ == '__main__':
    sys.exit(main())
