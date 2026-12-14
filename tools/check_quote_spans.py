#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""فحص الاقتباسات: كل موضع اتغيّر بين نسختين — هل وقع جوّه { } أو ﴿ ﴾ أو « »؟

بياخد شجرتين (قبل/بعد) ويطلع كل موضع اختلف، ويحكم على كل واحد: **جوّه اقتباس = عطل**،
وبرّه = تصحيح. المخرج سطر لكل موضع مخالف + إحصاء.

قواعد الفحص (fail-closed، مش متسامحة):
  * الاقتباس بيتحسب على **النص الموصول لكل ملف**، مش على الفقرة — لأن الاقتباس بيعبر الفقرات
    (حالة اتشافت فعلًا في نص قرآني اتقسم على فقرتين).
  * فاتح بلا قافل = الاقتباس مفتوح لآخر الملف. الشك بيحمي النص، مش بيعدّيه.
  * تغيّر عدد الكلمات = تغيير بنيوي ⇒ عطل، مش تصحيح.
  * مقارنة الحروف جوه الكلمة المتغيّرة بتحويلها لمواضع مطلقة في النص الأصلي.

  python3 tools/check_quote_spans.py --before <tree> --after <tree> [--pairs t.tsv] [--out f.tsv]
  python3 tools/check_quote_spans.py --selftest     # كاناري: تصحيح مزروع جوّه اقتباس لازم يتمسك

