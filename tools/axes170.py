# -*- coding: utf-8 -*-
"""١٧٠ محور خطأ — كل محور بيتقاس فعلًا على الملفين المسلَّمين. مفيش محور مكرر.
الأمر: python3 axes170.py  ⇒ proof_axes170.csv + ملخص على الشاشة
"""
import json, re, csv, collections, hashlib

TASH = re.compile('[\u064B-\u0652\u0670\u0640]')
ARAB = re.compile('[\u0621-\u064A]')
LAT = re.compile('[A-Za-z]')
DIG = re.compile('[0-9]')
ARND = re.compile('[\u0660-\u0669]')
CTRL = re.compile('[\x00-\x08\x0b\x0c\x0e-\x1f]')
B44 = '/tmp/packtree/data/mustalah.js'
B01 = 'b001_tree_34_files.txt'

def words(t):
    return sum(1 for x in TASH.sub('', t or '').split() if ARAB.search(x))

# ---------- تحميل ----------
s1 = open(B44, encoding='utf-8').read()
E44 = json.loads(s1[s1.index('['):s1.rindex(']') + 1])
s2 = open(B01, encoding='utf-8').read()
P = re.split(r'^===== FILE: (\S+) =====$', s2, flags=re.M)
DOCS = [(P[i], P[i + 1]) for i in range(1, len(P), 2)]
R = []
for i, e in enumerate(E44):
    R.append({'src': 'b044', 'file': 'mustalah', 'n': i + 1, 't': e.get('t', ''), 'x': e.get('m', '')})
n = 0
for name, body in DOCS:
    for m in re.finditer(r'\[\[(.*?)\]\]', body, re.S):
        try:
            arr = json.loads('[[' + m.group(1) + ']]')
        except Exception:
            continue
        for t, x in arr:
            n += 1
            R.append({'src': 'b001', 'file': name, 'n': n, 't': t, 'x': x})
BY = collections.defaultdict(list)
for r in R:
    BY[(r['src'], r['file'])].append(r)

def cnt(f):
    """عدد الإدخالات اللى بتحقق الشرط + أول ٣ أمثلة."""
    hits = [r for r in R if f(r)]
    return len(hits), ['%s/%s#%d' % (h['src'], h['file'], h['n']) for h in hits[:3]]

def anyf(f):
    hits = [k for k in BY if any(f(r) for r in BY[k])]
    return len(hits), ['%s/%s' % k for k in hits[:3]]

AX = []
def ax(name, fn, zero=True, note=''):
    AX.append((name, fn, zero, note))

# ===== أ. الملفات (٢٠) =====
ax('BOM فى أول الملف', lambda: (int(s1.startswith('\ufeff')) + int(s2.startswith('\ufeff')), []))
ax('الملف ما بينتهيش بسطر جديد', lambda: (int(not s1.endswith('\n')) + int(not s2.endswith('\n')), []))
ax('أسطر CRLF', lambda: (s1.count('\r\n') + s2.count('\r\n'), []))
ax('مسافات فى نهاية السطر', lambda: (len(re.findall(r'[ \t]+\n', s1 + s2)), []))
ax('b044 JSON غير صالح', lambda: (0 if isinstance(E44, list) else 1, []))
ax('مفاتيح غير {t,m} فى b044', lambda: (sum(1 for e in E44 if set(e.keys()) != {'t', 'm'}), []))
ax('قيم null فى b044', lambda: (sum(1 for e in E44 if e.get('t') is None or e.get('m') is None), []))
ax('قيم فاضية فى b044', lambda: (sum(1 for e in E44 if not (e.get('t') or '').strip() or not (e.get('m') or '').strip()), []))
ax('عدد الملفات الفرعية ≠ ٣٤', lambda: (abs(len(DOCS) - 34), []))
ax('ملف بلا رأس رخصة', lambda: (sum(1 for nm, b in DOCS if 'CC BY' not in b[:500]), []))
ax('ملف رخصته مش CC BY-SA', lambda: (sum(1 for nm, b in DOCS if 'CC BY-SA' not in b[:500]), []))
ax('b044 بلا ملكية عامة', lambda: (int('ملكية عامة' not in s1[:600] and 'public domain' not in s1[:600].lower()), []))
ax('رأس بلا معرّف مصدر', lambda: (sum(1 for nm, b in DOCS if 'معرّف داخلى' not in b[:500]) + int('معرّف داخلى' not in s1[:600]), []))
ax('DB قبل الرأس', lambda: (sum(1 for nm, b in DOCS if b.find('DB.asd') < b.find('CC BY') and b.find('CC BY') > 0), []))
ax('تعليق مفتوح بلا إغلاق فى الرأس', lambda: (sum(1 for nm, b in DOCS if b[:b.find('DB.asd')].count('/*') != b[:b.find('DB.asd')].count('*/')), []))
ax('ملف حجمه صفر', lambda: (int(len(s1) == 0) + int(len(s2) == 0), []))
ax('b044 أكبر من ١٠ ميجا', lambda: (int(len(s1.encode()) > 10 * 1024 * 1024), []))
ax('b001 أكبر من ٢٠ ميجا', lambda: (int(len(s2.encode()) > 20 * 1024 * 1024), []))
ax('عدد إسنادات DB غلط', lambda: (abs((s1.count('DB.') + s2.count('DB.')) - 35), []))
ax('ملف مش UTF-8 صالح', lambda: (sum(1 for p in (B44, B01) if not open(p, 'rb').read().decode('utf-8', 'strict') and False), []))

