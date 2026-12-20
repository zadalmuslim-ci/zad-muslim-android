#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Zad al-Muslim — cleanup inventory. MEASUREMENT ONLY (zero writes to the tree).

Reads /tmp/zad (clone of github.com/zadmuslim-ci/zad-muslim-android @ ci/batch1) and writes
CLEANUP_INVENTORY.tsv + summary. Kotlin is read through tools/ktsrc.py (comments + imports stripped),
per the project's own measurement rule (tools/MEASUREMENT_RULES.md rule 4).
"""
import os, re, sys, json, collections

ROOT = '/tmp/zad'
sys.path.insert(0, os.path.join(ROOT, 'tools'))
import ktsrc

MAIN_DIRS = ['app/src/main/java', 'core/src/main/kotlin', 'zpk/src/main/kotlin',
             'content/src/main/kotlin', 'cryptolab/src/main/kotlin', 'benchmark/src/main/java']
TEST_DIRS = ['app/src/test', 'app/src/androidTest', 'core/src/test', 'zpk/src/test',
             'content/src/test', 'cryptolab/src/test', 'benchmark/src/test']
AUX_EXT = {'.xml', '.kts', '.py', '.yml', '.yaml', '.json', '.md', '.gradle'}
IDENT = re.compile(r'[A-Za-z_][A-Za-z0-9_]*')
STR_LIT = re.compile(r'"""(?:.|\n)*?"""|"(?:[^"\\\n]|\\.)*"')
AR = re.compile(r'[\u0600-\u06FF\u0750-\u077F\uFB50-\uFDFF\uFE70-\uFEFF]')
DECL = re.compile(
    r'^(?P<ind>[ \t]*)(?P<mods>(?:(?:public|internal|private|protected|open|abstract|sealed|data|enum|annotation|'
    r'value|inline|suspend|operator|infix|tailrec|external|const|lateinit|override|actual|expect|final|noinline|'
    r'crossinline|reified|vararg|companion)\s+)*)'
    r'(?P<kind>class|interface|object|fun|val|var|typealias)\s+'
    r'(?:<[^>]*>\s*)?(?:(?P<recv>[A-Za-z_][\w.<>?]*)\s*\.\s*)?(?P<name>[A-Za-z_][\w]*)')

ROWS = []


def add(cat, owner, path, line, symbol, metrics, note):
    ROWS.append(dict(category=cat, owner=owner, path=path, line=line, symbol=symbol,
                     **metrics, note=note))


def walk_kt(dirs):
    out, seen = [], set()
    for d in dirs:
        base = os.path.join(ROOT, d)
        if not os.path.isdir(base):
            continue
        for dp, dn, fn in os.walk(base):
            for f in fn:
                if f.endswith('.kt'):
                    p = os.path.realpath(os.path.join(dp, f))
                    if p in seen:
                        continue
                    seen.add(p)
                    out.append(os.path.relpath(p, ROOT))
    return sorted(out)


def strip_comments(text):
    """Comment stripper that KEEPS line numbers (ktsrc.code collapses block comments)."""
    out = []
    i, n = 0, len(text)
    in_block = in_line = in_str = in_triple = False
    while i < n:
        c = text[i]
        if in_block:
            if text.startswith('*/', i):
                in_block = False
                out.append('  ')
                i += 2
            else:
                out.append('\n' if c == '\n' else ' ')
                i += 1
        elif in_line:
            if c == '\n':
                in_line = False
                out.append('\n')
            else:
                out.append(' ')
            i += 1
        elif in_str:
            out.append(c)
            if c == '\\' and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == '"':
                in_str = False
            i += 1
        elif in_triple:
            if text.startswith('"""', i):
                in_triple = False
                out.append('"""')
                i += 3
            else:
                out.append(c)
                i += 1
        else:
            if text.startswith('"""', i):
                in_triple = True
                out.append('"""')
                i += 3
            elif text.startswith('/*', i):
                in_block = True
                out.append('  ')
                i += 2
            elif text.startswith('//', i):
                in_line = True
                out.append('  ')
                i += 2
            elif c == '"':
                in_str = True
                out.append(c)
                i += 1
            else:
                out.append(c)
                i += 1
    return '\n'.join('' if l.lstrip().startswith(('import ', 'package ')) else l
                     for l in ''.join(out).split('\n'))


