#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تدقيق إملائي حتمي لنصوص الكتب المشحونة — سجل تصحيحات بالدليل، وبوابة تمنع الرجوع.

قاعدة العمل: تصحيح إملائي بحت. لا إعادة صياغة، لا حذف، لا تغيير معنى.
- النص القرآني بين {} أو ﴿﴾ يُتخطّى بالكامل: يُطابَق بالمصحف، لا بقواعد الإملاء.
- النص المنقول بين «» مراجعة بشرية فقط، ولا يُعدَّل آليًا.
- الأصل لا يُلمس: التصحيح يُكتب في مجلد منفصل بنفس إعدادات ضغط الملف الأصلي.

القراءة من نفس أدوات الكوربس الموجودة (corpus_lz.Source): باك v2/v3 مقفول أو ملفات الشجرة.

الأوامر (كلها حتمية: نفس المدخل ⇒ نفس الخرج بالبايت):
  freq     قاموس تكرار الكلمات من الكوربس نفسه
  audit    فحص الكوربس كامل -> spell_ledger.jsonl + spell_summary.json
  report   تقرير عربي: الإجمالي، التوزيع بالقاعدة، التوزيع بالكتاب، عيّنة ٢٠ خطأ بالسياق
  patch    يكتب المدخلات المصححة (lzma بنفس إعدادات corpus_patch.py) في مجلد منفصل
  verify   يفك كل مدخل مصحح ويقارنه بالأصل: القراءة، عدد الأقسام، البصمات
  pin      يثبّت بصمات الحالة المصححة (tools/spell_pins.json) للبوابة
  gate     يشغّل بوابة G84 وحدها
  install  يركّب بوابة G84 في tools/gates.py (idempotent، بيتحقق بالكومبايل قبل الكتابة)
  all      freq + audit + report + patch + verify بأمر واحد

الاستخدام:
  python3 tools/spell_audit.py all . --out /tmp/spell
  python3 tools/spell_audit.py audit . --out /tmp/spell --jobs 4
