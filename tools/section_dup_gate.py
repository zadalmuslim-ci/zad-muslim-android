#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""section_dup_gate.py — بوابة أقسام المكتبة: تمنع الكتاب إنه يتولّد بأقسام أكتر من متنه (D-19: الاستخراج بيفتح ×٣).

المشكلة اللي بتحرسها
--------------------
لو خط الاستخراج اشتغل على نفس الملف أكتر من مرة (أو دمج سكربتين على نفس المدخل)، الأقسام بتتكرر:
كل نص بيتولّد ٢ أو ٣ مرات. النتيجة: حزمة أكبر + فهرس مليان تكرار + قارئ بيعرض نفس الفقرة مرتين وتلاتة.
البوابة بتقيس التكرار من **البايتات المشحونة**، مش من تقرير السكربت — فمستحيل تتجمّل.

إشارة العطل (اتنين، والاتنين لازم يتحققوا)
------------------------------------------
  1) **نسبة التضخّم** = عدد الأقسام ÷ عدد النصوص المتمايزة. طبيعي ≤ ٢٫٥. الاستخراج المكرر ×٢ أو ×٣ بيرفعها.
  2) **تكرار متتالٍ**: نفس النص (غير الفاضي) ٣ مرات ورا بعض. الكتاب الطبيعي بيكرر نصًا في أبواب مختلفة
     (مقيس: `mizan04` فيه نص متكرر ١٬٣٩٨ مرة) — لكن **مش ورا بعضه**.

حالات المعايرة (مقيسة على `d7574a8` = `d7574a83a1e64f891c637bc4c95c1fb848b5887a`، ١٢ ديسمبر ٢٠٢٦)
-------------------------------------------------------------------------------------------
البوابة اتظبطت على البيانات دي، وكل حالة مسجّلة عشان أي حد بعد كده يعرف **ليه** الحد ٦٠ حرف:

  olr14.lzma   ٤ تكرارات ثلاثية · النص المتكرر `'ه]\n\nو'` (٥ حروف)        ⇒ **إنذار كاذب**: فاصل صفحة
  olr23.lzma   ٦ تكرارات ثلاثية · نفس الشظية `'ه]\n\nو'` (٥ حروف)          ⇒ إنذار كاذب
  olr05.lzma   ١ تكرار ثلاثي  · `'قد ذكر.'` (٧ حروف)                        ⇒ إنذار كاذب
  mizan04.lzma نسبة 1.76 · نص واحد متكرر **١٬٣٩٨ مرة** لكن **مش ورا بعضه** ⇒ مش عطل: تكرار إسناد/متن طبيعي
  mizan03 913 · mizan01 685 · mizan02 566 — نفس النمط (تكرار متفرّق، مش متتالٍ) ⇒ مش عطل

الحد النهائي: **٦٠ حرف** للنص المتكرر + نسبة تضخّم < ٢٫٥. بالحد ده الشجرة القديمة بترجع **صفر مخالفة**،
وبدونه كانت بترفض ٣ ملفات سليمة. `--selftest` بيتحقق من التصنيف ده على حالات مصنّعة في أقل من ثانية.

الاستخدام
---------
  section_dup_gate.py --scan DIR                  # جدول + حكم (كود خروج ١ لو أي كتاب اتخرق)
  section_dup_gate.py --scan DIR --csv before.csv # نفس الجدول كـCSV (خط أساس)
  section_dup_gate.py --diff before.csv after.csv # جدول قبل/بعد: أقسام · حجم · حروف · صفر تكرار
  section_dup_gate.py --selftest                  # يتحقق من التصنيف على حالات المعايرة المصنّعة
