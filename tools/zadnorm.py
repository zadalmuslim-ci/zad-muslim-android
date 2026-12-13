#!/usr/bin/env python3
# © زاد المسلم · 2026
# التطبيع الواحد في بايثون — نسخة مطابقة لـ core/src/main/kotlin/zadcore/SearchNorm.kt
#
# ليه: أدوات القياس في tools/ كان كل واحد فيها norm خاصة بيه. أداة بتطبّع بتعريف مختلف بتقيس حاجة
# تانية غير اللي التطبيق بيعملها. المقاس 2026-12-13: تطبيع القرآن بشكل واحد من غير الشكلين ساب
# ١٥١٧ من ١٤٦٣٧ كلمة (١٠٫٤٪) مش بتتلاقى.
# قاعدة: أي أداة في tools/ بتلمس نص عربي تستورد من هنا. مفيش norm تانية (بوابة G620).
#   from zadnorm import norm, forms, hit, terms
#   python3 tools/zadnorm.py --selftest
import re
import sys
import unicodedata

HON = {'\uFD40':'رحمه الله','\uFD41':'رضي الله عنه','\uFD42':'رضي الله عنها','\uFD43':'رضي الله عنهم',
       '\uFD44':'رضي الله عنهما','\uFD47':'عليه السلام','\uFD4A':'عليه الصلاة والسلام',
       '\uFD4E':'تبارك وتعالى','\uFDFF':'عز وجل'}
TBL = {}
for c in "أإآٱٲٳٵ": TBL[c] = "ا"
for c in "ىيئٶٷ۶": TBL[c] = "ي"
for c in "ؤۈۆۉۋ": TBL[c] = "و"
for c in "ةهہۃۂۅ": TBL[c] = "ه"
for c in "کڪڬڭگڮ": TBL[c] = "ك"
TBL['پ']='ب'; TBL['چ']='ج'; TBL['ٹ']='ت'; TBL['ڈ']='د'; TBL['ڑ']='ر'; TBL['ں']='ن'
for c in "ڤڥڦ": TBL[c]="ف"
TBL['ڧ']='ق'; TBL['ڨ']='ق'
for c in "ﻻﻼﻷﻸﻹﻺﻵﻶ": TBL[c]="لا"
for i2, c in enumerate("٠١٢٣٤٥٦٧٨٩"): TBL[c]=str(i2)
for i2, c in enumerate("۰۱۲۳۴۵۶۷۸۹"): TBL[c]=str(i2)

def is_invisible(c):
    t = ord(c)
    return (t in (0x200B,0x200C,0x200D,0x200E,0x200F,0x061C,0x034F,0x180E,0x00AD,0xFEFF,0x0000,0x000B,0x000C)
            or 0x2060 <= t <= 0x2064 or 0x202A <= t <= 0x202E or 0x2066 <= t <= 0x2069
            or 0xFE00 <= t <= 0xFE0F or 0x0001 <= t <= 0x0008 or 0x000E <= t <= 0x001F or 0x007F <= t <= 0x009F)

def is_diacritic(c):
    t = ord(c)
    return (0x0610 <= t <= 0x061A or 0x064B <= t <= 0x065F or t == 0x0670 or 0x06D6 <= t <= 0x06ED
            or t == 0x0640 or 0x08D3 <= t <= 0x08FF or t in (0x0653,0x0654,0x0655))

ALAH_HA = re.compile(r'(^| )الاه(?= |$)')
FADAR = re.compile(r'فادارءتم|فادرءتم|فادراتم|فادرتم')