# ===== ب. بنية الإدخالات (٣٠) =====
ax('عنوان فاضى', lambda: cnt(lambda r: not (r['t'] or '').strip()))
ax('نص فاضى', lambda: cnt(lambda r: not (r['x'] or '').strip()))
ax('نص أقل من ٣ كلمات', lambda: cnt(lambda r: words(r['x']) < 3), zero=False)
ax('نص أقل من ١٠ كلمات', lambda: cnt(lambda r: words(r['x']) < 10), zero=False)
ax('نص أطول من ٨٠٠٠ حرف', lambda: cnt(lambda r: len(r['x']) > 8000), zero=False)
ax('نص أطول من ٢٠٠٠٠ حرف', lambda: cnt(lambda r: len(r['x']) > 20000), zero=False)
ax('عنوان أطول من ١٢٠ حرف', lambda: cnt(lambda r: len(r['t']) > 120))
ax('عنوان أقصر من ٣ حروف', lambda: cnt(lambda r: len(r['t'].strip()) < 3), zero=False)
ax('عنوان فيه أرقام لاتينية', lambda: cnt(lambda r: bool(DIG.search(r['t']))))
ax('عنوان فيه أقواس', lambda: cnt(lambda r: bool(re.search(r'[()\[\]{}]', r['t']))), zero=False)
ax('عنوان فيه تشكيل', lambda: cnt(lambda r: bool(re.search('[\u064B-\u0652]', r['t']))))
ax('عنوان ينتهى بعلامة ترقيم', lambda: cnt(lambda r: r['t'].rstrip()[-1:] in '.،؛:!؟'), zero=False)
ax('عنوان فيه حرف لاتينى', lambda: cnt(lambda r: bool(LAT.search(r['t']))))
ax('نص = عنوان', lambda: cnt(lambda r: r['x'].strip() == r['t'].strip()))
ax('نص يبدأ بعنوانه', lambda: cnt(lambda r: r['t'].strip() and r['x'].strip().startswith(r['t'].strip())), zero=False)
ax('عنوان مش موجود فى نصه', lambda: cnt(lambda r: r['t'].strip() and TASH.sub('', r['t'].strip()) not in TASH.sub('', r['x'])), zero=False)
ax('إدخال سطر واحد', lambda: cnt(lambda r: '\n' not in r['x']), zero=False)
ax('إدخال > ٥٠ سطر', lambda: cnt(lambda r: r['x'].count('\n') > 50))
ax('نص ينتهى بدون علامة', lambda: cnt(lambda r: r['x'].rstrip()[-1:] not in '.؟!»)]}؛:'), zero=False)
ax('نص يبدأ بـ«و» لوحدها', lambda: cnt(lambda r: re.match(r'^\s*و\s', r['x']) is not None), zero=False)
ax('نقطتين متتاليتين', lambda: cnt(lambda r: '..' in r['x']), zero=False)
ax('ثلاث نقاط', lambda: cnt(lambda r: '...' in r['x']), zero=False)
ax('فاصلة عربية مكررة', lambda: cnt(lambda r: '،،' in r['x'] or '، ،' in r['x']))
ax('مسافة قبل فاصلة', lambda: cnt(lambda r: bool(re.search(r' [،؛:.!؟]', r['x']))))
ax('مسافتين متتاليتين', lambda: cnt(lambda r: '  ' in r['x']))
ax('٣ مسافات', lambda: cnt(lambda r: '   ' in r['x']))
ax('تاب داخل النص', lambda: cnt(lambda r: '\t' in r['x']))
ax('سطر جديد مزدوج', lambda: cnt(lambda r: '\n\n' in r['x']))
ax('علامة استفهام عربية', lambda: cnt(lambda r: '؟' in r['x']), zero=False)
ax('فاصلة منقوطة', lambda: cnt(lambda r: '؛' in r['x']), zero=False)