"""
import argparse
import hashlib
import json
import lzma
import os
import re
import sys
import time
from collections import Counter, defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import corpus_lz as CL  # noqa: E402

SCHEMA = 'spell-audit/1'
# نفس إعدادات corpus_patch.py: LZMA-alone, lc=2 lp=0 pb=0, dict 2 MiB
LZ_FILTERS = [{'id': lzma.FILTER_LZMA1, 'dict_size': 2 << 20, 'lc': 2, 'lp': 0, 'pb': 0}]
OI_PREFIX = 'data/oi_lz/'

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
FOREIGN_MAP = {'\u06cc': '\u064a', '\u06a9': '\u0643', '\u06c1': '\u0647',
               '\u06d2': '\u0649', '\u06c3': '\u0629', '\u06ba': '\u0646'}
FOREIGN_BAD = {'\u067e': 'پ', '\u0686': 'چ', '\u0698': 'ژ', '\u06af': 'گ',
               '\u0679': 'ٹ', '\u0688': 'ڈ', '\u0691': 'ڑ', '\u06d3': 'ۓ'}
ARABIC_LETTERS = set('ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي')
TOKEN_RE = re.compile(r'[\u0621-\u063a\u0641-\u064a\u064b-\u065f\u0670\u0671-\u06d3\u06fa-\u06ff\u0640]+')
QURAN_SPAN = re.compile(r'[{\u06de\u06e9][^{}\u06de\u06e9]{0,400}[}\u06dd]')
AYAH_SPAN = re.compile('\ufd3f[^\ufd3e]{0,600}\ufd3e')
QUOTE_SPAN = re.compile(r'\u00ab[^\u00bb]{0,600}\u00bb')
MULTISPACE = re.compile(r'(?<=\S)[ \t]{2,}(?=\S)')
SPACE_BEFORE_PUNCT = re.compile(r'[ \t]+([،؛؟:!.,])')
NO_SPACE_AFTER_PUNCT = re.compile(r'([،؛؟])(?=[\u0621-\u064a])')
REPEAT_LETTER = re.compile(r'([\u0621-\u064a])\1{2,}')
LATIN_IN_WORD = re.compile(r'[\u0621-\u064a][A-Za-z]|[A-Za-z][\u0621-\u064a]')


def base_of(t):
    return ''.join(c for c in t if c not in MARKS and c != TATWEEL)


def norm_key(t):
    b = base_of(t)
    for a, c in (('\u0623', '\u0627'), ('\u0625', '\u0627'), ('\u0622', '\u0627'),
                 ('\u0624', '\u0648'), ('\u0626', '\u064a'), ('\u0649', '\u064a'),
                 ('\u0629', '\u0647')):
        b = b.replace(a, c)
    return b


# ---------------------------------------------------------------- قواعد قطعية
EXACT = {
    'إسم': 'اسم', 'الإسم': 'الاسم', 'إسمه': 'اسمه', 'إسمها': 'اسمها',
    'إجتماع': 'اجتماع', 'إجتماعي': 'اجتماعي', 'إجتماعية': 'اجتماعية',
    'إجتماعات': 'اجتماعات', 'إجتماعهم': 'اجتماعهم', 'إجتماعًا': 'اجتماعًا',
    'إحتجاج': 'احتجاج', 'إحترام': 'احترام', 'إحترامي': 'احترامي',
    'إستغفار': 'استغفار', 'إستقامة': 'استقامة', 'إستغفر': 'استغفر',
    'إستطاع': 'استطاع', 'إستطاعة': 'استطاعة', 'إستمع': 'استمع',
    'إستماع': 'استماع', 'إنتفاع': 'انتفاع', 'إنصراف': 'انصراف',
    'إنكسار': 'انكسار', 'إبتدأ': 'ابتدأ', 'إبتداء': 'ابتداء',
    'إبتغاء': 'ابتغاء', 'إبتلاء': 'ابتلاء',
    'مسئلة': 'مسألة', 'مسائلة': 'مسألة', 'مسئولية': 'مسؤولية',
    'شئ': 'شيء', 'شىء': 'شيء', 'شيئ': 'شيء', 'عبئ': 'عبء', 'بطئ': 'بطء',
    'مئوى': 'مأوى', 'مسئول': 'مسؤول', 'مسئولون': 'مسؤولون',
    'هذة': 'هذه', 'هاذه': 'هذه', 'هاذا': 'هذا', 'هاذين': 'هذين',
    'ذالك': 'ذلك', 'كذالك': 'كذلك', 'اللة': 'الله', 'الى': 'إلى',
    'الذى': 'الذي', 'التى': 'التي', 'اللذى': 'اللذي', 'اللتى': 'اللتي',
    'هى': 'هي', 'فى': 'في', 'لاكن': 'لكن', 'لاكنه': 'لكنه', 'لاكنها': 'لكنها',
    'اذا': 'إذا', 'اولئك': 'أولئك', 'هؤلا': 'هؤلاء',
    'انت': 'أنت', 'انا': 'أنا', 'انتم': 'أنتم', 'انتن': 'أنتن', 'الان': 'الآن', 'الي': 'إلى', 'اين': 'أين',
    'إنشالله': 'إن شاء الله', 'إنشاءالله': 'إن شاء الله',
    'انشالله': 'إن شاء الله', 'انشاءالله': 'إن شاء الله',
    'انشأ': 'أنشأ', 'إنشأ': 'أنشأ',
}
PHRASES = [
    (re.compile(r'صلى\s+الله\s+علية\s+وسلم'), 'صلى الله عليه وسلم', '«علية» هاء بدل تاء مربوطة'),
    (re.compile(r'علية\s+السلام'), 'عليه السلام', '«علية» هاء بدل تاء مربوطة'),
    (re.compile(r'علية\s+الصلاة\s+والسلام'), 'عليه الصلاة والسلام', '«علية» هاء بدل تاء مربوطة'),
    # «رضى الله عنه» صيغة مطبوعة في طبعات قديمة: مراجعة بشرية مش تصحيح آلي (نص ديني)
    (re.compile(r'رضى\s+الله\s+عنه'), None, '«رضى» بألف مقصورة — صيغة مطبوعة قديمة: مراجعة'),
    (re.compile(r'رضى\s+الله\s+عنها'), None, '«رضى» بألف مقصورة — صيغة مطبوعة قديمة: مراجعة'),
    (re.compile(r'رضى\s+الله\s+عنهم'), None, '«رضى» بألف مقصورة — صيغة مطبوعة قديمة: مراجعة'),
    # «أن شاء الله»: صيغة دينية — مراجعة بشرية، مفيش تعديل آلي
    (re.compile(r'أن\s+شاء\s+الله'), None, '«أن» بفتح الهمزة بدل كسرها — مراجعة'),
    (re.compile(r'إن\s+شاء\s+اللة'), 'إن شاء الله', '«اللة» هاء بدل تاء مربوطة'),
]
PROTECTED = {'الله', 'اللهم', 'صلى', 'رضي', 'تعالى', 'عز', 'جل'}
REVIEW_MAP = {
    'وفى': 'وفي (لو كانت حرف جر) / وفى بالوعد (فعل) — حسب السياق',
    'وهى': 'وهي (ضمير) / وَهَى (انهار) — حسب السياق',
    'بأذن': 'بإذن (القياسي)', 'بأذنه': 'بإذنه', 'بأذنها': 'بإذنها', 'بأذنهم': 'بإذنهم',
    'الا': 'إلا/ألا', 'اذن': 'إذن/أذن', 'ان': 'أن/إن', 'انما': 'إنما',
    'اول': 'أول', 'اخر': 'آخر', 'اكثر': 'أكثر', 'اهم': 'أهم', 'افضل': 'أفضل',
    'اكبر': 'أكبر', 'اصبح': 'أصبح', 'اعلم': 'أعلم', 'امام': 'إمام/أمام',
    'اسلام': 'إسلام', 'اسلامي': 'إسلامي', 'اسلامية': 'إسلامية', 'اثر': 'أثر',
    'ارض': 'أرض', 'اصحاب': 'أصحاب', 'اهل': 'أهل', 'امر': 'أمر', 'انس': 'أنس',
    'اية': 'آية', 'ايات': 'آيات', 'فان': 'فإن', 'فانه': 'فإنه', 'فانها': 'فإنها',
    'إبن': 'ابن', 'الإبن': 'الابن', 'إبنه': 'ابنه', 'إبنة': 'ابنة', 'إبنته': 'ابنته',
}
TANWIN_WORDS = {'شكرا', 'ايضا', 'أيضا', 'ابدا', 'أبدا', 'كثيرا', 'جميعا', 'مثلا',
                'حقا', 'تقريبا', 'جدا', 'فعلا', 'طبعا', 'أولا', 'اولا', 'ثانيا',
                'ثالثا', 'اخيرا', 'أخيرا', 'مطلقا', 'اطلاقا', 'إطلاقا', 'يقينا'}


def _align(old, new):
    import difflib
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


_PAIRS = {w: (r, _align(w, r)) for w, r in EXACT.items() if w != r}


def _rewrite(tok, pairs):
    out, bi = [], 0
    for ch in tok:
        if ch in MARKS or ch == TATWEEL:
            out.append(ch)
            continue
        out.append(pairs[bi] if bi in pairs else ch)
        bi += 1
    return ''.join(out)


def _spans(line):
    s = [(m.start(), m.end(), 'q') for m in QURAN_SPAN.finditer(line)]
    s += [(m.start(), m.end(), 'q') for m in AYAH_SPAN.finditer(line)]
    s += [(m.start(), m.end(), 't') for m in QUOTE_SPAN.finditer(line)]
    return sorted(s)


def _kind(pos, spans):
    for a, b, k in spans:
        if a <= pos < b:
            return k
    return None


def _mc(posmap, c):
    """موضع العمود في السطر الأصلي (بعد ما نشيل كشيدة أو محارف غير مرئية)."""
    return posmap[c] if posmap and 0 <= c < len(posmap) else c


HIJRI_TAIL = re.compile('\\d+ه(ـ)')   # «852هـ»: التطويل بعد الهاء علامة هجري، مش كشيدة


QURAN_FILES = ('hisn106.js',)   # أذكار/أدعية/قرآن: مفيش كشيدة ولا محارف غير مرئية


def hijri_keep(line):
    """مواضع التطويل اللي لازم تفضل (تطويل «هـ» بعد رقم = علامة هجري)."""
    return {m.start(1) for m in HIJRI_TAIL.finditer(line)}


def _qprot(raw, opts):
    """سطر محمي: ملف قرآن/أذكار، أو سطر فيه علامة آية."""
    return bool(opts.get('quran_file')) or '\ufd3e' in raw or '\ufd3f' in raw


AYAH_NUM = re.compile('\ufd3f\s*[0-9\u0660-\u0669]+\s*\ufd3e')


def exempt_reason(line, opts):
    """سبب الاستثناء المسجّل لسطر محمي — واحد من تلاتة بس، ومعاه دليله."""
    m = AYAH_NUM.search(line)
    if m:
        return 'سطر قرآني برقم سورة/آية', m.group(0)
    if '\ufd3f' in line or '\ufd3e' in line:
        return 'سطر قرآني برقم سورة/آية', 'علامة آية بلا رقم'
    h = HIJRI_TAIL.search(line)
    if h:
        return 'نمط «(ت 852هـ)»', h.group(0)
    return 'كشيدة/تطويل في الموضع', 'كشيدة ×%d' % line.count(TATWEEL)


def strip_tatweel(line):
    """يشيل الكشيدة ويسيب «هـ» اللي بعد رقم (علامة سنة هجرية)."""
    keep = hijri_keep(line)
    out = []
    for i, ch in enumerate(line):
        if ch == TATWEEL and i not in keep:
            continue
        out.append(ch)
    return ''.join(out)


def scan_line(raw, freq, opts):
    """(fixes, reviews) لسطر واحد. كل عنصر: (rule, col, original, proposed, reason)."""
    fixes, reviews, exempts = [], [], []
    if not raw.strip():
        return fixes, reviews, exempts
    spans = _spans(raw)

    posmap = list(range(len(raw)))          # موضع كل حرف بعد التنظيف -> موضعه في السطر الأصلي
    kept, removed = [], Counter()
    for ch in raw:
        if ch in INVISIBLE:
            removed[INVISIBLE[ch]] += 1
        else:
            kept.append(ch)
    if removed and _qprot(raw, opts):
        _w, _ev = exempt_reason(raw, opts)
        exempts.append(('R014', 0, raw, ''.join(kept), _w + ' — ' + _ev))
    elif removed:
        posmap = [q for q, ch in zip(posmap, raw) if ch not in INVISIBLE]
        new = ''.join(kept)
        fixes.append(('R014', 0, raw, new,
                      'محارف غير مرئية: ' + '، '.join(f'{k}×{v}' for k, v in sorted(removed.items()))))
        raw = new
        spans = _spans(raw)
    for ch, rep in FOREIGN_MAP.items():
        if ch in raw:
            n = raw.count(ch)
            raw = raw.replace(ch, rep)
            fixes.append(('R015', 0, f'{ch!r}×{n}', f'{rep!r}×{n}',
                          'حرف فارسي/أردي في نص عربي؛ النظير العربي'))
    for ch, shown in FOREIGN_BAD.items():
        if ch in raw:
            reviews.append(('R015r', raw.index(ch), f'{ch!r}×{raw.count(ch)}', '',
                            f'حرف غير عربي «{shown}» داخل نص عربي'))
    if TATWEEL in raw and _qprot(raw, opts):
        _w, _ev = exempt_reason(raw, opts)
        if strip_tatweel(raw) != raw:
            exempts.append(('R016', 0, raw, strip_tatweel(raw), _w + ' — ' + _ev))
    elif TATWEEL in raw:
        n = raw.count(TATWEEL)
        stripped = strip_tatweel(raw)
        if stripped != raw:
            keep = hijri_keep(raw)
            fixes.append(('R016', 0, raw, stripped,
                          f'تطويل (كشيدة) زائد ×{n}'))
            posmap = [q for i, (q, ch) in enumerate(zip(posmap, raw))
                      if ch != TATWEEL or i in keep]
            raw = stripped
        else:
            _h = HIJRI_TAIL.search(raw)
            if _h:
                exempts.append(('R016', 0, raw, raw,
                                'نمط «(ت 852هـ)» — ' + _h.group(0)))

    for rx, rep, why in PHRASES:
        for m in rx.finditer(raw):
            k = _kind(m.start(), spans)
            if k == 'q':
                if rep:
                    _w, _ev = exempt_reason(raw, opts)
                    exempts.append(('R002', _mc(posmap, m.start()), m.group(0), rep,
                                    'كلمة جوّه آية — ' + _w + ' — ' + _ev))
                continue
            rec = ('R002', _mc(posmap, m.start()), m.group(0), rep or '', why)
            (reviews if (k == 't' or rep is None) else fixes).append(rec)

    for m in MULTISPACE.finditer(raw):
        reviews.append(('R013', m.start(), m.group(0), ' ',
                        f'مسافة مكررة ×{len(m.group(0))}'))
    for m in SPACE_BEFORE_PUNCT.finditer(raw):
        reviews.append(('R011', m.start(), m.group(0), m.group(1), 'مسافة قبل علامة ترقيم'))
    for m in NO_SPACE_AFTER_PUNCT.finditer(raw):
        reviews.append(('R012', m.start(), m.group(0), m.group(1) + ' ',
                        'لا مسافة بعد علامة ترقيم'))
    for m in LATIN_IN_WORD.finditer(raw):
        reviews.append(('R017', m.start(), m.group(0), '', 'حروف لاتينية داخل كلمة عربية'))

    for m in TOKEN_RE.finditer(raw):
        tok = m.group(0)
        base = base_of(tok)
        if not base:
            continue
        col = m.start()
        k = _kind(col, spans)
        _inq = (k == 'q')
        if base in PROTECTED:
            continue
        hit = _PAIRS.get(base)
        pre = ''
        if not hit and len(base) > 2:
            for p in ('وال', 'بال', 'فال', 'كال', 'لل', 'ال', 'و', 'ف', 'ب', 'ل', 'ك'):
                if len(p) == 1 and len(base) - 1 < 4:
                    continue          # كفى/والى/بالى/بهى/لهى: كلمة سليمة مش «ك»+«فى»
                if base.startswith(p) and base[len(p):] in _PAIRS:
                    hit = _PAIRS[base[len(p):]]
                    pre = p
                    break
        if hit:
            rep, pairs = hit
            if pre:
                n, cut = 0, 0
                for i, ch in enumerate(tok):
                    if ch not in MARKS and ch != TATWEEL:
                        n += 1
                        if n == len(pre):
                            cut = i + 1
                            break
                new = tok[:cut] + _rewrite(tok[cut:], pairs)
            else:
                new = _rewrite(tok, pairs)
            if new != tok:
                if _inq:
                    _w, _ev = exempt_reason(raw, opts)
                    exempts.append(('R001', _mc(posmap, col), tok, new,
                                    'كلمة جوّه آية — ' + _w + ' — ' + _ev))
                else:
                    rec = ('R001', _mc(posmap, col), tok, new,
                           f'صيغة إملائية غير قياسية؛ القياسي «{base_of(new)}»')
                    (reviews if k == 't' else fixes).append(rec)
            continue
        hint = REVIEW_MAP.get(base)
        if hint:
            reviews.append(('R026', _mc(posmap, col), tok, hint,
                            'همزة/صيغة ملتبسة: تحتاج نظرًا في السياق'))
            continue
        if REPEAT_LETTER.search(base):
            reviews.append(('R021', _mc(posmap, col), tok, '', 'حرف مكرر أكثر من مرتين'))
            continue
        if base in TANWIN_WORDS and opts.get('vocalized') and base.endswith('ا'):
            reviews.append(('R024', col, tok, tok[:-1] + 'ًا', 'تنوين منصوب غير مرسوم في نص مشكول'))
        if not freq:
            continue
        ftok = freq.get(norm_key(tok), 0)
        if len(base) >= 6 and ftok <= 2:
            for i in range(3, len(base) - 2):
                left, right = base[:i], base[i:]
                if right.startswith('ال') and len(right) >= 4:
                    fl = freq.get(norm_key(left), 0)
                    fr = freq.get(norm_key(right), 0)
                    if fl >= opts['min_freq'] and fr >= opts['min_freq']:
                        reviews.append(('R020', _mc(posmap, col), tok, left + ' ' + right,
                                        f'كلمتان ملزوقتان (كل واحدة ترد منفصلة {fl} و{fr} مرة)'))
                        break
        if len(base) >= 3 and base.endswith('ه'):
            fa = freq.get(norm_key(base[:-1] + 'ة'), 0)
            if fa >= opts['min_freq'] * 10 and ftok <= 2:
                reviews.append(('R022', _mc(posmap, col), tok, tok[:-1] + 'ة',
                                f'تاء مربوطة مرسومة هاءً (بالتاء {fa} مرة، وهذه {ftok})'))
        if len(base) >= 3 and base.endswith('ي'):
            fa = freq.get(norm_key(base[:-1] + 'ى'), 0)
            if fa >= opts['min_freq'] * 20 and ftok <= 2:
                reviews.append(('R023', _mc(posmap, col), tok, tok[:-1] + 'ى',
                                f'ألف مقصورة مرسومة ياءً (بالألف {fa} مرة، وهذه {ftok})'))
        if len(base) >= 4 and base[0] == '\u0627' and ftok <= 2:
            for h in ('\u0623', '\u0625'):
                fa = freq.get(norm_key(h + base[1:]), 0)
                if fa >= opts['min_freq'] * 20:
                    reviews.append(('R025', _mc(posmap, col), tok, h + tok[1:],
                                    f'همزة قطع ساقطة (بالصيغة المشكولة {fa} مرة، وهذه {ftok})'))
                    break
    return fixes, reviews, exempts


# ---------------------------------------------------------------- المصادر
# نصوص الكتب على الشجرة بصيغة JS:  window.DB=window.DB||{};DB.<ns>[<key>]=[["عنوان","نص"],…]
# وممكن تكون جوّه باك مقفول كـ.lzma. الاتنين بيتقروا من هنا.
SKIP_NAMES = {'quran.js'}                 # نص قرآني: يُطابَق بالمصحف، لا يُصحَّح إملائيًا
SKIP_SUFFIX = ('_idx.js', '_index.js')    # فهارس عناوين مش نص
SKIP_DIRS = {'build', 'oi_lz', 'androidTest'}
# DB.bid[1]=[[…]]  و  DB.riyad=[[…]]  و  DB.oi["z1441"]=[[…]] — كلها بنفس المعنى
ASSIGN = re.compile(r'DB\.([A-Za-z_][\w]*)\s*(?:\[\s*"?([^"\]\n]{1,80}?)"?\s*\])?\s*=\s*\[')


BOOKS_DIR = os.path.join('app', 'src', 'main', 'assets', 'vol', 'data')


def books_dir(root):
    """مجلد نصوص الكتب المشحونة — وجوده هو شرط القياس (مش أي شجرة)."""
    p = os.path.join(root, BOOKS_DIR)
    return p if os.path.isdir(p) else None


EXC_REL = os.path.join('tools', 'SPELLING_EXCEPTIONS.tsv')


def load_exceptions(root):
    """استثناءات موثّقة من الفحص الإملائي — أعمدة: path · reason · date · owner · ends_when.

    سطر بلا سبب مكتوب = مش استثناء، وبيتجاهل. الاستثناء بيتكتب بشرط انتهائه،
    عشان يبقى قرارًا قابلًا للمراجعة مش إسكاتًا دائمًا.
    """
    p = os.path.join(root, EXC_REL)
    if not os.path.isfile(p):
        return []
    rows = []
    with open(p, encoding='utf-8') as f:
        for i, l in enumerate(f):
            if i == 0 or not l.strip():
                continue
            parts = [x.strip() for x in l.rstrip('\n').split('\t')]
            if len(parts) >= 2 and parts[0] and parts[1]:
                rows.append(parts)
    return rows


def _exc_for(rel, rows):
    """أول استثناء يطابق المسار (نمط glob). بيقبل مسار الشجرة أو مسار الكوربس الداخلي."""
    import fnmatch
    rel = rel.replace(os.sep, '/')
    cands = {rel}
    if '/oi_lz/' in rel:
        cands.add('data/oi_lz/' + rel.rsplit('/', 1)[-1])
    for parts in rows:
        pat = parts[0].replace('\\', '/')
        for c in cands:
            if fnmatch.fnmatchcase(c, pat):
                return parts
    return None


def tree_files(root):
    """ملفات نصوص الكتب على الشجرة (js) + مدخلات oi_lz لو موجودة."""
    out, skipped = [], []
    excs = load_exceptions(root)
    base = books_dir(root)
    if base:
        for dirpath, dirnames, filenames in os.walk(base):
            dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
            for fn in sorted(filenames):
                if not fn.endswith('.js'):
                    continue
                rel = os.path.relpath(os.path.join(dirpath, fn), root)
                if fn in SKIP_NAMES:
                    skipped.append({'file': rel, 'why': 'نص قرآني — يُطابَق بالمصحف لا يُصحَّح'})
                    continue
                if fn.endswith(SKIP_SUFFIX) or fn == 'oi_index.js':
                    skipped.append({'file': rel, 'why': 'فهرس عناوين مش نص'})
                    continue
                out.append(rel)
    # مدخلات lzma المشحونة: assets/data/oi_lz (المسار الحقيقي) و vol/data/oi_lz لو موجود
    subs = [os.path.join('app', 'src', 'main', 'assets', 'data', 'oi_lz')]
    if base:
        subs.append(os.path.join(base, 'oi_lz'))
    for sub in subs:
        d = os.path.join(root, sub)
        if not os.path.isdir(d):
            continue
        for dirpath, _dn, filenames in os.walk(d):
            for fn in sorted(filenames):
                if fn.endswith('.lzma'):
                    if fn[:-5].endswith('_idx'):
                        skipped.append({'file': os.path.relpath(os.path.join(dirpath, fn), root),
                                        'why': 'فهرس مداخل مش نص'})
                        continue
                    _rel = os.path.relpath(os.path.join(dirpath, fn), root)
                    _exc = _exc_for(_rel, excs)
                    if _exc:
                        skipped.append({'file': _rel, 'why': 'استثناء موثّق: ' + _exc[1]})
                        continue
                    out.append(_rel)
    return sorted(set(out)), skipped


def pack_entries(src):
    return sorted({n for z in src.packs for n in z.files
                   if n.startswith(OI_PREFIX) and n.endswith('.lzma')
                   and not os.path.basename(n)[:-5].endswith('_idx')})


def read_unit(src, rel):
    """(نص, مصدر) لأي وحدة: ملف js/lzma على الشجرة أو مدخل في باك."""
    p = os.path.join(src.root, rel)
    if os.path.isfile(p):
        raw = open(p, 'rb').read()
        if rel.endswith('.lzma'):
            try:
                return lzma.decompress(raw, format=lzma.FORMAT_AUTO).decode('utf-8', 'replace'), 'tree:lzma'
            except Exception as e:
                return None, 'فك lzma فشل: ' + str(e)[:50]
        return raw.decode('utf-8', 'replace'), 'tree'
    return src.text(rel)


def _target_of(txt, i):
    j = max(txt.rfind(';', 0, i), txt.rfind('\n', 0, i))
    return txt[j + 1:i].strip()


def _span(txt, start):
    """آخر موضع للقوس اللي بدأ عند start (مع احترام النصوص)."""
    open_ch = txt[start]
    close_ch = ']' if open_ch == '[' else '}'
    depth, i, n = 0, start, len(txt)
    quote = None
    while i < n:
        c = txt[i]
        if quote:
            if c == '\\':
                i += 2
                continue
            if c == quote:
                quote = None
        elif c in '"\'':
            quote = c
        elif c == open_ch:
            depth += 1
        elif c == close_ch:
            depth -= 1
            if depth == 0:
                return i + 1
        i += 1
    return -1


def _js_literal(chunk):
    """يحوّل نص JS (مفرد/مزدوج/مفاتيح بلا اقتباس) لكائن بايثون. للبيانات بس."""
    import ast
    fixed = chunk.replace('true', 'True').replace('false', 'False').replace('null', 'None')
    try:
        return ast.literal_eval(fixed)
    except Exception:
        pass
    quoted = re.sub(r'([{,]\s*)([A-Za-z_$][\w$]*)\s*:', r'\1"\2":', fixed)
    try:
        return ast.literal_eval(quoted)
    except Exception:
        return None


def assignments(txt):
    """كل إسناد JS في الملف: (الاسم, الكائن). يغطي window.x=… · DB.x=… · window.bid["01"]=…"""
    out, i = [], 0
    while True:
        i = txt.find('=', i)
        if i < 0:
            return out
        if i + 1 < len(txt) and txt[i + 1] in '[{':
            obj = None
            try:
                obj = json.JSONDecoder().raw_decode(txt, i + 1)[0]
            except Exception:
                end = _span(txt, i + 1)
                if end > 0:
                    obj = _js_literal(txt[i + 1:end])
            if obj is None:
                i += 1
                continue
            out.append((_target_of(txt, i), obj))
        i += 1


def sections_of(obj, path=''):
    """كل نص جوّه الكائن بمساره: (المسار, النص). بيغطي المصفوفات والقواميس المتداخلة."""
    out = []
    if isinstance(obj, str):
        if obj.strip():
            out.append((path, obj))
    elif isinstance(obj, list):
        for k, v in enumerate(obj):
            out.extend(sections_of(v, f'{path}[{k}]'))
    elif isinstance(obj, dict):
        for k, v in obj.items():
            out.extend(sections_of(v, f'{path}.{k}'))
    return out


def load_freq(path):
    if not path or not os.path.exists(path):
        return {}
    with open(path, encoding='utf-8') as f:
        return json.load(f)


def cmd_freq(src, out, min_count=2):
    files, _sk = tree_files(src.root)
    units = files + pack_entries(src)
    c = Counter()
    for rel in units:
        txt, why = read_unit(src, rel)
        if txt is None:
            continue
        for m in TOKEN_RE.finditer(txt):
            c[norm_key(m.group(0))] += 1
    keep = {k: v for k, v in sorted(c.items()) if v >= min_count and len(k) >= 2}
    p = os.path.join(out, 'spell_freq.json')
    os.makedirs(out, exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(keep, f, ensure_ascii=False, separators=(',', ':'), sort_keys=True)
    print(json.dumps({'freq_words': len(keep), 'units': len(units), 'out': p}, ensure_ascii=False))
    return keep


def _audit_unit(rel, txt, freq, opts, index=None):
    opts = dict(opts)
    opts['quran_file'] = os.path.basename(rel) in QURAN_FILES
    recs, st = [], {'sections': 0, 'chars': len(txt), 'words': 0, 'fix': 0, 'review': 0, 'dbkeys': []}
    for target, obj in assignments(txt):
        secs = sections_of(obj)
        if not secs:
            continue
        st['dbkeys'].append(target)
        tp = title_paths(obj, index=index)
        for path, body in secs:
            st['sections'] += 1
            st['words'] += len(body.split())
            off = 0
            for ln, line in enumerate(body.split('\n'), 1):
                fixes, reviews, exempts = scan_line(line, freq, opts)
                for sev, items in (('fix', fixes), ('review', reviews),
                                   ('exempt', [e for e in exempts if not e[4].startswith('كلمة جوّه آية')]),
                                   ('qword', [e for e in exempts if e[4].startswith('كلمة جوّه آية')])):
                    for rule, col, orig, prop, why in items:
                        recs.append({'file': rel, 'dbkey': target, 'sec': path, 'line': ln,
                                     'off': off + col, 'col': col, 'rule': rule,
                                     'severity': sev, 'original': orig,
                                     'proposed': prop, 'reason': why,
                                     'in_title': path in tp})
                st['fix'] += len(fixes)
                st['review'] += len(reviews)
                off += len(line) + 1
    return recs, st


def cmd_audit(src, out, freq_path=None, min_freq=25):
    os.makedirs(out, exist_ok=True)
    freq = load_freq(freq_path or os.path.join(out, 'spell_freq.json'))
    opts = {'min_freq': min_freq, 'vocalized': False}
    files, skipped = tree_files(src.root)
    units = files + pack_entries(src)
    _packs = set(pack_entries(src))
    index = load_index(src.root)
    ledger = os.path.join(out, 'spell_ledger.jsonl')
    by_rule, by_file = Counter(), {}
    tot = {'units': 0, 'sections': 0, 'words': 0, 'fix': 0, 'review': 0, 'fix_title': 0,
           'typo': 0}
    unavailable = []
    deadline = os.environ.get('SPELL_DEADLINE')
    deadline = float(deadline) if deadline else None
    t0 = time.time()
    incomplete = False
    with open(ledger, 'w', encoding='utf-8') as lf:
        for idx, rel in enumerate(units, 1):
            if deadline and time.time() - t0 > deadline:
                incomplete = True
                print('FAIL: الموعد النهائي (%dث) خلص بعد %d من %d ملف — النتيجة جزئية'
                      % (deadline, idx - 1, len(units)), flush=True)
                break
            txt, why = read_unit(src, rel)
            if txt is None:
                unavailable.append({'file': rel, 'why': why})
                continue
            recs, st = _audit_unit(rel, txt, freq, opts, index)
            for r in recs:
                lf.write(json.dumps(r, ensure_ascii=False, sort_keys=True) + '\n')
                by_rule[r['rule']] += 1
                if r['severity'] == 'review' and r['rule'] in ('R011', 'R012', 'R013'):
                    tot['typo'] += 1
                if r['severity'] == 'exempt':
                    tot['exempt'] = tot.get('exempt', 0) + 1
                if r['severity'] == 'qword':
                    tot['qword'] = tot.get('qword', 0) + 1
            tot['units'] += 1
            tot['sections'] += st['sections']
            tot['words'] += st['words']
            tot['fix'] += st['fix']
            if rel in _packs:
                tot['fix_pack'] = tot.get('fix_pack', 0) + st['fix']
            tot['fix_title'] += sum(1 for r in recs if r['severity'] == 'fix' and r.get('in_title'))
            tot['review'] += st['review']
            print('[%d/%d] %s — أقسام %d · كلمات %d · تصحيح %d · مراجعة %d'
                  % (idx, len(units), rel.split('/')[-1], st['sections'], st['words'],
                     st['fix'], st['review']), flush=True)
            if st['fix'] or st['review'] or st['sections']:
                fr = Counter(r['rule'] for r in recs if r['severity'] == 'fix')
                rv = Counter(r['rule'] for r in recs if r['severity'] == 'review')
                by_file[rel] = {'fix': st['fix'], 'review': st['review'],
                                'sections': st['sections'], 'words': st['words'],
                                'fix_by_rule': dict(sorted(fr.items())),
                                'review_by_rule': dict(sorted(rv.items())),
                                'dbkeys': st['dbkeys']}
    def _fp(path):
        try:
            with open(path, 'rb') as _f:
                return hashlib.sha256(_f.read()).hexdigest()[:16]
        except Exception:
            return ''

    if tot['units'] == 0:
        incomplete = True
    summary = {'schema': SCHEMA, 'corpus_sha256': _corpus_sha(src, units),
               'freq_sha256': _fp(freq_path) if freq_path else '',
               'pairs_sha256': _fp(os.path.join(HERE, 'spell_pairs.json')),
               'units_total': len(units), 'units_audited': tot['units'],
               'units_read': tot['units'], 'incomplete': incomplete,
               'sections': tot['sections'], 'words': tot['words'],
               'fix_total': tot['fix'], 'fix_in_titles': tot['fix_title'],
               'fix_exempt_rules': tot.get('exempt', 0),
               'quran_words_skipped': tot.get('qword', 0),
               'fix_exempt_packs': tot.get('fix_pack', 0),
               'fix_editable': tot['fix'] - tot.get('fix_pack', 0),
               'fix_applied': tot['fix'] - tot['fix_title'],
               'review_total': tot['review'],
               'typography_total': tot.get('typo', 0),
               'by_rule': dict(sorted(by_rule.items())),
               'by_file': {k: by_file[k] for k in sorted(by_file)},
               'units_note': 'الوحدة = ملف .js واحد أو مدخل واحد جوّه باك',
               'title_protection': ('index:' + str(len(load_index(src.root)))) if load_index(src.root) else 'off (oi_index.js مش موجود)',
               'skipped': skipped, 'unavailable': unavailable}
    with open(os.path.join(out, 'spell_summary.json'), 'w', encoding='utf-8') as f:
        json.dump(summary, f, ensure_ascii=False, indent=1, sort_keys=True)
    print(json.dumps({k: summary[k] for k in
                      ('units_total', 'units_audited', 'sections', 'words', 'fix_total',
                       'review_total', 'by_rule', 'incomplete',
                       'fix_exempt_rules', 'fix_exempt_packs', 'fix_editable',
                       'quran_words_skipped',
                       'freq_sha256', 'pairs_sha256')}, ensure_ascii=False), flush=True)
    if incomplete:
        print('FAIL: %d من %d ملف اتقرأوا — مفيش نتيجة كاملة، ومفيش تثبيت'
              % (tot['units'], len(units)), flush=True)
    return summary


def _corpus_sha(src, units):
    h = hashlib.sha256()
    for rel in units:
        p = os.path.join(src.root, rel)
        if os.path.isfile(p):
            h.update(rel.encode())
            with open(p, 'rb') as f:
                for chunk in iter(lambda: f.read(1 << 20), b''):
                    h.update(chunk)
    return h.hexdigest()


def _enc(s):
    """تمثيل النص جوّه ملف JS (سطر جديد \\n، اقتباس \\")."""
    return (s.replace('\\', '\\\\').replace('\r', '\\r')
            .replace('\n', '\\n').replace('"', '\\"'))


def _looks_like_title(s):
    """عنوان: سطر واحد، قصير، وبلا علامة نهاية جملة."""
    if not s or len(s) > 90:
        return False
    if any(ch in s for ch in '.؟!\n'):
        return False
    return True


INDEX_CACHE = {}


def load_index(root):
    """عناوين الفهرس من oi_index.js (لو موجودة) — المصدر الوحيد الموثوق للعناوين."""
    key = os.path.abspath(root)
    if key in INDEX_CACHE:
        return INDEX_CACHE[key]
    titles = set()
    for cand in (os.path.join(root, BOOKS_DIR, 'oi_index.js'),
                 os.path.join(root, 'app', 'src', 'main', 'assets', 'oi_index.js'),
                 os.path.join(root, 'app', 'src', 'main', 'assets', 'data', 'oi_index.js')):
        if not os.path.isfile(cand):
            continue
        with open(cand, encoding='utf-8', errors='replace') as f:
            txt = f.read()
        for _t, obj in assignments(txt):
            for _p, b in sections_of(obj):
                if isinstance(b, str) and b.strip():
                    titles.add(b.strip())
    INDEX_CACHE[key] = titles
    return titles


def title_paths(obj, path='', index=None):
    """مسارات النصوص اللي هي عناوين الفهرس — مطابقة نصية على الفهرس، مش تخمين.

    الفهرس هو اللي بوابة G69 بتقارن بيه، فأي تصحيح جوّه عنوان بيكسر المطابقة.
    لو الفهرس مش موجود، الحماية بتكون مقفولة والملخص بيقول كده صراحةً.
    """
    out = set()
    if not index:
        return out
    if isinstance(obj, str):
        return out
    for _p, b in sections_of(obj):
        if b.strip() in index:
            out.add(_p)
    return out


def _fix_file(txt, freq, opts, index=None):
    """يصحح نصوص الوحدات جوّه الملف ويحافظ على كل بايت تاني كما هو.

    مش بنمرّر الملف كله على الماسح: أقواس JS كانت هتتحسب أقواس آية. بنفك الإسنادات،
    بنصحح كل نص لوحده، وبنستبدل النص الأصلي بتمثيله في الملف.
    """
    out, cursor = txt, 0
    for _target, obj in assignments(txt):
        skip = title_paths(obj, index=index)
        for _path, body in sections_of(obj):
            enc = _enc(body)
            i = out.find(enc, cursor)
            if i < 0:
                continue
            fixed = body if _path in skip else _fix_text(body, freq, opts)
            if fixed != body:
                fenc = _enc(fixed)
                out = out[:i] + fenc + out[i + len(enc):]
                cursor = i + len(fenc)
            else:
                cursor = i + len(enc)
    return out


def cmd_patch(src, out):
    if not tree_files(src.root)[0] and not pack_entries(src):
        print(json.dumps({'patched_files': 0, 'error': 'مفيش وحدات على المسار — مفيش ترقيع'},
                         ensure_ascii=False))
        return 1

    """يكتب الوحدات المصححة في <out>/fixed/ بنفس المسارات. الأصل ما يتلمسش."""
    freq = load_freq(os.path.join(out, 'spell_freq.json'))
    opts = {'min_freq': 25, 'vocalized': False}
    dst_root = os.path.join(out, 'fixed')
    os.makedirs(dst_root, exist_ok=True)
    index = load_index(src.root)
    files, _sk = tree_files(src.root)
    report = []
    for rel in files + pack_entries(src):
        txt, why = read_unit(src, rel)
        if txt is None:
            continue
        new = _fix_file(txt, freq, opts, index)
        if new == txt:
            continue
        dst = os.path.join(dst_root, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        if rel.endswith('.lzma'):
            data = lzma.compress(new.encode('utf-8'), format=lzma.FORMAT_ALONE, filters=LZ_FILTERS)
        else:
            data = new.encode('utf-8')
        with open(dst, 'wb') as f:
            f.write(data)
        report.append({'file': rel, 'chars_before': len(txt), 'chars_after': len(new),
                       'delta': len(new) - len(txt),
                       'md5_before': hashlib.md5(txt.encode('utf-8')).hexdigest(),
                       'md5_after': hashlib.md5(new.encode('utf-8')).hexdigest(),
                       'sha256_after': hashlib.sha256(data).hexdigest()})
    with open(os.path.join(out, 'patch_report.json'), 'w', encoding='utf-8') as f:
        json.dump(report, f, ensure_ascii=False, indent=1, sort_keys=True)
    print(json.dumps({'patched_files': len(report), 'dir': dst_root}, ensure_ascii=False))
    return report


def _apply_at(new, col, orig, prop):
    """يستبدل orig بـprop عند col، وبيتسامح مع كشيدة/محارف غير مرئية جوّه الأصل.

    الماسح بيشيل الكشيدة قبل مطابقة الصيغة، فالموضع بيرجع للسطر الأصلي اللي لسه فيه
    الكشيدة. المطابقة المباشرة بتفشل، فبنطابق مع تجاهل الكشيدة والمحارف غير المرئية.
    """
    if new[col:col + len(orig)] == orig:
        return new[:col] + prop + new[col + len(orig):]
    j, k = col, 0
    while j < len(new) and k < len(orig):
        ch = new[j]
        if ch == TATWEEL or ch in INVISIBLE:
            j += 1
            continue
        if ch != orig[k]:
            return None
        j += 1
        k += 1
    if k == len(orig):
        return new[:col] + prop + new[j:]
    return None


def _fix_text(txt, freq, opts):
    """يطبّق تصحيحات severity=fix على نص الوحدة، سطرًا سطرًا، من الآخر للأول."""
    out_lines = []
    for line in txt.split('\n'):
        if _qprot(line, opts):
            out_lines.append(line)
            continue
        fixes, _, _ = scan_line(line, freq, opts)
        if not fixes:
            out_lines.append(line)
            continue
        new = line
        for rule, col, orig, prop, _why in sorted(fixes, key=lambda x: -x[1]):
            if rule in ('R014', 'R015', 'R016'):
                continue
            got = _apply_at(new, col, orig, prop)
            if got is not None:
                new = got
        for ch in INVISIBLE:
            new = new.replace(ch, '')
        for ch, rep in FOREIGN_MAP.items():
            new = new.replace(ch, rep)
        new = strip_tatweel(new)
        out_lines.append(new)
    return '\n'.join(out_lines)


def _diff_proof(orig, fixed, freq=None, opts=None, index=None):
    """إثبات إن اللي اتغيّر هو التصحيحات المسجّلة بس — بلا difflib (ملفات ميجا)."""
    expect = _fix_file(orig, freq or {}, opts or {'min_freq': 25, 'vocalized': False}, index)
    exact = expect == fixed
    strip = lambda t: ''.join(c for c in t if c != TATWEEL and c not in INVISIBLE)
    return {'exact_apply': exact, 'ok': exact,
            'letters_same_after_strip': strip(orig) == strip(fixed),
            'chars_before': len(orig), 'chars_after': len(fixed),
            'delta': len(fixed) - len(orig)}


def cmd_verify(src, out):
    """كل ملف مصحح: يُقرأ، تُقارن أقسامه بالأصل، ويُعاد فحصه (لازم صفر أخطاء)."""
    freq = load_freq(os.path.join(out, 'spell_freq.json'))
    opts = {'min_freq': 25, 'vocalized': False}
    root = os.path.join(out, 'fixed')
    os.makedirs(root, exist_ok=True)
    index = load_index(src.root)
    res = []
    _n = sum(len(fs) for _, _, fs in os.walk(root))
    if not _n:
        print(json.dumps({'files': 0, 'error': 'مفيش ملفات مصححة في %s — مفيش تحقق' % root},
                         ensure_ascii=False))
        return 1
    for dirpath, _, filenames in os.walk(root):
        for fn in sorted(filenames):
            p = os.path.join(dirpath, fn)
            rel = os.path.relpath(p, root)
            rec = {'file': rel}
            try:
                raw = open(p, 'rb').read()
                rec['sha256'] = hashlib.sha256(raw).hexdigest()
                txt = (lzma.decompress(raw, format=lzma.FORMAT_AUTO).decode('utf-8')
                       if rel.endswith('.lzma') else raw.decode('utf-8'))
                rec['readable'] = True
                rec['sections_after'] = sum(len(sections_of(a)) for _k, a in assignments(txt))
                rec['chars'] = len(txt)
                # أخطاء باقية = خارج العناوين بس؛ تصحيحات العناوين بتتخطى عن قصد
                left, skipped = 0, 0
                for _k, o in assignments(txt):
                    tp = title_paths(o)
                    for _p, _b in sections_of(o):
                        _fx, _, _ = scan_line(_b, freq, opts)
                        if _p in tp:
                            skipped += len(_fx)
                        else:
                            left += len(_fx)
                rec['fix_left'] = left
                rec['title_fixes_skipped'] = skipped
                orig, _why = read_unit(src, rel)
                if orig is not None:
                    rec['sections_before'] = sum(len(sections_of(a)) for _k, a in assignments(orig))
                    rec['chars_before'] = len(orig)
                    rec['same_structure'] = rec['sections_before'] == rec['sections_after']
                    # الإثبات: كل فرق بين الأصل والمصحح لازم يكون زوجًا مسجّلًا
                    rec['diff'] = _diff_proof(orig, txt, freq, opts, index)
                    def _counts(t):
                        n_str = n_ttl = 0
                        for _k, o in assignments(t):
                            tp = title_paths(o)
                            for _p, _b in sections_of(o):
                                n_str += 1
                                n_ttl += 1 if _p in tp else 0
                        return n_str, n_ttl
                    rec['strings_before'], rec['headings_before'] = _counts(orig)
                    rec['strings_after'], rec['headings_after'] = _counts(txt)
                    # عنوان بعنوان، مش عدّاد: أي عنوان اتغيّر أو اختفى = FAIL
                    def _titles(t):
                        out = []
                        for _k, o in assignments(t):
                            tp = title_paths(o)
                            for _p, _b in sections_of(o):
                                if _p in tp:
                                    out.append(_b)
                        return out
                    tb, ta_ = _titles(orig), _titles(txt)
                    rec['titles_before'] = len(tb)
                    rec['titles_after'] = len(ta_)
                    rec['titles_changed'] = sorted(set(tb) - set(ta_))[:10]
                    rec['titles_added'] = sorted(set(ta_) - set(tb))[:10]
                    rec['titles_same'] = (tb == ta_)
            except Exception as e:
                rec['readable'] = False
                rec['error'] = f'{e.__class__.__name__}: {e}'
            res.append(rec)
    bad = [r for r in res if not r.get('readable') or r.get('fix_left', 1) != 0
           or r.get('same_structure') is False
           or r.get('strings_before') != r.get('strings_after')
           or r.get('headings_before') != r.get('headings_after')
           or r.get('titles_same') is False
           or (r.get('diff') and not r['diff'].get('ok'))]
    with open(os.path.join(out, 'verify.json'), 'w', encoding='utf-8') as f:
        json.dump(res, f, ensure_ascii=False, indent=1, sort_keys=True)
    print(json.dumps({'files': len(res), 'bad': len(bad), 'sample_bad': bad[:3]},
                     ensure_ascii=False))
    return res


def cmd_report(src, out, samples=20):
    if not os.path.isfile(os.path.join(out, 'spell_summary.json')):
        print(json.dumps({'error': 'شغّل audit الأول — مفيش spell_summary.json'}, ensure_ascii=False))
        return 1

    with open(os.path.join(out, 'spell_summary.json'), encoding='utf-8') as f:
        s = json.load(f)
    recs = [json.loads(l) for l in open(os.path.join(out, 'spell_ledger.jsonl'), encoding='utf-8')]
    fixes = [r for r in recs if r['severity'] == 'fix']
    picks, seen_rule, seen_file = [], set(), set()
    for r in fixes:
        if r['rule'] in seen_rule or r['file'] in seen_file:
            continue
        seen_rule.add(r['rule'])
        seen_file.add(r['file'])
        picks.append(r)
        if len(picks) >= samples:
            break
    for r in fixes:
        if len(picks) >= samples:
            break
        if r not in picks:
            picks.append(r)
    top = sorted(s['by_file'].items(), key=lambda kv: -(kv[1]['fix'] + kv[1]['review']))[:30]
    lines = ['# تقرير الفحص الإملائي لنصوص الكتب', '',
             f"- ملفات: {s['units_audited']} من {s['units_total']}",
             f"- أقسام: {s['sections']:,} · كلمات: {s['words']:,}",
             f"- أخطاء قابلة للتصحيح: {s['fix_total']:,}",
             f"- حالات مراجعة بشرية: {s['review_total']:,}",
             f"- مستثنى: {len(s['skipped'])} · غير مقروء: {len(s['unavailable'])}", '',
             '## التوزيع بالقاعدة', '']
    for k, v in s['by_rule'].items():
        lines.append(f'- {k}: {v:,}')
    lines += ['', '## التوزيع بالملف (أعلى ٣٠)', '']
    for k, v in top:
        lines.append(f"- {k}: تصحيح {v['fix']:,} · مراجعة {v['review']:,} · أقسام {v['sections']:,}")
    lines += ['', f'## عيّنة {len(picks)} خطأ بالأدلة', '']
    for i, r in enumerate(picks, 1):
        lines += [f"**{i}. {r['file']} · {r['dbkey']} · قسم {r['sec']} · سطر {r['line']} · عمود {r['col']}**",
                  f"- الأصل: «{r['original']}»", f"- المقترح: «{r['proposed']}»",
                  f"- السبب: {r['reason']}", '']
    p = os.path.join(out, 'spell_report.md')
    with open(p, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))
    print(json.dumps({'report': p, 'samples': len(picks)}, ensure_ascii=False))
    return p


def _text_assets(root):
    out = []
    base = os.path.join(root, 'app', 'src', 'main', 'assets')
    if not os.path.isdir(base):
        return out
    for dirpath, dirnames, filenames in os.walk(base):
        dirnames[:] = sorted(d for d in dirnames if d not in ('oi_lz', 'build'))
        for fn in sorted(filenames):
            if not fn.endswith(('.json', '.js', '.txt')):
                continue
            p = os.path.join(dirpath, fn)
            if os.path.getsize(p) > 8 << 20:
                continue
            out.append(os.path.relpath(p, root))
    return out


def cmd_pin(root, out, write=False):
    """يثبّت خط الأساس — بشرط صفر خطأ باقي. dry-run افتراضي، والكتابة بـ--write."""
    summ = os.path.join(out, 'spell_summary.json')
    if not os.path.isfile(summ):
        print(json.dumps({'pins': None, 'error': 'شغّل audit الأول — مفيش spell_summary.json'},
                         ensure_ascii=False))
        return 1
    with open(summ, encoding='utf-8') as f:
        sm = json.load(f)
    if 'fix_editable' not in sm and 'fix_total' not in sm:
        print(json.dumps({'pins': None, 'error': 'MISSING: spell_summary.json بلا fix_total/fix_editable '
                                                 '— مش هثبّت خط أساس على صفر مفبرك'}, ensure_ascii=False))
        return 1
    left = sm.get('fix_editable', sm.get('fix_total', 0) - sm.get('fix_exempt_packs', 0))
    left = left - sm.get('fix_in_titles', 0)
    if left:
        top = sorted(((v['fix'], k) for k, v in sm.get('by_file', {}).items()), reverse=True)[:5]
        print(json.dumps({'pins': None, 'fix_total': sm.get('fix_total'),
                          'fix_editable': sm.get('fix_editable'),
                          'fix_exempt_packs': sm.get('fix_exempt_packs'),
                          'error': 'مفيش تثبيت: %d خطأ باقي — صلّحهم الأول' % left,
                          'top_files': [f'{k}: {v}' for v, k in top]}, ensure_ascii=False))
        return 1
    files, _sk = tree_files(root)
    if not files:
        print(json.dumps({'pins': None, 'files': 0,
                          'error': 'مفيش ملفات على المسار %s — مفيش تثبيت' % root},
                         ensure_ascii=False))
        return 1
    pins = {'files': {}, 'packs': {}, 'schema': 'spell-pins/2'}
    for rel in files:
        pth = os.path.join(root, rel)
        with open(pth, 'rb') as f:
            pins['files'][rel] = hashlib.sha256(f.read()).hexdigest()
    for pp in CL.find_packs(root):
        with open(pp, 'rb') as f:
            pins['packs'][os.path.relpath(pp, root)] = hashlib.sha256(f.read()).hexdigest()
    out_p = os.path.abspath(os.path.join(root, 'tools', 'spell_pins.json'))
    if not out_p.startswith(os.path.abspath(root) + os.sep):
        print(json.dumps({'pins': None, 'error': 'المسار بره الشجرة: ' + out_p},
                         ensure_ascii=False))
        return 1
    if not write:
        print(json.dumps({'dry_run': True, 'would_write': out_p,
                          'files': len(pins['files']), 'packs': len(pins.get('packs', {}))},
                         ensure_ascii=False))
        return 0
    os.makedirs(os.path.dirname(out_p), exist_ok=True)
    if os.path.isfile(out_p):
        import shutil
        shutil.copy2(out_p, out_p + '.bak')
    with open(out_p, 'w', encoding='utf-8') as f:
        json.dump(pins, f, ensure_ascii=False, indent=1, sort_keys=True)
    print('wrote: ' + out_p)
    print(json.dumps({'pins': out_p, 'files': len(pins['files']),
                      'packs': len(pins.get('packs', {}))}, ensure_ascii=False))
    return 0


TYPO_RULES = ('R011', 'R012', 'R013')


def cmd_approve(root, out, table, hold=()):
    """يطبّق الصفوف الموافق عليها بس — بموضعها الدقيق من السجل، وبإثبات لكل صف."""
    if not os.path.isfile(table):
        print(json.dumps({'error': 'مفيش جدول: ' + table}, ensure_ascii=False))
        return 1
    with open(table, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        rows = [dict(zip(head, ln.rstrip('\n').split('\t'))) for ln in f if ln.strip()]
    todo = [r for r in rows if r.get('القرار') and r['القرار'] != 'اتركها']
    held = [r for r in todo if r['الكلمة'] in hold]
    todo = [r for r in todo if r['الكلمة'] not in hold]
    by_file = {}
    for r in todo:
        by_file.setdefault(r['الملف'], []).append(r)
    dst_root = os.path.join(out, 'fixed')
    os.makedirs(dst_root, exist_ok=True)
    applied, inside, missed = [], [], []
    for rel, items in sorted(by_file.items()):
        pth = os.path.join(root, rel)
        if not os.path.isfile(pth):
            missed += [{'file': rel, 'line': r['السطر'], 'why': 'الملف مش موجود'} for r in items]
            continue
        with open(pth, encoding='utf-8') as f:
            txt = f.read()
        out_txt, cursor = txt, 0
        for target, obj in assignments(txt):
            for path, body in sections_of(obj):
                enc = _enc(body)
                i = out_txt.find(enc, cursor)
                if i < 0:
                    continue
                cursor = i + len(enc)
                mine = [r for r in items
                        if r.get('المفتاح') == target and r.get('القسم') == path]
                if not mine:
                    continue
                new_body, touched = body, False
                spans = _spans(body)
                for r in sorted(mine, key=lambda x: -int(x.get('الموضع', 0))):
                    w, to = r['الكلمة'], r['القرار']
                    off = int(r.get('الموضع', 0))
                    if body[off:off + len(w)] != w:
                        j = body.find(w, max(0, off - 30))
                        if j < 0 or abs(j - off) > 40:
                            missed.append({'file': rel, 'line': r.get('السطر'),
                                           'word': w, 'why': 'الموضع مش مطابق'})
                            continue
                        off = j
                    kind = _kind(off, spans)
                    if kind in ('q', 't'):
                        inside.append({'file': rel, 'line': r.get('السطر'), 'word': w,
                                       'why': 'جوّه قوس آية/اقتباس — متوقّف'})
                        continue
                    ctx = body[max(0, off - 40):off + len(w) + 40].replace('\n', ' ')
                    new_body = new_body[:off] + to + new_body[off + len(w):]
                    applied.append({'file': rel, 'line': r.get('السطر'), 'from': w, 'to': to,
                                    'context': ctx, 'kind': kind or 'plain'})
                    touched = True
                if touched:
                    fenc = _enc(new_body)
                    out_txt = out_txt[:i] + fenc + out_txt[cursor:]
                    cursor = i + len(fenc)
        if out_txt != txt:
            dst = os.path.join(dst_root, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            with open(dst, 'w', encoding='utf-8') as f:
                f.write(out_txt)
    rep = {'approved_rows': len(todo) + len(held), 'to_apply': len(todo),
           'applied': len(applied),
           'held_words': [{'file': r['الملف'], 'line': r.get('السطر'), 'word': r['الكلمة'],
                           'to': r['القرار'], 'context': r.get('السياق')} for r in held],
           'held_inside_quotes': inside, 'missed': missed, 'audit': applied, 'dir': dst_root}
    with open(os.path.join(out, 'approve_report.json'), 'w', encoding='utf-8') as f:
        json.dump(rep, f, ensure_ascii=False, indent=1, sort_keys=True)
    print(json.dumps({'to_apply': len(todo), 'applied': len(applied),
                      'held_words': len(held), 'held_inside_quotes': len(inside),
                      'missed': len(missed)}, ensure_ascii=False))
    return 0


def cmd_refused(root, out):
    """قايمتين: قرارات بشرية (إملاء/همزات) وتنسيق (مسافات) — منفصلين عن قصد."""
    led = os.path.join(out, 'spell_ledger.jsonl')
    if not os.path.isfile(led):
        print(json.dumps({'error': 'شغّل audit الأول'}, ensure_ascii=False))
        return 1
    rows = [json.loads(l) for l in open(led, encoding='utf-8')]
    if not rows:
        print(json.dumps({'error': 'السجل فاضي — مفيش صف واحد اتفحص', 'rows': 0},
                         ensure_ascii=False))
        return 1
    WHY = {'R026': 'همزة/صيغة ملتبسة — نظر في السياق',
           'R020': 'كلمة ملزوقة — ترجيح بالقاموس', 'R021': 'حرف مكرر',
           'R022': 'تاء مربوطة/هاء — ترجيح', 'R023': 'ألف مقصورة/ياء — ترجيح',
           'R024': 'تنوين منصوب', 'R025': 'همزة قطع ساقطة',
           'R011': 'مسافة قبل ترقيم (تنسيق)', 'R012': 'مسافة بعد ترقيم (تنسيق)',
           'R013': 'مسافات متعددة (تنسيق)', 'R017': 'حروف لاتينية داخل كلمة',
           'R015r': 'حرف غير عربي'}
    human, typo = [], []
    for r in rows:
        if r['severity'] == 'fix' and r.get('in_title'):
            human.append((r, 'جوّه عنوان — لازم يطابق فهرس التطبيق قبل التصحيح'))
        elif r['severity'] == 'review':
            why = WHY.get(r['rule'], 'مراجعة')
            (typo if r['rule'] in TYPO_RULES else human).append((r, why))
    def _write(path, items, title):
        with open(path, 'w', encoding='utf-8') as f:
            f.write('الملف\tالمسار\tالسطر\tالنص\tالمقترح\tالقاعدة\tالسبب\n')
            for r, why in items:
                f.write('\t'.join([r['file'].split('/')[-1], r['dbkey'] + r['sec'],
                                   str(r['line']), r['original'][:80].replace('\t', ' '),
                                   r['proposed'][:80].replace('\t', ' '),
                                   r['rule'], why]) + '\n')
    ph = os.path.join(out, 'spell_refused.tsv')
    pt = os.path.join(out, 'spell_typography.tsv')
    _write(ph, human, 'قرارات بشرية')
    _write(pt, typo, 'تنسيق')
    print(json.dumps({'human_decisions': len(human), 'typography': len(typo),
                      'human_out': ph, 'typography_out': pt,
                      'human_by_reason': dict(sorted(Counter(w for _r, w in human).items()))},
                     ensure_ascii=False))
    return 0


CANARY_TEXT = [('قال فى الباب', 'R001'), ('هذة المسئلة', 'R001'), ('الى المسجد', 'R001'),
               ('علية السلام', 'R002'), ('رضى الله عنه', 'R002'), ('کتاب', 'R015'),
               ('محـــمد', 'R016')]


def scanner_works():
    for text, rule in CANARY_TEXT:
        f, r, _ = scan_line(text, {}, {'min_freq': 25})
        if rule not in {x[0] for x in f} | {x[0] for x in r}:
            return False, f'الماسح مش بيمسك العطل المحقون {rule} في «{text}»'
    return True, 'الماسح بيمسك كل الأعطال المحقونة'


def G84(root):
    """بوابة الفحص الإملائي: أي خطأ إملائي رجع بعد التصحيح = FAIL.

    المحتوى ثقيل (٣٣ ميجا على الشجرة + باكات)، فمش بنعيد الفحص كله كل بناء:
    بنثبّت بصمة كل ملف نصي وبصمة كل باك. الملف زي ما هو ⇒ يتخطى. اتغيّر ⇒ يتفحص هو بس،
    وأي خطأ إملائي فيه = FAIL. ملف جديد بلا تثبيت = FAIL (مش بيتخطى بصمت).
    """
    ok, why = scanner_works()
    if not ok:
        return False, why
    # التثبيت والقواميس من الشجرة اللي بتتقاس (ومعاها الشجرة المصنوعة في الـselftest)،
    # وإلا من مجلد الأدوات نفسه.
    tdir = os.path.join(root, 'tools')
    pins_path = os.path.join(tdir, 'spell_pins.json')
    if not os.path.isfile(pins_path):
        return False, ('شجرة بلا تثبيت: %s مش موجود — FAIL، ومش بيتقاس على تثبيت الأداة'
                       % pins_path)
    with open(pins_path, encoding='utf-8') as f:
        pins = json.load(f)
    freq = load_freq(os.path.join(tdir, 'spell_freq.json'))
    if not freq:
        freq = load_freq(os.path.join(HERE, 'spell_freq.json'))
    opts = {'min_freq': 25, 'vocalized': False}
    if not books_dir(root):
        return None, 'مفيش مجلد نصوص كتب على الشجرة (%s) — N/A مش PASS' % BOOKS_DIR
    files, _sk = tree_files(root)
    # الباكات: أي باك اتغيّر أو جديد بلا بصمة = FAIL (المحتوى جوّاه مش بيتفحص هنا)
    pinned_packs = pins.get('packs') or {}
    if not pinned_packs and CL.find_packs(root):
        return False, 'التثبيت مفيهوش بصمات باكات — أعد pin'
    for pp in CL.find_packs(root):
        relp = os.path.relpath(pp, root)
        with open(pp, 'rb') as f:
            h = hashlib.sha256(f.read()).hexdigest()
        if pinned_packs.get(relp) != h:
            return False, ('باك اتغيّر أو جديد بلا تثبيت: %s — أعد التدقيق وpin' % relp)
    bad, changed, unpinned = [], 0, []
    for rel in files:
        p = os.path.join(root, rel)
        with open(p, 'rb') as f:
            sha = hashlib.sha256(f.read()).hexdigest()
        want = pins.get('files', {}).get(rel)
        if want is None:
            unpinned.append(rel)
            continue
        if want == sha:
            continue
        changed += 1
        txt, why = read_unit(_SRC_CACHE.setdefault(root, CL.Source(root)), rel)
        if txt is None:
            bad.append(rel + ': غير مقروء')
            continue
        recs, st = _audit_unit(rel, txt, freq, opts)
        if st['fix']:
            first = next(r for r in recs if r['severity'] == 'fix')
            bad.append(f"{rel}: {st['fix']} خطأ — {first['original']}→{first['proposed']} (س{first['line']})")
    if unpinned:
        return False, f'{len(unpinned)} ملف نصي جديد بلا تثبيت إملائي: ' + '، '.join(unpinned[:3])
    if bad:
        return False, 'رجوع أخطاء إملائية: ' + ' · '.join(bad[:3])
    _ex = [s for s in _sk if str(s.get('why', '')).startswith('استثناء موثّق')]
    _exmsg = (' · %d ملف مستثنى بسببه (%s)' % (len(_ex), _ex[0]['why'][:40])) if _ex else ''
    return True, (f'{changed} ملف متغيّر مفصول · {len(pins.get("files", {}))} ملف مثبَّت · '
                  f'صفر خطأ إملائي{_exmsg}')


_SRC_CACHE = {}


def cmd_pairs(root):
    if not os.path.isfile(os.path.join(HERE, 'spell_pairs.json')):
        print(json.dumps({'error': 'مفيش spell_pairs.json جنب الأداة'}, ensure_ascii=False))
        return 1

    """مصدر واحد لقايمة الصيغ: tools/spell_pairs.json — بتقراه بوابة G85 وبوابة G84."""
    out = {'schema': 'spell-pairs/1',
           'fix': dict(sorted((w, r) for w, r in EXACT.items()
                              if w != r and w not in REVIEW_MAP)),
           'review': dict(sorted(REVIEW_MAP.items()))}
    p = os.path.join(root, 'tools', 'spell_pairs.json')
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, indent=1, sort_keys=True)
    print(json.dumps({'fix_pairs': len(out['fix']), 'review_pairs': len(out['review']), 'out': p},
                     ensure_ascii=False))
    return 0


def cmd_coverage(root, out):
    """تغطية مقيسة: كام ملف مشحون · كام اتقرا · كام مش مقروء (باسمه وسببه) · كام كلمة وخطأ."""
    src = CL.Source(root)
    files, skipped = tree_files(root)
    packs = pack_entries(src)
    units = files + packs
    if not units:
        print(json.dumps({'error': 'مفيش وحدات على المسار %s — مفيش قياس' % root,
                          'units_total': 0}, ensure_ascii=False))
        return 1
    freq = load_freq(os.path.join(root, 'tools', 'spell_freq.json')) or \
        load_freq(os.path.join(out, 'spell_freq.json'))
    opts = {'min_freq': 25, 'vocalized': False}
    index = load_index(root)
    read, unread, words, fixes, applied = [], [], 0, 0, 0
    for rel in units:
        txt, why = read_unit(src, rel)
        if txt is None:
            unread.append({'file': rel, 'why': why})
            continue
        read.append(rel)
        recs, st = _audit_unit(rel, txt, freq, opts, index)
        words += st['words']
        fixes += st['fix']
        applied += sum(1 for r in recs if r['severity'] == 'fix' and not r.get('in_title'))
    pins_path = os.path.join(root, 'tools', 'spell_pins.json')
    pinned = 0
    if os.path.isfile(pins_path):
        with open(pins_path, encoding='utf-8') as f:
            pinned = len(json.load(f).get('files', {}))
    cov = {'units_shipped': len(units), 'units_read': len(read), 'units_unreadable': len(unread),
           'unreadable': unread, 'words': words, 'fix_total': fixes, 'fix_applied': applied,
           'freq_words': len(freq), 'pinned_files': pinned, 'skipped': skipped,
           'schema': 'spell-coverage/1'}
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, 'spell_coverage.json'), 'w', encoding='utf-8') as f:
        json.dump(cov, f, ensure_ascii=False, indent=1, sort_keys=True)
    print(json.dumps({k: cov[k] for k in ('units_shipped', 'units_read', 'units_unreadable',
                                          'words', 'fix_total', 'fix_applied', 'freq_words',
                                          'pinned_files')}, ensure_ascii=False))
    if not freq:
        print('  ⚠ قاموس التكرار مش موجود (tools/spell_freq.json) — شغّل freq الأول: '
              'قواعد الترجيح بتشتغل بالقاموس، ومن غيره الفحص أضعف')
    for u in unread[:10]:
        print('  مش مقروء:', u['file'], '—', u['why'])
    return cov


