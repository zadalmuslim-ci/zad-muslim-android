#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبني جزء oi_lz من ملف مصدر OpenITI — قاعدة التقسيم 2026-12-13.
`###`=قسم جديد · `#`=سطر متن في القسم الحالي · `~~`=تكملة · `PageV*/ms*`/`#META#`=ترميز يتشال.
صفر سطر يتحوّل قسمًا من غير `###`.
  python3 build_oi_part.py --source X.mARkdown --key olr --out /tmp/olr01.lzma
"""
import argparse, hashlib, json, lzma, os, re, sys

META_END = '#META#Header#End#'
# ضغط حتمي: كل المعاملات مكتوبة — صفر اعتماد على الافتراضي (2026-12-13)
FILTERS = [{'id': lzma.FILTER_LZMA1, 'preset': 6, 'dict_size': 1 << 23}]
HEAD = re.compile(r'^#+\s*\|')  # عنوان = أي مستوى # + شرطة، مش النص اللي بيبدأ بـ#


PAGE = re.compile(r'^#+\s*\$\s*[\d\s\-–—]*')   # علامة صفحة `### $ 1 -` — مش عنوان ومش متن
# 2026-12-13 (قرار main): علامة الصفحة اللي بعدها كلام مش علامة — دي مدخل بنصه.
# مقيس: `### $ 2 - ومنه عبيد مولى رسول الله ...` في تاريخ دمشق ٨٤٦٤ سطر، تهذيب التهذيب ١١٩٥٨،
# ومعجم البلدان ٨٣٧٧، وأسد الغابة ٦٦٩٢ — كانت بتتشال كلها كأنها أرقام صفحات ⇒ نص ضايع.
PAGE_NUM = re.compile(r'^#+\s*\$+\s*[\d\s\-–—]*(?:ms\d+)?\s*')
ENTRY_TITLE_MAX = 120   # مدخل قصير ⇒ عنوان قسم؛ أطول ⇒ متن قسم بلا عنوان (صفر حذف وصفر اختراع)


def strip_markup(s):
    s = re.sub(r'\s?PageV\d+P\d+', '', s)
    # 2026-12-14 (قرار main): `ms###` **ما يتشالش**. أمر محمد ١٢ ديسمبر «اوعى تحذف حاجة من المحتوى
    # نهائيا صلح اه اما يحذف لا»، وقاعدة التنقية: المادة الدخيلة تتخطاها طبقة العرض ومتشالش من المشحون.
    # المشحون الحالي فيه العلامات، والباني كان بيشيلها ⇒ إعادة بناء كانت هتحذفها من ١٠٢ كتاب.
    # الفلتر في العرض (G140 · G227) هو اللي بيخفيها عن المستخدم، مش الباني.
    # 2026-12-13 (main): تفريغات ويكي مصدر بتسيب وسوم HTML وأقواس قوالب جوّه المتن.
    # مقيس في `x033` (النكت والعيون للماوردي): ٤٬٤٣٩ سطر فيه <div dir="rtl" id="book-container">
    # و`{{` حوالين آية. الوسم والقوس مش نص كتاب، والنص اللي بينهم بيفضل زي ما هو.
    s = re.sub(r'</?div[^>]*>', ' ', s)
    s = re.sub(r'</?span[^>]*>', ' ', s)
    s = re.sub(r'\{\{|\}\}', ' ', s)
    return s


def parse(text, fallback=False):
    # fallback: مصدر بلا `#+ |` خالص ⇒ عناوينه `#`/`##`/`###` بلا شرطة (اصطلاح OpenITI نفسه).
    head_rx = HEAD if not fallback else re.compile(r'^#+\s+\S')
    lines = text.split('\n')
    start = 0
    for i, l in enumerate(lines):
        if l.startswith(META_END):
            start = i + 1
            break
    secs = []
    cur = None
    for i in range(start, len(lines)):
        l = lines[i]
        if not l.strip():
            continue
        if PAGE.match(l):
            m = PAGE_NUM.match(l)
            rest = l[m.end():].strip() if m else ''
            if not rest:
                continue                  # علامة صفحة فاضية: تتشال، مش قسم ومش متن
            if len(rest) <= ENTRY_TITLE_MAX:
                if cur:
                    secs.append(cur)
                cur = [strip_markup(rest), []]
            else:
                if cur is None:
                    cur = ['', []]
                cur[1].append(strip_markup(rest))
            continue
        if head_rx.match(l):
            if cur:
                secs.append(cur)
            cur = [re.sub(r'^#+\s*\|*\s*', '', l).strip(), []]
            continue
        if l.startswith('~~'):
            t = strip_markup(l[2:].strip())
            if cur is None:
                cur = ['', []]
            if cur[1]:
                cur[1][-1] = cur[1][-1] + ' ' + t
            else:
                cur[1].append(t)
            continue
        if l.startswith('#'):
            if cur is None:
                cur = ['', []]
            cur[1].append(strip_markup(l[1:].strip()))
            continue
        if cur is not None:
            cur[1].append(strip_markup(l.strip()))
    if cur:
        secs.append(cur)
    out = [(t, ' '.join(b).strip()) for t, b in secs]
    if fallback and not any(t for t, _b in out):
        # مفيش عنوان خالص: أول سطر غير فاضي يبقى عنوان القسم الوحيد (قرار main)، وإلا رفض.
        body = ' '.join(b for _t, b in out).strip()
        first = next((x.strip() for x in body.split('\n') if x.strip()), '')
        return [('', body)] if body else []
    return out


# ---------------------------------------------------------------- ترويسة الناشر/المحقق
# 2026-12-13 (قرار main): الترويسة الببليوغرافية في أول المتن (`المؤلف:` · `المحقق:` · `الناشر:` ·
# `الطبعة:` · `عدد الأجزاء:` · `[ترقيم الكتاب…]`) مش كلام المؤلف، والمستخدم بيقراها على إنها كلامه.
# **مكان التنقية هنا — في الباني — مش أداة بتمشي بعده**: أداة بعد الباني معناها أول إعادة بناء
# بترجّع الترويسة ومحدش يعرف ليه. مقيس: ٧ متون من ٥١١.
# **اللي بيتشال**: البلوك المنظّم بس. **اللي بيفضل**: النثر بعده (ترجمة المؤلف، مقدمة المحقق النصية) —
# شيل بيانات ≠ شيل محتوى.
# 2026-12-13: ماركرات الخط الآلي (AUTO / EDITOR / CHECK) كانت بتدخل العناوين المشحونة —
# G161 قاس ١٬٢١٩ عنوان في ١١ مجلد. الماركر أثر أداة، مش نص كتاب، فبيتشال هنا في الباني:
# من **أول** العنوان بس، وبقية العنوان ما تتلمسش (نفس قاعدة tools/clean_titles.py).
TITLE_MARK = re.compile(r'^\s*(AUTO|EDITOR|CHECK)\s*[|\]:\-]?\s*')


BIB_LABELS = ("الكتاب", "المؤلف", "المحقق", "الناشر", "الطبعة", "عدد الأجزاء", "عدد الصفحات",
              "المصدر", "الجزء", "تحقيق", "الناشرون")
_BIB_ALT = "|".join(BIB_LABELS)
_BIB_AT = re.compile(r'^\s*(?:' + _BIB_ALT + r')\s*:')
_BIB_NEXT = re.compile(r'(?:^|\n)\s*(?:' + _BIB_ALT + r')\s*:')
_BIB_BRACKET = re.compile(r'^\s*\[[^\]]*\]')
_BIB_META = re.compile(r'^\s*#+\s*META#\S*.*$', re.M)
# 2026-12-13 (main): الحد **مقيس** مش مخمَّن. أطول ترويسة ببليوغرافية حقيقية في الدفعة:
# ms1727 (صحيح مسلم — نسخة الشاملة) = ١٦٧٣ حرفًا مقيسة بـstrip_bib_header. الحد ١٨٠٠ = المقيس + هامش.
# مش أكبر: oja بيرفع ١٨٣٨٣ حرفًا (مش ترويسة — الشيل بياكل متن)، وdata:موطأ مالك بيشيل ٤٤ مدى قرآني
# (حارس الأقواس بيرفضه) — الاتنين بيفضلوا مرفوضين بالسبب، مش بحد أكبر.
BIB_MAX_STRIP = 1800


def _bib_cut_one(s):
    """يقصّ حقلًا واحدًا من أول النص، أو None لو مفيش حقل."""
    m = _BIB_AT.match(s)
    if m:
        rest = s[m.end():]
        stops = [len(rest)]
        for rx in (_BIB_NEXT, _BIB_BRACKET):
            mm = rx.search(rest)
            if mm:
                stops.append(mm.start())
        nn = re.search(r'\n\s*\n', rest)
        if nn:
            stops.append(nn.start())
        # الحقل ممكن يمتد على أكتر من سطر: القص بينتهي عند أول سطر جديد بيبدأ بحقل أو قوس أو سطر فاضي.
        mline = re.search(r'\n(?=\s*(?:(?:' + _BIB_ALT + r')\s*:|\[|\n))', rest)
        if mline:
            stops.append(mline.start())
        return rest[min(stops):]
    m = _BIB_BRACKET.match(s)
    if m:
        return s[m.end():]
    m = _BIB_META.match(s)
    if m:
        return s[m.end():]
    return None


def strip_bib_header(secs):
    """يشيل الترويسة الببليوغرافية البادئة فقط. بيرجّع (secs, عدد_الأحرف_المشالة).

    2026-12-13 (main): **حارس fail-closed على المدى القرآني**. `{` ممكن يكون في قسم و`}` في القسم اللي بعده،
    فحماية على مستوى الفقرة مش كفاية. الحارس هنا: **عدد `{` و`}` قبل الشيل لازم يساوي بعدُه بالظبط** —
    لو اختلف، يبقى الشيل قطّع مدى قرآني ⇒ **نرفض ولا نكتب الملف** (الكتاب يتخطى، مش يتنضّف بالغلط).
    """
    before = (sum((b or '').count('{') for _t, b in secs), sum((b or '').count('}') for _t, b in secs))
    out = [list(x) for x in secs]
    removed = 0
    # 2026-12-13 (main): الشيل في **القسم الأول بس**. القياس: oja كان الشيل بيمشي على أقسام كتير
    # ويشيل ١٨٣٨٣ حرفًا من متنه (٠٫١٨٩ من الكتاب)، وdata:موطأ مالك شال ٤٤ مدى قرآني. الترويسة
    # مكانها أول المتن، مش أي قسم. الحد الأقصى للسيل (BIB_MAX_STRIP) بيفضل حارسًا فوق ده.
    for i in range(min(1, len(out))):
        body = out[i][1] or ''
        while True:
            nxt = _bib_cut_one(body)
            if nxt is None:
                break
            removed += len(body) - len(nxt)
            body = nxt
            if removed > BIB_MAX_STRIP:
                raise SystemExit('FAIL: الشيل عدّى %d حرف في قسم %d — ده مش بلوك مقدمة' % (BIB_MAX_STRIP, i))
        out[i][1] = body
        if body.strip():
            break
    after = (sum((b or '').count('{') for _t, b in out), sum((b or '').count('}') for _t, b in out))
    if after != before:
        raise SystemExit('FAIL: الشيل غيّر عدد أقواس المدى القرآني (%s ⇒ %s) — مدى عبر الأقسام. الكتاب يترفض.' % (before, after))
    return [tuple(x) for x in out], removed


def selftest():
    """كاناري: مصدر فيه علامة صفحة ⇒ العلامة لازم تفضل في الناتج.

    قرار 2026-12-14: `ms###` ما يتشالش من المحتوى (أمر المالك «اوعى تحذف حاجة من المحتوى»).
    كاناري بيفشل لو رجع حد يشيلها تاني.
    """
    import tempfile
    d = tempfile.mkdtemp()
    src = os.path.join(d, "src.txt")
    open(src, "w", encoding="utf-8").write(
        "### باب الطهارة\n# قال النبي ms001 إنما الأعمال بالنيات ms002 وقال\n"
        "### باب الصلاة\n# الصلاة عماد الدين ms003\n")
    out = os.path.join(d, "out.lzma")
    main(["--source", src, "--key", "canary", "--out", out])
    raw = lzma.decompress(open(out, "rb").read()).decode("utf-8")
    n = len(re.findall(r"ms\d+", raw))
    ok = n == 3 and "ms001" in raw
    print("CANARY %s — علامات في الناتج=%d (المطلوب ٣) · ms001=%s"
          % ("PASS" if ok else "FAIL", n, "ms001" in raw))
    return 0 if ok else 1


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument('--source')
    ap.add_argument('--key')
    ap.add_argument('--out')
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest()
    if not (a.source and a.key and a.out):
        ap.error('--source --key --out required (أو --selftest)')
    text = open(a.source, encoding='utf-8', errors='replace').read()
    # fail-closed: مصدر بلا ### مالوش قاعدة معروفة — القاعدة الحالية بتحوّله قسم واحد،
    # وده يمسح الكتاب. فبنرفض البناء بدل ما نطلّع ناتج غلط (2026-12-13، عيّنة ٣ من ٦).
    # `######OpenITI#` بيبدأ بـ### كمان — فبنعدّ العناوين الحقيقية `#+ |` (أي مستوى)
    n_head = sum(1 for l in text.split(chr(10)) if re.match(r'^#+\s*\|', l))
    fallback = (n_head == 0)
    if fallback:
        n_alt = sum(1 for l in text.split(chr(10)) if re.match(r'^#+\s+\S', l))
        if n_alt == 0 and not any(x.strip() for x in text.split(chr(10))):
            print('REFUSED — صفر عنوان وصفر سطر غير فاضي ⇒ مفيش قاعدة · ' + a.source, file=sys.stderr)
            return 3
    secs = parse(text, fallback=fallback)
    # 2026-12-13 (قرار main): الترويسة الببليوغرافية بتتشال هنا — في الباني — مش في أداة بعده.
    secs, bib_removed = strip_bib_header(secs)
    marks = 0
    if secs:
        fixed = []
        for t, b in secs:
            t = t or ''
            if TITLE_MARK.match(t):
                t = TITLE_MARK.sub('', t, count=1).strip()
                marks += 1
            # 2026-12-13 (main): ماركر الصفحة ممكن يبقى **ملزوق في آخر عنوان حقيقي**
            # («كتاب الوحي PageV01P216» في olf01) أو وسم span في آخره («…</span>» في oumd01).
            # فالتنضيف بيتطبق على كل عنوان، مش بس اللي بيبدأ بعلامة صفحة.
            t2 = strip_markup(t).strip()
            if t2 != t:
                marks += 1
                t = t2
            if not t and not (b or '').strip():
                continue
            fixed.append((t, b))
        secs = fixed
    arr = [[t, b] for t, b in secs]
    head = 'DB.oi=window.DB.oi||{};DB.oi["%s"]=' % a.key
    blob = (head + json.dumps(arr, ensure_ascii=False) + ';').encode('utf-8')
    open(a.out, 'wb').write(lzma.compress(blob, format=lzma.FORMAT_ALONE, filters=FILTERS))
    data = open(a.out, 'rb').read()
    letters = sum(len(t) + len(b) for t, b in secs)
    print('bib_removed=%d markers_cleaned=%d ' % (bib_removed, marks) + 'key=%s · أقسام=%d · بعنوان=%d · بلا_عنوان=%d · حروف=%d · lzma=%d · sha256=%s' % (
        a.key, len(secs), sum(1 for t, b in secs if t), sum(1 for t, b in secs if not t),
        letters, len(data), hashlib.sha256(data).hexdigest()))
    return 0


if __name__ == '__main__':
    sys.exit(main())