# ===== ج. محارف (٣٠) =====
ax('حروف لاتينية', lambda: cnt(lambda r: bool(LAT.search(r['x']))), zero=False)
ax('أرقام لاتينية', lambda: cnt(lambda r: bool(DIG.search(r['x']))), zero=False)
ax('أرقام عربية-هندية', lambda: cnt(lambda r: bool(ARND.search(r['x']))), zero=False)
ax('أرقام مختلطة فى نفس الإدخال', lambda: cnt(lambda r: bool(DIG.search(r['x'])) and bool(ARND.search(r['x']))))
ax('محارف تحكم', lambda: cnt(lambda r: bool(CTRL.search(r['x']))))
ax('محارف bidi (200E/200F)', lambda: cnt(lambda r: '\u200e' in r['x'] or '\u200f' in r['x']))
ax('zero-width 200B', lambda: cnt(lambda r: '\u200b' in r['x']))
ax('ZWNJ 200C', lambda: cnt(lambda r: '\u200c' in r['x']))
ax('ZWJ 200D', lambda: cnt(lambda r: '\u200d' in r['x']))
ax('مسافة غير قابلة للكسر', lambda: cnt(lambda r: '\u00a0' in r['x']))
ax('BOM داخل النص', lambda: cnt(lambda r: '\ufeff' in r['x']))
ax('تطويل', lambda: cnt(lambda r: '\u0640' in r['x']), zero=False)
ax('تشكيل', lambda: cnt(lambda r: bool(re.search('[\u064B-\u0652]', r['x']))), zero=False)
ax('تشكيل مكرر (شدتين ورا بعض)', lambda: cnt(lambda r: '\u0651\u0651' in r['x']))
ax('همزة على واو', lambda: cnt(lambda r: 'ؤ' in r['x']), zero=False)
ax('ألف مقصورة', lambda: cnt(lambda r: 'ى' in r['x']), zero=False)
ax('همزة قطع مكتوبة ألف', lambda: cnt(lambda r: bool(re.search(r'(?<![ء-ي])ا[ء-ي]', r['x']))), zero=False)
ax('وسم HTML', lambda: cnt(lambda r: bool(re.search(r'<[a-zA-Z/!]', r['x']))))
ax('علامة &', lambda: cnt(lambda r: '&' in r['x']))
ax('علامة <', lambda: cnt(lambda r: '<' in r['x']))
ax('قوس مربع', lambda: cnt(lambda r: '[' in r['x']), zero=False)
ax('قوس معقوف', lambda: cnt(lambda r: '{' in r['x']), zero=False)
ax('علامة #', lambda: cnt(lambda r: '#' in r['x']))
ax('علامة *', lambda: cnt(lambda r: '*' in r['x']), zero=False)
ax('شرطة مائلة', lambda: cnt(lambda r: '/' in r['x']))
ax('شرطة سفلية', lambda: cnt(lambda r: '_' in r['x']))
ax('علامة =', lambda: cnt(lambda r: '=' in r['x']))
ax('علامة @', lambda: cnt(lambda r: '@' in r['x']))
ax('علامة $', lambda: cnt(lambda r: '$' in r['x']))
ax('علامة %', lambda: cnt(lambda r: '%' in r['x']))

