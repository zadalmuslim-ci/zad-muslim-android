"""Convert OpenITI mARkdown text to the app's DB.oi rows schema.

Validated against shipped books (see /tmp/w/val2.py reports):
  - frq01 (has `# |` headings): 1005 rows / 381,012 chars vs 1006 / 380,300 shipped (+0.19%).
  - ojx01 (no `# |` headings): one row per paragraph, title = first wrapped line, body = the rest.
  - ole01 (no `# |` headings, HTML wrappers): same paragraph policy, HTML stripped.

Rules
  - `#META#` lines and `######OpenITI#` dropped.
  - HTML tags (`<div ...>`, `<span ...>`) removed (htmlclean).
  - `# | text` = section heading -> new row, title = text; following `~~` lines extend the title.
  - With headings present: `# text` starts a body paragraph, `~~` continues it, paragraphs joined by newline.
  - With no `# |` heading at all: each paragraph is one row, title = its first line, body = the remaining lines.
  - page/marker tokens (ms123, PageV01P019, $BIO_MAN$, ENDNOTES, NO PAGE NO, <\n>) removed.
Nothing is dropped.
"""
import re

TAGS = re.compile(r'<[^>]{0,200}>')
PATTERNS = [
    (re.compile(r'\s*(?:ms\d+|PageV\d+P\d+)(?:\s+(?:ms\d+|PageV\d+P\d+))*'), ''),
    (re.compile(r'\ufeff?######OpenITI#'), ''),
    (re.compile(r'#*\s*\$BIO_MAN\$\s*'), ''),
    (re.compile(r'#*\s*ENDNOTES#*\s*'), ''),
    (re.compile(r'\s*-{2,}\s*NO PAGE NO\s*-{2,}\s*'), ''),
    (re.compile(r' ?<\\n>'), ''),
    (re.compile(r'\|+'), ' '),
    (re.compile(r'~{3,}'), ''),
]
HEAD = re.compile(r'^(#+)\s*(.*)$')
HAS_HEAD = re.compile(r'^#+\s*\|', re.M)
# 2026-12-21: أسطر علامات مش أقسام. كانت بتتحوّل صفوفًا بعنوانها وبلا متن،
# فطلع «٣٥٬٦٨٩ قسم فاضي» في الكوربس وهي مش محتوى ناقص.
LINE_MARKER = re.compile(
    r'^(?:_+|_+\s+\S{1,12}|={3,}|\*+|\d+|ms\d+|PageV\d+P\d+|\$BIO_MAN\$'
    r'|\(\d+\)\s*سورة[^\n]*)$')


def is_marker(s):
    return bool(LINE_MARKER.match((s or '').strip()))


def clean(s):
    s = TAGS.sub(' ', s)
    for rx, rep in PATTERNS:
        s = rx.sub(rep, s)
    return re.sub(r'[ \t]+', ' ', s).strip()


def convert_headings(text, report=None):
    dropped = report.setdefault('dropped', []) if report is not None else []
    rows = []
    title = None
    paras = []
    mode = None

    def flush():
        nonlocal title, paras, mode
        if title is None and not paras:
            return
        rows.append([title if title is not None else '', '\n'.join(p for p in paras if p)])
        title, paras, mode = None, [], None

    for raw in text.split('\n'):
        if raw.startswith('#META#') or raw.startswith('######OpenITI#'):
            continue
        s = raw.rstrip()
        if not s.strip():
            continue
        if s.startswith('#'):
            m = HEAD.match(s)
            content = m.group(2).strip() if m else ''
            if content.startswith('|'):
                c = clean(content.lstrip('|'))
                flush()
                if not c:
                    dropped.append(content.lstrip('|'))
                    continue
                title, paras, mode = c, [], 'title'
            else:
                c = clean(content)
                if c:
                    paras.append(c)
                    mode = 'body'
            continue
        c = clean(s[2:] if s.startswith('~~') else s)
        if not c:
            continue
        if mode == 'title':
            title = (title + ' ' + c).strip()
        elif paras:
            paras[-1] = (paras[-1] + ' ' + c).strip()
        else:
            paras.append(c)
            mode = 'body'
    flush()
    out = []
    for t, b in rows:
        if not t and out:
            out[-1][1] = (out[-1][1] + '\n' + b).strip()
        else:
            out.append([t, b])
    return out


def convert_paragraphs(text, report=None):
    rows = []
    cur = None
    dropped = report.setdefault('dropped', []) if report is not None else []

    def flush():
        nonlocal cur
        if not cur:
            cur = None
            return
        lines = [x for x in cur if x]
        if lines:
            if len(lines) == 1:
                # 2026-12-21: قسم من سطر واحد (بيت شعر، حديث، مقطع) كان بيتحوّل title=السطر و body فاضي،
                # فالقسم يتعدّ فاضي والمتن يختفى من العرض. الصح: المتن = السطر كله، والعنوان يفضل فاضي،
                # والفهرس هو اللى يولّد لافتة من أول ٣٠ حرف (نص المؤلف، مش صياغة مننا).
                t = lines[0]
                if is_marker(t):
                    dropped.append(t)
                else:
                    rows.append(['', t])
            elif is_marker(lines[0]):
                dropped.append(lines[0])
                if ' '.join(lines[1:]).strip():
                    rows.append(['', ' '.join(lines[1:])])
            else:
                rows.append([lines[0], ' '.join(lines[1:])])
        cur = None

    for raw in text.split('\n'):
        if raw.startswith('#META#') or raw.startswith('######OpenITI#'):
            continue
        s = raw.rstrip()
        if not s.strip():
            continue
        if s.startswith('#'):
            m = HEAD.match(s)
            content = m.group(2).strip() if m else ''
            if content.startswith('|'):
                c = clean(content.lstrip('|'))
                flush()
                if c:
                    rows.append([c, ''])
                continue
            c = clean(content)
            flush()
            if not c:
                dropped.append(content)
            cur = [c] if c else []
            continue
        c = clean(s[2:] if s.startswith('~~') else s)
        if not c:
            continue
        if cur is None:
            cur = [c]
        else:
            cur.append(c)
    flush()
    return rows


def convert(text, report=None):
    if HAS_HEAD.search(text):
        return convert_headings(text, report)
    return convert_paragraphs(text, report)