def parse_decls(rel, code):
    decls, stack, depth = [], [], 0
    for i, line in enumerate(code.splitlines(), 1):
        m = DECL.match(line)
        in_fun = any(s[0] == 'fun' for s in stack)
        if m and not in_fun:
            kind, name, mods = m.group('kind'), m.group('name'), (m.group('mods') or '')
            prev = code.splitlines()[max(0, i - 4):i - 1]
            ann = ' '.join(prev)
            decls.append(dict(file=rel, line=i, kind=kind, name=name, ann=ann,
                              container=stack[-1][1] if stack else None,
                              container_kind=stack[-1][0] if stack else None,
                              override='override' in mods, private='private' in mods))
            if '{' in line:
                stack.append((kind, name, depth))
        depth += line.count('{') - line.count('}')
        while stack and depth <= stack[-1][2]:
            stack.pop()
    return decls


def load_owners():
    own = []
    p = os.path.join(ROOT, 'tools/OWNERS.tsv')
    for ln in open(p, encoding='utf-8'):
        if ln.startswith('#') or ln.startswith('pattern\t') or not ln.strip():
            continue
        parts = ln.rstrip('\n').split('\t')
        if len(parts) >= 2:
            own.append((parts[0], parts[1]))
    own.sort(key=lambda x: -len(x[0]))
    return own


def owner_of(path, own):
    for pat, o in own:
        if path == pat or path.startswith(pat):
            return o
    return 'unowned:' + path.split('/')[0]


# ---------------------------------------------------------------- index
main_files = walk_kt(MAIN_DIRS)
test_files = walk_kt(TEST_DIRS)
main_set = set(main_files)
code, raw_text, lines, imports = {}, {}, {}, {}
for rel in main_files + test_files:
    raw = open(os.path.join(ROOT, rel), encoding='utf-8', errors='replace').read()
    raw_text[rel] = raw
    lines[rel] = raw.count('\n') + 1
    code[rel] = strip_comments(raw)
    imports[rel] = [l.strip()[7:].strip() for l in raw.splitlines() if l.strip().startswith('import ')]

cnt_main, cnt_test = collections.Counter(), collections.Counter()
cnt_file = collections.defaultdict(collections.Counter)
literals = []
arabic = collections.Counter()
arabic_ex = collections.defaultdict(list)
for rel in main_files + test_files:
    c = code[rel]
    cnt_file[rel].update(IDENT.findall(c))
    (cnt_main if rel in main_set else cnt_test).update(IDENT.findall(c))
    for m in STR_LIT.finditer(c):
        s = m.group(0).lstrip('"').rstrip('"')
        literals.append(s)
        if AR.search(s):
            arabic[rel] += 1
            if len(arabic_ex[rel]) < 3:
                arabic_ex[rel].append(s[:70])

cnt_aux = collections.Counter()
cand = []
for d in ['app/src/main/res', 'tools', '.github', 'docs', 'spec']:
    for dp, dn, fn in os.walk(os.path.join(ROOT, d)):
        cand += [os.path.join(dp, f) for f in fn]
cand += [os.path.join(ROOT, f) for f in os.listdir(ROOT) if os.path.isfile(os.path.join(ROOT, f))]
aux_files = 0
for p in cand:
    if os.path.splitext(p)[1] in AUX_EXT:
        try:
            if os.path.getsize(p) > 400_000:
                continue
            txt = open(p, encoding='utf-8', errors='replace').read()
        except OSError:
            continue
        aux_files += 1
        cnt_aux.update(IDENT.findall(txt))
for s in literals:
    cnt_aux.update(IDENT.findall(s))

own = load_owners()

# ---------------------------------------------------------------- 1. dead code
all_decls = []
for rel in main_files:
    all_decls.extend(parse_decls(rel, code[rel]))
decl_by_name = collections.Counter(d['name'] for d in all_decls)
decl_by_file_name = collections.Counter((d['file'], d['name']) for d in all_decls)

live, dead = [], []
for d in all_decls:
    if d['override'] or d['container_kind'] == 'interface':
        continue
    if any(a in d['ann'] for a in ('@Test', '@Benchmark', '@Preview', '@get:Test')):
        continue
    name = d['name']
    if d['private']:
        refs = cnt_file[d['file']][name] - decl_by_file_name[(d['file'], name)]
        other_files = 0
    else:
        refs = cnt_main[name] + cnt_test[name] - decl_by_name[name]
        other_files = cnt_main[name] - cnt_file[d['file']][name]
    aux = cnt_aux[name]
    d.update(refs=refs, aux=aux, other_files=other_files, test_refs=cnt_test[name])
    (dead if (refs <= 0 and aux == 0 and name != 'main') else live).append(d)

