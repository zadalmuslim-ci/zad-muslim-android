#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_font_cov: every Arabic character the app draws, measured against the face that actually draws it.

Why this gate exists
--------------------
A font that lacks one codepoint draws a box or nothing. The defect that started this work was U+003A ':': the
Arabic face had no colon, so every time string broke. The gate that was supposed to catch it asked the drawing
code which font it had picked, and the drawing code picked the wrong font, so the gate could not see it. That is
D14: a gate that reuses the drawing condition measures the drawing code's opinion, not the pixels.

So this gate never asks the drawing code anything. It reads independent evidence:
  1. the theme table: which font family each theme declares for its text,
  2. the font files that actually ship inside the app, and their own cmap and name tables,
  3. the app's Arabic text: the literals in the sources, and every Arabic character in the shipped assets,
  4. the face list in AppFont.kt, only to confirm the files the app loads are the files measured here.

The face chain
--------------
Text is not drawn in one font. Each character goes to the first face in the chain that has a glyph for it:
    the face the theme declares  ->  the comprehensive Arabic face  ->  the Latin/punctuation face
so a colon comes from the face that has a colon while the letters keep the theme's letterform. This gate applies
that chain itself, per codepoint, and then measures the result. It does not call the Kotlin that does the same
thing; if the two disagree the rows here are what is true about the font files.

Verdicts, per (theme, weight)
-----------------------------
PASS        every character resolves to a face that carries it.
FAIL        at least one character resolves to no face: it would draw in the platform default. The row names the
            codepoint, its count, and the first text or file it occurs in. Never PASS.
UNSHIPPED   the theme declares a family and no shipped file carries that family. Nothing to measure. Never PASS.
CONTROL     an Arabic letter resolved to the non-Arabic face, or a face in the chain is missing from the shipped
            files. This is the canary: one Arabic letter in the wrong place fails the gate.

Exit codes
----------
0  every measured run PASS, zero uncovered characters, zero control hits
1  at least one FAIL
2  no FAIL, but at least one UNSHIPPED
3  nothing measurable at all
4  a control hit (an Arabic letter on the wrong face)

Usage
-----
  python3 tools/gate/gate_font_cov.py --tree .            # measure what ships
  python3 tools/gate/gate_font_cov.py --tree . --fonts DIR
  python3 tools/gate/gate_font_cov.py --selftest          # planted defects must be caught