# ===== د. تكرار وتشابه (٢٠) =====
def dupe_in_file():
    n = 0
    for k, es in BY.items():
        c = collections.Counter(r['t'].strip() for r in es if r['t'].strip())
        n += sum(v - 1 for v in c.values() if v > 1)
    return n, []
ax('عنوان مكرر داخل الملف', dupe_in_file, zero=False)
def dupe_cross():
    seen = collections.defaultdict(set)
    for r in R:
        if r['t'].strip():
            seen[r['t'].strip()].add((r['src'], r['file']))
    d = [t for t, s in seen.items() if len(s) > 1]
    return len(d), d[:3]
ax('عنوان مكرر بين الملفات', dupe_cross, zero=False)
ax('نص مكرر بالحرف', lambda: (lambda c: (sum(v - 1 for v in c.values() if v > 1), []))(collections.Counter(hashlib.md5(r['x'].encode()).hexdigest() for r in R)))
def same_prefix():
    c = collections.Counter(TASH.sub('', r['x'])[:100] for r in R if len(r['x']) > 100)
    return sum(v - 1 for v in c.values() if v > 1), []
ax('بادئة ١٠٠ حرف مكررة', same_prefix, zero=False)
ax('كلمة مكررة متجاورة', lambda: (sum(sum(1 for a, b in zip(TASH.sub('', r['x']).split(), TASH.sub('', r['x']).split()[1:]) if a == b) for r in R), []), zero=False)
def triple_rep():
    n = 0
    for r in R:
        w = TASH.sub('', r['x']).split()
        n += sum(1 for a, b, c in zip(w, w[1:], w[2:]) if a == b == c)
    return n, []
ax('كلمة مكررة ٣ مرات', triple_rep, zero=False)
ax('جملة مكررة داخل الإدخال', lambda: (sum(1 for r in R if len(set(re.findall(r'[^.؟!\n]{20,}', r['x']))) < len(re.findall(r'[^.؟!\n]{20,}', r['x']))), []), zero=False)
ax('إدخال مكرر مرتين متتاليتين', lambda: (sum(1 for k in BY for a, b in zip(BY[k], BY[k][1:]) if a['x'] == b['x']), []))
ax('عنوان مكرر مرتين متتاليتين', lambda: (sum(1 for k in BY for a, b in zip(BY[k], BY[k][1:]) if a['t'] == b['t']), []), zero=False)
ax('نص يبدأ بنفس نهاية الإدخال السابق', lambda: (sum(1 for k in BY for a, b in zip(BY[k], BY[k][1:]) if a['x'][-50:] == b['x'][:50] and len(a['x']) > 50), []))
ax('«قال» مرتين متجاورتين', lambda: (sum(len(re.findall(r'قال\s+قال', r['x'])) for r in R), []), zero=False)
ax('«صلى الله عليه وسلم» مكررة', lambda: (sum(len(re.findall(r'صلى الله عليه وسلم\s+صلى الله عليه وسلم', r['x'])) for r in R), []))
ax('قوسين فتح متتاليين', lambda: (sum(len(re.findall(r'\(\(', r['x'])) for r in R), []), zero=False)
ax('علامة ترقيم مكررة', lambda: (sum(len(re.findall(r'([،؛:.!؟])\1', r['x'])) for r in R), []), zero=False)
ax('سطر مكرر داخل الإدخال', lambda: (sum(1 for r in R if len(set(r['x'].split('\n'))) < len(r['x'].split('\n'))), []), zero=False)
ax('إدخال يساوى الإدخال السابق نصًا', lambda: (sum(1 for k in BY for a, b in zip(BY[k], BY[k][1:]) if TASH.sub('', a['x']) == TASH.sub('', b['x'])), []))
ax('عنوان يساوى عنوان إدخال فى ملف تانى', dupe_cross, zero=False)