def cmd_gate(root):
    ok, detail = G84(root)
    label = 'N/A' if ok is None else ('PASS' if ok else 'FAIL')
    print(f'{label} {detail}')
    # N/A = مفيش قياس، ومفيش قياس مش نجاح
    return 0 if ok is True else 1


# ---------------------------------------------------------------- تركيب البوابة

GATE_BLOCK = r'''# ================= G84: الفحص الإملائي لنصوص الكتب =================
# الشرط الحاكم: كل خطأ إملائي اتصلح ما يرجعش. النصوص ٣٣ ميجا على الشجرة + باكات، فمش
# بنعيد الفحص كله كل بناء: بصمة كل ملف وبصمة كل باك مثبتة في tools/spell_pins.json.
# الملف زي ما هو ⇒ PASS فوري. اتغيّر ⇒ يتفحص هو بس، وأي خطأ إملائي = FAIL. ملف جديد
# بلا تثبيت = FAIL (مش بيتخطى بصمت). الماسح نفسه بيتثبت بكاناري داخلي: ٧ أعطال محقونة
# لازم يمسكها، وإلا البوابة تفشل لأن الماسح هو اللي بايظ.
def G84(root):
    try:
        import spell_audit as _sa
    except BaseException as e:
        return False, "محرك الفحص الإملائي مش موجود: " + str(e)[:60]
    return _sa.G84(root)


GATES.append(("G84", "الفحص الإملائي لنصوص الكتب: أي خطأ اتصلح ما يرجعش", G84))
# كاناري G84: تثبيت ببصمة مش مطابقة + أصل فيه خطأ إملائي ⇒ البوابة لازم تفشل
CANARY["G84"] = ("__files__", [
    ("tools/spell_pins.json",
     '{"files": {"app/src/main/assets/vol/data/spell_canary.js": "' + "0" * 64 + '"}, "packs": {}, "schema": "spell-pins/2"}'),
    ("app/src/main/assets/vol/data/spell_canary.js",
     'window.DB=window.DB||{};DB.canary=[["باب","قال المؤلف فى هذا الباب: هذة المسئلة."]];'),
])
'''

