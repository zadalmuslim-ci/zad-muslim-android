#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
تدقيق إملائي حتمي لنصوص الكتب العربية — زاد المسلم.

قاعدة العمل: تصحيح إملائي بحت. لا إعادة صياغة، لا حذف، لا تغيير معنى،
ولا مساس بنص قرآني (يُتخطّى بالكامل) ولا بنص منقول بين «» (مراجعة فقط).

كل تصحيح يُسجَّل: الملف، السطر، الإزاحة، النص الأصلي، النص المقترح، السبب.

الأوامر:
  freq     بناء قاموس تكرار الكلمات من نصوص الكتب
  audit    فحص النصوص وإخراج سجل التصحيحات + الملخص + تجميع المراجعة
  baseline تثبيت خط أساس من ملخص فحص (لمنع رجوع الأخطاء)
  apply    تطبيق التصحيحات القاطعة فقط في مجلد خرج (لا يلمس الأصل)
  gate     بوابة: تفشل لو ظهر أي خطأ جديد فوق خط الأساس
  verify   مقارنة بصمات md5/sha256 بين الأصل والمعدَّل

بايثون stdlib فقط.
"""
import argparse
import difflib
import hashlib
import json
import lzma
import os
import re
import sys
from collections import Counter, defaultdict

# ---------------------------------------------------------------- الحروف

MARKS = set('\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0653\u0654\u0655'
            '\u0656\u0657\u0658\u0670\u06d6\u06d7\u06d8\u06d9\u06da\u06db\u06dc'
            '\u06dd\u06de\u06df\u06e0\u06e1\u06e2\u06e3\u06e4\u06e5\u06e6\u06e7'
            '\u06e8\u06e9\u06ea\u06eb\u06ec\u06ed')
TATWEEL = '\u0640'
INVISIBLE = {'\u200b': 'ZERO_WIDTH_SPACE', '\u200c': 'ZWNJ', '\u200d': 'ZWJ',
             '\u200e': 'LRM', '\u200f': 'RLM', '\ufeff': 'BOM',
             '\u202a': 'LRE', '\u202b': 'RLE', '\u202c': 'PDF', '\u202d': 'LRO',
             '\u202e': 'RLO', '\u2066': 'LRI', '\u2067': 'RLI', '\u2068': 'FSI',
             '\u2069': 'PDI', '\u00ad': 'SOFT_HYPHEN'}

# حروف فارسية/أردية لها نظير عربي واحد (تُصحَّح)
FOREIGN_MAP = {'\u06cc': '\u064a',  # ی -> ي
               '\u06a9': '\u0643',  # ک -> ك
               '\u06c1': '\u0647',  # ہ -> ه
               '\u06d2': '\u0649',  # ے -> ى
               '\u06c3': '\u0629',  # ۃ -> ة
               '\u06ba': '\u0646'}  # ں -> ن
# حروف فارسية/أردية بلا نظير عربي (مراجعة)
FOREIGN_BAD = {'\u067e': 'پ', '\u0686': 'چ', '\u0698': 'ژ', '\u06af': 'گ',
               '\u0679': 'ٹ', '\u0688': 'ڈ', '\u0691': 'ڑ', '\u06d3': 'ۓ'}

ARABIC_LETTERS = set('ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي')
TOKEN_RE = re.compile(r'[\u0621-\u063a\u0641-\u064a\u0671-\u06d3\u06fa-\u06ff'
                      r'\u0640]+')
QURAN_SPAN = re.compile(r'[{\u06de\u06e9][^{}\u06de\u06e9]{0,400}[}\u06dd]')
QUOTE_SPAN = re.compile(r'\u00ab[^\u00bb]{0,600}\u00bb')

MULTISPACE = re.compile(r'(?<=\S)[ \t]{2,}(?=\S)')
SPACE_BEFORE_PUNCT = re.compile(r'[ \t]+([،؛؟:!.,])')
NO_SPACE_AFTER_PUNCT = re.compile(r'([،؛؟])(?=[\u0621-\u064a])')
REPEAT_LETTER = re.compile(r'([\u0621-\u064a])\1{2,}')
LATIN_IN_WORD = re.compile(r'[\u0621-\u064a][A-Za-z]|[A-Za-z][\u0621-\u064a]')


def base_of(token):
    return ''.join(c for c in token if c not in MARKS and c != TATWEEL)


def norm_key(token):
    b = base_of(token)
    for a, b2 in (('\u0623', '\u0627'), ('\u0625', '\u0627'), ('\u0622', '\u0627'),
                  ('\u0624', '\u0648'), ('\u0626', '\u064a'), ('\u0649', '\u064a'),
                  ('\u0629', '\u0647')):
        b = b.replace(a, b2)
    return b


def diacritic_density(text):
    letters = sum(1 for c in text if c in ARABIC_LETTERS)
    marks = sum(1 for c in text if c in MARKS)
    return marks / letters if letters else 0.0


# ---------------------------------------------------------------- قواعد قطعية
# كلمة واحدة. تُطبَّق على الأساس (بلا علامات) مع الحفاظ على العلامات.
EXACT = {
    # همزة القطع/الوصل في بدء الكلمة
    'إسم': 'اسم', 'الإسم': 'الاسم', 'إسمه': 'اسمه', 'إسمها': 'اسمها',
    'إبن': 'ابن', 'الإبن': 'الابن', 'إبنه': 'ابنه', 'إبنة': 'ابنة',
    'إبنته': 'ابنته', 'إبنهم': 'ابنهم', 'إبنة': 'ابنة',
    'إجتماع': 'اجتماع', 'إجتماعي': 'اجتماعي', 'إجتماعية': 'اجتماعية',
    'إجتماعات': 'اجتماعات', 'إجتماعهم': 'اجتماعهم', 'إجتماعًا': 'اجتماعًا',
    'إحتجاج': 'احتجاج', 'إحترام': 'احترام', 'إحترامي': 'احترامي',
    'إستغفار': 'استغفار', 'إستقامة': 'استقامة', 'إستغفر': 'استغفر',
    'إستطاع': 'استطاع', 'إستطاعة': 'استطاعة', 'إستمع': 'استمع',
    'إستماع': 'استماع', 'إنتفاع': 'انتفاع', 'إنصراف': 'انصراف',
    'إنكسار': 'انكسار', 'إبتدأ': 'ابتدأ', 'إبتداء': 'ابتداء',
    'إبتغاء': 'ابتغاء', 'إبتلاء': 'ابتلاء',
    # الهمزة المتوسطة والمتطرفة
    'مسئلة': 'مسألة', 'مسائلة': 'مسألة', 'مسئولية': 'مسؤولية',
    'شئ': 'شيء', 'شىء': 'شيء', 'شيئ': 'شيء', 'عبئ': 'عبء', 'بطئ': 'بطء',
    'مئوى': 'مأوى', 'مسئول': 'مسؤول', 'مسئولون': 'مسؤولون',
    'بأذن': 'بإذن', 'بأذنه': 'بإذنه', 'بأذنها': 'بإذنها', 'بأذنهم': 'بإذنهم',
    # تاء مربوطة / هاء
    'هذة': 'هذه', 'هاذه': 'هذه', 'هاذا': 'هذا', 'هاذين': 'هذين',
    'ذالك': 'ذلك', 'كذالك': 'كذلك', 'اللة': 'الله', 'الى': 'إلى',
    # ألف مقصورة / ياء
    'الذى': 'الذي', 'التى': 'التي', 'اللذى': 'اللذي', 'اللتى': 'اللتي',
    'هى': 'هي', 'فى': 'في', 'لاكن': 'لكن', 'لاكنه': 'لكنه', 'لاكنها': 'لكنها',
    # قطع/وصل شائعة
    'اذا': 'إذا', 'اولئك': 'أولئك', 'هؤلا': 'هؤلاء',
    'إنشالله': 'إن شاء الله', 'إنشاءالله': 'إن شاء الله',
    'انشالله': 'إن شاء الله', 'انشاءالله': 'إن شاء الله',
    'انشأ': 'أنشأ', 'إنشأ': 'أنشأ',
}

# صيغ ملتبسة: قد تكون صحيحة في سياق آخر — مراجعة فقط، لا تعديل آلي
REVIEW_MAP = {
    'الا': 'إلا/ألا', 'اذن': 'إذن/أذن', 'ان': 'أن/إن', 'انما': 'إنما',
    'اول': 'أول', 'اخر': 'آخر', 'اكثر': 'أكثر', 'اهم': 'أهم', 'افضل': 'أفضل',
    'اكبر': 'أكبر', 'اصبح': 'أصبح', 'اعلم': 'أعلم', 'امام': 'إمام/أمام',
    'اسلام': 'إسلام', 'اسلامي': 'إسلامي', 'اسلامية': 'إسلامية', 'اثر': 'أثر',
    'ارض': 'أرض', 'اصحاب': 'أصحاب', 'اهل': 'أهل', 'امر': 'أمر', 'انس': 'أنس',
    'اية': 'آية', 'ايات': 'آيات', 'استمع': 'استمع/أستمع', 'فان': 'فإن',
    'فانه': 'فإنه', 'فانها': 'فإنها', 'وان': 'وإن', 'فلا': 'فلا',
}

# عبارات متعددة الكلمات (تُطبَّق على السطر كاملًا)
PHRASES = [
    (re.compile(r'صلى\s+الله\s+علية\s+وسلم'), 'صلى الله عليه وسلم',
     '«علية» باء بدل هاء في الصلاة على النبي'),
    (re.compile(r'علية\s+السلام'), 'عليه السلام', '«علية» باء بدل هاء'),
    (re.compile(r'علية\s+الصلاة\s+والسلام'), 'عليه الصلاة والسلام', '«علية» باء بدل هاء'),
    (re.compile(r'رضى\s+الله\s+عنه'), 'رضي الله عنه', '«رضى» بألف مقصورة بدل ياء'),
    (re.compile(r'رضى\s+الله\s+عنها'), 'رضي الله عنها', '«رضى» بألف مقصورة بدل ياء'),
    (re.compile(r'رضى\s+الله\s+عنهم'), 'رضي الله عنهم', '«رضى» بألف مقصورة بدل ياء'),
    (re.compile(r'أن\s+شاء\s+الله'), 'إن شاء الله', '«أن» بفتح الهمزة بدل كسرها'),
    (re.compile(r'إن\s+شاء\s+اللة'), 'إن شاء الله', '«اللة» باء بدل هاء'),
    (re.compile(r'بأذن\s+الله'), 'بإذن الله', '«بأذن» بفتح الهمزة بدل كسرها'),
    (re.compile(r'عز\s+وجل'), 'عز وجل', ''),
]

# كلمات محمية: أعلام وألفاظ لا تُلمس حتى لو طابقت قاعدة
PROTECTED = {'الله', 'اللهم', 'صلى', 'رضي', 'تعالى', 'عز', 'جل'}

# تنوين منصوب شائع في نص مشكول (مراجعة)
TANWIN_WORDS = {'شكرا', 'ايضا', 'أيضا', 'ابدا', 'أبدا', 'كثيرا', 'كثيرًا',
                'جميعا', 'مثلا', 'حقا', 'تقريبا', 'حوالي', 'جدا', 'فعلا',
                'طبعا', 'أولا', 'اولا', 'ثانيا', 'ثالثا', 'اخيرا', 'أخيرا',
                'خاصة', 'عامة', 'مطلقا', 'إطلاقا', 'اطلاقا', 'يقينا', 'أبدا'}


def _align_pairs(old, new):
    sm = difflib.SequenceMatcher(a=old, b=new, autojunk=False)
    pairs = {}
    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == 'equal':
            continue
        if tag in ('replace', 'insert'):
            pairs[i1] = new[j1:j2]
            if tag == 'replace':
                for k in range(i1 + 1, i2):
                    pairs[k] = ''
        else:
            for k in range(i1, i2):
                pairs[k] = ''
    return pairs


_EXACT_PAIRS = {w: (r, _align_pairs(w, r)) for w, r in EXACT.items() if w != r}


def _rewrite_with_marks(raw, pairs):
    out, bi = [], 0
    for ch in raw:
        if ch in MARKS or ch == TATWEEL:
            out.append(ch)
            continue
        out.append(pairs[bi] if bi in pairs else ch)
        bi += 1
    return ''.join(out)


def protected_spans(line):
    spans = [(m.start(), m.end(), 'quran') for m in QURAN_SPAN.finditer(line)]
    spans += [(m.start(), m.end(), 'quote') for m in QUOTE_SPAN.finditer(line)]
    return sorted(spans)


def span_kind(pos, spans):
    for a, b, k in spans:
        if a <= pos < b:
            return k
    return None


# ---------------------------------------------------------------- فحص السطر

def scan_line(raw, lineno, freq, opts):
    fixes, reviews = [], []
    if not raw.strip():
        return fixes, reviews
    spans = protected_spans(raw)

    # 1) محارف غير مرئية
    kept, removed = [], Counter()
    for ch in raw:
        if ch in INVISIBLE:
            removed[INVISIBLE[ch]] += 1
            continue
        kept.append(ch)
    if removed:
        new = ''.join(kept)
        fixes.append(dict(rule='R014', col=0, original=raw[:160], proposed=new[:160],
                          reason='محارف غير مرئية داخل النص: ' +
                                 '، '.join(f'{k}×{v}' for k, v in sorted(removed.items()))))
        raw = new
        spans = protected_spans(raw)

    # 2) حروف فارسية/أردية
    for ch, rep in FOREIGN_MAP.items():
        if ch in raw:
            n = raw.count(ch)
            raw = raw.replace(ch, rep)
            fixes.append(dict(rule='R015', col=0, original=f'{ch!r}×{n}',
                              proposed=f'{rep!r}×{n}',
                              reason='حرف فارسي/أردي في نص عربي؛ النظير العربي'))
    for ch, shown in FOREIGN_BAD.items():
        if ch in raw:
            reviews.append(dict(rule='R015r', col=raw.index(ch), original=f'{ch!r}×{raw.count(ch)}',
                                proposed='', reason=f'حرف غير عربي «{shown}» داخل نص عربي'))

    # 3) كشيدة
    if TATWEEL in raw:
        n = raw.count(TATWEEL)
        fixes.append(dict(rule='R016', col=0, original=raw[:160],
                          proposed=raw.replace(TATWEEL, '')[:160],
                          reason=f'تطويل (كشيدة) زائد ×{n} داخل السطر'))
        raw = raw.replace(TATWEEL, '')

    # 4) عبارات
    for rx, rep, why in PHRASES:
        for m in rx.finditer(raw):
            if span_kind(m.start(), spans) == 'quran':
                continue
            sev = 'review' if span_kind(m.start(), spans) == 'quote' else 'fix'
            target = fixes if sev == 'fix' else reviews
            target.append(dict(rule='R002', col=m.start(), original=m.group(0),
                               proposed=rep, reason=why or 'صيغة قياسية للعبارة'))

    # 5) مسافات وترقيم
    for m in MULTISPACE.finditer(raw):
        reviews.append(dict(rule='R013', col=m.start(), original=m.group(0), proposed=' ',
                            reason=f'مسافة مكررة ×{len(m.group(0))} (قد تكون محاذاة شعر)'))
    for m in SPACE_BEFORE_PUNCT.finditer(raw):
        reviews.append(dict(rule='R011', col=m.start(), original=m.group(0),
                            proposed=m.group(1), reason='مسافة قبل علامة ترقيم'))
    for m in NO_SPACE_AFTER_PUNCT.finditer(raw):
        reviews.append(dict(rule='R012', col=m.start(), original=m.group(0),
                            proposed=m.group(1) + ' ', reason='لا مسافة بعد علامة ترقيم'))
    for m in LATIN_IN_WORD.finditer(raw):
        reviews.append(dict(rule='R017', col=m.start(), original=m.group(0), proposed='',
                            reason='حروف لاتينية داخل كلمة عربية'))

    # 6) الكلمات
    for m in TOKEN_RE.finditer(raw):
        tok = m.group(0)
        base = base_of(tok)
        if not base:
            continue
        col = m.start()
        kind = span_kind(col, spans)
        if kind == 'quran':
            continue  # النص القرآني لا يُلمس: يُطابَق بالمصحف لا بقواعد الإملاء
        if base in PROTECTED:
            continue

        hit = _EXACT_PAIRS.get(base)
        prefix = ''
        rest_raw = tok
        if not hit and len(base) > 4:
            for pre in ('وال', 'بال', 'فال', 'كال', 'لل', 'ال', 'و', 'ف', 'ب', 'ل', 'ك'):
                if base.startswith(pre) and base[len(pre):] in _EXACT_PAIRS:
                    hit = _EXACT_PAIRS[base[len(pre):]]
                    prefix = pre
                    break
        if hit:
            rep, pairs = hit
            if prefix:
                # نفصل السابقة عن الكلمة ثم نعيد كتابة الجزء الباقي وحده
                n = 0
                cut = 0
                for i, ch in enumerate(tok):
                    if ch not in MARKS and ch != TATWEEL:
                        n += 1
                        if n == len(prefix):
                            cut = i + 1
                            break
                head, rest_raw = tok[:cut], tok[cut:]
                new = head + _rewrite_with_marks(rest_raw, pairs)
            else:
                new = _rewrite_with_marks(tok, pairs)
            if new != tok:
                rec = dict(rule='R001', col=col, original=tok, proposed=new,
                           reason=f'صيغة إملائية غير قياسية؛ القياسي «{rep}»')
                (reviews if kind == 'quote' else fixes).append(rec)
            continue

        rv_hint = REVIEW_MAP.get(base)
        if rv_hint:
            reviews.append(dict(rule='R026', col=col, original=tok, proposed=rv_hint,
                                reason='همزة/صيغة ملتبسة: تحتاج نظرًا في السياق'))
            continue

        if REPEAT_LETTER.search(base):
            reviews.append(dict(rule='R021', col=col, original=tok, proposed='',
                                reason='حرف مكرر أكثر من مرتين'))
            continue

        if base in TANWIN_WORDS and opts.get('vocalized'):
            if base.endswith('ا') and not base.endswith('ًا'):
                reviews.append(dict(rule='R024', col=col, original=tok,
                                    proposed=tok[:-1] + 'ًا',
                                    reason='تنوين منصوب غير مرسوم في نص مشكول'))

        if freq:
            ftok = freq.get(norm_key(tok), 0)
            # كلمة ملزوقة
            if len(base) >= 6 and ftok <= 2:
                for i in range(3, len(base) - 2):
                    left, right = base[:i], base[i:]
                    if right.startswith('ال') and len(right) >= 4:
                        fl = freq.get(norm_key(left), 0)
                        fr = freq.get(norm_key(right), 0)
                        if fl >= opts['min_freq'] and fr >= opts['min_freq']:
                            reviews.append(dict(
                                rule='R020', col=col, original=tok,
                                proposed=left + ' ' + right,
                                reason=f'كلمتان ملزوقتان (ترد كل واحدة منفصلة {fl} و{fr} مرة)'))
                            break
            # هاء مكان تاء مربوطة
            if len(base) >= 3 and base.endswith('ه'):
                alt = base[:-1] + 'ة'
                fa = freq.get(norm_key(alt), 0)
                if fa >= opts['min_freq'] * 10 and ftok <= 2:
                    reviews.append(dict(rule='R022', col=col, original=tok,
                                        proposed=tok[:-1] + 'ة',
                                        reason=f'تاء مربوطة مرسومة هاءً (بالتاء {fa} مرة، وهذه {ftok})'))
            # ياء مكان ألف مقصورة
            if len(base) >= 3 and base.endswith('ي'):
                alt = base[:-1] + 'ى'
                fa = freq.get(norm_key(alt), 0)
                if fa >= opts['min_freq'] * 20 and ftok <= 2:
                    reviews.append(dict(rule='R023', col=col, original=tok,
                                        proposed=tok[:-1] + 'ى',
                                        reason=f'ألف مقصورة مرسومة ياءً (بالألف {fa} مرة، وهذه {ftok})'))
            # همزة قطع ساقطة في أول الكلمة
            if len(base) >= 4 and base[0] == '\u0627' and ftok <= 2:
                for hamza in ('\u0623', '\u0625'):
                    alt = hamza + base[1:]
                    fa = freq.get(norm_key(alt), 0)
                    if fa >= opts['min_freq'] * 20:
                        reviews.append(dict(rule='R025', col=col, original=tok,
                                            proposed=tok[0].replace('\u0627', hamza) + tok[1:],
                                            reason=f'همزة قطع ساقطة (بالصيغة المشكولة {fa} مرة، وهذه {ftok})'))
                        break
    return fixes, reviews


# ---------------------------------------------------------------- قراءة النصوص

SKIP_DIRS = {'.git', 'build', '.gradle', '.idea', '__pycache__'}


def iter_text_files(root):
    if os.path.isfile(root):
        yield root, ('lzma' if root.endswith(('.lzma', '.xz')) else 'text')
        return
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for fn in sorted(filenames):
            p = os.path.join(dirpath, fn)
            if fn.endswith(('.lzma', '.xz')):
                yield p, 'lzma'
            elif fn.endswith(('.txt', '.mARkdown', '.md')):
                yield p, 'text'


def read_text(path, kind):
    with open(path, 'rb') as f:
        raw = f.read()
    if kind == 'lzma':
        for fmt in (lzma.FORMAT_XZ, lzma.FORMAT_ALONE):
            try:
                raw = lzma.decompress(raw, format=fmt)
                break
            except lzma.LZMAError:
                continue
        else:
            raise ValueError(f'تعذر فك ضغط {os.path.basename(path)}')
    for enc in ('utf-8', 'utf-8-sig'):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode('cp1256', 'replace')


def build_freq(root, out_path, min_count=2):
    os.makedirs(os.path.dirname(out_path) or '.', exist_ok=True)
    c = Counter()
    n = 0
    for path, kind in iter_text_files(root):
        try:
            text = read_text(path, kind)
        except Exception as e:
            print(f'skip {os.path.basename(path)}: {e}', file=sys.stderr)
            continue
        for m in TOKEN_RE.finditer(text):
            c[norm_key(m.group(0))] += 1
        n += 1
    keep = {k: v for k, v in c.items() if v >= min_count and len(k) >= 2}
    with open(out_path, 'w', encoding='utf-8') as f:
        json.dump(keep, f, ensure_ascii=False, separators=(',', ':'))
    print(f'freq: {len(keep)} كلمة من {n} ملف -> {out_path}')
    return keep


def load_freq(path):
    if not path or not os.path.exists(path):
        print('تحذير: قاموس التكرار غير موجود — قواعد الرجوع بالتكرار معطّلة', file=sys.stderr)
        return {}
    with open(path, encoding='utf-8') as f:
        return json.load(f)


# ---------------------------------------------------------------- audit

def audit(root, freq, opts, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    ledger = os.path.join(out_dir, 'spell_ledger.jsonl')
    summ = {'root': root, 'files': 0, 'chars': 0, 'words': 0,
            'fix_total': 0, 'review_total': 0, 'quran_spans': 0,
            'by_rule': Counter(), 'by_book': {}, 'errors': []}
    review_groups = Counter()
    with open(ledger, 'w', encoding='utf-8') as lf:
        for path, kind in iter_text_files(root):
            rel = os.path.relpath(path, root) if os.path.isdir(root) else os.path.basename(path)
            try:
                text = read_text(path, kind)
            except Exception as e:
                summ['errors'].append({'file': rel, 'error': str(e)})
                continue
            if diacritic_density(text) > 0.05:
                opts = dict(opts, vocalized=True)
            fx = rv = 0
            for lineno, line in enumerate(text.splitlines(), 1):
                fixes, reviews = scan_line(line, lineno, freq, opts)
                for item in fixes + reviews:
                    item['severity'] = 'fix' if item in fixes else 'review'
                    item.update(file=rel, line=lineno)
                    lf.write(json.dumps(item, ensure_ascii=False) + '\n')
                    summ['by_rule'][item['rule']] += 1
                for r in reviews:
                    review_groups[(r['rule'], r['original'][:60], r['proposed'][:60])] += 1
                fx += len(fixes)
                rv += len(reviews)
                summ['quran_spans'] += len(QURAN_SPAN.findall(line))
            summ['files'] += 1
            summ['chars'] += len(text)
            summ['words'] += len(text.split())
            summ['fix_total'] += fx
            summ['review_total'] += rv
            if fx or rv:
                summ['by_book'][rel] = {'fix': fx, 'review': rv}
    summ['by_rule'] = dict(summ['by_rule'])
    with open(os.path.join(out_dir, 'spell_summary.json'), 'w', encoding='utf-8') as f:
        json.dump(summ, f, ensure_ascii=False, indent=1)
    with open(os.path.join(out_dir, 'review_groups.json'), 'w', encoding='utf-8') as f:
        json.dump([{'rule': k[0], 'original': k[1], 'proposed': k[2], 'count': v}
                   for k, v in review_groups.most_common(5000)], f,
                  ensure_ascii=False, indent=1)
    top = sorted(summ['by_book'].items(), key=lambda kv: -(kv[1]['fix'] + kv[1]['review']))[:15]
    print(json.dumps({k: v for k, v in summ.items() if k not in ('by_book', 'errors')},
                     ensure_ascii=False, indent=1))
    print(f'ملفات: {summ["files"]} · كتب متأثرة: {len(summ["by_book"])} · أخطاء السجل: {len(summ["errors"])}')
    print('أعلى ١٥:')
    for rel, c in top:
        print(f'  {c["fix"]:6d} fix {c["review"]:6d} rev  {rel}')
    return summ



# ---------------------------------------------------------------- report

RULE_NAMES = {
    'R001': 'صيغة إملائية غير قياسية (همزة/تاء/ألف/كلمة)',
    'R002': 'عبارة دينية مرسومة غلط (علية/رضى/أن شاء)',
    'R011': 'مسافة قبل علامة ترقيم',
    'R012': 'لا مسافة بعد علامة ترقيم',
    'R013': 'مسافة مكررة',
    'R014': 'محارف غير مرئية (ZWNJ/ZWJ/BOM…)',
    'R015': 'حروف فارسية/أردية مكان العربية',
    'R015r': 'حروف غير عربية داخل نص عربي',
    'R016': 'كشيدة (تطويل) زائدة',
    'R017': 'حروف لاتينية داخل كلمة عربية',
    'R020': 'كلمتان ملزوقتان بلا مسافة',
    'R021': 'حرف مكرر أكثر من مرتين',
    'R022': 'تاء مربوطة مرسومة هاءً',
    'R023': 'ألف مقصورة مرسومة ياءً',
    'R024': 'تنوين منصوب غير مرسوم',
    'R025': 'همزة قطع ساقطة',
    'R026': 'همزة/صيغة ملتبسة (مراجعة)',
}


def _book_names(books_json):
    if not books_json or not os.path.exists(books_json):
        return {}
    with open(books_json, encoding='utf-8') as f:
        data = json.load(f)
    books = data.get('books', data) if isinstance(data, dict) else data
    out = {}
    for b in books:
        key = str(b.get('key', ''))
        if key:
            out[key] = b.get('name', key)
    return out


def _book_of(rel, names):
    stem = os.path.basename(rel)
    for ext in ('.lzma', '.xz', '.txt', '.mARkdown', '.md'):
        if stem.endswith(ext):
            stem = stem[:-len(ext)]
    if stem in names:
        return names[stem]
    bare = re.sub(r'\d+$', '', stem)
    return names.get(bare, bare)


def make_report(out_dir, root=None, books_json=None, samples=20):
    with open(os.path.join(out_dir, 'spell_summary.json'), encoding='utf-8') as f:
        summ = json.load(f)
    names = _book_names(books_json)
    recs = [json.loads(l) for l in open(os.path.join(out_dir, 'spell_ledger.jsonl'),
                                        encoding='utf-8')]
    fixes = [r for r in recs if r.get('severity') == 'fix']
    reviews = [r for r in recs if r.get('severity') == 'review']

    by_book = Counter()
    for r in fixes:
        by_book[_book_of(r['file'], names)] += 1

    # عيّنة متنوعة: قاعدة مختلفة لكل مثال، مع سياق السطر
    picked, seen_rule, seen_book = [], set(), set()
    for r in fixes:
        bk = _book_of(r['file'], names)
        if r['rule'] in seen_rule or bk in seen_book:
            continue
        seen_rule.add(r['rule'])
        seen_book.add(bk)
        picked.append(r)
        if len(picked) >= samples:
            break
    for r in fixes:
        if len(picked) >= samples:
            break
        if r not in picked:
            picked.append(r)

    ctx = {}
    if root:
        for r in picked:
            path = os.path.join(root, r['file'])
            if path in ctx:
                continue
            try:
                text = read_text(path, 'lzma' if path.endswith(('.lzma', '.xz')) else 'text')
                ctx[path] = text.splitlines()
            except Exception:
                ctx[path] = []

    lines = ['# تقرير الفحص الإملائي لنصوص الكتب', '',
             f'- ملفات مفحوصة: {summ["files"]}',
             f'- كلمات: {summ["words"]:,}',
             f'- أخطاء قابلة للتصحيح آليًا: {summ["fix_total"]}',
             f'- حالات مراجعة بشرية: {summ["review_total"]}',
             f'- مواضع قرآنية تُخطّيت (لا تُلمس): {summ.get("quran_spans", 0)}', '',
             '## التوزيع بالقاعدة', '']
    for rule, n in sorted(summ['by_rule'].items(), key=lambda kv: -kv[1]):
        lines.append(f'- {rule} — {RULE_NAMES.get(rule, rule)}: {n}')
    lines += ['', '## التوزيع بالكتاب (أعلى ٣٠)', '']
    for bk, n in by_book.most_common(30):
        lines.append(f'- {bk}: {n}')
    lines += ['', f'## عيّنة {len(picked)} خطأ بالأدلة', '']
    for i, r in enumerate(picked, 1):
        path = os.path.join(root, r['file']) if root else None
        snippet = ''
        if path and path in ctx and r['line'] - 1 < len(ctx[path]):
            snippet = ctx[path][r['line'] - 1].strip()[:220]
        lines += [f'**{i}. {_book_of(r["file"], names)} — سطر {r["line"]} (عمود {r["col"]})**',
                  f'- الأصل: «{r["original"]}»',
                  f'- المقترح: «{r["proposed"]}»',
                  f'- السبب: {r["reason"]}',
                  f'- السياق: {snippet}', '']
    out_md = os.path.join(out_dir, 'spell_report.md')
    with open(out_md, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))
    with open(os.path.join(out_dir, 'spell_report.json'), 'w', encoding='utf-8') as f:
        json.dump({'summary': {k: v for k, v in summ.items() if k != 'by_book'},
                   'by_book': dict(by_book.most_common()),
                   'samples': picked}, f, ensure_ascii=False, indent=1)
    print(f'تقرير -> {out_md}')
    return out_md

# ---------------------------------------------------------------- baseline / gate

def write_baseline(summary_path, out_path):
    with open(summary_path, encoding='utf-8') as f:
        s = json.load(f)
    base = {'fix_total': s['fix_total'], 'by_rule': s.get('by_rule', {}),
            'by_book': {k: v['fix'] for k, v in s.get('by_book', {}).items()},
            'source_files': s['files'], 'words': s['words']}
    with open(out_path, 'w', encoding='utf-8') as f:
        json.dump(base, f, ensure_ascii=False, indent=1)
    print(f'baseline -> {out_path} (fix_total={base["fix_total"]})')


def gate_check(baseline_path, summary_path):
    """(ok, detail) — تُدمج في tools/gates.py."""
    if not os.path.exists(baseline_path):
        return False, f'لا يوجد خط أساس إملائي: {os.path.basename(baseline_path)}'
    if not os.path.exists(summary_path):
        return False, f'لا يوجد ملخص فحص إملائي: {os.path.basename(summary_path)}'
    with open(baseline_path, encoding='utf-8') as f:
        base = json.load(f)
    with open(summary_path, encoding='utf-8') as f:
        cur = json.load(f)
    bad = []
    if cur['fix_total'] > base.get('fix_total', 0):
        bad.append(f'إجمالي الأخطاء القابلة للتصحيح {cur["fix_total"]} > الأساس {base.get("fix_total", 0)}')
    for rule, n in base.get('by_rule', {}).items():
        m = cur.get('by_rule', {}).get(rule, 0)
        if m > n:
            bad.append(f'{rule}: {m} > {n}')
    if bad:
        return False, ' · '.join(bad[:6])
    return True, f'صفر خطأ جديد (الأساس {base.get("fix_total", 0)})'


# ---------------------------------------------------------------- apply

def apply_fixes(root, ledger_path, out_dir):
    by_file = defaultdict(list)
    with open(ledger_path, encoding='utf-8') as f:
        for line in f:
            rec = json.loads(line)
            if rec.get('severity', 'fix') == 'fix':
                by_file[rec['file']].append(rec)
    report = []
    for rel, recs in by_file.items():
        src = os.path.join(root, rel)
        kind = 'lzma' if src.endswith(('.lzma', '.xz')) else 'text'
        text = read_text(src, kind)
        lines = text.splitlines(keepends=True)
        md5_before = hashlib.md5(text.encode('utf-8')).hexdigest()
        per_line = defaultdict(list)
        for r in recs:
            if r['rule'] in ('R014', 'R015', 'R016'):
                continue
            per_line[r['line']].append(r)
        changed, skipped = 0, 0
        for idx in range(len(lines)):
            lineno = idx + 1
            items = per_line.get(lineno, [])
            body = lines[idx].rstrip('\r\n')
            eol = lines[idx][len(body):]
            for r in sorted(items, key=lambda x: -x['col']):
                seg = body[r['col']:r['col'] + len(r['original'])]
                if seg == r['original']:
                    body = body[:r['col']] + r['proposed'] + body[r['col'] + len(r['original']):]
                    changed += 1
                else:
                    skipped += 1
            # قواعد السطر: إزالة المحارف غير المرئية والحروف الأجنبية والكشيدة
            for ch in INVISIBLE:
                if ch in body:
                    body = body.replace(ch, '')
            for ch, rep in FOREIGN_MAP.items():
                if ch in body:
                    body = body.replace(ch, rep)
            if TATWEEL in body:
                body = body.replace(TATWEEL, '')
            lines[idx] = body + eol
        new_text = ''.join(lines)
        if new_text == text:
            continue
        dst = os.path.join(out_dir, 'fixed', rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        if kind == 'lzma':
            with open(dst, 'wb') as f:
                f.write(lzma.compress(new_text.encode('utf-8'), format=lzma.FORMAT_ALONE))
        else:
            with open(dst, 'w', encoding='utf-8', newline='') as f:
                f.write(new_text)
        report.append({'file': rel, 'applied': changed, 'skipped': skipped,
                       'md5_before': md5_before,
                       'md5_after': hashlib.md5(new_text.encode('utf-8')).hexdigest(),
                       'sha256_after': hashlib.sha256(new_text.encode('utf-8')).hexdigest(),
                       'out': dst})
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, 'apply_report.json'), 'w', encoding='utf-8') as f:
        json.dump(report, f, ensure_ascii=False, indent=1)
    print(f'ملفات معدَّلة: {len(report)} · تصحيحات مطبَّقة: {sum(r["applied"] for r in report)}')
    return report


# ---------------------------------------------------------------- verify

def verify(before_dir, after_dir, pins_path=None):
    out = []
    for dirpath, _, filenames in os.walk(after_dir):
        for fn in filenames:
            new = os.path.join(dirpath, fn)
            rel = os.path.relpath(new, after_dir)
            old = os.path.join(before_dir, rel)
            rec = {'file': rel,
                   'md5_after': hashlib.md5(open(new, 'rb').read()).hexdigest()}
            if os.path.exists(old):
                rec['md5_before'] = hashlib.md5(open(old, 'rb').read()).hexdigest()
                rec['changed'] = rec['md5_before'] != rec['md5_after']
            else:
                rec['md5_before'] = None
            # قابلية القراءة: فك الضغط وقراءة أول ١٠٠٠ محرف
            try:
                t = read_text(new, 'lzma' if new.endswith(('.lzma', '.xz')) else 'text')
                rec['readable'] = True
                rec['chars'] = len(t)
            except Exception as e:
                rec['readable'] = False
                rec['error'] = str(e)
            out.append(rec)
    with open(os.path.join(after_dir, 'verify.json'), 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    bad = [r for r in out if not r['readable']]
    print(json.dumps({'files': len(out), 'unreadable': len(bad),
                      'sample': out[:3]}, ensure_ascii=False, indent=1))
    return out


def main():
    ap = argparse.ArgumentParser(description='تدقيق إملائي حتمي لنصوص الكتب')
    ap.add_argument('cmd', choices=['freq', 'audit', 'baseline', 'apply', 'gate', 'verify', 'report'])
    ap.add_argument('--root', default=None, help='جذر نصوص الكتب')
    ap.add_argument('--out', default='/tmp/spell')
    ap.add_argument('--freq', default=None)
    ap.add_argument('--ledger', default=None)
    ap.add_argument('--baseline', default=None)
    ap.add_argument('--summary', default=None)
    ap.add_argument('--before-dir', default=None)
    ap.add_argument('--after-dir', default=None)
    ap.add_argument('--min-freq', type=int, default=25)
    ap.add_argument('--books-json', default=None, help='oi_books.json لربط الملف باسم الكتاب')
    ap.add_argument('--samples', type=int, default=20)
    a = ap.parse_args()
    opts = {'min_freq': a.min_freq, 'vocalized': False}

    if a.cmd == 'freq':
        build_freq(a.root, a.freq or os.path.join(a.out, 'freq.json'))
    elif a.cmd == 'audit':
        audit(a.root, load_freq(a.freq or os.path.join(a.out, 'freq.json')), opts, a.out)
    elif a.cmd == 'baseline':
        write_baseline(a.summary or os.path.join(a.out, 'spell_summary.json'),
                       a.baseline or os.path.join(a.out, 'baseline.json'))
    elif a.cmd == 'apply':
        apply_fixes(a.root, a.ledger or os.path.join(a.out, 'spell_ledger.jsonl'), a.out)
    elif a.cmd == 'gate':
        ok, detail = gate_check(a.baseline or os.path.join(a.out, 'baseline.json'),
                                a.summary or os.path.join(a.out, 'spell_summary.json'))
        print(('PASS ' if ok else 'FAIL ') + detail)
        sys.exit(0 if ok else 1)
    elif a.cmd == 'verify':
        verify(a.before_dir, a.after_dir)
    elif a.cmd == 'report':
        make_report(a.out, a.root, a.books_json, a.samples)


if __name__ == '__main__':
    main()