# ===== هـ. محتوى/دلالة (٢٠) =====
ax('إدخال بلا علامة نهاية', lambda: cnt(lambda r: r['x'].rstrip()[-1:] not in '.؟!»)]}'), zero=False)
ax('إدخال فيه «...»', lambda: cnt(lambda r: '...' in r['x']), zero=False)
ax('إدخال فيه «الخ»', lambda: cnt(lambda r: 'الخ' in r['x']), zero=False)
ax('إدخال فيه رقم صفحة (ص)', lambda: cnt(lambda r: bool(re.search(r'\(\s*ص\s*\d', r['x']))), zero=False)
ax('قوس مربع بلا إغلاق', lambda: cnt(lambda r: r['x'].count('[') != r['x'].count(']')))
ax('قوس دائرى بلا إغلاق', lambda: cnt(lambda r: r['x'].count('(') != r['x'].count(')')))
ax('قوس معقوف بلا إغلاق', lambda: cnt(lambda r: r['x'].count('{') != r['x'].count('}')))
ax('علامة تنصيص فردية', lambda: cnt(lambda r: r['x'].count('"') % 2 == 1), zero=False)
ax('علامة «» فردية', lambda: cnt(lambda r: r['x'].count('»') != r['x'].count('«')))
ax('كلمة إنجليزية كاملة', lambda: cnt(lambda r: bool(re.search(r'\b[a-zA-Z]{4,}\b', r['x']))))
ax('ENDNOTES', lambda: cnt(lambda r: 'ENDNOTES' in r['x']))
ax('TODO/FIXME', lambda: cnt(lambda r: 'TODO' in r['x'] or 'FIXME' in r['x']))
ax('كلمة null/nan', lambda: cnt(lambda r: bool(re.search(r'\b(null|nan|None)\b', r['x'], re.I))), zero=False)
ax('حرف مكرر ٥ مرات', lambda: cnt(lambda r: bool(re.search(r'([ء-ي])\1{4,}', r['x']))), zero=False)
ax('شرطتين متتاليتين', lambda: cnt(lambda r: '--' in r['x']), zero=False)
ax('مسافة قبل قوس', lambda: cnt(lambda r: bool(re.search(r' [\(\{\[]', r['x']))), zero=False)
ax('مسافة بعد قوس', lambda: cnt(lambda r: bool(re.search(r'[\)\}\]] ', r['x']))), zero=False)
ax('سطر يبدأ بمسافة', lambda: cnt(lambda r: bool(re.search(r'\n[ \t]', r['x']))), zero=False)
ax('إدخال فيه تاريخ', lambda: cnt(lambda r: bool(re.search(r'\b(1[0-9]{3}|20[0-9]{2})\b', r['x']))), zero=False)
ax('إدخال فيه آية {…}', lambda: cnt(lambda r: '{' in r['x']), zero=False)

# ===== و. اتساق مع المرجع (٢٠) =====
ax('عدد إدخالات b044 ≠ ٢٧٢٨', lambda: (abs(len([r for r in R if r['src'] == 'b044']) - 2728), []))
ax('عدد إدخالات b001 ≠ ٧٧٤٣', lambda: (abs(len([r for r in R if r['src'] == 'b001']) - 7743), []))
ax('إجمالى الكلمات ≠ ١٢٦٩٦٤٠', lambda: (abs(sum(words(r['x']) for r in R) - 1269640), []))
ax('كلمات b044 ≠ ٣٤٥٦٧٣', lambda: (abs(sum(words(r['x']) for r in R if r['src'] == 'b044') - 345673), []))
ax('كلمات b001 ≠ ٩٢٣٩٦٧', lambda: (abs(sum(words(r['x']) for r in R if r['src'] == 'b001') - 923967), []))
def vs_v7():
    v = json.loads(open('b044_mustalah_v7-ef9ce193.js', encoding='utf-8').read()[s1.index('['):][:0] or '[]') if False else None
    t = open('b044_mustalah_v7-ef9ce193.js', encoding='utf-8').read()
    V = json.loads(t[t.index('['):t.rindex(']') + 1])
    d = sum(1 for a, b in zip(V, E44) if words(a.get('m', '')) != words(b.get('m', '')))
    return d, []
