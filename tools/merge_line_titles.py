#!/usr/bin/env python3
# © زاد المسلم · 2026
"""دمج عنوان السطر في المتن — للأقسام اللي عنوانها نص حقيقي ومتنها فاضي.

قرار main 2026-12-21 (ب): الـ٦٠٬٣٠٨ قسمًا (جملة كاملة + شظية مقطوعة) عنوانها يندمج في المتن
والعنوان يتشال. **الأبواب/الفصول/البسملة/الأرقام ما تتلمسش** — دي فهرس الكتاب.

البوابة اللي بتحمي النص: دمج (عنوان+متن) لكل قسم بالترتيب قبل وبعد، وsha256 لازم يتطابق.
أي كتاب مش مطابق: مبيتكتبش، والأداة بتتوقف فورًا.

الاستخدام:
  python3 tools/merge_line_titles.py <tree>            # معاينة (مفيش كتابة)
  python3 tools/merge_line_titles.py <tree> --apply    # تنفيذ
"""
import glob, hashlib, json, lzma, os, re, sys

TERM = '.:!?،؛»"…'
HEAD = re.compile(r'^(باب|فصل|كتاب|مقدمة|المقدمة|الجزء|جزء|الباب|الفصل|الكتاب|تنبيه|فائدة|مسألة|فرع|ذكر|'
                  r'خاتمة|القسم|قسم|حديث|الحديث|المبحث|مبحث|تمهيد|المدخل|مدخل|الفهرس|فهرس|المجلد|مجلد)')
NUM = re.compile(r'^[\d\s\-–\.\(\)\[\]]+$')

def cls_of(t):
    if t.startswith('بسم الله'): return 'بسملة'
    if NUM.match(t): return 'رقم_فقط'
    if HEAD.match(t): return 'عنوان_باب'
    if t[-1] in TERM: return 'جملة_كاملة'
    return 'شظية_مقطوعة'

TARGET = {'جملة_كاملة', 'شظية_مقطوعة'}

def load(p):
    raw = lzma.decompress(open(p, 'rb').read(), format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
    if not m:
        return None
    dec = json.JSONDecoder()
    arr, end = dec.raw_decode(raw, m.end())
    return raw, m.end(), end, arr

def text_of(arr):
    """نص كل الأقسام بالترتيب — بايت-ببايت، بدون فواصل مخترعة."""
    parts = []
    for it in arr:
        if not isinstance(it, list):
            continue
        parts.append((it[0] or '') if len(it) > 0 else '')
        parts.append((it[1] or '') if len(it) > 1 else '')
    return ''.join(parts)

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    apply_ = '--apply' in sys.argv
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    rows = []
    done = reverted = skipped = 0
    merged_total = 0
    stop = False
    for p in sorted(glob.glob(os.path.join(D, '*.lzma'))):
        name = os.path.basename(p)
        if '_idx' in name or stop:
            continue
        got = load(p)
        if got is None:
            skipped += 1; continue
        raw, js, je, arr = got
        n = 0
        new = []
        for it in arr:
            if (isinstance(it, list) and len(it) >= 2
                    and isinstance(it[0], str) and isinstance(it[1], str)
                    and it[0].strip() and not it[1].strip()
                    and cls_of(it[0].strip()) in TARGET):
                it2 = list(it)
                it2[1] = it2[0] + it2[1]   # الدمج بيحفظ كل محرف، حتى المسافة اللي كانت في متن فاضي
                it2[0] = ''
                new.append(it2); n += 1
            else:
                new.append(it)
        if not n:
            continue
        before = text_of(arr); after = text_of(new)
        hb = hashlib.sha256(before.encode('utf-8')).hexdigest()
        ha = hashlib.sha256(after.encode('utf-8')).hexdigest()
        if hb != ha or len(new) != len(arr):
            reverted += 1
            rows.append((name, n, 'FAIL', hb, ha))
            stop = True
            print('توقف: %s مش مطابق — متن %s · بعد %s' % (name, hb[:16], ha[:16]))
            break
        if apply_:
            body = json.dumps(new, ensure_ascii=False, separators=(', ', ': '))
            data = (raw[:js] + body + raw[je:]).encode('utf-8')
            tmp = p + '.tmp'
            open(tmp, 'wb').write(lzma.compress(data, format=lzma.FORMAT_ALONE, preset=6))
            os.replace(tmp, p)
        done += 1
        merged_total += n
        rows.append((name, n, 'PASS', hb, ha))
    with open(os.path.join(root, 'tools', 'MERGE_LINE_TITLES.tsv'), 'w', encoding='utf-8', newline='') as fh:
        fh.write('file\tmerged\tgate\tsha_before\tsha_after\n')
        for r in rows:
            fh.write('%s\t%d\t%s\t%s\t%s\n' % r)
    print('وضع=%s · كتب عدّت البوابة=%d · كتب اترجعت=%d · كتب متخطّاة=%d · أقسام اندمجت=%d'
          % ('تنفيذ' if apply_ else 'معاينة', done, reverted, skipped, merged_total))

if __name__ == '__main__':
    main()