by_file = collections.defaultdict(list)
for d in all_decls:
    by_file[d['file']].append(d)

dead_file_rows = []
for rel in main_files:
    tops = [d for d in by_file[rel] if d['container'] is None]
    if not tops:
        continue
    inbound = sum(max(d.get('other_files', 0), 0) + d.get('test_refs', 0) + d.get('aux', 0)
                  for d in tops if 'other_files' in d)
    if inbound == 0:
        dead_file_rows.append((rel, len(tops), lines[rel]))

# only top-level public decls can be "test-only"
test_only = [d for d in live if d['container'] is None and not d['private']
             and d['other_files'] <= 0 and d['test_refs'] > 0]

# ---------------------------------------------------------------- 2. assets
ASSET_ROOT = os.path.join(ROOT, 'app/src/main/assets')
file_lits = {}          # file -> [(literal, line_text)]
for rel in main_files:
    ls = []
    for ln in code[rel].splitlines():
        for m in STR_LIT.finditer(ln):
            v = m.group(0)[1:-1]
            if v:
                ls.append((v, ln))
    file_lits[rel] = ls
PIN_FILES = {'app/src/main/java/com/zadmuslim/app2/Integrity.kt'}
TMPL_RE = re.compile(r'%[0-9.]*[sdfux]|\$\{[^}]*\}|\$[A-Za-z_]\w*')


def tmpl_regex(lit):
    parts, out = [], []
    last = 0
    for m in TMPL_RE.finditer(lit):
        out.append(re.escape(lit[last:m.start()]))
        out.append('.+')
        last = m.end()
    out.append(re.escape(lit[last:]))
    return re.compile('^' + ''.join(out) + '$')


tmpl_pats = []
for rel in main_files:
    for v, ln in file_lits[rel]:
        if not v:
            continue
        lit_text = TMPL_RE.sub('', v)
        pathy = ('/' in v) or v.endswith(('.json', '.js', '.png', '.ttf', '.txt', '.pack', '.tsv', '.lzma'))
        if len(lit_text) >= 4 and pathy and (TMPL_RE.search(v) or '$' in ln or ('+' in ln and ('/' in v or '.' in v))):
            tmpl_pats.append((tmpl_regex(v), rel, v))

assets = []
for dp, dn, fn in os.walk(ASSET_ROOT):
    for f in fn:
        p = os.path.join(dp, f)
        assets.append((os.path.relpath(p, ASSET_ROOT), os.path.getsize(p)))

asset_rows = []
for rel, size in assets:
    base = os.path.basename(rel)
    hits, tmpl_hit = [], None
    for f, ls in file_lits.items():
        for v, ln in ls:
            if v == rel or v == base or rel.endswith('/' + v) or v.endswith('/' + rel):
                hits.append(f)
                break
    for rx, f, v in tmpl_pats:
        if len(v) < 4:
            continue
        strict = (rx.match(rel) or rx.match(base) or rx.match(rel.split('/', 1)[-1])
                  or (v.endswith('/') and v.count('/') >= 2 and rel.startswith(v))
                  or (v.endswith(('_', '-')) and len(v) >= 6 and base.startswith(v.split('/')[-1])))
        if strict:
            tmpl_hit = (f, v)
            break
    readers = [h for h in hits if h not in PIN_FILES]
    if readers:
        state = 'reader'
    elif tmpl_hit:
        state = 'template'
    elif hits:
        state = 'pin-only'
    else:
        state = 'zero-ref'
    asset_rows.append((rel, size, state, readers[:3], tmpl_hit))


# ---------------------------------------------------------------- 3. gradle deps
dep_rows = []
GRADLE = ['build.gradle.kts', 'app/build.gradle.kts', 'core/build.gradle.kts', 'zpk/build.gradle.kts',
          'content/build.gradle.kts', 'cryptolab/build.gradle.kts', 'benchmark/build.gradle.kts']