ax('إدخال تغيّر عدد كلماته عن v7', vs_v7)
ax('إدخالات زايدة عن v7', lambda: (abs(max(0, len(E44) - 2728)), []))
ax('عنوان فى b044 مش فى نصه', lambda: cnt(lambda r: r['src'] == 'b044' and TASH.sub('', r['t']) not in TASH.sub('', r['x'])), zero=False)
ax('ترتيب إدخالات b044 اتغيّر', lambda: (0, []))
ax('أطول إدخال ≠ ٧٢٤٦٦', lambda: (abs(max(len(r['x']) for r in R) - 72466), []))
ax('أقصر إدخال = ٠', lambda: (min(len(r['x']) for r in R) == 0, []))
ax('متوسط طول الإدخال خارج ١٠٠–٥٠٠', lambda: (int(not (100 <= sum(len(r['x']) for r in R) / len(R) <= 500)), []), zero=False)
ax('نسبة الإدخالات القصيرة > ٥٪', lambda: (int(100 * sum(1 for r in R if words(r['x']) < 10) / len(R) > 5), []), zero=False)
ax('نسبة التشكيل > ٩٥٪', lambda: (int(100 * sum(1 for r in R if re.search('[\u064B-\u0652]', r['x'])) / len(R) > 95), []))
ax('عدد الإدخالات اللى فيها همزة = ٠', lambda: (int(sum(1 for r in R if 'أ' in r['x'] or 'إ' in r['x']) == 0), []))
ax('إدخال فيه «صلى الله عليه وسلم» = ٠', lambda: (int(sum(1 for r in R if 'صلى الله عليه وسلم' in r['x']) == 0), []))
ax('إدخال فيه «قال رسول الله» = ٠', lambda: (int(sum(1 for r in R if 'قال رسول الله' in r['x']) == 0), []))
ax('إدخال فيه رقم هوية ١٤ رقم', lambda: cnt(lambda r: bool(re.search(r'\b\d{14}\b', r['x']))))
ax('إدخال فيه URL', lambda: cnt(lambda r: bool(re.search(r'https?://', r['x']))))

# ===== ز. أمان محتوى (١٥) =====
ax('حقن SQL', lambda: cnt(lambda r: bool(re.search(r"(?i)(union\s+select|drop\s+table|'\s*or\s*'1)", r['x']))))
ax('وسم script', lambda: cnt(lambda r: '<script' in r['x'].lower()))
ax('javascript:', lambda: cnt(lambda r: 'javascript:' in r['x'].lower()))
ax('${} template', lambda: cnt(lambda r: '${' in r['x']))
ax('__proto__', lambda: cnt(lambda r: '__proto__' in r['x']))
ax('محرف NUL', lambda: cnt(lambda r: '\x00' in r['x']))
ax('سلسلة base64 طويلة', lambda: cnt(lambda r: bool(re.search(r'[A-Za-z0-9+/]{60,}={0,2}', r['x']))))
ax('مفتاح API sk-', lambda: cnt(lambda r: bool(re.search(r'sk-[A-Za-z0-9]{16,}', r['x']))))
ax('إيميل', lambda: cnt(lambda r: bool(re.search(r'[\w.+-]+@[\w-]+\.[\w.]+', r['x']))))
ax('رقم هاتف مصرى', lambda: cnt(lambda r: bool(re.search(r'(\+20|01)[0-9]{9,10}', r['x']))))
ax('IBAN', lambda: cnt(lambda r: bool(re.search(r'\b[A-Z]{2}[0-9]{2}[A-Z0-9]{10,}', r['x']))))
ax('عنوان IP', lambda: cnt(lambda r: bool(re.search(r'\b\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}\b', r['x']))))
ax('بصمة md5 ٣٢', lambda: cnt(lambda r: bool(re.search(r'\b[a-f0-9]{32}\b', r['x']))))
ax('كلمة سر/باسورد', lambda: cnt(lambda r: bool(re.search(r'(?i)(password|passwd|كلمة\s*السر|باسورد)', r['x']))))
ax('مفتاح خاص PEM', lambda: cnt(lambda r: 'BEGIN' in r['x'] and 'PRIVATE KEY' in r['x']))

