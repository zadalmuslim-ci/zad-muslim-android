#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_text_resolution: every `Text(...)` call in the app resolves to the app's own Text, with arguments it accepts.

Why this gate exists
--------------------
The font work replaced the app's text call with a project Text in the same package, and removed the
`import androidx.compose.material3.Text` that used to win. That makes one wide change with two ways to go wrong:
a file that keeps the old import silently keeps drawing in the platform font, and a call that passes an argument
the new signature does not have stops compiling. Both are checkable without a compiler, from the sources alone.

What it checks
--------------
1. every file that calls `Text(` sits in the package that declares the app's Text,
2. no file imports `androidx.compose.material3.Text`,
3. every named argument of every `Text(` call is a parameter the app's Text declares,
4. the first argument is never an AnnotatedString builder, which the app's Text does not take.

Exit codes: 0 all checks pass, 1 a finding, 3 nothing found to check.
Usage: python3 tools/gate/gate_text_resolution.py --tree .   |   --selftest
"""
import argparse
import os
import re
import sys

PKG = 'com.zadmuslim.app2'
APP_TEXT = os.path.join('app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'AppText.kt')
PARAMS = re.compile(r'^\s*(\w+)\s*:', re.M)


def read(p):
    with open(p, encoding='utf-8') as fh:
        return fh.read()


def signature_params(text):
    """Parameter names of `fun Text(` in AppText.kt."""
    i = text.index('fun Text(')
    j = i + len('fun Text(')
    depth = 1
    k = j
    while depth and k < len(text):
        if text[k] == '(':
            depth += 1
        elif text[k] == ')':
            depth -= 1
        k += 1
    body = text[j:k - 1]
    names = set()
    depth = 0
    cur = []
    for ch in body:
        if ch in '([<':
            depth += 1
        elif ch in ')]>':
            depth -= 1
        if ch == ',' and depth == 0:
            names.add(''.join(cur))
            cur = []
        else:
            cur.append(ch)
    names.add(''.join(cur))
    out = set()
    for n in names:
        m = PARAMS.match(n)
        if m:
            out.add(m.group(1))
    return out


def calls(src):
    """Every `Text(` call as (start, argument list), skipping the ones that are part of a declaration."""
    out = []
    for m in re.finditer(r'(?<![A-Za-z0-9_.])Text\(', src):
        start = m.start()
        line_start = src.rfind('\n', 0, start) + 1
        if 'fun Text(' in src[line_start:start + 9]:
            continue
        i = m.end()
        depth = 1
        buf = []
        while i < len(src) and depth:
            c = src[i]
            if c == '"':
                buf.append(c)
                i += 1
                while i < len(src) and src[i] != '"':
                    if src[i] == '\\':
                        buf.append(src[i])
                        i += 1
                    if i < len(src):
                        buf.append(src[i])
                        i += 1
                buf.append('"')
                i += 1
                continue
            if c in '([{':
                depth += 1
            elif c in ')]}':
                depth -= 1
                if not depth:
                    break
            if c == ',' and depth == 1:
                buf.append('\x00')
            else:
                buf.append(c)
            i += 1
        out.append((start, ''.join(buf).split('\x00')))
    return out


def spans_of(src, name):
    """(open, close) index of every `name(...)` call, string aware. Used to prove an argument sits inside a call."""
    out = []
    for m in re.finditer(r'(?<![A-Za-z0-9_.])%s\(' % name, src):
        open_i = m.end() - 1
        depth = 0
        i = open_i
        instr = False
        while i < len(src):
            c = src[i]
            if instr:
                if c == '\\':
                    i += 2
                    continue
                if c == '"':
                    instr = False
            else:
                if c == '"':
                    instr = True
                elif c == '(':
                    depth += 1
                elif c == ')':
                    depth -= 1
                    if depth == 0:
                        out.append((open_i, i))
                        break
            i += 1
    return out


def field_style_check(tree):
    """`AppFont.fieldTextStyle()` hands a text field its font. Written after the call's closing paren instead of
    inside it, it is a statement outside any function: the module still reads fine and the compiler does not.
    Twenty-one compile errors came from exactly that. So every occurrence must sit inside a Text(...) or
    OutlinedTextField(...) call."""
    findings = []
    total = 0
    for root, _dirs, files in os.walk(os.path.join(tree, 'app', 'src', 'main', 'java')):
        for f in sorted(files):
            if not f.endswith('.kt'):
                continue
            p = os.path.join(root, f)
            rel = os.path.relpath(p, tree)
            src = read(p)
            # The declaration itself is `fun fieldTextStyle()`: that one is not a use of it.
            hits = [m.start() for m in re.finditer(r'fieldTextStyle\(\)', src)
                    if not re.search(r'fun\s+$', src[src.rfind('\n', 0, m.start()) + 1:m.start()])]
            if not hits:
                continue
            total += len(hits)
            spans = spans_of(src, 'Text') + spans_of(src, 'OutlinedTextField') + spans_of(src, 'BasicTextField')
            for h in hits:
                if not any(a < h < b for a, b in spans):
                    line = src.count('\n', 0, h) + 1
                    findings.append('%s:%d: fieldTextStyle() is outside any Text(...)/OutlinedTextField(...) call'
                                    % (rel, line))
    return findings, total


# ملفات بتستعمل material3.Text عن قصد، بسبب مكتوب. البوابة بتطبع NOTE بيهم بدل ما تسكت عليهم.
# السبب لازم يكون سبب فني حقيقي (باراميتر مش موجود في Text بتاع التطبيق)، مش "مش عارف أصلحه".
M3_TEXT_ALLOWED = {
    'MushafFlow.kt': 'onTextLayout مطلوب لقياس تخطيط صفحة المصحف ١٥ سطر (٦٠٤/٦٠٤ متقاس)، وText بتاع التطبيق مش بياخده',
    'ZadMushaf.kt': 'رسم صفحة المصحف بخط الصفحة ومقاسات مقيسة؛ Text بتاع التطبيق بيحوّل النص لـannotated spans',
}


_NOTES = []


def check(tree):
    findings = []
    del _NOTES[:]
    params = signature_params(read(os.path.join(tree, APP_TEXT)))
    if not params:
        findings.append('AppText.kt: could not read the Text signature')
    checked = 0
    for root, _dirs, files in os.walk(os.path.join(tree, 'app', 'src', 'main', 'java')):
        for f in sorted(files):
            if not f.endswith('.kt'):
                continue
            p = os.path.join(root, f)
            rel = os.path.relpath(p, tree)
            src = read(p)
            cs = calls(src)
            if not cs:
                continue
            if f in M3_TEXT_ALLOWED:
                _NOTES.append('%s: متخطّى بقصد — %s' % (rel, M3_TEXT_ALLOWED[f]))
                continue
            checked += len(cs)
            if re.search(r'^import androidx\.compose\.material3\.Text$', src, re.M):
                findings.append('%s: imports androidx.compose.material3.Text, so its Text calls skip the app font' % rel)
            m = re.search(r'^package\s+(\S+)', src, re.M)
            if not m or m.group(1) != PKG:
                findings.append('%s: package %s cannot see the app Text' % (rel, m.group(1) if m else '?'))
                continue
            for _pos, args in cs:
                if not args:
                    continue
                first = args[0].strip()
                if first.startswith('AnnotatedString(') or first.startswith('buildAnnotatedString'):
                    findings.append('%s: Text(...) is given an AnnotatedString, which the app Text does not take' % rel)
                for a in args:
                    nm = re.match(r'\s*(\w+)\s*=(?!=)', a)
                    if nm and nm.group(1) not in params:
                        findings.append('%s: Text(%s = ...) is not a parameter of the app Text' % (rel, nm.group(1)))
    field_findings, field_total = field_style_check(tree)
    findings.extend(field_findings)
    return findings, checked, params, field_total


def selftest():
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as tmp:
        tree = os.path.join(tmp, 't')
        pkgdir = os.path.join(tree, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2')
        os.makedirs(pkgdir)
        with open(os.path.join(pkgdir, 'AppText.kt'), 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\n'
                     '@Composable\nfun Text(\n    text: String,\n    modifier: Modifier = Modifier,\n'
                     '    color: Color = Color.Unspecified,\n    maxLines: Int = Int.MAX_VALUE,\n) { }\n')
        good = os.path.join(pkgdir, 'Good.kt')
        with open(good, 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\nval a = Text("مرحبا", maxLines = 2)\n')
        findings, n, _p, _f = check(tree)
        cases = [('a clean call passes', findings == [] and n == 1)]
        with open(good, 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\nval a = Text("مرحبا", minLines = 2)\n')
        findings, _n, _p, _f = check(tree)
        cases.append(('an unknown parameter is caught', any('minLines' in f for f in findings)))
        with open(good, 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\nimport androidx.compose.material3.Text\n\nval a = Text("مرحبا")\n')
        findings, _n, _p, _f = check(tree)
        cases.append(('the material3 import is caught', any('material3.Text' in f for f in findings)))
        with open(good, 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\nval a = Text(buildAnnotatedString { append("x") })\n')
        findings, _n, _p, _f = check(tree)
        cases.append(('an AnnotatedString argument is caught', any('AnnotatedString' in f for f in findings)))
        other = os.path.join(tree, 'app', 'src', 'main', 'java', 'x')
        os.makedirs(other)
        with open(os.path.join(other, 'Far.kt'), 'w', encoding='utf-8') as fh:
            fh.write('package x\n\nval a = Text("مرحبا")\n')
        findings, _n, _p, _f = check(tree)
        cases.append(('a call from another package is caught', any('cannot see the app Text' in f for f in findings)))
        # The placement check: the same argument inside the call passes, after the call's closing paren fails.
        with open(good, 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\n'
                     'val a = OutlinedTextField(x, {}, textStyle = AppFont.fieldTextStyle())\n')
        findings, _n, _p, fcount = check(tree)
        cases.append(('fieldTextStyle() inside the call passes', not any('outside any' in f for f in findings) and fcount == 1))
        with open(good, 'w', encoding='utf-8') as fh:
            fh.write('package com.zadmuslim.app2\n\n'
                     'val a = OutlinedTextField(x, {})\n'
                     '    textStyle = AppFont.fieldTextStyle(),\n')
        findings, _n, _p, _f = check(tree)
        cases.append(('fieldTextStyle() after the closing paren is caught', any('outside any' in f for f in findings)))
        for name, passed in cases:
            print('SELFTEST %s %s' % ('ok  ' if passed else 'FAIL', name))
            ok = ok and passed
    print('SELFTEST RESULT ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    findings, n, params, field_total = check(os.path.abspath(a.tree))
    print('TEXTRES calls=%d field_styles=%d params=%s' % (n, field_total, ','.join(sorted(params))))
    for note in _NOTES:
        print('NOTE %s' % note)
    for f in findings:
        print('FINDING %s' % f)
    print('SUMMARY findings=%d calls=%d field_styles=%d' % (len(findings), n, field_total))
    if findings:
        return 1
    return 0 if n else 3


if __name__ == '__main__':
    sys.exit(main())
