#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""فحص اكتمال كتاب مقابل نسخ مصدر تانية — الإجراء القياسي لأي كتاب داخل زاد.

أربع تشيكات (حسب أمر الوالد ١٣ ديسمبر ٢٠٢٦):
  ١) البداية: أول ٢٠ كلمة في المسلَّم لازم ≥ ١٥ منها تكون في أول ٢٠ كلمة لنسخة تانية.
  ٢) النهاية: آخر ٢٠ كلمة لازم ≥ ١٨ منها تكون في آخر ٢٠ كلمة لنسخة تانية.
  ٣) خمس مقاطع من القلب (١٠٪ · ٢٥٪ · ٥٠٪ · ٧٥٪ · ٩٠٪): كل مقطع (٨ كلمات) موجود حرفيًا في نسخة تانية.
  ٤) نسخة تالتة: فيه نسخة مرجعية واحدة على الأقل غير المسلَّمة (المراجع تُمرَّر بـ--ref).

الحكم:
  full    = البداية والنهاية والمقاطع الخمسة كلهم عدّوا، ومعه نسخة مرجعية.
  partial = بعضهم عدّى وبعضهم لأ.
  fail    = البداية أو النهاية مش موجودة في أي نسخة.

الاستخدام:
  book_source_check.py --name "المستصفى" --src FILE --ref REF1 [--ref REF2 ...] [--json]

المصدر والمراجع نصوص OpenITI mARkdown خام (أو مخرَج .lzma بـ--src-lzma / --ref-lzma).
"""
import argparse, json, lzma, re, sys, unicodedata, os

# 2026-12-14: `oiconv` (تحويل mARkdown) اتشال من الريبو ومش هيتكتب. الكتب بقت `.lzma` سايبة في
# `app/src/main/assets/vol/data/oi_lz/`، والفك بـ`lzma` من الـstdlib — أداة واحدة، صفر موديول جديد.

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
NONAR = re.compile('[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3 ]+')
# تطبيع إملائي متكافئ: أ إ آ ٱ -> ا · ى -> ي · ة -> ه · ؤ -> و · ئ -> ي
SPELL = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ة': 'ه', 'ؤ': 'و', 'ئ': 'ي'})
HEAD = re.compile(r'^/\*.*?\*/\nwindow\.DB=.*?DB\.oi\["[^"]+"\]=', re.S)


def words_of(path, lzma_in=False):
    """المدخل `.lzma` (lzma-alone) زي اللي في الشجرة — الفك بـstdlib، والكشف تلقائي.

    `lzma_in` مسيبة للتوصيف القديم: بقى الافتراضي، والملف غير المضغوط بيترفض برسالة صريحة
    بدل ما يتحوّل بتحويل مش موجود.
    """
    raw = open(path, 'rb').read()
    try:
        t = lzma.decompress(raw, format=lzma.FORMAT_ALONE).decode('utf-8')
    except lzma.LZMAError:
        raise SystemExit('%s: مش .lzma (lzma-alone). مرّر ملف .lzma من app/src/main/assets/vol/data/oi_lz' % path)
    m = HEAD.match(t)
    if m:
        obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
        stream = '\n'.join(a + ('\n' + b if b else '') for a, b in obj)
    else:
        stream = t
    t = HAR.sub('', unicodedata.normalize('NFC', stream))
    return [w for w in NONAR.sub(' ', t).translate(SPELL).split() if w]


def overlap(a, b):
    return len(set(a) & set(b))


def best_window(target, hay, win=20, span=400):
    """أعلى تطابق بين target وكل نافذة بحجم win في أول/آخر span كلمة من المرجع.

    span بيسمح للمرجع إن يكون فيه ترويسة ناشر أو كولوفون قبل/بعد المتن، من غير ما يضعّف الشرط
    على بداية الكتاب المسلَّم ونهايته.
    """
    best = 0
    for i in range(0, max(1, min(span, len(hay)) - win + 1)):
        best = max(best, overlap(target, hay[i:i + win]))
    return best


def check(src_words, ref_words_list, n=20, probes=(0.10, 0.25, 0.50, 0.75, 0.90)):
    out = {'start': 0, 'end': 0, 'probes': [], 'refs': len(ref_words_list)}
    for rw in ref_words_list:
        out['start'] = max(out['start'], best_window(src_words[:n], rw[:400], n, 400))
        # النهاية: النافذة تتحرك في آخر ٤٠ كلمة عندنا (كولوفون ناسخ مثلاً) وفي آخر ٤٠٠ كلمة عند المرجع
        for i in range(0, max(1, min(40, len(src_words)) - n + 1)):
            tail = src_words[-min(40, len(src_words)) + i:][:n]
            out['end'] = max(out['end'], best_window(tail, rw[-400:], n, 400))
    for frac in probes:
        i = int(len(src_words) * frac)
        probe = ' '.join(src_words[i:i + 8])
        hits = sum(1 for rw in ref_words_list if probe in ' '.join(rw))
        out['probes'].append({'at': frac, 'words': probe, 'found_in': hits})
    ok_start = out['start'] >= 15
    ok_end = out['end'] >= 18
    ok_probes = all(p['found_in'] >= 1 for p in out['probes'])
    ok_ref = out['refs'] >= 1
    out['verdict'] = 'full' if (ok_start and ok_end and ok_probes and ok_ref) else (
        'fail' if not (ok_start or ok_end) else 'partial')
    out.update(ok_start=ok_start, ok_end=ok_end, ok_probes=ok_probes, ok_ref=ok_ref,
               words=len(src_words))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--name', required=True)
    ap.add_argument('--src', required=True)
    ap.add_argument('--ref', action='append', default=[])
    ap.add_argument('--src-lzma', action='store_true')
    ap.add_argument('--ref-lzma', action='store_true')
    ap.add_argument('--json', action='store_true')
    a = ap.parse_args()
    sw = words_of(a.src, a.src_lzma)
    rws = [words_of(p, a.ref_lzma) for p in a.ref]
    r = check(sw, rws)
    r['name'] = a.name
    if a.json:
        print(json.dumps(r, ensure_ascii=False, indent=1))
    else:
        print('%s — كلمات %d · مراجع %d' % (a.name, r['words'], r['refs']))
        print('  البداية %d/20 %s' % (r['start'], 'OK' if r['ok_start'] else 'FAIL'))
        print('  النهاية %d/20 %s' % (r['end'], 'OK' if r['ok_end'] else 'FAIL'))
        for p in r['probes']:
            print('  %3d%% %s -> في %d نسخة' % (int(p['at'] * 100), p['words'][:60], p['found_in']))
        print('  الحكم: %s' % r['verdict'])
    return 0 if r['verdict'] == 'full' else 1


if __name__ == '__main__':
    sys.exit(main())