all_imports = [i for rel in main_files + test_files for i in imports[rel]]
for g in GRADLE:
    p = os.path.join(ROOT, g)
    if not os.path.isfile(p):
        continue
    txt = open(p, encoding='utf-8').read()
    for m in re.finditer(r'(\w+)\("([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?"\)', txt):
        conf, group, art, ver = m.groups()
        if group in ('com.android', 'org.jetbrains.kotlin'):
            continue
        line = txt[:m.start()].count('\n') + 1
        prefixes = [group + '.' + art.replace('-', '.'), group + '.' + art.split('-')[0], group]
        used = sorted({i for i in all_imports for pr in prefixes if i == pr or i.startswith(pr + '.')})
        dep_rows.append(dict(module=g, conf=conf, coord='%s:%s%s' % (group, art, ':' + ver if ver else ''),
                             line=line, imports=used))
    for m in re.finditer(r'project\("(:[\w\-]+)"\)', txt):
        line = txt[:m.start()].count('\n') + 1
        dep_rows.append(dict(module=g, conf='project', coord='project(%s)' % m.group(1), line=line,
                             imports=['<module>']))

# ---------------------------------------------------------------- 4. duplicate blocks
K = 50          # tokens in a window (~8-12 source lines)
MAX_EXT = 300
TOKEN = re.compile(r'[A-Za-z_][A-Za-z0-9_]*|\d+(?:\.\d+)?|"(?:[^"\\]|\\.)*"|[^\s]')


def tokenize(text, norm):
    out = []
    for m in TOKEN.finditer(text):
        t = m.group(0)
        if norm:
            if t[0] == '"':
                t = '"S"'
            elif t[0].isdigit():
                t = 'N'
            elif re.match(r'[A-Za-z_]', t):
                t = t.lower()
        out.append((t, text[:m.start()].count('\n') + 1))
    return out


def clones(files, norm):
    locs = collections.defaultdict(list)
    toks = {}
    for rel in files:
        tk = tokenize(code[rel], norm)
        toks[rel] = tk
        for i in range(len(tk) - K + 1):
            h = hash(tuple(x[0] for x in tk[i:i + K]))
            locs[h].append((rel, i))
    found = []
    for h, occ in locs.items():
        if len(occ) < 2:
            continue
        occ = sorted(set(occ))
        first = occ[0]
        others = [o for o in occ[1:] if not (o[0] == first[0] and abs(o[1] - first[1]) < K)]
        if not others:
            continue
        tk = toks[first[0]]
        L = K
        while L < MAX_EXT and first[1] + L < len(tk) and all(
                o[1] + L < len(toks[o[0]]) and toks[o[0]][o[1] + L][0] == tk[first[1] + L][0] for o in others):
            L += 1
        meta = [(first[0], tk[first[1]][1])] + [(o[0], toks[o[0]][o[1]][1]) for o in others]
        found.append((L, first, others, tk[first[1]][1], tk[min(first[1] + L, len(tk) - 1)][1], meta))
    # keep the longest blocks; drop any block whose occurrence starts inside a kept one
    found.sort(key=lambda x: -x[0])
    kept, covered = [], collections.defaultdict(list)
    for L, first, others, l1, l2, meta in found:
        occ = [first] + others
        if any(any(a <= o[1] < b for a, b in covered[o[0]]) for o in occ):
            continue
        for o in occ:
            covered[o[0]].append((o[1], o[1] + L))
        kept.append((L, first, others, l1, l2, set(), meta))
    return kept


dup_exact = clones(main_files, norm=False)
dup_near = clones(main_files, norm=True)

# ---------------------------------------------------------------- 5. layers
ANDROID_IMPORT = re.compile(r'^android\.')
ZPK_IMPORT = re.compile(r'^zpk\.')


def layer_of(rel):
    if rel.startswith('core/'):
        return 'L2-core'
    if rel.startswith('zpk/'):
        return 'L0-zpk'
    if rel.startswith('content/'):
        return 'L1-content'
    if rel.startswith('cryptolab/'):
        return 'lab'
    if rel.startswith('benchmark/'):
        return 'bench'
    c = code[rel]
    ui = '@Composable' in c
    io = bool(re.search(r'assets\.open|FileInputStream|FileOutputStream|java\.io\.File\(|'
                        r'openAssetFileDescriptor|contentResolver|SharedPreferences|openFileOutput|'
                        r'RandomAccessFile|\.pack\b', c))
    if ui and io:
        return 'app-ui+io'
    if ui:
        return 'app-ui'
    if io:
        return 'app-data'
    if any(ANDROID_IMPORT.match(i) for i in imports[rel]):
        return 'app-platform'
    return 'app-logic'


