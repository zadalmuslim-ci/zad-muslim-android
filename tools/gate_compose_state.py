#!/usr/bin/env python3
"""G-COMPOSE-STATE — حالة Compose تُكتب من غير غلاف snapshot أو من خيط غير الـmain.

البوابة بتحلل **البلوكات** مش السطور، وبتشيل التعليقات قبل أي فحص، وبتجمع كل الـholders
من كل الملفات الأول وبعدين بتدوّر على الإسناد لأي واحد منهم في **كل** الملفات.

Fail cases:
  R1  إسناد لحالة (holder) مش جوّه غلاف snapshot / main-thread.
  R2  `remember { mutableStateOf }` جوّه بلوك off-main.

Exit 0 = pass, 1 = violations (one per line), 2 = nothing measured.
"""
import os, re, sys

# غلاف snapshot/الـmain، وأيضًا معالِجات الأحداث: الـlambda بتاعة onClick بتتنفّذ على الـmain thread بحكم العقد.
WRAP = ("withMutableSnapshot", "snap", "runOnUiThread", "Handler(", "post {", "safe-main",
        "onClick", "onCheckedChange", "onValueChange", "onDismiss", "onPreview", "onRetry",
        # ردائف كومبوز اللي بتاخد lambda بالموقع مش بالاسم، والعقد إنها على الـmain thread.
        # من غيرهم، أي كتابة حالة في زرار أو خانة إدخال كانت بتتحسب مخالفة وهي سليمة.
        "OutlinedTextField", "TextField", "TextButton", "Button(", "IconButton",
        "item {", "items(", "clickable", "pointerInput", "toggleable", "selectable",
        "LaunchedEffect", "DisposableEffect", "SideEffect", "rememberCoroutineScope")
OFFMAIN = re.compile(r'\b(Thread\s*[({]|thread\s*\{|launch\s*[({]|async\s*[({]|Dispatchers\.(IO|Default)|Executor)')
HOLDER = re.compile(
    r'(?:val|var)\s+([A-Za-z_]\w*)\s*(?::\s*[\w.<>?, ]+)?\s*=\s*'
    r'(?:androidx\.compose\.runtime\.)?'
    r'(?:mutableStateOf|mutableIntStateOf|mutableLongStateOf|mutableFloatStateOf|mutableDoubleStateOf|mutableStateListOf|mutableStateMapOf)\s*\(')
HOLDER_BY = re.compile(r'(?:val|var)\s+([A-Za-z_]\w*)\s+by\s+(?:[\w.]+\.)?'
        r'(?:remember(?:Saveable)?\s*\{\s*)?'
        r'(?:mutableStateOf|mutableIntStateOf|mutableLongStateOf|mutableFloatStateOf|mutableDoubleStateOf|mutableStateListOf|mutableStateMapOf)\s*\(')
OBJ = re.compile(r'\b(?:object|class)\s+([A-Za-z_]\w*)')


def strip_comments(text):
    out = []
    i, n = 0, len(text)
    state = None  # None | 'line' | 'block' | 'str' | 'char'
    while i < n:
        c = text[i]
        nxt = text[i + 1] if i + 1 < n else ''
        if state is None:
            if c == '/' and nxt == '/':
                state = 'line'; i += 2; continue
            if c == '/' and nxt == '*':
                state = 'block'; i += 2; continue
            if c == '"':
                state = 'str'; out.append(c); i += 1; continue
            if c == "'":
                state = 'char'; out.append(c); i += 1; continue
            out.append(c); i += 1; continue
        if state == 'line':
            if c == '\n':
                state = None; out.append(c)
            i += 1; continue
        if state == 'block':
            if c == '*' and nxt == '/':
                state = None; i += 2; continue
            if c == '\n':
                out.append('\n')
            i += 1; continue
        if state in ('str', 'char'):
            out.append(c)
            if c == '\\':
                if i + 1 < n:
                    out.append(text[i + 1]); i += 2; continue
            if (state == 'str' and c == '"') or (state == 'char' and c == "'"):
                state = None
            i += 1; continue
    return ''.join(out)


def enclosing_block_headers(text, pos):
    """عناوين البلوكات اللي بتحتوى الموضع، من الداخل للخارج (نص ما قبل `{` في سطره)."""
    depth, headers, i = 0, [], pos - 1
    while i >= 0:
        ch = text[i]
        if ch == '}':
            depth += 1
        elif ch == '{':
            if depth == 0:
                line_start = text.rfind('\n', 0, i) + 1
                headers.append(text[line_start:i + 1])
                if len(headers) >= 4:
                    break
            else:
                depth -= 1
        i -= 1
    return headers


