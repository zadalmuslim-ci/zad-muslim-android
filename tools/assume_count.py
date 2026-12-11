#!/usr/bin/env python3
"""عدّاد assume واحد: بيفك التعليقات والسترنجات الأول (lexer حقيقى لـKotlin، مش grep)،
وبيطلع أسماء الكلاسات والدوال، ويفصل عمودين: assume على مورد (ملف/باك/أصل) مقابل assume على بيئة (زمن/جهاز/إصدار).
مفيش محلل Kotlin AST على الجهاز (مفيش kotlinc)، فالعدّ بيتم على التوكنز بعد إزالة التعليقات والسترنجات — وده بالظبط
اللى بيسقط الحالات الكاذبة: assumeTrue فى تعليق، فى import، @Test فى تعليق."""
import os, re, sys, json, argparse

def strip_comments_strings(src):
    """يرجّع نص بنفس أطوال الأسطر: تعليقات وسترنجات بتتحول لمسافات (بيسيب \n) مع الحفاظ على أرقام الأسطر."""
    out = []
    i, n = 0, len(src)
    while i < n:
        c = src[i]
        if c == '/' and i + 1 < n and src[i+1] == '/':
            j = src.find('\n', i)
            j = n if j < 0 else j
            out.append(' ' * (j - i)); i = j
        elif c == '/' and i + 1 < n and src[i+1] == '*':
            j = src.find('*/', i + 2)
            j = n if j < 0 else j + 2
            out.append(''.join('\n' if ch == '\n' else ' ' for ch in src[i:j])); i = j
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3)
            j = n if j < 0 else j + 3
            out.append(''.join('\n' if ch == '\n' else ' ' for ch in src[i:j])); i = j
        elif c == '"':
            j = i + 1
            while j < n:
                if src[j] == '\\': j += 2; continue
                if src[j] == '"': j += 1; break
                j += 1
            out.append(''.join('\n' if ch == '\n' else ' ' for ch in src[i:j])); i = j
        elif c == "'":
            j = i + 1
            while j < n:
                if src[j] == '\\': j += 2; continue
                if src[j] == "'": j += 1; break
                j += 1
            out.append(' ' * (j - i)); i = j
        else:
            out.append(c); i += 1
    return ''.join(out)

ASSUME = re.compile(r'\b(assumeTrue|assumeFalse|assumeNotNull|assumeNoException|assumeEquals|assumeNotEquals|assumeThat)\b')
RESOURCE = re.compile(r'(File|Paths|getResource|resources|assets|\.pack|/downloads|/tmp/|/memory|corpus|Corpus|ZAD_|readText|exists\(|isFile|System\.getProperty|systemProperty|@TempDir|TemporaryFolder|os\.name|Runtime\.getRuntime)', re.I)
ENVIRONMENT = re.compile(r'(Locale|TimeZone|ZoneId|currentTimeMillis|nanoTime|Instant|LocalDate|LocalTime|LocalDateTime|Clock|availableProcessors|Runtime\.version|java\.version|System\.getenv|getProperty\("os|android\.os\.Build|Build\.VERSION|SDK_INT|isJvm|Random|random|Thread\.sleep|TimeUnit|memory|maxMemory|freeMemory|headless|graphics|awt|ui\.)', re.I)

def classify(arg, ctx=''):
    if RESOURCE.search(arg): return 'مورد'
    if re.search(r'(Packs\.|spec\b|rs\.size|Content|Corpus|Pack|Books|Source|Fingerprint|Vol|Chars|Tafsir|Hisn|Library)', arg + ' ' + ctx): return 'مورد'
    if ENVIRONMENT.search(arg): return 'بيئة'
    return 'غير مصنَّف'

def scan(root):
    rows = []
    for dirpath, _dirs, files in os.walk(root):
        for f in files:
            if not f.endswith('.kt'): continue
            p = os.path.join(dirpath, f)
            src = open(p, encoding='utf-8').read()
            clean = strip_comments_strings(src)
            lines = clean.split('\n')
            cls = '?' ; fun = '?'
            cls_stack = []
            for idx, line in enumerate(lines, 1):
                m = re.search(r'\b(class|object|interface)\s+(\w+)', line)
                if m: cls = m.group(2)
                mf = re.search(r'\bfun\s+`?([\w \u0600-\u06FF]+)`?\s*\(', line)
                if mf: fun = mf.group(1).strip()
                stripped = line.strip()
                if stripped.startswith('import ') or stripped.startswith('package '):
                    continue          # سطر import مش نداء: ده بالظبط الحالة الكاذبة اللى الـgrep بيمسكها
                for mm in ASSUME.finditer(line):
                    # الوسيط ممكن يمتد على أكتر من سطر: نقرا لحد قوس الإغلاق المتوازن من النص المنظّف.
                    start = sum(len(l) + 1 for l in lines[:idx-1]) + mm.end()
                    depth, j = 0, start
                    while j < len(clean):
                        ch = clean[j]
                        if ch == '(': depth += 1
                        elif ch == ')':
                            depth -= 1
                            if depth == 0: break
                        elif ch == '\n' and depth == 0:
                            break
                        j += 1
                    arg = ' '.join(clean[start:j].split())[:200]
                    rows.append({'file': os.path.relpath(p, root), 'line': idx, 'class': cls, 'fun': fun,
                                 'call': mm.group(1), 'arg': arg, 'kind': classify(arg, fun + ' ' + f)})
    return rows

if __name__ == '__main__':
    ap = argparse.ArgumentParser(); ap.add_argument('--root', default='app/src/test'); ap.add_argument('--json', action='store_true')
    a = ap.parse_args()
    rows = scan(a.root)
    if a.json:
        print(json.dumps(rows, ensure_ascii=False, indent=1)); sys.exit(0)
    from collections import Counter, defaultdict
    per = defaultdict(list)
    for r in rows: per[r['class']].append(r)
    print('%-38s %5s %5s %5s %5s' % ('CLASS', 'total', 'مورد', 'بيئة', 'غير'))
    for c in sorted(per, key=lambda k: (-len(per[k]), k)):
        rs = per[c]
        print('%-38s %5d %5d %5d %5d' % (c[:38], len(rs),
              sum(1 for r in rs if r['kind']=='مورد'), sum(1 for r in rs if r['kind']=='بيئة'),
              sum(1 for r in rs if r['kind']=='غير مصنَّف')))
    tot = len(rows)
    print('TOTAL assume = %d · classes = %d · مورد = %d · بيئة = %d · غير مصنَّف = %d'
          % (tot, len(per), sum(1 for r in rows if r['kind']=='مورد'),
             sum(1 for r in rows if r['kind']=='بيئة'), sum(1 for r in rows if r['kind']=='غير مصنَّف')))
    print('FILES = %d' % len({r['file'] for r in rows}))
    tests = 0; tests_fun = 0
    for dirpath, _d, files in os.walk(a.root):
        for f in files:
            if f.endswith('.kt'):
                clean = strip_comments_strings(open(os.path.join(dirpath, f), encoding='utf-8').read())
                tests += len(re.findall(r'@Test\b', clean))
                tests_fun += len(re.findall(r'@Test\b\s*(?:@\w+(?:\([^)]*\))?\s*)*fun\s', clean))
    print('@Test (بعد فك التعليقات) = %d · منها @Test ملزوق بـfun = %d' % (tests, tests_fun))