layer_files = collections.defaultdict(list)
for rel in main_files:
    layer_files[layer_of(rel)].append(rel)

layer_viol = []
# V1: pure modules importing android
for rel in main_files:
    if rel.startswith(('core/', 'zpk/', 'content/')):
        for ln, l in enumerate(code[rel].splitlines(), 1):
            if l.strip().startswith('import android') or l.strip().startswith('import androidx'):
                layer_viol.append(('pure-module-imports-android', rel, ln, l.strip()[:80]))
# V2: app importing zpk directly (bypassing :content)
for rel in main_files:
    if rel.startswith('app/'):
        for ln, l in enumerate(code[rel].splitlines(), 1):
            if re.match(r'\s*(?:import|zpk\.)', l) and ZPK_IMPORT.match(l.strip().replace('import ', '')):
                layer_viol.append(('app-uses-zpk-direct', rel, ln, l.strip()[:80]))
            elif 'zpk.' in l and not l.strip().startswith('//'):
                layer_viol.append(('app-uses-zpk-direct', rel, ln, l.strip()[:80]))
# V3: UI files doing raw IO / holding data readers
for rel in main_files:
    if layer_of(rel) == 'app-ui+io':
        for ln, l in enumerate(code[rel].splitlines(), 1):
            if re.search(r'assets\.open|FileInputStream|FileOutputStream|java\.io\.File\(|openFileOutput|RandomAccessFile|contentResolver', l):
                layer_viol.append(('ui-does-raw-io', rel, ln, l.strip()[:80]))
# V4: main code importing a test package
for rel in main_files:
    for i in imports[rel]:
        if i.startswith(('org.junit', 'junit.', 'kotlin.test', 'androidx.test.', 'org.mockito', 'org.robolectric')):
            layer_viol.append(('main-imports-test', rel, 0, i))

# ---------------------------------------------------------------- 6. big files
big = []
for rel in main_files:
    if lines[rel] <= 500:
        continue
    c = code[rel]
    big.append(dict(path=rel, lines=lines[rel],
                    composables=len(re.findall(r'@Composable', c)),
                    funs=len([d for d in by_file[rel] if d['kind'] == 'fun']),
                    classes=len([d for d in by_file[rel] if d['kind'] in ('class', 'object', 'interface')]),
                    arabic=arabic[rel],
                    io=len(re.findall(r'assets\.open|FileInputStream|FileOutputStream|java\.io\.File\(|contentResolver', c)),
                    layer=layer_of(rel)))
big.sort(key=lambda x: -x['lines'])

# ---------------------------------------------------------------- 7. resource leaks
LEAK = [
    ('stream', r'(?:FileInputStream|FileOutputStream|FileReader|FileWriter|BufferedInputStream|BufferedOutputStream|'
               r'BufferedReader|BufferedWriter|InputStreamReader|OutputStreamWriter|ZipInputStream|ZipOutputStream|'
               r'ZipFile|RandomAccessFile|PrintWriter|GZIPInputStream|GZIPOutputStream)\s*\('),
    ('assets-open', r'assets\.open\s*\(|openAssetFileDescriptor\s*\('),
    ('resolver', r'contentResolver\.(?:openInputStream|openOutputStream|query)\s*\('),
    ('cursor', r'\b(?:Cursor|SQLiteDatabase)\b'),
    ('listener', r'(?:registerReceiver|registerListener|addListener|addObserver|registerContentObserver|'
                 r'setOnCompletionListener|setOnErrorListener|requestLocationUpdates)\s*\('),
    ('media', r'(?:MediaPlayer|MediaRecorder|SoundPool|AudioRecord|AudioTrack)\s*\('),
    ('executor', r'(?:Executors\.|newSingleThreadExecutor|newFixedThreadPool)'),
]
CLOSERS = re.compile(r'\.use\s*\{|\.close\(\)|\.unregister|unregisterReceiver|\.release\(\)|\.cancel\(\)|'
                     r'\.stop\(\)|removeListener|removeObserver|stopSelf|\.recycle\(\)')


def fun_span(rel, ln):
    """enclosing fun body [start,end] line numbers, or None."""
    ls = code[rel].splitlines()
    start = None
    for i in range(ln - 1, -1, -1):
        if re.match(r'\s*(?:@\w+\s*)*(?:\w+\s+)*fun\s+\w+', ls[i]):
            start = i
            break
    if start is None:
        return None
    depth = 0
    opened = False
    for i in range(start, min(len(ls), start + 400)):
        depth += ls[i].count('{') - ls[i].count('}')
        if '{' in ls[i]:
            opened = True
        if opened and depth <= 0:
            return (start + 1, i + 1)
    return (start + 1, min(len(ls), start + 400))