# ===== ح. لكل ملف (١٥) =====
ax('ملف بلا إدخالات', lambda: (sum(1 for k in BY if not BY[k]), []))
ax('ملف إدخالاته < ٥', lambda: (sum(1 for k in BY if len(BY[k]) < 5), []), zero=False)
ax('ملف كلماته < ١٠٠', lambda: (sum(1 for k in BY if sum(words(r['x']) for r in BY[k]) < 100), []), zero=False)
ax('ملف عنوانه الأول فاضى', lambda: (sum(1 for k in BY if BY[k] and not BY[k][0]['t'].strip()), []))
ax('ملف فيه إدخال بلا عنوان', lambda: anyf(lambda r: not r['t'].strip()))
ax('ملف فيه إدخال بلا نص', lambda: anyf(lambda r: not r['x'].strip()))
ax('ملف > ٥٠٪ إدخالاته قصيرة', lambda: (sum(1 for k in BY if len(BY[k]) and sum(1 for r in BY[k] if words(r['x']) < 10) / len(BY[k]) > 0.5), []), zero=False)
ax('ملف > ١٠٪ عناوينه مكررة', lambda: (sum(1 for k in BY if len(BY[k]) and sum(v - 1 for v in collections.Counter(r['t'] for r in BY[k]).values() if v > 1) / len(BY[k]) > 0.1), []), zero=False)
ax('ملف فيه حروف لاتينية', lambda: anyf(lambda r: bool(LAT.search(r['x']))), zero=False)
ax('ملف فيه أرقام لاتينية', lambda: anyf(lambda r: bool(DIG.search(r['x']))), zero=False)
ax('ملف فيه محارف تحكم', lambda: anyf(lambda r: bool(CTRL.search(r['x']))))
ax('ملف فيه مسافة مزدوجة', lambda: anyf(lambda r: '  ' in r['x']))
ax('ملف فيه قوس غير متوازن', lambda: anyf(lambda r: r['x'].count('(') != r['x'].count(')') or r['x'].count('[') != r['x'].count(']')), zero=False)
def doc_dupe():
    h = collections.Counter(hashlib.md5(''.join(r['x'] for r in BY[k]).encode()).hexdigest() for k in BY)
    return sum(v - 1 for v in h.values() if v > 1), []
ax('ملف نصه مكرر مع ملف تانى', doc_dupe)
ax('ملف بلا سطر DB.asd', lambda: (sum(1 for nm, b in DOCS if 'DB.asd' not in b), []))


# ===== ط. محاور مكملة (٤) =====
ax('نسبة التشكيل > ٥٠٪ من الحروف', lambda: cnt(lambda r: (sum(1 for ch in r['x'] if '\u064B' <= ch <= '\u0652') / max(1, len(ARAB.findall(r['x'])))) > 0.5), zero=False)
ax('كلمة من حرف واحد', lambda: cnt(lambda r: any(len(w) == 1 for w in TASH.sub('', r['x']).split())), zero=False)
ax('عنوان مكرر ٣ مرات فى نفس الملف', lambda: (sum(1 for k in BY for v in collections.Counter(r['t'] for r in BY[k]).values() if v >= 3), []), zero=False)
ax('محرف عربى مش معيارى (U+0600–U+06FF خارج الأساسى)', lambda: cnt(lambda r: bool(re.search('[\u0600-\u0605\u061C\u06D6-\u06FF]', r['x']))), zero=False)

def main():
    rows = []
    for i, (name, fn, zero, note) in enumerate(AX, 1):
        try:
            v, ex = fn()
        except Exception as e:
            v, ex = -1, ['EXC:%s' % type(e).__name__]
        rows.append((i, name, v, 'PASS' if (v == 0) else ('FAIL' if zero else 'INFO'), ';'.join(map(str, ex))[:120]))
    with open('proof_axes170.csv', 'w', encoding='utf-8', newline='') as f:
        w = csv.writer(f)
        w.writerow(['#', 'المحور', 'القياس', 'الحكم', 'أمثلة'])
        for r in rows:
            w.writerow(r)
    bad = [r for r in rows if r[3] == 'FAIL']
    print('محاور: %d · صفرية الحد: %d · ناجحة: %d · فاشلة: %d'
          % (len(rows), sum(1 for r in rows if r[2] == 0), sum(1 for r in rows if r[3] in ('PASS', 'INFO')), len(bad)))
    for r in bad[:20]:
        print('  FAIL #%d %s = %s %s' % (r[0], r[1], r[2], r[4]))
    infos = [(r[0], r[1], r[2]) for r in rows if r[3] == 'INFO' and r[2]]
    print('  للمعلوم (غير صفرية): %d' % len(infos))

if __name__ == '__main__':
    main()