def object_spans(text):
    """(name, open, close) لكل object/class بمساحة أقواسه.

    قبل كده الكائن كان بيتحدد بـ«آخر object فوق السطر»، فأي دالة بعد object في نفس الملف
    كانت بتتحسب جواه. المساحة بتخلّي النسبة صح."""
    out = []
    for m in OBJ.finditer(text):
        j = text.find('{', m.end())
        if j == -1:
            continue
        depth, k = 0, j
        while k < len(text):
            if text[k] == '{':
                depth += 1
            elif text[k] == '}':
                depth -= 1
                if depth == 0:
                    break
            k += 1
        out.append((m.group(1), j, k))
    return out


def obj_at(spans, pos):
    best = None
    for name, a, b in spans:
        if a < pos < b and (best is None or a > best[1]):
            best = (name, a, b)
    return best[0] if best else None


def scan(root):
    files, skipped_tests = [], []
    for d, _, fs in os.walk(root):
        for f in fs:
            if not f.endswith('.kt'):
                continue
            q = os.path.join(d, f)
            # تستات JVM بتشتغل على خيطها الرئيسي بحكم العقد، فقاعدة «حالة Compose على الـmain»
            # مش قابلة للتطبيق عليها. بتتعدّ وتتطبع، مش بتتشال في الخفاء.
            if '/src/test/' in q or '/src/androidTest/' in q or q.endswith('Test.kt'):
                skipped_tests.append(q)
                continue
            files.append(q)
    if not files:
        return None, [], [], [], []
    clean, raw = {}, {}
    for p in sorted(files):
        src = open(p, encoding='utf-8', errors='ignore').read()
        raw[p] = src.splitlines()
        clean[p] = strip_comments(src)

    # 1) كل الـholders: finditer مش search (search كان بيلقط واحد في السطر، فسطر object Data اللي فيه ٦
    #    حالات كان بيسجّل واحدة بس)، وكل واحدة مربوطة بالكائن اللي جواها فعلاً وبمساحة تعريفها.
    holders = []   # (name, obj, file, decl_start, decl_end)
    spans_of = {}
    for p, t in clean.items():
        spans = object_spans(t)
        spans_of[p] = spans
        for rx in (HOLDER, HOLDER_BY):
            for m in rx.finditer(t):
                holders.append((m.group(1), obj_at(spans, m.start()), p, m.start(), m.end()))

    viol, seen, just = [], set(), []

    def annotated(p, ln):
        """SAFE-MAIN على نفس السطر أو السطر اللي فوقه = إقرار مكتوب من الكاتب إن النداء على الـmain.

        الإقرار لازم يبقى ملاصق للسطر؛ لو بعيد سطرين مش بيتحسب — عشان ما يبقاش تصريح عام على الملف كله."""
        lines = raw.get(p) or []
        for i in (ln - 1, ln - 2):
            if 0 <= i < len(lines) and 'SAFE-MAIN' in lines[i]:
                return True
        return False

    def flag(pos, t, p, tag):
        if any(w in h for h in enclosing_block_headers(t, pos) for w in WRAP):
            return
        ln = t.count('\n', 0, pos) + 1
        line_start = t.rfind('\n', 0, pos) + 1
        line_end = t.find('\n', pos)
        line = t[line_start:line_end if line_end != -1 else len(t)].strip()
        key = (p, ln, line)
        if key in seen:
            return
        seen.add(key)
        if annotated(p, ln):
            just.append('%s %s:%d %s' % (tag, os.path.basename(p), ln, line[:100]))
            return
        viol.append('%s %s:%d %s' % (tag, os.path.basename(p), ln, line[:120]))

    # 2) الإسناد، مقيّد بمكانه: المرجع المسمّى بالكائن (Obj.name) في أي ملف، والاسم العاري في ملف
    #    التعريف بس وجوّه الكائن. قبل كده الاسم العاري كان بيتدوّر عليه في الشجرة كلها، فمتغير محلي
    #    اسمه q في ملف تاني كان بيتحسب كتابة على الحالة q.
    for name, obj, hp, ds, de in holders:
        if obj:
            pat = re.compile(r'(?<![\w.])' + re.escape(obj) + r'\.' + re.escape(name) + r'(\.value)?\s*=(?!=)')
            for p, t in clean.items():
                for m in pat.finditer(t):
                    flag(m.start(), t, p, 'R1')
        pat = re.compile(r'(?<![\w.])' + re.escape(name) + r'(\.value)?\s*=(?!=)')
        t = clean[hp]
        for m in pat.finditer(t):
            if ds <= m.start() < de:
                continue                                  # سطر التعريف نفسه
            if obj and obj_at(spans_of[hp], m.start()) != obj:
                continue                                  # عاري بره الكائن = متغير تاني بنفس الاسم
            flag(m.start(), t, hp, 'R1')

    # 3) remember { mutableStateOf } جوّه بلوك off-main
    for p, t in clean.items():
        if 'remember' not in t or 'mutableStateOf' not in t:
            continue
        for m in re.finditer(r'remember\s*\{[^}]*mutable(?:State|IntState)Of', t):
            if any(OFFMAIN.search(h) for h in enclosing_block_headers(t, m.start())):
                ln = t.count('\n', 0, m.start()) + 1
                viol.append('R2 %s:%d remember{mutableStateOf} inside an off-main block' % (os.path.basename(p), ln))

    return files, viol, holders, just, skipped_tests