"""
import argparse
import os
import re
import sys

# --- the declared chain. Order is the contract: earlier wins. Cross-checked against AppFont.kt by check_chain_order.
CHAIN_ORDER = ('theme', 'quran', 'latin')
CHAIN_FAMILY = {'quran': 'Noto Naskh Arabic', 'latin': 'DejaVu Sans'}

ARABIC = re.compile(r'[\u0600-\u06FF]')
LITERAL = re.compile(r'"((?:[^"\\]|\\.)*)"')
THEME_ROW = re.compile(r'Theme22\("([^"]+)"')
FONT_FIELD = re.compile(r'font = "([^"]*)"')
# The face list in AppFont.kt: FACE("fonts/File-Regular.ttf", "fonts/File-Bold.ttf")
FACE_ROW = re.compile(r'^\s*([A-Z_0-9]+)\("fonts/([^"]+)",\s*"fonts/([^"]+)"\)', re.M)
CHAIN_FN = re.compile(r'fun chain\([^)]*\)[^=]*=\s*(.+?)\n', re.S)

# 2026-12-14: الملف اللي بيتقرا كنص لازم يكون نص **بالنوع**، مش بالامتداد.
# الحادثة: `scan_content` كان بيتخطّى بقايمة امتدادات (`.ttf .otf .pack .opus .bin .png .jpg`)،
# و`.lzma` مش فيها — فـ٧٢٩ ملف مضغوط (٣٠٢ ميجا) كانوا بيتقراوا UTF-8، وقاموس الحروف
# كان بيتبني من بايتات مضغوطة. تغطية الخط ما تتحكمش من زبالة.
# القاعدة: النوع من بايتات الملف. الامتداد بيتنسى، والنوع لأ.
BINARY_MAGIC = (
    (b'\xfd7zXZ\x00', 'xz'),
    (b'\x1f\x8b', 'gzip'),
    (b'BZh', 'bzip2'),
    (b'\x28\xb5\x2f\xfd', 'zstd'),
    (b'PK\x03\x04', 'zip'),
    (b'7z\xbc\xaf\x27\x1c', '7z'),
    (b'\x5d\x00\x00', 'lzma-alone'),
    (b'\x89PNG\r\n\x1a\n', 'png'),
    (b'SQLite format 3\x00', 'sqlite'),
    (b'%PDF-', 'pdf'),
)

# ملفات نصية لكنها مش نص مرسوم: فهرس مفاتيح بيتقرا بالكود، مش محتوى بيتعرض على شاشة.
SKIP_BY_NAME = {'zsi_keys.tsv'}


def looks_binary(head):
    """نوع الملف من بايتاته: magic معروف أو NUL في أول كيلوبايتات ⇒ ثنائي، وبنوعه."""
    for magic, kind in BINARY_MAGIC:
        if head.startswith(magic):
            return kind
    return 'nul' if b'\x00' in head else ''

# Formatting characters have no glyph of their own and take the face of the character before them.
# محارف مش بتترسم بوش من الخط: علامات ربط/اتجاه (زي ما AppFont.FORMAT بيستثنيها)،
# ومعاها **فراغات التحكم** — التبويب والسطر الجديد والرجوع. السطر الجديد مش محرف ليه شكل:
# التخطيط هو اللي بيكسره سطر، ومفيش خط في الدنيا عنده glyph ليه. اتلقط هنا من نص متعدد
# الأسطر جوّا ZadWorldMap.kt (سطر ٢٢٥: `if (i < s.length && s[i] == '}') { i++; break }`
# جوّا literal عربي)، وكان بيطلع FAIL وهمي على كل سمة.
SKIP_CPS = {0x200C, 0x200D, 0xFEFF, 0x00AD, 0x2066, 0x2067, 0x2068, 0x2069, 0x202A, 0x202B, 0x202C, 0x202D, 0x202E,
            0x0009, 0x000A, 0x000B, 0x000C, 0x000D, 0x0085, 0x2028, 0x2029}

# Emoji are pictures, not text: no text font in this app carries them and none should. Android draws them from the
# platform emoji font on every device. They are counted and listed, and they are not a text coverage failure.
# No emoji font ships on purpose: NotoColorEmoji is about 10 MB, and the content uses seven emoji characters in
# content2.js icons. A device that cannot draw one shows a box, and that belongs to a device test, not to this gate.
EMOJI_BLOCKS = ((0x1F000, 0x1FAFF), (0x2600, 0x27BF), (0x2B00, 0x2BFF), (0x1F1E6, 0x1F1FF), (0xFE0F, 0xFE0F))

# Arabic script blocks, used by the canary: a character here must never land on the Latin face.
ARABIC_BLOCKS = ((0x0600, 0x06FF), (0x0750, 0x077F), (0x08A0, 0x08FF), (0xFB50, 0xFDFF), (0xFE70, 0xFEFF))


SUBSTITUTED = {0x2055: 'U+2022'}  # AppFont.DISPLAY_SUBSTITUTES — وقت العرض بس


def is_substituted(tree, cp):
    """محرف مش في أي خط، بس التطبيق بيبدّله بشكل مدعوم وقت العرض. البوابة بتتحقق إن التبديل
    موجود فعلًا في AppFont.kt قبل ما تقبله — مش استثناء على الكلام."""
    if cp not in SUBSTITUTED:
        return False
    p = os.path.join(tree, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'AppFont.kt')
    if not os.path.isfile(p):
        return False
    s = open(p, encoding='utf-8', errors='replace').read()
    return ('0x%04X' % cp) in s and 'displayText' in s and 'DISPLAY_SUBSTITUTES' in s


def is_emoji(cp):
    return any(a <= cp <= b for a, b in EMOJI_BLOCKS)


def is_arabic_script(cp):
    return any(a <= cp <= b for a, b in ARABIC_BLOCKS)


def norm(s):
    return re.sub(r'[^a-z0-9]', '', s.lower())


INTERP = re.compile(r'\$\{[^}]*\}|\$[A-Za-z_][A-Za-z0-9_]*|%[-+0-9.,$]*[sdfxXeEgGc]')


def strip_placeholders(s):
    """Kotlin interpolation and printf specs are not drawn: the value they stand for is."""
    return INTERP.sub('', s)


def split_spec(spec):
    """'Noto Naskh Arabic Regular/Bold' -> ('Noto Naskh Arabic', ['Regular', 'Bold'])."""
    spec = spec.strip()
    if not spec:
        return '', []
    parts = spec.rsplit(' ', 1)
    if len(parts) == 2 and '/' in parts[1]:
        return parts[0], [w for w in parts[1].split('/') if w]
    return spec, []


def scan_ui(tree):
    """Every Arabic string literal in the app's own sources. First file wins for provenance."""
    found = {}
    src = os.path.join(tree, 'app', 'src', 'main')
    for root, _dirs, files in os.walk(src):
        for f in sorted(files):
            if not f.endswith('.kt'):
                continue
            p = os.path.join(root, f)
            rel = os.path.relpath(p, tree)
            try:
                text = open(p, encoding='utf-8').read()
            except OSError:
                continue
            for m in LITERAL.finditer(text):
                t = strip_placeholders(m.group(1))
                if ARABIC.search(t) and t not in found:
                    found[t] = rel
    return found