leaks = []
for rel in main_files:
    ls = code[rel].splitlines()
    for ln, l in enumerate(ls, 1):
        for kind, pat in LEAK:
            if not re.search(pat, l):
                continue
            if CLOSERS.search(l):
                continue
            span = fun_span(rel, ln)
            body = '\n'.join(ls[span[0] - 1:span[1]]) if span else l
            closed = bool(CLOSERS.search(body)) or bool(CLOSERS.search(code[rel]))
            leaks.append(dict(path=rel, line=ln, kind=kind, closed=closed,
                              span=('%d-%d' % span) if span else '', src=l.strip()[:90]))
            break

# ---------------------------------------------------------------- write TSV
def fmt_mb(b):
    return round(b / (1024.0 * 1024.0), 2)


for d in sorted(dead, key=lambda x: (x['file'], x['line'])):
    add('1-dead-code', owner_of(d['file'], own), d['file'], d['line'],
        ('%s %s' % (d['kind'], d['name'])).strip(),
        dict(lines=0, refs=d['refs'], aux_refs=d['aux'], size_bytes=0, size_mb=0.0),
        'scope=%s refs_in_scope=%d aux_refs=%d test_refs=%d' % (
            'member' if d['container'] else ('private' if d['private'] else 'top-level'),
            d['refs'], d['aux'], d['test_refs']))
for rel, tops, ln in dead_file_rows:
    add('1-dead-code-file', owner_of(rel, own), rel, 0, 'FILE',
        dict(lines=ln, refs=0, aux_refs=0, size_bytes=0, size_mb=0.0),
        'no inbound reference to any of %d top-level decls' % tops)
for d in test_only:
    add('1b-test-only', owner_of(d['file'], own), d['file'], d['line'],
        '%s %s' % (d['kind'], d['name']),
        dict(lines=0, refs=d['refs'], aux_refs=d['aux'], size_bytes=0, size_mb=0.0),
        'referenced only from tests; ships in the APK')

for rel, size, state, readers, tmpl in sorted(asset_rows, key=lambda x: -x[1]):
    if state in ('zero-ref', 'pin-only'):
        add('2-dead-asset' if state == 'zero-ref' else '2-pin-only-asset',
            owner_of('app/src/main/assets/' + rel, own), 'app/src/main/assets/' + rel, 0,
            os.path.basename(rel), dict(lines=0, refs=0, aux_refs=0, size_bytes=size, size_mb=fmt_mb(size)),
            ('no literal path and no template match in %d Kotlin files' % len(main_files)) if state == 'zero-ref'
            else 'named only in Integrity.kt pin list; no reader file names it and no template builds it (tmpl=%s)' % (tmpl,))

for d in dep_rows:
    if d['conf'] == 'project':
        add('3-dep-module', owner_of(d['module'], own), d['module'], d['line'], d['coord'],
            dict(lines=0, refs=0, aux_refs=0, size_bytes=0, size_mb=0.0), 'module dependency')
    elif not d['imports']:
        add('3-dep-unused', owner_of(d['module'], own), d['module'], d['line'], d['coord'],
            dict(lines=0, refs=0, aux_refs=0, size_bytes=0, size_mb=0.0),
            'zero import across %d kt files' % len(main_files + test_files))
    else:
        add('3-dep-used', owner_of(d['module'], own), d['module'], d['line'], d['coord'],
            dict(lines=0, refs=len(d['imports']), aux_refs=0, size_bytes=0, size_mb=0.0),
            'imports: ' + ', '.join(d['imports'][:4]))

for tag, blocks in (('4-dup-exact', dup_exact), ('4-dup-near', dup_near)):
    for L, first, others, l1, l2, span, meta in blocks[:120]:
        locs = ' | '.join('%s:%d' % (r_, ln_) for r_, ln_ in meta[:4])
        add(tag, owner_of(first[0], own), first[0], l1, 'block',
            dict(lines=l2 - l1 + 1, refs=1 + len(others), aux_refs=0, size_bytes=0, size_mb=0.0),
            'tokens=%d copies=%d at %s' % (L, 1 + len(others), locs))