REQ_LINE = '"G84": "الفحص الإملائي: محتاج كوربس + tools/spell_pins.json — الشجرة المصنوعة مالهاش",'


def install_gate(root, write=False):
    """يركّب بوابة G84 في tools/gates.py بلا patch سياقي: الشجرة بتتغيّر تحته.

    idempotent: لو G84 موجودة مفيش أي تغيير. ولو الناتج مش هيترجم، مش بيكتب حاجة.
    """
    gp = os.path.join(root, 'tools', 'gates.py')
    if not os.path.isfile(gp):
        return 1, 'مفيش tools/gates.py تحت ' + root
    src = open(gp, encoding='utf-8').read()
    if '("G84"' in src:
        return 0, 'G84 مركّبة بالفعل — مفيش تغيير'
    lines = src.split('\n')
    ri = next((i for i, ln in enumerate(lines)
               if ln.strip().startswith('REQUIRES_REAL_DATA')), None)
    if ri is None:
        return 1, 'مفيش REQUIRES_REAL_DATA في gates.py — G84 هتفضل UNMEASURED، وقفت'
    ind = lines[ri][:len(lines[ri]) - len(lines[ri].lstrip())]
    close = next((j for j in range(ri + 1, len(lines))
                  if lines[j].strip() == '}' and lines[j][:len(lines[j]) - len(lines[j].lstrip())] == ind), None)
    if close is None:
        return 1, 'مقدرتش ألاقي آخر قاموس REQUIRES_REAL_DATA'
    eind = ind + '    '
    if close - ri > 1 and lines[ri + 1].strip():
        e0 = lines[ri + 1]
        e0ind = e0[:len(e0) - len(e0.lstrip())]
        if len(e0ind) > len(ind):
            eind = e0ind
    lines.insert(close, eind + REQ_LINE.strip())
    mi = next((i for i, ln in enumerate(lines) if ln.startswith('if __name__')), None)
    if mi is None:
        return 1, 'مفيش if __name__ في gates.py'
    lines[mi:mi] = GATE_BLOCK.rstrip('\n').split('\n') + ['', '']
    new = '\n'.join(lines)
    try:
        compile(new, gp, 'exec')
    except SyntaxError as e:
        return 1, 'النتيجة مش هتترجم فمفيش كتابة: ' + str(e)[:120]
    gp_abs = os.path.abspath(gp)
    if not gp_abs.startswith(os.path.abspath(root) + os.sep):
        return 1, 'المسار بره الشجرة، مفيش كتابة: ' + gp_abs
    if not write:
        return 0, ('dry-run: هيكتب %d بايت في %s — استعمل --write'
                   % (len(new.encode('utf-8')), gp_abs))
    if os.path.isfile(gp):
        import shutil
        shutil.copy2(gp, gp + '.bak')
    with open(gp, 'w', encoding='utf-8') as f:
        f.write(new)
    print('wrote: ' + gp_abs)
    return 0, 'G84 اتركبت في ' + gp_abs + ' (احتياطي: ' + gp_abs + '.bak)'