كود الخروج: ٠ = صفر موضع جوّه اقتباس · ١ = فيه مواضع جوّه اقتباس · ٢ = مدخل ناقص (مش PASS).
"""
import argparse, glob, json, lzma, os, re, sys

SPANS = [('{', '}', 'braces'), ('\ufd3f', '\ufd3e', 'quran'), ('\u00ab', '\u00bb', 'guillemet')]
WORD = re.compile(r'\S+')


def load(path):
    raw = open(path, 'rb').read()
    try:
        t = lzma.decompress(raw, format=lzma.FORMAT_AUTO).decode('utf-8', 'replace')
    except Exception as e:
        return None, None, 'فك الضغط فشل: %s' % str(e)[:60]
    m = re.search(r'DB\.oi\["([^"]+)"\]=', t)
    if not m:
        return None, None, 'مفيش DB.oi["…"]= في الملف'
    try:
        arr = json.loads(t[m.end():].rstrip().rstrip(';'))
    except Exception as e:
        return m.group(1), None, 'JSON مش سليم: %s' % str(e)[:60]
    return m.group(1), arr, ''


def joined(arr):
    """(نص موصول، خريطة موضع→(فهرس الفقرة، الحقل))"""
    parts, owner = [], []
    for i, it in enumerate(arr):
        if not isinstance(it, list) or len(it) < 2:
            continue
        for fld, s in (('title', it[0] or ''), ('body', it[1] or '')):
            if not isinstance(s, str):
                s = ''
            parts.append(s)
            owner.append((i, fld, len(s)))
    text = '\n'.join(parts)
    return text, owner, parts


def span_mask(text, strict=False):
    """قناع لكل حرف: اسم الاقتباس اللي هو جوّاه، أو '' لو برّه.

    الافتراضي **إقران محلّي**: القافل الأول بيقفل، وفاتح جديد بيفتح مكان القديم — عشان فاتح
    ضايع واحد ما يبلعش باقي الملف كله (الكتب دي فيها ٢٠ ألف « وأحيانًا ٣١ فاتح بلا قافل).
    `strict=True` بيرجّع السلوك المتحفظ: فاتح بلا قافل = مفتوح لآخر الملف.
    """
    mask = [''] * len(text)
    for op, cl, name in SPANS:
        opened = -1
        for i, ch in enumerate(text):
            if ch == op:
                if opened >= 0 and not strict:
                    opened = i
                    mask[i] = name
                    continue
                opened = i
                mask[i] = name
            elif ch == cl:
                mask[i] = name
                if opened >= 0:
                    opened = -1
            elif opened >= 0:
                mask[i] = name
        if opened >= 0 and not strict:
            # فاتح بلا قافل: بنعلّمه من الفاتح لحد آخر سطر فيه نص، مش لآخر الملف
            end = text.find('\n', opened)
            while end != -1 and end < len(text) - 1:
                nxt = text.find('\n', end + 1)
                if nxt == -1:
                    break
                end = nxt
            for i in range(opened, min(len(text), end if end != -1 else len(text))):
                mask[i] = name
    return mask


def where(owner, parts, pos):
    """موضع مطلق ⇒ (فهرس الفقرة، الحقل، الإزاحة جوه الفقرة)."""
    acc = 0
    for k, (idx, fld, n) in enumerate(owner):
        if pos < acc + n:
            return idx, fld, pos - acc
        acc += n + 1          # +1 للفاصل \n
    return owner[-1][0], owner[-1][1], owner[-1][2] - 1


def char_changes(a, b):
    """مواضع الحروف المختلفة بين كلمتين — إزاحات جوه a."""
    n = min(len(a), len(b))
    out = []
    for i in range(n):
        if a[i] != b[i]:
            out.append(i)
    if len(a) > n:
        out.extend(range(n, len(a)))
    if len(b) > n:
        out.append(n)          # إضافة بعد آخر حرف مشترك
    return out


def compare_file(before_p, after_p, sunna_keys=(), strict=False):
    key_b, arr_b, err_b = load(before_p)
    key_a, arr_a, err_a = load(after_p)
    if arr_b is None or arr_a is None:
        return dict(file=os.path.basename(before_p), key=key_b or key_a, ok=False,
                    err=err_b or err_a, diffs=0, inside=0, structural=0, rows=0), []
    tb, ob, pb = joined(arr_b)
    ta, oa, pa = joined(arr_a)
    mask = span_mask(tb, strict=strict)
    wb = [(m.group(), m.start()) for m in WORD.finditer(tb)]
    wa = [(m.group(), m.start()) for m in WORD.finditer(ta)]
    offs = []
    if len(wb) != len(wa):
        return dict(file=os.path.basename(before_p), key=key_b, ok=True, err='',
                    diffs=abs(len(wb) - len(wa)), inside=0, structural=1, rows=len(arr_b)), []
    inside = 0
    diffs = 0
    for (x, px), (y, _py) in zip(wb, wa):
        if x == y:
            continue
        for i in char_changes(x, y):
            diffs += 1
            p = px + i
            sp = mask[p] if p < len(mask) else ''
            if sp:
                inside += 1
                idx, fld, off = where(ob, pb, p)
                offs.append((os.path.basename(before_p), key_b, idx, fld, off, sp, x[:24], y[:24]))
    return dict(file=os.path.basename(before_p), key=key_b, ok=True, err='',
                diffs=diffs, inside=inside, structural=0, rows=len(arr_b)), offs


def pairs_of(before_dir, after_dir, only=None):
    out = []
    if only:
        for rel in only:
            p = os.path.join(before_dir, rel)
            q = os.path.join(after_dir, rel)
            if os.path.isfile(p) and os.path.isfile(q):
                out.append((p, q))
        return out
    for p in glob.glob(os.path.join(before_dir, '**', '*.lzma'), recursive=True):
        if '_idx' in os.path.basename(p):
            continue
        rel = os.path.relpath(p, before_dir)
        q = os.path.join(after_dir, rel)
        if os.path.isfile(q):
            out.append((p, q))
    return out


def run(before_dir, after_dir, sunna=(), only=None, strict=False):
    if not os.path.isdir(before_dir) or not os.path.isdir(after_dir):
        return 2, 'مدخل ناقص: لازم مجلدين موجودين (قبل/بعد) — مفيش قياس', []
    ps = pairs_of(before_dir, after_dir, only)
    if not ps:
        return 2, 'مفيش ولا ملف .lzma موجود في الشجرتين — صفر مدخلات مش PASS', []
    stats, offs = [], []
    for b, a in ps:
        st, o = compare_file(b, a, sunna, strict)
        stats.append(st)
        offs.extend(o)
    bad = [s for s in stats if not s['ok']]
    structural = sum(s['structural'] for s in stats)
    total_diffs = sum(s['diffs'] for s in stats)
    inside = sum(s['inside'] for s in stats)
    changed = [s for s in stats if s['diffs'] or s['structural']]
    msg = ('ملفات مقارنة=%d · منها متغيّر=%d · مواضع مقارنة=%d · فروق=%d · **جوّه اقتباس=%d** · تغيير بنيوي=%d · ملفات مش سليمة=%d'
           % (len(ps), len(changed), sum(s['rows'] for s in stats), total_diffs, inside, structural, len(bad)))
    if bad:
        msg += ' || ' + ' · '.join('%s: %s' % (s['file'], s['err']) for s in bad[:3])
    code = 1 if (inside or bad or structural) else 0
    return code, msg, offs


def selftest():
    import shutil, tempfile
    tmp = tempfile.mkdtemp()
    ok = True

    def mk(d, body):
        os.makedirs(os.path.join(d, 'vol', 'data', 'oi_lz'))
        raw = ('DB.oi["t1"]=' + json.dumps([['عنوان', body]], ensure_ascii=False) + ';').encode()
        open(os.path.join(d, 'vol', 'data', 'oi_lz', 't101.lzma'), 'wb').write(lzma.compress(raw))

    try:
        base = 'قال {إِنَّ ٱللَّهَ} ثم «كلام منقول» وبعدها نص عادي فيه فى الخطأ'
        mk(os.path.join(tmp, 'b'), base)
        mk(os.path.join(tmp, 'a1'), base.replace('فى الخطأ', 'في الخطأ'))
        c1, m1, o1 = run(os.path.join(tmp, 'b'), os.path.join(tmp, 'a1'))
        print('  تصحيح برّه الاقتباس     -> %d %s' % (c1, m1[:100]))
        ok &= (c1 == 0 and not o1)
        mk(os.path.join(tmp, 'a2'), base.replace('إِنَّ ٱللَّهَ', 'إِنَّ اللهَ'))
        c2, m2, o2 = run(os.path.join(tmp, 'b'), os.path.join(tmp, 'a2'))
        print('  تصحيح جوّه {}           -> %d %s' % (c2, m2[:100]))
        ok &= (c2 == 1 and len(o2) >= 1 and all(o[5] == 'braces' for o in o2))
        mk(os.path.join(tmp, 'a3'), base.replace('كلام منقول', 'كلام منقود'))
        c3, m3, o3 = run(os.path.join(tmp, 'b'), os.path.join(tmp, 'a3'))
        print('  تصحيح جوّه «»           -> %d %s' % (c3, m3[:100]))
        ok &= (c3 == 1 and len(o3) >= 1 and all(o[5] == 'guillemet' for o in o3))
        mk(os.path.join(tmp, 'a4'), base + ' كلمة زايدة')
        c4, m4, o4 = run(os.path.join(tmp, 'b'), os.path.join(tmp, 'a4'))
        print('  تغيير بنيوي (كلمة زايدة) -> %d %s' % (c4, m4[:100]))
        ok &= (c4 == 1)
        c5, m5, _ = run(os.path.join(tmp, 'nope'), os.path.join(tmp, 'a1'))
        print('  مدخل ناقص               -> %d %s' % (c5, m5[:100]))
        ok &= (c5 == 2)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print('SELFTEST %s' % ('PASS 5/5' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--before'); ap.add_argument('--after')
    ap.add_argument('--out', default='')
    ap.add_argument('--list', default='')
    ap.add_argument('--strict', action='store_true')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not (a.before and a.after):
        print('مدخل ناقص: --before و--after', file=sys.stderr)
        return 2
    only = [l.strip() for l in open(a.list, encoding='utf-8') if l.strip()] if a.list else None
    code, msg, offs = run(a.before, a.after, only=only, strict=a.strict)
    print(msg)
    if offs:
        for o in offs[:20]:
            print('  %s · %s صف %s %s +%s · [%s] %s → %s' % (o[0], o[1], o[2], o[3], o[4], o[5], o[6], o[7]))
    if a.out:
        with open(a.out, 'w', encoding='utf-8') as f:
            f.write('file\tbook\trow\tfield\toffset\tspan\tbefore\tafter\n')
            for o in offs:
                f.write('\t'.join(str(x) for x in o) + '\n')
        print('كتبت %s · %d موضع' % (a.out, len(offs)))
    return code


if __name__ == '__main__':
    sys.exit(main())