def selftest():
    """كل حالة عطل مزروع: لازم تحمر. وكل حالة سليمة: لازم تعدّي.

    كاناري «كتابة off-main على by remember» هي اللي كانت ناقصة: البوابة كانت بتقول PASS عليها."""
    import shutil, tempfile
    ok = True
    tmp = tempfile.mkdtemp()
    try:
        def tree(files):
            d = tempfile.mkdtemp(dir=tmp)
            for name, text in files.items():
                q = os.path.join(d, name)
                os.makedirs(os.path.dirname(q), exist_ok=True)
                open(q, 'w', encoding='utf-8').write(text)
            return d

        GOOD = '''package x
fun S() {
    var v by remember { mutableStateOf(0) }
    Column {
        TextButton(onClick = { v = 1 }) { Text("x") }
        OutlinedTextField("", { v = 2 })
    }
}
'''
        OFFMAIN_BY = '''package x
fun S() {
    var v by remember { mutableStateOf(0) }
    Thread {
        v = 5
    }
}
'''
        OBJ_OFFMAIN = '''package x
object A { val q = mutableStateOf(0) }
fun f() {
    Thread {
        A.q.value = 1
    }
}
'''
        COLLIDE_A = '''package x
object A { val q = mutableStateOf(0) }
fun f() {
    TextButton(onClick = { A.q.value = 1 }) { Text("x") }
}
'''
        COLLIDE_B = '''package x
fun g() {
    val q = listOf(1)
}
'''
        R2 = '''package x
fun S() {
    Thread {
        val q = remember { mutableStateOf(0) }
    }
}
'''
        ANNOTATED = '''package x
fun f() {
    Thread {
        // SAFE-MAIN: النداء ده جوه snap
        A.q.value = 1
    }
}
object A { val q = mutableStateOf(0) }
'''
        ANNOTATED_FAR = '''package x
fun f() {
    Thread {
        // SAFE-MAIN: تصريح بعيد
        val k = 1
        A.q.value = 1
    }
}
object A { val q = mutableStateOf(0) }
'''
        cases = [
            ('main-thread writes (onClick / OutlinedTextField lambda) pass', tree({'S.kt': GOOD}), False),
            ('off-main write to a `by remember` holder fails', tree({'S.kt': OFFMAIN_BY}), True),
            ('off-main write to an object holder fails', tree({'S.kt': OBJ_OFFMAIN}), True),
            ('a local named like a holder in another file does not fail', tree({'A.kt': COLLIDE_A, 'B.kt': COLLIDE_B}), False),
            ('remember{mutableStateOf} off-main fails', tree({'S.kt': R2}), True),
            ('a SAFE-MAIN annotation on the line above passes', tree({'S.kt': ANNOTATED}), False),
            ('a SAFE-MAIN annotation two lines above does NOT pass', tree({'S.kt': ANNOTATED_FAR}), True),
        ]
        for name, root, want_fail in cases:
            files, viol, holders, just, skipped = scan(root)
            got_fail = bool(viol)
            good = got_fail == want_fail
            ok = ok and good
            print('SELFTEST %s %s | holders=%d violations=%d%s'
                  % ('ok  ' if good else 'FAIL', name, len(holders or []), len(viol),
                     (' | ' + viol[0][:110]) if viol else ''))
        files, viol, holders, just, skipped = scan(os.path.join(tmp, 'nothing-here'))
        good = files is None
        ok = ok and good
        print('SELFTEST %s an empty tree is NOT MEASURED (scan returns None -> rc 2)' % ('ok  ' if good else 'FAIL'))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print('SELFTEST RESULT ' + ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    args = sys.argv[1:]
    if '--selftest' in args:
        return selftest()
    root = args[0] if args and not args[0].startswith('--') else 'app/src/main'
    files, viol, holders, just, skipped = scan(root)
    if files is None:
        print('G-COMPOSE-STATE FAIL مفيش ملفات'); return 2
    print('G-COMPOSE-STATE files=%d holders=%d ملفات_تست_مستثناة=%d' % (len(files), len(holders), len(skipped)))
    for v in viol:
        print(v)
    for v in just:
        print('JUSTIFIED ' + v)
    print('G-COMPOSE-STATE', 'FAIL' if viol else 'PASS',
          'violations=%d' % len(viol), 'مُبرَّر_بإقرار=%d' % len(just))
    return 0 if not viol else 1


if __name__ == '__main__':
    sys.exit(main())