def cmd_install(root, write=False):
    rc, msg = install_gate(root, write=write)
    print(('OK ' if rc == 0 else 'FAIL ') + msg)
    return rc


# ---------------------------------------------------------------- CLI

def main():
    ap = argparse.ArgumentParser(description='تدقيق إملائي حتمي لنصوص الكتب')
    ap.add_argument('cmd', choices=['freq', 'audit', 'report', 'patch', 'verify', 'pin',
                                    'gate', 'install', 'pairs', 'coverage', 'refused', 'approve', 'all'])
    ap.add_argument('root', nargs='?', default='.')
    ap.add_argument('--out', default='/tmp/spell')
    ap.add_argument('--freq', default=None)
    ap.add_argument('--jobs', type=int, default=1)
    ap.add_argument('--samples', type=int, default=20)
    ap.add_argument('--min-freq', type=int, default=25)
    ap.add_argument('--deadline', type=float, default=0)
    ap.add_argument('--table', default='')
    ap.add_argument('--hold', action='append', default=[])
    ap.add_argument('--apply', action='store_true',
                    help='all: يكتب النسخة المصححة ويعمل verify (افتراضيًا مفيش كتابة)')
    ap.add_argument('--write', action='store_true',
                    help='ينفّذ الكتابة فعلاً في pin/install (افتراضيًا dry-run)')
    a = ap.parse_args()
    if a.deadline:
        os.environ['SPELL_DEADLINE'] = str(a.deadline)
    os.makedirs(a.out, exist_ok=True)
    if a.cmd == 'gate':
        return cmd_gate(a.root)
    if a.cmd == 'install':
        return cmd_install(a.root, write=a.write)
    if a.cmd == 'pairs':
        return cmd_pairs(a.root)
    if a.cmd == 'coverage':
        return cmd_coverage(a.root, a.out)
    if a.cmd == 'refused':
        return cmd_refused(a.root, a.out)
    if a.cmd == 'approve':
        return cmd_approve(a.root, a.out, a.table, tuple(a.hold or ()))
    src = CL.Source(a.root)
    rc = 0
    if a.cmd in ('freq', 'all'):
        cmd_freq(src, a.out)
    if a.cmd in ('audit', 'all'):
        _sm = cmd_audit(src, a.out, a.freq, a.min_freq)
        if _sm.get('incomplete'):
            rc = 2
    if a.cmd in ('report', 'all'):
        rc = cmd_report(src, a.out, a.samples) or rc
    if a.cmd == 'patch' or (a.cmd == 'all' and a.apply):
        rc = cmd_patch(src, a.out) or rc
    if a.cmd == 'verify' or (a.cmd == 'all' and a.apply):
        rc = cmd_verify(src, a.out) or rc
    if a.cmd == 'pin':
        return cmd_pin(a.root, a.out, write=a.write)
    return rc


if __name__ == '__main__':
    sys.exit(main())