"""
import argparse, collections, csv, glob, hashlib, json, lzma, os, re, subprocess, sys

MAX_RATIO = 2.5          # فوق كده الأقسام أكتر من المتن
TRIPLE_RUN = 3           # نفس النص ٣ مرات ورا بعض = عطل
# النص لازم يكون طويل كفاية عشان «قسم اتكرر» يكون معناه حاجة. مقيس على d7574a8: التكرارات الثلاثية الحقيقية
# كانت كلها شظايا ٥–٧ حروف من فواصل الصفحات (مثال 'ه]\n\nو' و'قد ذكر.') — مش أقسام. أي حاجة أقصر من ٦٠ حرف
# بتتساب، وإلا البوابة بتصرخ على كل كتاب فيه فاصل صفحة متكرر (٣ ملفات في الشجرة القديمة).
TRIPLE_MIN_CHARS = 60


def sections_of(path):
    b = open(path, 'rb').read()
    try:
        raw = lzma.decompress(b, format=lzma.FORMAT_ALONE)
    except Exception:
        return None, None, len(b)
    txt = raw.decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\s*\[[^\]]*\]\s*=\s*(\[.*)', txt, re.S)
    if not m:
        return None, raw, len(b)
    s = m.group(1)
    k = s.rfind(';')
    if k >= 0:
        s = s[:k]
    try:
        arr = json.loads(s)
    except Exception:
        return None, raw, len(b)
    return (arr if isinstance(arr, list) else None), raw, len(b)


def measure(path):
    arr, raw, size = sections_of(path)
    row = {'file': os.path.basename(path), 'bytes': size,
           'sections': 0, 'distinct': 0, 'ratio': 0.0, 'max_repeat': 0,
           'triple_runs': 0, 'letters': 0, 'parse': 'ok'}
    if arr is None:
        row['parse'] = 'مش DB.oi'
        if raw:
            row['letters'] = sum(1 for c in raw.decode('utf-8', 'replace') if '\u0621' <= c <= '\u064a')
        return row
    # هوية القسم = (العنوان + المتن) مش المتن لوحده: كتب فيها فهرس أسماء بتخزّن الاسم في العنوان
    # والمتن فاضي، فعدّ المتون لوحدها بيحسب كل الأسماء نص واحد ويطلّع نسبة وهمية (شفا: 2.73 ← 1.01).
    texts = [(str(r[0]) + '\n' + str(r[1])) for r in arr if isinstance(r, list) and len(r) > 1 and isinstance(r[1], str)]
    n = len(arr)
    d = len(set(texts)) if texts else 0
    row['sections'] = n
    row['distinct'] = d
    row['ratio'] = round(n / d, 3) if d else 0.0
    if texts:
        row['max_repeat'] = collections.Counter(texts).most_common(1)[0][1]
        for i in range(len(texts) - 2):
            t = texts[i]
            if len(t) >= TRIPLE_MIN_CHARS and t == texts[i + 1] == texts[i + 2]:
                row['triple_runs'] += 1
    row['letters'] = sum(1 for t in texts for c in t if '\u0621' <= c <= '\u064a')
    return row


def classify(texts):
    """الحكم على قائمة نصوص: (أقسام, متمايز, نسبة, ثلاثي متتالٍ). نفس القاعدة اللي في measure."""
    n = len(texts)
    d = len(set(texts))
    ratio = round(n / d, 3) if d else 0.0
    triples = 0
    for i in range(len(texts) - 2):
        t = texts[i]
        if len(t) >= TRIPLE_MIN_CHARS and t == texts[i + 1] == texts[i + 2]:
            triples += 1
    return n, d, ratio, triples


def selftest():
    """حالات المعايرة: الشظايا القصيرة المتكررة مش عطل، والنص الطويل المتكرر ٣ مرات عطل."""
    cases = [
        ('فاصل صفحة ٥ حروف ×٣ (olr14/olr23)', ['ه]\n\nو'] * 3 + ['نص عادي طويل ' * 3], False),
        ('شظية ٧ حروف ×٣ (olr05)', ['قد ذكر.'] * 3 + ['نص عادي طويل ' * 3], False),
        ('نص ١٠٠ حرف ×٣ ورا بعض', ['ن' * 100] * 3, True),
        ('نص ١٠٠ حرف ×٣ متفرّق (mizan04)', ['ن' * 100, 'ب' * 100, 'ن' * 100, 'ج' * 100, 'ن' * 100], False),
        ('تضخّم ×٣ كامل', ['ن' * 100, 'ب' * 100] * 3, True),
    ]
    bad = 0
    for name, texts, want_flag in cases:
        n, d, ratio, triples = classify(texts)
        got = ratio >= MAX_RATIO or triples > 0
        ok = got == want_flag
        bad += 0 if ok else 1
        print('  %-40s أقسام %2d · متمايز %2d · نسبة %.2f · ثلاثي %d ⇒ %s %s'
              % (name, n, d, ratio, triples, 'مرفوض' if got else 'مقبول',
                 '' if ok else '← غلط'))
    print('  == %s' % ('مقبول: التصنيف زي المعايرة' if not bad else 'مرفوض: %d حالة غلط' % bad))
    return 0 if not bad else 1


def tree_sha():
    try:
        return subprocess.run(['git', 'rev-parse', 'HEAD'], capture_output=True, text=True).stdout.strip()
    except Exception:
        return 'unknown'


def scan(root, csv_out=None):
    files = sorted(glob.glob(os.path.join(root, '*.lzma')))
    if not files:
        sys.exit('section_dup_gate.py: مفيش ملفات .lzma في %s' % root)
    rows = [measure(p) for p in files]
    bad = [r for r in rows if r['ratio'] >= MAX_RATIO or r['triple_runs'] > 0]
    tot_s = sum(r['sections'] for r in rows)
    tot_d = sum(r['distinct'] for r in rows)
    tot_b = sum(r['bytes'] for r in rows)
    tot_l = sum(r['letters'] for r in rows)
    print('== بوابة الأقسام · %s' % root)
    print('  ملفات: %d · أقسام: %d · نصوص متمايزة: %d · نسبة التضخّم: %.2f'
          % (len(rows), tot_s, tot_d, tot_s / max(1, tot_d)))
    print('  بايتات: %d · حروف: %d' % (tot_b, tot_l))
    print('  الحد: نسبة ≥ %.1f أو تكرار ثلاثي متتالٍ ⇒ مرفوض' % MAX_RATIO)
    for r in sorted(rows, key=lambda x: -x['ratio'])[:10]:
        print('    %-28s أقسام %6d · متمايز %6d · نسبة %5.2f · أقصى تكرار %5d · ثلاثي %d'
              % (r['file'], r['sections'], r['distinct'], r['ratio'], r['max_repeat'], r['triple_runs']))
    if bad:
        print('  == مرفوض: %d كتاب اتخرق' % len(bad))
        for r in bad[:15]:
            print('    - %s: نسبة %.2f · ثلاثي %d' % (r['file'], r['ratio'], r['triple_runs']))
    else:
        print('  == مقبول: صفر كتاب بأقسام أكتر من متنه')
    if csv_out:
        with open(csv_out, 'w', encoding='utf-8', newline='') as f:
            w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
            w.writeheader()
            w.writerows(rows)
        print('  CSV: %s' % csv_out)
    return 0 if not bad else 1


def diff(before, after):
    def load(p):
        with open(p, encoding='utf-8') as f:
            return {r['file']: r for r in csv.DictReader(f)}
    a, b = load(before), load(after)
    keys = sorted(set(a) | set(b))
    print('== قبل/بعد · %d ملف' % len(keys))
    print('  %-26s %8s %8s %8s %8s %8s %8s %7s'
          % ('ملف', 'أقسام ق', 'أقسام ب', 'متمايز ق', 'متمايز ب', 'حجم ق', 'حجم ب', 'حروف'))
    ts = tb = tl = 0
    dup_lost = 0
    worse = []
    for k in keys:
        x, y = a.get(k), b.get(k)
        if not x or not y:
            print('  %-28s (ملف %s)' % (k, 'زايد' if y else 'ناقص'))
            continue
        s1, s2 = int(x['sections']), int(y['sections'])
        b1, b2 = int(x['bytes']), int(y['bytes'])
        ts += s2 - s1
        tb += b2 - b1
        tl += int(y['letters'])
        dup_lost += (s2 - int(y['distinct'])) - (s1 - int(x['distinct']))
        if s2 > s1:
            worse.append((k, s1, s2))
        print('  %-26s %8d %8d %8d %8d %8d %8d %7d'
              % (k, s1, s2, int(x['distinct']), int(y['distinct']), b1, b2, int(y['letters'])))
    print('  الفرق: أقسام %+d · بايتات %+d · حروف (بعد) %d · تغيّر التكرار (أقسام−متمايز) %+d'
          % (ts, tb, tl, dup_lost))
    if worse:
        print('  == مرفوض: %d كتاب أقسامه زادت' % len(worse))
        for k, s1, s2 in worse[:10]:
            print('    - %s: %d → %d' % (k, s1, s2))
        return 1
    print('  == مقبول: صفر كتاب زادت أقسامه')
    return 0


def main():
    ap = argparse.ArgumentParser(description='بوابة تكرار الأقسام (D-19)')
    ap.add_argument('--scan', metavar='DIR')
    ap.add_argument('--csv', metavar='F')
    ap.add_argument('--diff', nargs=2, metavar=('BEFORE', 'AFTER'))
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if a.diff:
        return diff(*a.diff)
    if a.scan:
        print('  (الشجرة: %s)' % tree_sha())
        return scan(a.scan, a.csv)
    ap.print_help()
    return 2


if __name__ == '__main__':
    sys.exit(main())