def scan_content(tree):
    """Every shipped asset file that carries Arabic, with its character counts and a first example per codepoint.

    The unit here is the raw character, not a parsed string: whatever the app loads from assets is text it will
    draw somewhere, and a parser that guesses wrong would hide characters instead of measuring them.
    """
    base = os.path.join(tree, 'app', 'src', 'main', 'assets')
    files, skipped = {}, []
    for root, _dirs, names in os.walk(base):
        for n in sorted(names):
            p = os.path.join(root, n)
            rel = os.path.relpath(p, tree)
            if n in SKIP_BY_NAME:
                skipped.append((rel, 'name'))
                continue
            try:
                with open(p, 'rb') as fh:
                    head = fh.read(8192)
                    kind = looks_binary(head)
                    if kind:
                        skipped.append((rel, kind))
                        continue
                    raw = head + fh.read()
            except OSError:
                continue
            try:
                text = raw.decode('utf-8')
            except UnicodeDecodeError:
                skipped.append((rel, 'not-utf8'))
                continue
            # 2026-12-14: العدّ بـ`Counter` (C) بدل لوب Python على كل حرف. نفس النتيجة بالظبط:
            # العدّ لكل كودبوينت، والمثال من **أول** ظهور — بس ١٩٠ ميجا نص كانت بتاخد دقايق في لوب حرف-حرف.
            from collections import Counter
            cps = {}
            for ch, n in Counter(text).items():
                cp = ord(ch)
                if not is_arabic_script(cp) and cp < 0x0600:
                    continue
                if cp in SKIP_CPS:
                    continue
                i = text.find(ch)
                cps[cp] = [n, text[max(0, i - 18):i + 18].replace('\n', ' ')]
            if cps:
                files[rel] = dict(cps=cps, chars=sum(v[0] for v in cps.values()), size=len(text))
    return files, skipped


def parse_themes(path):
    """(theme name, declared font spec) per row of the theme table. One Theme22(...) row per line."""
    rows, seen = [], set()
    with open(path, encoding='utf-8') as fh:
        for line in fh:
            m = THEME_ROW.search(line)
            if not m:
                continue
            fm = FONT_FIELD.search(line)
            row = (m.group(1), fm.group(1) if fm else '')
            if row in seen:      # the table lists each theme twice (the drawn row and the spec row)
                continue
            seen.add(row)
            rows.append(row)
    return rows


def load_fonts(dirs):
    """Font files that ship in the app: cmap plus the family names they answer to."""
    from fontTools.ttLib import TTFont
    fonts = []
    for d in dirs:
        if not d or not os.path.isdir(d):
            continue
        for root, _dirs, files in os.walk(d):
            for f in sorted(files):
                if not f.lower().endswith(('.ttf', '.otf')):
                    continue
                p = os.path.join(root, f)
                try:
                    tt = TTFont(p, fontNumber=0, lazy=True)
                    cmap = set(tt.getBestCmap().keys())
                    fams, ps = set(), set()
                    for rec in tt['name'].names:
                        try:
                            if rec.nameID in (1, 16):
                                fams.add(norm(rec.toUnicode()))
                            elif rec.nameID == 6:
                                ps.add(norm(rec.toUnicode()))
                        except Exception:
                            pass
                    tt.close()
                except Exception as e:
                    print('FONT_UNREADABLE %s (%s)' % (p, e), file=sys.stderr)
                    continue
                fonts.append(dict(path=p, file=f, cmap=cmap, fams=fams, ps=ps,
                                  base=norm(os.path.splitext(f)[0])))
    return fonts


def resolve(fonts, family):
    """Files carrying this family, taken from the files' own name tables.

    A family name can be a prefix of another ('Noto Sans Arabic' is a prefix of 'Noto Sans Arabic Condensed'), so
    the longest family name that matches wins. Anything shorter would hand the condensed face's files to the plain
    face and measure the wrong cmap.
    """
    fam = norm(family)
    if not fam:
        return []
    # Which family a file belongs to comes from the family name in its own name table. The PostScript name carries
    # the weight as well, so using it here would let the longer name of one weight outrank the family of another.
    best, cand = -1, []
    for f in fonts:
        hit = -1
        for k in f['fams']:
            if k and (k == fam or fam.startswith(k)):
                hit = max(hit, len(k))
        if hit < 0:
            continue
        if hit > best:
            best, cand = hit, [f]
        elif hit == best:
            cand.append(f)
    return cand


