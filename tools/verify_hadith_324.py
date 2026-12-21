#!/usr/bin/env python3
"""تحقّق حرفي لذكرين: «لا إله إلا الله العظيم الحليم…» (٣٢٥) و«سبحان الله وبحمده…» (٢٩٢).

الأول: في باب «الرقية الشرعية من السنة» = لفظ البخاري ٦٣٤٦ ومسلم ٢٧٣٠.

الاستخدام من جذر الشجرة:  python3 tools/verify_hadith_324.py
المقارنة مُطبَّعة (بلا تشكيل ولا علامات ترقيم) عشان اختلاف الرسم ما يخفّيش فرقًا في اللفظ،
وبيطبع أول كلمة مختلفة لو فيه فرق. rc=0 = مطابق، rc=1 = مش مطابق.

المرجع: صحيح البخاري ٦٣٤٦ · صحيح مسلم ٢٧٣٠ — «لَا إِلَهَ إِلَّا اللَّهُ الْعَظِيمُ الْحَلِيمُ، لَا إِلَهَ إِلَّا اللَّهُ
رَبُّ الْعَرْشِ الْعَظِيمِ، لَا إِلَهَ إِلَّا اللَّهُ رَبُّ السَّمَاوَاتِ وَرَبُّ الْأَرْضِ وَرَبُّ الْعَرْشِ الْكَرِيمِ».
"""
import json, re, sys

CANON = 'لا إله إلا الله العظيم الحليم لا إله إلا الله رب العرش العظيم لا إله إلا الله رب السماوات ورب الأرض ورب العرش الكريم'
PREFIX = 'لا إله إلا الله العظيم الحليم'
CHAPTER = 132          # «الرقية الشرعية من السنة النبوية»
JP = 'app/src/main/assets/adhkar_hisn61.json'
JS = 'app/src/main/assets/vol/data/hisn106.js'
D = re.compile(r'[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]')


def norm(s):
    s = D.sub('', s)
    for a, b in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ى', 'ي'), ('ة', 'ه'),
                 ('ؤ', 'و'), ('ئ', 'ي'), ('ٱ', 'ا')):
        s = s.replace(a, b)
    s = re.sub(r'[^\u0621-\u064a ]', ' ', s)
    return re.sub(r'\s+', ' ', s).strip()


def load_js(path):
    raw = open(path, encoding='utf-8').read()
    pre = 'window.HISN106='
    k = raw.index(pre) + len(pre)
    body = raw[k:].rstrip()
    if body.endswith(';'):
        body = body[:-1]
    return json.loads(body)


def check(label, texts):
    want, pre = norm(CANON), norm(PREFIX)
    hits = [t for t in texts if norm(t).startswith(pre)]
    if len(hits) != 1:
        print('%s: FAIL — عدد المطابقات في الباب %d (المتوقع ١)' % (label, len(hits)))
        return False
    got = norm(hits[0])
    if got == want:
        print('%s: PASS — مطابق حرفيًا (%d كلمة)' % (label, len(want.split())))
        return True
    g, w = got.split(), want.split()
    print('%s: FAIL' % label)
    print('   عندنا : %s' % ' '.join(g))
    print('   الصح  : %s' % ' '.join(w))
    for i in range(max(len(g), len(w))):
        a = g[i] if i < len(g) else '∅'
        b = w[i] if i < len(w) else '∅'
        if a != b:
            print('   أول فرق عند الكلمة %d: «%s» ≠ «%s»' % (i + 1, a, b))
            break
    return False


def check292(label, texts):
    """«حطت خطاياه وإن كانت مثل زبد البحر» — البخاري ٦٤٠٥ · مسلم ٢٦٩١."""
    want = norm('حطت خطاياه وإن كانت مثل زبد البحر')
    bad = norm('حطت خطاياه ولو كانت')
    hits = [t for t in texts if want in norm(t)]
    wrong = [t for t in texts if bad in norm(t)]
    if len(hits) == 1 and not wrong:
        print('%s (٢٩٢): PASS — «وإن كانت» موجودة و«ولو كانت» مش موجودة' % label)
        return True
    print('%s (٢٩٢): FAIL — مطابقات %d · بقايا «ولو كانت» %d' % (label, len(hits), len(wrong)))
    return False


ok = True
d = json.load(open(JP, encoding='utf-8'))
ok &= check('adhkar_hisn61.json', [x['text'] for x in d if x['chapter_index'] == CHAPTER])
jd = load_js(JS)
ok &= check('hisn106.js', [it['text'] for it in jd['chapters'][CHAPTER]['items']])
ok &= check292('adhkar_hisn61.json', [x['text'] for x in d if x['chapter_index'] == 128])
ok &= check292('hisn106.js', [it['text'] for it in jd['chapters'][128]['items']])
print('VERIFY_HADITH', 'PASS' if ok else 'FAIL')
sys.exit(0 if ok else 1)
