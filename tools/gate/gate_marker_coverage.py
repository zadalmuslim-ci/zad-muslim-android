#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G227 — تغطية ماركرات العرض.

الفكرة: الماركر اللي في البيانات ومش في `DisplayText.MARKERS` **بيوصل للمستخدم**،
والقارئ مش بيعرف يفرّقه عن نص المؤلف. البوابة دي بتشتغل على **اللي المستخدم بيشوفه**
بعد خط الأنابيب، مش على وجود النمط في الكود.

قاعدتين:
  A) الأنواع المعروفة (١٧) — كل نوع موجود في البيانات لازم خط الأنابيب يشيله.
  B) أي توكن لاتيني كابيتال واقف لوحده ونجا من خط الأنابيب = نوع جديد مش مغطى ⇒ فشل بالاسم.

الكاناري بيزرع `tools/marker_fixtures/canary.txt` بتوكن جديد، والبواية لازم تفشل باسمه.
"""
import os, re, sys, glob, lzma, json

from gate_scanned import scanned

NAME = "كل ماركر في البيانات بيتشال من العرض — نوع جديد يفشل بالاسم"

KT = "core/src/main/kotlin/zadcore/DisplayText.kt"
CORPUS = "app/src/main/assets/vol/data/oi_lz"
FIXTURES = "tools/gate/marker_fixtures"
ALLOW = "tools/gate/marker_coverage_allow.tsv"

DATA = [
    ('ms',        r'(?<![\u0621-\u064A])ms\d+'),
    ('openiti',   r'######OpenITI#'),
    ('bio_man',   r'\$BIO_MAN\$'),
    ('empty_tag', r'<\\n>'),
    ('atxxx',     r'@[A-Z]{2,4}\d+'),
    ('tilde',     r'~~'),
    ('AUTO',      r'(?<![\u0621-\u064A])AUTO(?![\u0621-\u064A])'),
    ('AUT',       r'(?<![\u0621-\u064A])AUT(?![\u0621-\u064A])'),
    ('NOTMATCH',  r'NOTMATCH'),
    ('CHECK',     r'(?<![\u0621-\u064A])CHECK(?![\u0621-\u064A])'),
    ('EDITOR',    r'(?<![\u0621-\u064A])EDITOR(?![\u0621-\u064A])'),
    ('PARATEXT',  r'PARATEXT'),
    ('pipe',      r'\|'),
    ('pagev',     r'PageV\d+P\d+'),
    ('meta',      r'#?META#'),
    ('vers',      r'\d{0,2}#VERS#[A-Z]+#*:'),
    ('qur',       r'QUR@\d+'),
    ('had',       r'@HAD@'),
    ('footnote',  r'FOOTNOTE'),
    ('html',      r'<[a-zA-Z/][^>]{0,40}>'),
    # `[ص: N]` **عنوان قسم** = رقم صفحة. جوّه المتن `[ص: 35]` = سورة ص آية ٣٥ (عيّنة ٢٠/٢٠ في
    # المتن آية) ⇒ اللي بيتشال العنوان الكامل بس. المتن مش عيب ومش بيتشال.
    ('sada_page', r'^\s*\[\s*ص\s*:\s*\d+\s*\]\s*$'),
]
DATA = [(n, re.compile(r)) for n, r in DATA]

TOKEN = re.compile(r'(?<![A-Za-z])([A-Z]{3,15})(?![A-Za-z])')


def _kt_to_py(lit):
    """Kotlin literal → Python regex. التحويل الصح: `\\\\` (٢ باك سلاش في المصدر) = باك سلاش
    واحد في الـregex. النسخة الأولى كانت بترجّع ٢، فـ`[\u0621-\u064A]` بقى كلاس غلط و`EDITOR`
    نجا من الفلتر والبواية شافته. اتصلح 2026-12-13."""
    s = lit.replace("${'$'}", "$")
    s = s.replace('\\\\\\\\', '\x00')   # ٤ باك سلاش ⇒ علامة مؤقتة
    s = s.replace('\\\\', '\\')          # ٢ ⇒ ١
    s = s.replace('\x00', '\\\\')          # العلامة ⇒ ٢ (باك سلاش حرفي في الـregex)
    return s


def read_markers(root):
    p = os.path.join(root, KT)
    if not os.path.isfile(p):
        return None, "%s مش موجود" % KT
    src = open(p, encoding='utf-8').read()
    named = {}
    for m in re.finditer(r'private val (\w+) = Regex\("((?:[^"\\]|\\.)*)"\)', src):
        named[m.group(1)] = _kt_to_py(m.group(2))
    mm = re.search(r'private val MARKERS = listOf\((.*?)\)\s*\n', src, re.S)
    if not mm:
        return None, "قايمة MARKERS مش موجودة في %s" % KT
    out = []
    for n in [x.strip() for x in re.split(r'[,\n]', mm.group(1)) if x.strip()]:
        if n not in named:
            return None, "MARKERS بتشاور على %s اللي مش معرّف Regex فوق" % n
        try:
            out.append((n, re.compile(named[n])))
        except re.error as e:
            return None, "نمط %s مش بيتصرّف: %s" % (n, e)
    return out, None


def clean(text, pipeline):
    for _n, rx in pipeline:
        text = rx.sub('', text)
    return text


def sections(blob):
    """أقسام الملف. ٢٦٨ من ٦٤٣ ملف بس كانوا بيتفكّوا قبل كده: الفاصل `;` بعد المصفوفة
    كان بيكسر json.loads، والباقي كان بيتقاس كبلوك واحد ⇒ أرقام مضخّمة. اتصلح 2026-12-13."""
    m = re.match(r'^(.*?DB\.oi(?:Idx)?\["[^"]+"\]=)', blob, re.S)
    body = blob[m.end():] if m else blob
    body = body.strip().rstrip(';').strip()
    try:
        arr = json.loads(body)
    except Exception:
        return None
    out = []
    for a in arr:
        if isinstance(a, list) and len(a) >= 2:
            out.append((str(a[0]), str(a[1])))
        elif isinstance(a, dict) and 'secs' in a:
            secs = a['secs']
            if isinstance(secs, list) and len(secs) >= 2:
                out.append((str(secs[0]), str(secs[1])))
    return out


def scan(root, max_files=0, samples=20):
    pipeline, err = read_markers(root)
    if err:
        return False, err
    names = [n for n, _ in pipeline]

    present, survive, survive_ex = {}, {}, {}
    unknown, unknown_ex = {}, {}

    allow = set()
    ap = os.path.join(root, ALLOW)
    if os.path.isfile(ap):
        for line in open(ap, encoding='utf-8'):
            line = line.strip()
            if line and not line.startswith('#'):
                allow.add(line.split('\t')[0])

    files = sorted(glob.glob(os.path.join(root, CORPUS, '*.lzma')))
    if max_files:
        files = files[:max_files]
    fix = sorted(glob.glob(os.path.join(root, FIXTURES, '*.txt')))
    blobs = []
    for p in fix:
        blobs.append((p, open(p, encoding='utf-8', errors='replace').read()))
    for p in files:
        try:
            blobs.append((p, lzma.open(p, 'rt', encoding='utf-8', errors='ignore').read()))
        except Exception:
            continue

    # الملفات التجريبية الأول، وبانقطاع: الكاناري بيزرع ماركر جديد، ولازم البوابة تفشل
    # **بسرعه** باسمه بدل ما تلف على ٦٤٣ ملف. وده كمان أسرع رن للـCI في حالة الفشل.
    unparsed = 0
    for path, blob in blobs[:len(fix)]:
        sec = sections(blob) or [('', blob)]
        for title, body in sec:
            for raw in (title, body):
                t = clean(raw, pipeline)
                for n, rx in DATA:
                    if rx.search(t):
                        survive[n] = survive.get(n, 0) + 1
                for m in TOKEN.finditer(t):
                    tok = m.group(1)
                    if tok not in allow:
                        unknown[tok] = unknown.get(tok, 0) + 1
    if survive or unknown:
        bad = ["%s (%d)" % (n, survive[n]) for n in sorted(survive)]
        if unknown:
            bad.append("أنواع مش معروفة: " + ", ".join(sorted(unknown)))
        return False, "الماركرات التجريبية: " + " · ".join(bad)

    for path, blob in blobs[len(fix):]:
        sec = sections(blob)
        if sec is None:
            if path.startswith(os.path.join(root, FIXTURES)) or '/marker_fixtures/' in path:
                sec = [('', blob)]          # ملف تجريبي: نص عادي، قسم واحد
            else:
                unparsed += 1
                continue
        for title, body in sec:
            for raw in (title, body):
                for n, rx in DATA:
                    if rx.search(raw):
                        present[n] = present.get(n, 0) + 1
                t = clean(raw, pipeline)
                for n, rx in DATA:
                    m = rx.search(t)
                    if m:
                        survive[n] = survive.get(n, 0) + 1
                        if n not in survive_ex:
                            survive_ex[n] = "%s %s" % (os.path.relpath(path, root), t[max(0, m.start()-25):m.end()+25].replace('\n', ' '))
                for m in TOKEN.finditer(t):
                    tok = m.group(1)
                    if tok in allow:
                        continue
                    unknown[tok] = unknown.get(tok, 0) + 1
                    if tok not in unknown_ex:
                        unknown_ex[tok] = "%s %s" % (os.path.relpath(path, root), t[max(0, m.start()-25):m.end()+25].replace('\n', ' '))

    bad = ["%s (%d)" % (n, survive[n]) for n in sorted(survive)]
    if unknown:
        bad.append("أنواع مش معروفة: " + ", ".join("%s (%d)" % (k, v) for k, v in sorted(unknown.items(), key=lambda x: -x[1])[:8]))

    print("G227 — الماركرات المقروءة من الكود: %d — %s" % (len(names), ', '.join(names)))
    print("G227 — ملفات مفحوصة: %d (منها %d تجريبي) · ملفات مش بتتفكّك: %d" % (len(files), len(fix), unparsed))
    if unparsed:
        return False, "%d ملف مش بتتفكّك — البوابة مش شايفة محتواها" % unparsed
    print("G227 — أنواع ظاهرة في البيانات: %d/%d" % (len(present), len(DATA)))
    for n, _ in DATA:
        st = "مغطى" if n in present and n not in survive else ("ظاهر للمستخدم" if n in survive else "مش موجود")
        print("   %-10s قبل=%-6d بعد=%-6d %s" % (n, present.get(n, 0), survive.get(n, 0), st))
    for n in sorted(survive):
        print("   مثال %s: %s" % (n, survive_ex[n]))
    for tok in sorted(unknown, key=lambda x: -unknown[x])[:samples]:
        print("   توكن غير مغطى %s (%d): %s" % (tok, unknown[tok], unknown_ex[tok]))

    if bad:
        return False, ("ماركرات ظاهرة للمستخدم: " + " · ".join(bad)
                       + " · " + scanned(len(present), 'marker-types'))
    return True, "صفر ماركر ظاهر · %d نوع مغطى · صفر توكن غير معروف · %s" % (len(present), scanned(len(present), 'marker-types'))


def gate(root):
    # G227_MAX_FILES يقلّص الرن للتشخيص السريع؛ الافتراضي صفر = كل الملفات.
    return scan(root, max_files=int(os.environ.get('G227_MAX_FILES', '0') or 0))


if __name__ == '__main__':
    roots = [a for a in sys.argv[1:] if not a.startswith('-')] or ['.']
    sys.exit(0 if all(scan(r)[0] for r in roots) else 1)