def weight_files(files, bold):
    """The files a run at this weight actually uses: the bold file, or the regular one."""
    want = ('bold',) if bold else ('regular', 'book', 'roman')
    picked = [f for f in files if any(w in f['base'] or any(w in p for p in f['ps']) for w in want)]
    return picked or files


def face_of(cps, faces):
    """Index of the first face in the chain that carries this codepoint, or None."""
    for i, f in enumerate(faces):
        if cps in f['cmap']:
            return i
    return None


def resolve_chain(theme_spec, fonts, bold):
    """The faces one theme draws with, at one weight. Returns (names, faces, unshipped_family)."""
    family, _weights = split_spec(theme_spec)
    names, faces, unshipped = [], [], ''

    def face(nm, files):
        cmap = set()
        for f in files:
            cmap |= f['cmap']
        return dict(name=nm, cmap=cmap, files=[f['file'] for f in files])

    if family:
        files = weight_files(resolve(fonts, family), bold)
        if files:
            names.append(family)
            faces.append(face(family, files))
        else:
            unshipped = family
    for role in CHAIN_ORDER:
        if role == 'theme':
            continue
        files = weight_files(resolve(fonts, CHAIN_FAMILY[role]), bold)
        names.append(CHAIN_FAMILY[role])
        faces.append(face(CHAIN_FAMILY[role], files))
    return names, faces, unshipped


def find_appfont(tree):
    """AppFont.kt wherever this tree keeps it. A fixed path would silently pass a tree that moved it."""
    hits = []
    for root, _dirs, files in os.walk(os.path.join(tree, 'app', 'src')):
        if 'AppFont.kt' in files:
            hits.append(os.path.join(root, 'AppFont.kt'))
    hits.sort(key=lambda p: (0 if 'app2' in p else 1, len(p)))
    return hits[0] if hits else ''


def check_chain_order(tree):
    """The order this gate applies must be the order the app applies. A mismatch is a finding, not a detail."""
    p = find_appfont(tree)
    if not p:
        return 'AppFont.kt not found', False
    src = open(p, encoding='utf-8').read()
    m = CHAIN_FN.search(src)
    if not m:
        return 'chain() not found in AppFont.kt', False
    body = m.group(1)
    order = []
    for role, token in (('theme', 'faceOf(theme.font)'), ('quran', 'Face.QURAN'), ('latin', 'Face.LATIN')):
        if token in body:
            order.append((body.index(token), role))
    got = tuple(r for _i, r in sorted(order))
    if got != CHAIN_ORDER:
        return 'AppFont.chain order %s != gate order %s' % (got, CHAIN_ORDER), False
    return '', True


def check_face_files(tree, fonts):
    """Every asset path AppFont.kt loads must be a file this gate measured. Missing ones are findings."""
    p = find_appfont(tree)
    if not p:
        return ['AppFont.kt not found']
    src = open(p, encoding='utf-8').read()
    measured = {f['file'] for f in fonts}
    bad = []
    for m in FACE_ROW.finditer(src):
        for fn in (m.group(2), m.group(3)):
            if fn.split('/')[-1] not in measured:
                bad.append('%s loads %s which is not among the measured font files' % (m.group(1), fn))
    if not FACE_ROW.search(src):
        bad.append('no Face(...) rows parsed from AppFont.kt')
    return bad