def norm(inp):
    if not inp: return ''
    nfkc = unicodedata.normalize('NFKC', inp)
    sb = []
    for c in nfkc:
        if is_invisible(c): continue
        h = HON.get(c)
        if h is not None: sb.append(' '+h+' '); continue
        if ord(c) == 0x0670: sb.append('ا'); continue
        if is_diacritic(c): continue
        m = TBL.get(c)
        if m is not None: sb.append(m); continue
        sb.append(c)
    out = []
    pending = False
    # HON بتحوّل رمز واحد لأكتر من حرف، فبنلف على الحروف بعد الضم — زي StringBuilder في الكوتلن.
    for c in ''.join(sb):
        t = ord(c)
        if 0x0621 <= t <= 0x064A or 0x30 <= t <= 0x39 or 0x61 <= t <= 0x7A:
            k = c
        elif 0x41 <= t <= 0x5A:
            k = c.lower()
        else:
            k = ' '
        if k == ' ':
            pending = True; continue
        if pending and out: out.append(' ')
        pending = False
        out.append(k)
    r = ''.join(out)
    r = ALAH_HA.sub(r'\1اله', r)
    r = FADAR.sub('فاداراتم', r)
    return r

def dagger_forms(raw):
    # الشكل التاني للكلمة اللي فيها ألف خنجرية (U+0670): بلا الألف اللي الرسم العثماني مش بيكتبها.
    if not raw or '\u0670' not in raw:
        return []
    a = norm(raw)
    b = norm(raw.replace('\u0670', ''))
    return [] if a == b else [b]


def ya_split(s):
    # وصل «يا» النداء: الرسم العثماني بيكتبها ملزوقة (يَٰٓأَبَتِ = «يا أبت») والمستخدم بيكتبها مفصولة.
    if 'ي' not in s:
        return s
    out = []
    for tok in s.split(' '):
        if len(tok) >= 4 and tok.startswith('يا'):
            out.append('يا')
            out.append(tok[2:])
        else:
            out.append(tok)
    return ' '.join(x for x in out if x)


def forms(raw):
    # كل الأشكال اللي البحث لازم يقارن بيها نص واحد — زي SearchNorm.forms في الكوتلن.
    st = []
    a = norm(raw)
    if a:
        st.append(a)
    for d in dagger_forms(raw):
        if d and d not in st:
            st.append(d)
    for f in list(st):
        y = ya_split(f)
        if y not in st:
            st.append(y)
    return st


def hit(text, query_norm):
    # هل النص فيه الاستعلام المطبَّع بأي شكل من أشكاله.
    if not query_norm:
        return False
    return any(query_norm in f for f in forms(text))


def terms(query):
    return [t for t in norm(query).split(' ') if t]


SELFTEST = [
    ("norm(أحمد)==norm(احمد)", lambda: norm("أحمد") == norm("احمد")),
    ("norm(مصطفى)==norm(مصطفي)", lambda: norm("مصطفى") == norm("مصطفي")),
    ("norm(صلاة)==norm(صلاه)", lambda: norm("صلاة") == norm("صلاه")),
    ("norm(كِتَاب)==كتاب", lambda: norm("كِتَاب") == "كتاب"),
    ("norm(كـــتاب)==كتاب", lambda: norm("كـــتاب") == "كتاب"),
    ("norm(U+FDFA)==norm(صلى الله عليه وسلم)", lambda: norm("\uFDFA") == norm("صلى الله عليه وسلم")),
    ("norm(١   ٢)=='1 2'", lambda: norm("١   ٢") == "1 2"),
    ("norm(بيت)!=norm(بنت)", lambda: norm("بيت") != norm("بنت")),
    ("terms(الصلاة في المسجد)==[الصلاه,في,المسجد]",
     lambda: terms("الصلاة في المسجد") == ["الصلاه", "في", "المسجد"]),
]


def selftest():
    ok = 0
    for name, fn in SELFTEST:
        good = bool(fn())
        ok += good
        print(("PASS " if good else "FAIL ") + name)
    print("zadnorm selftest %d/%d" % (ok, len(SELFTEST)))
    return 0 if ok == len(SELFTEST) else 1


if __name__ == "__main__":
    sys.exit(selftest() if "--selftest" in sys.argv else 0)
