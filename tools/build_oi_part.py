#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبني جزء oi_lz من ملف مصدر OpenITI — قاعدة التقسيم 2026-12-13.
`###`=قسم جديد · `#`=سطر متن في القسم الحالي · `~~`=تكملة · `PageV*/ms*`/`#META#`=ترميز يتشال.
صفر سطر يتحوّل قسمًا من غير `###`.
  python3 build_oi_part.py --source X.mARkdown --key olr --out /tmp/olr01.lzma
"""
import argparse, hashlib, json, lzma, os, re, sys

META_END = '#META#Header#End#'
# وسم span السايب من المصدر: إغلاق أو فتح، وبأي خصائص لحد 40 حرفًا. النص اللي جوّه الوسم
# **بيفضل** — بيتشال الوسم نفسه بس.
SPAN_TAG = re.compile(r'</?span[^>]{0,40}>')
_LAST_INFO = (0, 0)   # (bib_removed, markers_cleaned) من آخر prepare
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
    # 2026-12-21 (G712 · DEC-2086): في وضع fallback (مصدر بلا `#+ |` خالص) الأسطر اللي بتبدأ بـ`#`
    # **مش عناوين** — دي فقرات معلَّمة بعلامة السطر في اصطلاح OpenITI. اعتبارها عناوين كان بيعمل
    # قسمًا لكل سطر، والعنوان بيتقصّ عند ENTRY_TITLE_MAX فيضيع باقيه (نص بيضيع، مش بيتخزن)،
    # ومتن القسم يفضل فاضي. المقيس: olr قبل إعادة البناء 204,683 قسمًا · 31,158 متنهم فاضي ·
    # 13,626,352 حرف متن؛ وبعد البناء من المصدر 31,946 قسمًا · صفر فاضي · 18,975,888 حرف (+39.3%).
    # القاعدة: في fallback مفيش تخمين عنوان. الأسطر كلها متن، والمصدر اللي مالوش أي بنية بيطلع
    # قسمًا واحدًا (الفرع تحت) — فصفر قسم بمتن فاضي وصفر حرف بيضيع.
    head_rx = HEAD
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
            # 2026-12-14: عنوان أطول من ENTRY_TITLE_MAX سطر متن في القسم الحالي، مش قسم جديد.
            # مقيس على ١٤٨ كتابًا: ١٬٥٨٧ عنوانًا أطول من ١٢٠ حرفًا، كلهم سطور متن معلّمة `### |`
            # في المصدر. نفس قاعدة علامة الصفحة (مدخل قصير ⇒ عنوان، أطول ⇒ متن).
            htext = re.sub(r'^#+\s*\|*\s*', '', l).strip()
            if len(htext) > ENTRY_TITLE_MAX:
                if cur is None:
                    cur = ['', []]
                cur[1].append(strip_markup(htext))
                continue
            if cur:
                secs.append(cur)
            cur = [htext, []]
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
    # 2026-12-14: قسم عنوانه بلا متن = المستخدم بيفتحه على صفحة فاضية. مقيس: ٧٬٨٩٠ قسمًا
    # في ١٤٨ كتابًا، كلهم عناوين `### |` (كتاب/باب) لازق فيها العنوان اللي بعدها. الدمج بيحفظ
    # كل كلمة: العنوان بيتقدّم على عنوان القسم اللي بعده، ومفيش قسم فاضي بيفتح.
    flat = [(t, ' '.join(b).strip()) for t, b in secs]
    merged = []
    carry = None
    for t, b in flat:
        if carry is not None:
            # 2026-12-14 (قرار main): الحد ١٢٠ ما يتجاوزش. لو الدمج عدّاه، عنوان الباب بس —
            # عنوان الكتاب معروض في القارئ والرف أصلًا، ومش لازم يتكرر في عنوان القسم.
            joined = (carry + " · " + t) if t else carry
            t = joined if len(joined) <= ENTRY_TITLE_MAX else (t or carry)
            carry = None
        if not (b or '').strip():
            carry = t
            continue
        merged.append((t, b))
    if carry:                      # آخر قسم فاضي: يفضل قسمًا بعنوانه بدل ما يضيع
        merged.append((carry, ''))
    out = merged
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
# 2026-12-14: الماركر مش دايماً في أول العنوان — `مقدمات · AUTO مقدمة الأمير` و`كتاب الطلاق ·
# AUTO ذكر الأمر…`. فالقاعدة بقت على أي موضع في العنوان، **وبتستبدل بمسافة مش بحذف**:
# حذف الفواصل حوالين الماركر بيلزق الكلمات في بعضها («مقدماتمقدمة») وده عدّ الحروف ما بيكشفهوش.
TITLE_MARK_ANY = re.compile(r'\s*[|·:#\-]*\s*\b(?:CHECK|EDITOR|AUTO)\b\s*[|·:\-]*\s*')
# `###` ماركداون سايب في أول العنوان بس — مش أي `#` في النص.
TITLE_HASH = re.compile(r'^#+\s*')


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


VOL_MARK = re.compile(r'PageV(\d+)P\d+')


def volume_spans(text):
    """(مقدمة, [(رقم المجلد, بداية, نهاية)]) — **تجزئة** بالنص: كل حرف في مجلد واحد بالظبط.

    2026-12-14: النسخة اللي كانت بتقسّم بـ`re.split` وتجمع كانت بتكرر سطر الترويسة (+٩٧ حرفًا
    في olu). النسخة دي إزاحات: مقدمة الكتاب قبل أول علامة، وبعدها مقطع لكل مجلد،
    وكل مقطع يبدأ **بعد** علامته وينتهي عند بداية العلامة اللي بعدها.
    """
    marks = [(int(m.group(1)), m.start(), m.end()) for m in VOL_MARK.finditer(text)]
    if not marks:
        return None
    # المقدمة تبدأ **بعد** كتلة `#META#`: جواها اسم المؤلف والعنوان وURI — بيانات وصفية
    # مش نص كتاب، و`parse` بيرميها. دخولها في مقطع كان بيزوّد ٩٧ حرفًا في olu و١٥٢ في buld
    # (مقيس: نفس عدد حروف كتلة الـMETA بالظبط).
    _m = text.find(META_END)
    _start = text.find("\n", _m) + 1 if _m >= 0 else 0
    front = text[_start:marks[0][1]]
    spans = []
    for i, (v, a, b) in enumerate(marks):
        nxt = marks[i + 1][1] if i + 1 < len(marks) else len(text)
        spans.append((v, b, nxt))
    return front, spans


def volume_text(text, vol):
    """نص مجلد واحد. المقدمة بتروح لمجلد البداية مرة واحدة، ومجموع الكل = النص بلا ماركرات."""
    r = volume_spans(text)
    if r is None:
        return None
    front, spans = r
    out = [text[a:b] for v, a, b in spans if v == vol]
    if not out:
        return None
    # تحقق: تغطية كاملة، مرة واحدة، صفر فجوة وصفر تكرار — وإلا رفض، مش تحذير.
    _m = text.find(META_END)
    _start = text.find("\n", _m) + 1 if _m >= 0 else 0
    joined = front + "".join(text[a:b] for v, a, b in spans)
    stripped = VOL_MARK.sub("", text[_start:])
    if joined != stripped:
        raise SystemExit("REFUSED — تجزئة المجلدات مش تغطية كاملة: %d مقابل %d"
                         % (len(joined), len(stripped)))
    if vol == spans[0][0]:
        return front + "".join(out)
    return "".join(out)


# 2026-12-14 (main): كتب مصدرها فيه علامات صفحات كتير وعنوان واحد بس (osndn01: ١٧ مجلدًا
# في ملف واحد، قسم واحد بـ١٬٣٦١٬٧٦٩ حرفًا) — المستخدم بيفتح الكتاب ومش قادر يتنقّل فيه.
# الحل: علامة الصفحة نفسها تبقى عنوان قسم. التقسيم من المصدر، مش اختراع من عندنا.
PAGE_MARK = re.compile(r'PageV(\d+)P(\d+)')
PAGE_MIN_CHARS = 20   # مقطع أقصر من كده بين صفحتين = صفحة فاضية/علامة مكررة ⇒ بيتدمج


def _safe_cut(text, pos):
    """حدّ سطر آمن للحقن: بداية سطر مش `~~` **واللي قبله مش `~~`**.

    2026-12-14 (كاناري `omi01/06/07/08`): حقن العنوان جوّه سلسلة تكملة `~~` بيقطع السطر من
    اللي قبله، فالكلمات بتلزق في بعضها (الحروف ثابتة والكلمات بتنقص — omi01: −٧٠ · omi06: −٩ ·
    omi07: −٤٢ · omi08: −٦٦) و`~~` بيفضل في المتن. القطع عند حدّ سطر بين سطرين عاديين بيحمي السلسلة.
    يرجّع None لو مفيش حدّ آمن بعد الموضع (آخر النص).
    """
    i = pos
    n = len(text)
    while True:
        le = text.find('\n', i)
        if le < 0 or le + 1 >= n:
            return None
        ls = le + 1
        nle = text.find('\n', ls)
        line = text[ls:(nle if nle >= 0 else n)]
        ps = text.rfind('\n', 0, ls - 1) + 1 if ls > 0 else 0
        prev_line = text[ps:ls - 1] if ls > 0 else ''
        if not line.startswith('~~') and not prev_line.startswith('~~'):
            return ls
        i = ls


def inject_page_headings(text, min_chars=PAGE_MIN_CHARS):
    """يحوّل علامات الصفحة لعناوين أقسام `### | المجلد V · ص P` ويرجّع (النص، (محقون، مشال، مدموج)).

    علامات المصدر مش نظيفة: في osndn01 من ٥٬٧١٨ علامة فيه **٣٬٢١٦ تكرار متتالي** و**١٨ تراجعًا**
    (رقم صفحة بيقل جوّه نفس المجلد) و١٢ قفزة أكبر من ٥ صفحات. فبنسيب العلامة اللي رقمها **زاد**
    داخل المجلد بس، وبنشيل المقطع اللي أقصر من min_chars.
    مقيس على osndn01: ٢٬٢١٢ عنوان صفحة · الحروف ١٬٣٦١٬٧٦٩ قبل = بعد · الكلمات قبل = بعد.
    مفيش حرف واحد بيضيع: العلامة كانت بتتشال أصلًا في strip_markup، مكانها بقى عنوان.
    """
    out, prev = [], 0
    curv, curp = None, -1
    kept = dropped = tiny = 0
    for m in PAGE_MARK.finditer(text):
        v, p = int(m.group(1)), int(m.group(2))
        if v != curv:
            curv, curp = v, -1
        if p <= curp:
            dropped += 1
            continue
        seg = re.sub(r'\s+', ' ', VOL_MARK.sub('', text[prev:m.start()])).strip()
        if len(seg) < min_chars and kept:
            tiny += 1
            curp = p
            continue
        cut = _safe_cut(text, m.start())
        if cut is None or cut <= prev:
            dropped += 1          # مفيش حدّ سطر آمن (جوّه سلسلة `~~` أو آخر النص): الصفحة تتشال
            curp = p
            continue
        out.append(text[prev:cut])
        out.append('\n### | المجلد %d · ص %d\n' % (v, p))
        prev = cut
        curp = p
        kept += 1
    out.append(text[prev:])
    return ''.join(out), (kept, dropped, tiny)


def _norm(t):
    return re.sub(r"\s+", " ", (t or "")).strip()


def _norm_body(b):
    """متن للمقارنة: بلا علامات صفحات وبلا فرق مسافات (المشحون اتبنى بباني قديم شال العلامات)."""
    return _norm(re.sub(r"ms\d+", " ", b or ""))[:40]


def shipped_secs(path):
    """أقسام ملف مشحون كما هي — دي الحقيقة اللي بنطابق عليها، مش أرقام على ورق."""
    raw = lzma.decompress(open(path, "rb").read()).decode("utf-8", "replace")
    m = re.search(r'DB\.oi\["[^"]+"\]\s*=\s*(\[.*\]);?\s*$', raw.strip(), re.S)
    if not m:
        return None
    try:
        return json.loads(m.group(1))
    except Exception:
        return None


def align(secs, want, hint=None):
    """(lo, hi) في `secs` اللي بيطابق `want` (أقسام الملف المشحون)، أو None.

    2026-12-14: نطاقات البيان مش كلها مظبوطة — `buld04` مسجّل 354..470 (١١٧ قسم) والمشحون
    ١١٨ قسم، فنقص ٣٬٣٥٣ حرف. المرساة على أول قسم **غير فاضي** في المشحون، والأقسام الفاضية
    اللي قبله بتتحسب من أول المصدر (buld01 بيبدأ بقسم فاضي).

    `hint` = بداية البيان: البحث حواليه ±٨ أقسام بس. البحث في المصدر كله بيلقط عنوان مكرر
    في مكان تاني (مقيس: dalil14003 ناقص ٤٥٬١٠٧ حرف)، فالمصدر كله بيتفتح بس لو مفيش مطابقة
    حوالين الدليل وكانت المطابقة **وحيدة**.
    """
    anchor = None
    for i, row in enumerate(want):
        t, b = (row[0] or ""), (row[1] if len(row) > 1 else "")
        if _norm(t) or _norm(b):
            anchor = i
            break
    if anchor is None:
        return None
    wt, wb = _norm(want[anchor][0]), _norm_body(want[anchor][1] if len(want[anchor]) > 1 else "")

    def matches(row):
        t, b = (row[0] or ""), (row[1] or "")
        if _norm(t) != wt:
            return False
        return wb == "" or _norm_body(b) == wb

    cands = [j for j, row in enumerate(secs) if matches(row)]
    if not cands:
        return None
    # الأقرب للدليل الأول، وبعده الأصغر
    # الأقرب للموضع المتوقّع (بداية البيان): العناوين بتتكرر (أرقام صفحات)، والبحث
    # في نافذة ضيقة حوالين رقم غلط بيلقط عنوان مكرر قبل مكانه (مقيس: dalil14003 ناقص ٤٥٬١٠٧).
    hit = min(cands, key=lambda j: (abs(j - anchor - hint), j)) if hint is not None else cands[0]
    lo = hit - anchor
    if lo < 0:
        if all(not _norm(r[0]) and not _norm(r[1] if len(r) > 1 else "") for r in want[:anchor]):
            lo = 0
        else:
            return None
    # العدد = كل أقسام المشحون بالحرف، الفاضي معاهم: الحواشي مربوطة بـ`key|vol|sec`
    # (Footnotes.spans)، فأي زحزحة في الترقيم بتزحزح الحواشي. المشحون فيه كتب بتبدأ بقسم
    # فاضي (buld01 · ibnqydhimma01 · ibnqyruh01 · z15001) وكتب أسقطته (mizan01) — فالباني
    # بيتبعت له `--keep-empty` من المشحون نفسه، والعدد هنا بيبقى عدد المشحون بالحرف.
    n = len(want)
    hi = lo + n - 1
    if hi >= len(secs):
        return None
    return lo, hi


def prepare(text, by_volume=None, by_fraction=None, keep_empty=False, align_to=None,
            section_start=None, section_end=None, part_index=None, part_count=None,
            split_pages=False, drop_ms=False):
    """الأقسام كما سيكتبها الباني — **مسار واحد** للبناء وللفحص.

    2026-12-14: الفحص في `rebuild_corpus` و`G690` كان بيكرر التحضير، وأول ما الباني
    اتغيّر (لزق المقدمة بمتن أول قسم) الفحص بقى يقول +45 حرفًا وهي مش موجودة. المصدر
    الواحد ده يمنع الافتراق من أصله.
    بيرجع (secs, None) أو (None, (كود, رسالة)).
    """
    text = text if isinstance(text, str) else open(text, encoding='utf-8', errors='replace').read()
    _pre_glue = ''
    if split_pages and by_volume is not None:
        # 2026-12-14: التقسيم بالصفحات **جوّه مجلد واحد** (omi · omm · …): بناخد مقطع المجلد من
        # النص الخام **قبل** ما علاماته تتشال، وبعدين بنحقن العناوين جوّاه. الترتيب العكسي مستحيل:
        # `volume_text` بيشيل `PageV` فمفيش حاجة نحقنها. والمقدمة بتلزق بأول مجلد زي مسار by_volume.
        r = volume_spans(text)
        if r is None:
            print('REFUSED — مفيش علامة مجلد في المصدر', file=sys.stderr)
            return None, (6, 'مفيش علامة مجلد في المصدر')
        front, spans = r
        # 2026-12-14: مقطع المجلد = من نهاية أول علامة ليه لحد **بداية أول علامة في المجلد اللي بعده**.
        # جمع `text[a:b]` لكل علامة كان بيدي المقاطع اللي **بين** العلامات (يعني بلا ولا علامة)،
        # فـ`inject_page_headings` كانت بتلاقي صفر علامة في omi/omm وتطلّع قسم واحد.
        idx = [i for i, (v, a, b) in enumerate(spans) if v == by_volume]
        if not idx:
            print('REFUSED — مفيش علامة مجلد %d في المصدر' % by_volume, file=sys.stderr)
            return None, (6, 'مفيش علامة مجلد %d في المصدر' % by_volume)
        seg = text[spans[idx[0]][1]:spans[idx[-1]][2]]
        if by_volume == spans[0][0]:
            seg = front + seg
        # الحقن **بعد** أول عنوان في المصدر فقط: كل اللي قبله (المقدمة) بيتعامل زي مسار by_volume
        # بالحرف — يتلزق بأول قسم. لو حقننا قبله، العنوان المحقون يبقى «أول عنوان»، والمقدمة
        # كلها تروح مسار `pre` الخام (بلا strip_markup) ⇒ `PageV` و`~~` بيرجعوا في المتن
        # (مقيس على omi01: PageV01P119 في المتن · الكلمات +١١٤).
        _m0 = re.search(r'^#+\s*\|', seg, re.M)
        head_part, rest = (seg[:_m0.start()], seg[_m0.start():]) if _m0 else (seg, '')
        rest, _pg = inject_page_headings(rest)
        print('page_headings=%d dropped=%d merged_tiny=%d' % _pg, file=sys.stderr)
        seg = head_part + rest
        _m = re.search(r'^#+\s*\|', seg, re.M)
        # المقدمة بتعدي strip_markup زي أي سطر متن: مسار `pre` في prepare بيلزقها خام، فأي
        # `PageV`/وسم فيها كان بيوصل للمتن (مقيس: omi01 — ١٣٩ علامة + ١١٤ كلمة).
        _pre_glue = re.sub(r'(?m)^~~', '', strip_markup(seg[:_m.start()] if _m else seg)).strip()
        text = seg[_m.start():] if _m else seg
        by_volume = None
        seg, _pg = inject_page_headings(seg)
        print('page_headings=%d dropped=%d merged_tiny=%d' % _pg, file=sys.stderr)
    elif split_pages:
        # نفس معالجة المقدمة زي مسار المجلد: اللي قبل أول عنوان بيتلزق بأول قسم (منضّف).
        # من غيرها `parse` بيرميه (مقيس على مقطع omm05: −٥٧٢ حرفًا).
        _m0 = re.search(r'^#+\s*\|', text, re.M)
        if _m0:
            _head, _rest = text[:_m0.start()], text[_m0.start():]
            _rest, _pg = inject_page_headings(_rest)
            print('page_headings=%d dropped=%d merged_tiny=%d' % _pg, file=sys.stderr)
            text = _rest
        else:
            # مقطع بلا ولا عنوان في المصدر (omm05): عناوين الصفحات نفسها هي العناوين.
            text, _pg = inject_page_headings(text)
            print('page_headings=%d dropped=%d merged_tiny=%d' % _pg, file=sys.stderr)
            _head = ''
        # اللي قبل أول عنوان (من المصدر أو من العناوين المحقونة) بيتلزق بأول قسم منضّف.
        # `parse` بيرميه لو سبناه (مقيس: omm05 −٥٧٢ · omm10 −٢٬٧٨١ حرفًا).
        _m = re.search(r'^#+\s*\|', text, re.M)
        if _m:
            _head = _head + text[:_m.start()]
            text = text[_m.start():]
        _pre_glue = re.sub(r'(?m)^~~', '', strip_markup(_head)).strip()
        # المقدمة بتعدّي `parse` نفسه — لا `strip_markup` لوحدها. `strip_markup` مش بتشيل
        # علامة السطر (`#` · `### $`) فكانت بتوصل للمتن: مقيس في omm05 — `#` زيادة بعد
        # «دنياه»، وفي omm02 — `### $` قبل «عبدالله بن أم مكتوب».
        if _pre_glue:
            _ps = parse('### | __pre__\n' + _pre_glue)
            _pre_glue = ' '.join(b for t, b in _ps if (b or '').strip()).strip()
    if drop_ms:
        text = re.sub(r'\s?\bms\d+', '', text)
    if by_volume is not None:
        seg = volume_text(text, by_volume)
        if seg is None:
            print('REFUSED — مفيش علامة مجلد %d في المصدر' % by_volume, file=sys.stderr)
            return None, (6, 'مفيش علامة مجلد %d في المصدر' % by_volume)
        text = seg
    # fail-closed: مصدر بلا ### مالوش قاعدة معروفة — القاعدة الحالية بتحوّله قسم واحد،
    # وده يمسح الكتاب. فبنرفض البناء بدل ما نطلّع ناتج غلط (2026-12-13، عيّنة ٣ من ٦).
    # `######OpenITI#` بيبدأ بـ### كمان — فبنعدّ العناوين الحقيقية `#+ |` (أي مستوى)
    n_head = sum(1 for l in text.split(chr(10)) if re.match(r'^#+\s*\|', l))
    fallback = (n_head == 0)
    if fallback:
        n_alt = sum(1 for l in text.split(chr(10)) if re.match(r'^#+\s+\S', l))
        if n_alt == 0 and not any(x.strip() for x in text.split(chr(10))):
            print('REFUSED — صفر عنوان وصفر سطر غير فاضي ⇒ مفيش قاعدة', file=sys.stderr)
            return None, (3, 'صفر عنوان وصفر سطر غير فاضي')
    # 2026-12-14: النص اللي قبل أول عنوان في **مقطع مجلد** هو آخر كلام القسم اللي قبله اللي
    # امتد على حدّ المجلد، مش مقدمة. `parse` بيرميه، فبنمسكه وبنلزقه بمتن أول قسم.
    pre = _pre_glue or ""
    if by_volume is not None:
        m = re.search(r'^#+\s*\|', text, re.M)
        if m:
            pre = text[:m.start()].strip()
            text = text[m.start():]
    secs = parse(text, fallback=fallback)
    if pre and secs:
        t0, b0 = secs[0]
        secs[0] = (t0, (pre + " " + (b0 or "")).strip())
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
            # ماركر في أي موضع، ثم `###` في الأول
            t3 = TITLE_MARK_ANY.sub(' ', t)
            t3 = TITLE_HASH.sub('', t3).strip()
            t3 = re.sub(r'\s{2,}', ' ', t3).strip()
            if t3 != t:
                marks += 1
                t = t3
            # 2026-12-14: وسم `span` السايب من المصدر بيوصل للمستخدم **جوّه المتن**، مش في
            # العنوان بس — `dalil14007/8` عندهم `<span class="matn">` في أول المتن و`jarh01`
            # عنده ٦ `</span>` في أول متن أقسام. الريجيكس ضيّق عمدًا (≤40 حرفًا للوسم): أي وسم
            # أطول بيتسجّل ويتبلّغ عنه، مش بيتوسّع له الريجيكس.
            if b:
                b2 = SPAN_TAG.sub('', b)
                if b2 != b:
                    marks += 1
                    b = b2
            if not t and not (b or '').strip() and not keep_empty:
                continue
            fixed.append((t, b))
        secs = fixed
    if by_fraction:
        i, n = [int(x) for x in by_fraction.split("/")]
        lo = int(round(len(secs) * (i - 1) / float(n)))
        hi = int(round(len(secs) * i / float(n)))
        if not (0 <= lo < hi <= len(secs)):
            print('REFUSED — نسبة جزء بره المصدر: %d/%d' % (i, n), file=sys.stderr)
            return None, (7, 'نسبة جزء بره المصدر')
        secs = secs[lo:hi]
    elif align_to:
        want = shipped_secs(align_to)
        if want is None:
            print('REFUSED — الملف المشحون مش مقروء: %s' % align_to, file=sys.stderr)
            return None, (5, 'الملف المشحون مش مقروء')
        hint = section_start
        if part_index and part_count and part_count > 1:
            hint = int(round(len(secs) * (part_index - 1) / float(part_count)))
        rng = align(secs, want, hint)
        if rng is None:
            print('REFUSED — مش لاقي أول قسم المشحون في المصدر: %s' % align_to, file=sys.stderr)
            return None, (5, 'الملف المشحون مش مقروء')
        secs = secs[rng[0]:rng[1] + 1]
    elif section_start is not None or section_end is not None:
        # نفس ترتيب التحضير اللي `split_oi_parts.py` بيعمل بيه (تحليل ⇒ ترويسة ⇒ تنضيف ⇒ إسقاط
        # الفاضي)، وبعدين القصّ — فالحدود اللي في البيان بتقع على نفس الأقسام.
        lo = section_start or 0
        hi = (section_end + 1) if section_end is not None else len(secs)
        if lo < 0 or hi > len(secs) or lo >= hi:
            print('REFUSED — نطاق أقسام بره المصدر: %d..%d من %d' % (lo, hi, len(secs)),
                  file=sys.stderr)
            return 4
        secs = secs[lo:hi]
    global _LAST_INFO
    _LAST_INFO = (bib_removed, marks)
    return secs, None


def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument('--source')
    ap.add_argument('--key')
    ap.add_argument('--out')
    # 2026-12-14: الكتب المشحونة أجزاءً (١١٧ من ١٥٢) بتتبني من **نطاق أقسام** في مصدر واحد،
    # زي ما البيان مسجّل بالحرف (section_start..section_end). من غيرها الباني بيطلّع المصدر كله:
    # قياس على omi03 — ٥٬٦٧٠٬٤٢٠ حرف بدل ٣٨٬٠٩١.
    # 2026-12-14: إسقاط القسم اللي عنوانه ومتنه فاضيين قاعدة بناء كامل. مع نطاق صريح من البيان
    # القسم الفاضي جزء من العدد: ٤ ملفات مشحونة بتبدأ بقسم فاضي (buld01 · ibnqydhimma01 ·
    # ibnqyruh01 · z15001)، وإسقاطه بيزحزح كل الأقسام بواحد ويقصّ آخر قسم.
    ap.add_argument('--keep-empty', action='store_true')
    # 2026-12-14: النطاق يتحدد من الملف المشحون نفسه — أرقام البيان بتغلط (buld04 ناقص ٣٬٣٥٣ حرف).
    ap.add_argument('--align-to', default=None)
    # موضع الجزء في الكتاب: بداية متوقّعة = نسبة أقسام المصدر. أرقام `section_start` في البيان
    # بتغلط (dalil14003: 532 والصحيح 592 — ٨ أجزاء × ٢٩٦ قسم)، والنسبة بتطلع صح.
    ap.add_argument('--part-index', type=int, default=None)
    # 2026-12-14 (قرار main): حدود الأجزاء من **المصدر** — علامات المجلد `PageV##P###`.
    # التقسيم النسبي بيحط ١٨٩ قسم في جزء و٢٠٠ في تاني، والمستخدم شايف «المجلد ٢ من ١٦».
    ap.add_argument('--by-volume', type=int, default=None)
    # 2026-12-14 (main): كتاب مصدره فيه علامات صفحات وعنوان واحد ⇒ قسم واحد مستحيل يتنقّل فيه.
    # التقسيم عند علامات الصفحة (المصدر) بدل قسم واحد.
    ap.add_argument('--split-pages', action='store_true')
    # 2026-12-14: osndn01 المشحون اتبنى **قبل** قرار «`ms###` ما يتشالش» (١٤ ديسمبر) — مش فيه ولا
    # علامة ms، وكلماته ٣٦٦٬٣٩٢. إعادة بنائه بالباني الحالي بترجّع ١٬٢٠١ علامة ms من المصدر
    # (زيادة مش نقص: ٣٦٧٬٥٩٣ كلمة). الفلاج ده للكتب اللي مشحونها اتبنى بالطريقة القديمة، وبيتسجّل
    # في التقرير — مش بيغيّر الافتراضي ولا قرار ms.
    ap.add_argument('--drop-ms', action='store_true')
    # للكتب اللي مصدرها مفيهوش علامات مجلد: تقسيم نسبي، وبيتسجّل بالاسم في التقرير.
    ap.add_argument('--by-fraction', default=None)
    ap.add_argument('--part-count', type=int, default=None)
    ap.add_argument('--section-start', type=int, default=None)
    ap.add_argument('--section-end', type=int, default=None)
    a = ap.parse_args(argv)
    if a.selftest:
        return selftest()
    if not (a.source and a.key and a.out):
        ap.error('--source --key --out required (أو --selftest)')
    secs, err = prepare(
        open(a.source, encoding='utf-8', errors='replace').read(),
        by_volume=a.by_volume, by_fraction=a.by_fraction, keep_empty=a.keep_empty,
        align_to=a.align_to, section_start=a.section_start, section_end=a.section_end,
        part_index=a.part_index, part_count=a.part_count, split_pages=a.split_pages,
        drop_ms=a.drop_ms)
    if err:
        code, msg = err
        print('REFUSED — ' + msg, file=sys.stderr)
        return code
    bib_removed, marks = _LAST_INFO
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