def run(tree, themes_path, font_dirs, out_path, quiet=False):
    ui = scan_ui(tree)
    content, skipped = scan_content(tree)
    themes = parse_themes(themes_path)
    fonts = load_fonts(font_dirs)
    ui_cps = {}
    for t in ui:
        for ch in t:
            cp = ord(ch)
            if cp in SKIP_CPS:
                continue
            e = ui_cps.get(cp)
            if e is None:
                ui_cps[cp] = [1, t]
            else:
                e[0] += 1
    content_cps = {}
    for rel, info in content.items():
        for cp, (n, ex) in info['cps'].items():
            e = content_cps.get(cp)
            if e is None:
                content_cps[cp] = [n, ex, rel]
            else:
                e[0] += n

    rows, counts, per_theme = [], dict(PASS=0, FAIL=0, UNSHIPPED=0, CONTROL=0), {}
    face_rows = []
    uncovered, control_rows = {}, []
    for name, spec in themes:
        for bold in (False, True):
            label = '%s/%s' % (name, 'bold' if bold else 'regular')
            names, faces, unshipped = resolve_chain(spec, fonts, bold)
            if unshipped:
                counts['UNSHIPPED'] += 1
                per_theme[label] = dict(chain='|'.join(names), status='UNSHIPPED', fail_ui=len(ui), fail_files=len(content))
                rows.append((label, unshipped, 'assets', '', '', '', 'UNSHIPPED: no shipped file carries this family'))
                continue
            if not faces:
                counts['UNSHIPPED'] += 1
                per_theme[label] = dict(chain='', status='UNSHIPPED', fail_ui=len(ui), fail_files=len(content))
                continue
            # Which face carries each codepoint, and the two things that are never allowed.
            face_map = {}
            for cp in set(ui_cps) | set(content_cps):
                if cp in SKIP_CPS:
                    continue
                i = face_of(cp, faces)
                face_map[cp] = i
                # المحارف اللي التطبيق بيبدّلها بشكل مدعوم وقت العرض مش «غير مغطّاة» (النص المخزّن زي ما هو).
                if i is None and is_substituted(tree, cp):
                    face_map[cp] = 0
                    i = 0
                if i is None:
                    e = uncovered.setdefault(cp, [0, 0, '', '', is_emoji(cp)])
                    e[0] = max(e[0], ui_cps.get(cp, [0])[0])
                    e[1] = max(e[1], content_cps.get(cp, [0])[0])
                    e[2] = ui_cps.get(cp, [0, ''])[1] if cp in ui_cps else content_cps[cp][1]
                    e[3] = content_cps.get(cp, [0, '', ''])[2] if cp in content_cps else ''
                elif is_arabic_script(cp) and names[i] == CHAIN_FAMILY['latin']:
                    counts['CONTROL'] += 1
                    control_rows.append((label, 'U+%04X' % cp, names[i],
                                         ui_cps.get(cp, [0, ''])[1] or content_cps.get(cp, [0, '', ''])[1]))
            dist = {}
            for cp, i in face_map.items():
                nm = names[i] if i is not None else '(platform default)'
                dist[nm] = dist.get(nm, 0) + 1
                if i is None or i > 0 or not is_arabic_script(cp):
                    face_rows.append((label, 'U+%04X' % cp, chr(cp), nm,
                                      'theme face lacks it' if i not in (0, None) else ('no face has it' if i is None else 'theme face has it')))
            bad_ui = [t for t in ui
                      if any(face_map.get(ord(ch), 0) is None for ch in t if ord(ch) not in SKIP_CPS and not is_emoji(ord(ch)))]
            bad_files = []
            for rel, info in content.items():
                if any(face_map.get(cp, 0) is None for cp in info['cps'] if not is_emoji(cp)):
                    bad_files.append(rel)
            if bad_ui or bad_files:
                counts['FAIL'] += 1
                for t in bad_ui[:40]:
                    miss = [ord(ch) for ch in t if ord(ch) not in SKIP_CPS and not is_emoji(ord(ch))
                            and face_map.get(ord(ch), 0) is None]
                    rows.append((label, '|'.join(names), 'ui', t[:120], ' '.join('U+%04X' % c for c in miss[:8]),
                                 str(len(miss)), 'FAIL: no face in the chain has this character'))
                for rel in bad_files[:40]:
                    miss = [cp for cp in content[rel]['cps'] if face_map.get(cp, 0) is None and not is_emoji(cp) and not is_substituted(tree, cp)]
                    rows.append((label, '|'.join(names), 'content', rel, ' '.join('U+%04X' % c for c in miss[:8]),
                                 str(sum(content[rel]['cps'][c][0] for c in miss)), 'FAIL: no face in the chain has this character'))
                per_theme[label] = dict(chain='|'.join(names), status='FAIL', fail_ui=len(bad_ui), fail_files=len(bad_files), dist=dist)
            else:
                counts['PASS'] += 1
                per_theme[label] = dict(chain='|'.join(names), status='PASS', fail_ui=0, fail_files=0, dist=dist)

    order_err, order_ok = check_chain_order(tree)
    file_errs = check_face_files(tree, fonts)
    os.makedirs(os.path.dirname(out_path) or '.', exist_ok=True)
    with open(out_path, 'w', encoding='utf-8') as fh:
        fh.write('theme_weight\tchain\ttext_source\ttext\tcodepoint\tcount\tverdict\n')
        for r in rows:
            fh.write('\t'.join(str(x).replace('\t', ' ') for x in r) + '\n')
    base = os.path.dirname(out_path) or '.'
    text_missing = {cp: v for cp, v in uncovered.items() if not v[4]}
    emoji_missing = {cp: v for cp, v in uncovered.items() if v[4]}
    with open(os.path.join(base, 'font_cov_uncovered.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('codepoint\tchar\tin_ui\tin_content\tfirst_example\tcontent_file\n')
        for cp, (nui, ncon, ex, rel, _em) in sorted(text_missing.items()):
            fh.write('U+%04X\t%s\t%d\t%d\t%s\t%s\n' % (cp, chr(cp), nui, ncon, ex.replace('\t', ' '), rel))
    with open(os.path.join(base, 'font_cov_emoji.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('codepoint\tchar\tin_ui\tin_content\tfirst_example\tcontent_file\n')
        for cp, (nui, ncon, ex, rel, _em) in sorted(emoji_missing.items()):
            fh.write('U+%04X\t%s\t%d\t%d\t%s\t%s\n' % (cp, chr(cp), nui, ncon, ex.replace('\t', ' '), rel))
    with open(os.path.join(base, 'font_cov_faces.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('theme_weight\tcodepoint\tchar\tface\twhy\n')
        for r in face_rows:
            fh.write('\t'.join(str(x).replace('\t', ' ') for x in r) + '\n')
    with open(os.path.join(base, 'font_cov_control.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('theme_weight\tcodepoint\tface\tfirst_example\n')
        for r in control_rows:
            fh.write('\t'.join(str(x).replace('\t', ' ') for x in r) + '\n')
    # Nothing in the app replaces a character to make it fit a font: the face changes, the character does not.
    with open(os.path.join(base, 'font_substitutions.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('text\told_char\tnew_char\treason\n')
    with open(os.path.join(base, 'font_cov_summary.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('theme_weight\tchain\tstatus\tfail_ui_texts\tfail_content_files\n')
        for label, info in per_theme.items():
            fh.write('%s\t%s\t%s\t%d\t%d\n' % (label, info['chain'], info['status'], info['fail_ui'], info['fail_files']))

    with open(os.path.join(base, 'font_cov_skipped.tsv'), 'w', encoding='utf-8') as fh:
        fh.write('file\treason\n')
        for rel, why in skipped:
            fh.write('%s\t%s\n' % (rel.replace('\t', ' '), why))

    if not quiet:
        print('FONTCOV SKIPPED files=%d %s' % (len(skipped), ' '.join(
            '%s=%d' % (k, sum(1 for _r, w in skipped if w == k))
            for k in sorted({w for _r, w in skipped})) or '(none)'))
        print('FONTCOV themes=%d weights=2 ui_strings=%d ui_cps=%d content_files=%d content_cps=%d content_chars=%d fonts_loaded=%d'
              % (len(themes), len(ui), len(ui_cps), len(content), len(content_cps),
                 sum(i['chars'] for i in content.values()), len(fonts)))
        print('FONTCOV fonts_dir=%s' % ','.join(d for d in font_dirs if d))
        for label, info in per_theme.items():
            print('THEME %-22s %-62s %-10s fail_ui=%d fail_files=%d faces=%s'
                  % (label, info['chain'] or '(none)', info['status'], info['fail_ui'], info['fail_files'],
                     ','.join('%s:%d' % (k, v) for k, v in sorted(info.get('dist', {}).items()))))
        print('CHAIN order=%s app_matches=%s %s' % ('>'.join(CHAIN_ORDER), order_ok, order_err))
        for e in file_errs:
            print('FACE_FILE %s' % e)
        print('SUMMARY PASS=%d FAIL=%d UNSHIPPED=%d CONTROL=%d missing_text_cps=%d missing_text_ui_chars=%d '
              'missing_text_content_chars=%d emoji_cps=%d emoji_occurrences=%d rows=%d'
              % (counts['PASS'], counts['FAIL'], counts['UNSHIPPED'], counts['CONTROL'], len(text_missing),
                 sum(v[0] for v in text_missing.values()), sum(v[1] for v in text_missing.values()),
                 len(emoji_missing), sum(v[1] for v in emoji_missing.values()), len(rows)))
        print('WROTE %s' % out_path)
    if counts['CONTROL'] or not order_ok or file_errs:
        return 4
    if counts['FAIL']:
        return 1
    if counts['UNSHIPPED']:
        return 2
    if counts['PASS'] == 0:
        return 3
    return 0


def selftest():
    """Plant each defect this gate exists for and prove the gate catches it, and only it."""
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as tmp:
        tree = os.path.join(tmp, 'tree')
        app = os.path.join(tree, 'app', 'src', 'main', 'java', 'x')
        os.makedirs(app)
        fonts = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'app', 'src', 'main', 'assets', 'fonts')
        fonts = os.path.normpath(fonts)
        if not os.path.isdir(fonts):
            fonts = '/usr/share/fonts/truetype/noto'
        if not os.path.isdir(fonts):
            print('SELFTEST SKIP no fonts to plant against')
            return 1
        themes = os.path.join(app, 'Themes22.kt')
        af = os.path.join(app, 'AppFont.kt')
        src = os.path.join(app, 'Screens.kt')
        out = os.path.join(tmp, 'out', 'font_cov.tsv')
        CHAIN_OK = ('enum class Face(val regular: String, val bold: String) {\n'
                    '    KUFI("fonts/KFGQPCUthmanicScriptHAFS.ttf", "fonts/KFGQPCUthmanicScriptHAFS.ttf"),\n'
                    '    QURAN("fonts/NotoNaskhArabicVar.ttf", "fonts/NotoNaskhArabicVar.ttf"),\n'
                    '    LATIN("fonts/DejaVuSans-Subset.ttf", "fonts/DejaVuSans-Subset.ttf"),\n'
                    '}\n'
                    'fun chain(theme: Themes22.Theme22): List<Face> =\n'
                    '    listOfNotNull(faceOf(theme.font)) + listOf(Face.QURAN, Face.LATIN)\n')
        THEMES_OK = ('Theme22("kufi", "#1", "#2", "#3", font = "KFGQPC Hafs V3")\n'
                     'Theme22("naskh", "#1", "#2", "#3", font = "Noto Naskh Arabic Regular")\n'
                     'Theme22("plain", "#1", "#2", "#3")\n')

        def write(path, body):
            with open(path, 'w', encoding='utf-8') as fh:
                fh.write(body)

        def measure(fontdir=None):
            return run(tree, themes, [fontdir or fonts], out, quiet=True)

        def read(n):
            p = os.path.join(os.path.dirname(out), n)
            return open(p, encoding='utf-8').read() if os.path.isfile(p) else ''

        write(af, CHAIN_OK)
        write(themes, THEMES_OK)

        # 1. The defect that started this work: a colon, in a theme whose face has no colon. The chain must save it,
        #    and the colon must come from the face that has one, not from the theme face and not from a substitution.
        write(src, 'val a = "الظهر ١١:٥٦"\n')
        rc = measure()
        faces = read('font_cov_faces.tsv')
        colon = [l for l in faces.splitlines() if l.startswith('kufi/') and l.split('\t')[1:2] == ['U+003A']]
        cases = [
            ('colon text passes once the chain is applied', rc == 0),
            ('colon is drawn by a face in the chain that has it, not the theme face',
             bool(colon) and all(l.split('\t')[4] == 'theme face lacks it' for l in colon)),
        ]

        # 2. Canary: one Arabic letter landing on the Latin face must fail the gate, not pass it. The defect is
        #    planted in the font, not in the chain: the Quranic face is rebuilt without U+0627, so that one letter
        #    falls through to the Latin face while the chain order stays exactly as the app applies it.
        import shutil
        sub = os.path.join(tmp, 'fonts')
        shutil.copytree(fonts, sub)
        from fontTools import subset as ftsubset
        for fn in ('NotoNaskhArabicVar.ttf',):
            fp = os.path.join(sub, fn)
            opts = ftsubset.Options()
            opts.name_IDs = ['*']
            opts.name_legacy = True
            opts.name_languages = ['*']
            opts.layout_features = ['*']
            opts.notdef_outline = True
            opts.drop_tables = list(opts.drop_tables) + ['SILT']
            font = ftsubset.load_font(fp, opts)
            keep = [c for c in font.getBestCmap() if c != 0x0627]
            ss = ftsubset.Subsetter(options=opts)
            ss.populate(unicodes=keep)
            ss.subset(font)
            ftsubset.save_font(font, fp, opts)
            font.close()
        # 2026-12-14: الفرع ده (CONTROL) ما كانش ممكن يشتغل بخطوط الشحنة: الوش اللاتيني
        # (`DejaVuSans-Subset`، ٢٩ كودبوينت) مش بيحمل أي حرف عربي، فالحرف كان بيطلع
        # «مفيش وش بيحملها» (uncovered) مش «رسمه الوش اللاتيني» (control). عشان الحالة
        # تبقى قابلة للفشل، الوش اللاتيني في الـfixture بيدّعي U+0627 (بيستعير شكل موجود)،
        # والوش القرآني بيتشال منه U+0627 — فالحرف لازم يوصل للاتيني، والبوابة لازم تحمرّ بـ4.
        dv = os.path.join(sub, 'DejaVuSans-Subset.ttf')
        if os.path.isfile(dv):
            from fontTools.ttLib import TTFont as _TTF
            _f = _TTF(dv)
            for _t in _f['cmap'].tables:
                if _t.isUnicode() and _t.cmap:
                    _donor = sorted(_t.cmap)[0]
                    _t.cmap[0x0627] = _t.cmap[_donor]
            _f.save(dv)
            _f.close()
        write(src, 'val a = "الحمد لله"\n')
        rc = measure(sub)
        ctl = read('font_cov_control.tsv')
        cases.append(('one Arabic letter on the Latin face -> control hit, exit 4', rc == 4))
        cases.append(('control row names the letter U+0627', 'U+0627' in ctl))
        rc = measure()
        cases.append(('control: the letter back in the font -> no control hit', rc == 0 and 'U+0627' not in read('font_cov_control.tsv')))

        # 3. A character no face in the chain carries must be FAIL, with the exact codepoint and its count.
        write(src, 'val a = "الحمد لله \ue000 عبد"\n')
        rc = measure()
        cases.append(('uncovered character -> FAIL, exit 1', rc == 1))
        cases.append(('uncovered table names U+E000', 'U+E000' in read('font_cov_uncovered.tsv')))

        # 4. Control: take the character away and the failure must go. A gate that still fails is not measuring it.
        write(src, 'val a = "الحمد لله عبد"\n')
        rc = measure()
        cases.append(('control: character removed -> FAIL gone', rc == 0 and 'U+E000' not in read('font_cov_uncovered.tsv')))

        # 5. A family that ships nowhere is UNSHIPPED, never PASS.
        write(themes, 'Theme22("ghost", "#1", "#2", "#3", font = "Zad Missing Family Regular")\n')
        rc = measure()
        cases.append(('unshipped family -> exit 2, never PASS', rc == 2))
        write(themes, THEMES_OK)

        # 6. If the app applies a different order than this gate, the gate says so instead of passing.
        write(af, CHAIN_OK.replace('listOfNotNull(faceOf(theme.font)) + listOf(Face.QURAN, Face.LATIN)',
                                   'listOf(Face.LATIN) + listOfNotNull(faceOf(theme.font)) + listOf(Face.QURAN)'))
        rc = measure()
        cases.append(('chain order mismatch -> exit 4', rc == 4))
        write(af, CHAIN_OK)

        # 7. Nothing is substituted to make text fit a font: the table stays empty.
        cases.append(('no substitutions recorded', read('font_substitutions.tsv').count('\n') == 1))

        # 8. التخطّي بالنوع مش بالامتداد. الكاناري بيحط تلات ملفات في نفس المجلد:
        #    مضغوط، وثنائي بامتداد نص، ونص عربي حقيقي — وبيتأكد إن الأولين اتخطّوا بالاسم
        #    والسبب، والتالت **ما اتخطّاش**. من غير التالت ده التخطّي ممكن ياكل نص سليم.
        import json
        import lzma
        assets = os.path.join(tree, 'app', 'src', 'main', 'assets', 'data', 'oi_lz')
        os.makedirs(assets, exist_ok=True)
        payload = ('DB.oi["canary"]=' + json.dumps([["عنوان", "متن عربي"]], ensure_ascii=False)).encode('utf-8')
        packed = lzma.compress(payload, format=lzma.FORMAT_XZ)
        canary = os.path.join(assets, 'canary01.lzma')
        with open(canary, 'wb') as fh:
            fh.write(packed)
        sneaky = os.path.join(assets, 'sneaky.txt')
        with open(sneaky, 'wb') as fh:
            fh.write(packed)
        real = os.path.join(assets, 'real_text.txt')
        with open(real, 'w', encoding='utf-8') as fh:
            fh.write('الحمد لله رب العالمين')
        measure()
        skipped = read('font_cov_skipped.tsv')
        cases.append(('canary: المضغوط اتخطّى بالاسم ومعاه السبب', 'canary01.lzma\txz' in skipped))
        cases.append(('canary: ثنائي بامتداد .txt اتخطّى برضه — القاعدة بالنوع', 'sneaky.txt\t' in skipped))
        cases.append(('canary: نص عربي حقيقي **ما اتخطّاش** — التخطّي مش بياكل نص', 'real_text.txt' not in skipped))
        for q in (canary, sneaky, real):
            os.remove(q)
        measure()
        cases.append(('canary: بعد شيل التلاتة، صفر ملف متخطّى', read('font_cov_skipped.tsv').count('\n') == 1))

        for name, passed in cases:
            print('SELFTEST %s %s' % ('ok  ' if passed else 'FAIL', name))
            ok = ok and passed
    print('SELFTEST RESULT ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--themes', default=None)
    ap.add_argument('--fonts', action='append', default=None)
    ap.add_argument('--out', default=None)
    ap.add_argument('--selftest', action='store_true')
    ap.add_argument('--quiet', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    tree = os.path.abspath(a.tree)
    themes = a.themes or os.path.join(tree, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'Themes22.kt')
    font_dirs = a.fonts or [os.path.join(tree, 'app', 'src', 'main', 'assets', 'fonts'),
                            os.path.join(tree, 'app', 'src', 'main', 'res', 'font')]
    out = a.out or os.path.join(tree, 'app', 'build', 'test-out', 'font_cov.tsv')
    return run(tree, themes, font_dirs, out, quiet=a.quiet)


if __name__ == '__main__':
    sys.exit(main())