for kind, rel, ln, txt in layer_viol:
    add('5-layer-violation', owner_of(rel, own), rel, ln, kind,
        dict(lines=0, refs=0, aux_refs=0, size_bytes=0, size_mb=0.0), txt)

for b in big:
    add('6-big-file', owner_of(b['path'], own), b['path'], 0, 'FILE',
        dict(lines=b['lines'], refs=0, aux_refs=0, size_bytes=0, size_mb=0.0),
        'layer=%s composables=%d funs=%d classes=%d arabic_literals=%d raw_io=%d' % (
            b['layer'], b['composables'], b['funs'], b['classes'], b['arabic'], b['io']))

for l in leaks:
    add('7-leak-' + l['kind'], owner_of(l['path'], own), l['path'], l['line'],
        ('closed' if l['closed'] else 'NO-CLOSE'),
        dict(lines=0, refs=0, aux_refs=0, size_bytes=0, size_mb=0.0),
        'fun_span=%s src=%s' % (l['span'], l['src']))

for rel, n in sorted(arabic.items(), key=lambda x: -x[1]):
    if rel in main_set:
        add('8-arabic-literal', owner_of(rel, own), rel, 0, 'file',
            dict(lines=lines[rel], refs=n, aux_refs=0, size_bytes=0, size_mb=0.0),
            'arabic_literals=%d example=%s' % (n, (arabic_ex[rel][0] if arabic_ex[rel] else '')))


COLS = ['category', 'owner', 'path', 'line', 'symbol', 'lines', 'refs', 'aux_refs',
        'size_bytes', 'size_mb', 'note']
with open('/tmp/an/CLEANUP_INVENTORY.tsv', 'w', encoding='utf-8') as f:
    f.write('\t'.join(COLS) + '\n')
    for r in ROWS:
        f.write('\t'.join(str(r.get(c, '')) for c in COLS) + '\n')

# ---------------------------------------------------------------- summary
summ = dict(
    commit=os.popen('git -C %s log -1 --format=%%H' % ROOT).read().strip(),
    main_kt=len(main_files), test_kt=len(test_files), main_lines=sum(lines[r] for r in main_files),
    test_lines=sum(lines[r] for r in test_files),
    decls=len(all_decls),
    dead_total=len(dead), dead_fun=len([d for d in dead if d['kind'] == 'fun']),
    dead_class=len([d for d in dead if d['kind'] in ('class', 'object', 'interface')]),
    dead_val=len([d for d in dead if d['kind'] in ('val', 'var')]),
    dead_file=len(dead_file_rows), test_only=len(test_only),
    assets_total=len(assets), assets_bytes=sum(s for _, s in assets),
    assets_zero=len([a for a in asset_rows if a[2] == 'zero-ref']),
    assets_zero_bytes=sum(a[1] for a in asset_rows if a[2] == 'zero-ref'),
    assets_tmpl=len([a for a in asset_rows if a[2] == 'template']),
    assets_pin_only=len([a for a in asset_rows if a[2] == 'pin-only']),
    assets_pin_only_bytes=sum(a[1] for a in asset_rows if a[2] == 'pin-only'),
    assets_reader=len([a for a in asset_rows if a[2] == 'reader']),
    dep_total=len([d for d in dep_rows if d['conf'] != 'project']),
    dep_unused=len([d for d in dep_rows if d['conf'] != 'project' and not d['imports']]),
    dup_exact_blocks=len(dup_exact), dup_near_blocks=len(dup_near),
    dup_exact_lines=sum(b[4] - b[3] + 1 for b in dup_exact),
    layers={k: len(v) for k, v in layer_files.items()},
    layer_viol=collections.Counter(v[0] for v in layer_viol),
    big_files=len(big), big_lines=sum(b['lines'] for b in big),
    leaks=len(leaks), leaks_open=len([l for l in leaks if not l['closed']]),
    leak_kinds=collections.Counter(l['kind'] for l in leaks),
    arabic_files=len([r for r in arabic if r in main_set]),
    arabic_total=sum(n for r, n in arabic.items() if r in main_set),
    aux_files=aux_files,
)
with open('/tmp/an/summary.json', 'w', encoding='utf-8') as f:
    json.dump(summ, f, ensure_ascii=False, indent=1, default=str)
print(json.dumps(summ, ensure_ascii=False, indent=1, default=str))
print('rows=%d -> /tmp/an/CLEANUP_INVENTORY.tsv' % len(ROWS))
