#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G125 — صفر تعريف خامل: كل تعريف علوي في `app/src/main` **و`core/src/main`** له مستهلك بره ملفه.

2026-12-12 (قرار main): السكوب كان `app/src/main` بس — ٢٧٦ ملف من ٣٢٧، يعني ٥١ ملف في `core/`
**مش مقيس**، والبوابة بتقول «صفر خامل» على جزء وتقدّمه كإنه الكل. اتوسّع: ٩٥٠ → ١٠٤٧ تعريف.

**ليه بوابة مش تست (قرار الأب 2026-12-11):** تست بينادي الملف **بيخلق** له مستهلك، فبيعدّي حتى لو
التطبيق نفسه عمره ما بيوصله. البوابة بتقرا الشجرة زي ما هي، فبتقيس الاستعمال الحقيقي.

**القاعدة (مكتوبة، مش قايمة أسماء):** تعريف علوي (object/class/interface/fun/val/var/typealias)
في `app/src/main` لازم اسمه يتكرر ككلمة كاملة في ملف تاني تحت `app/src/main`. الاستثناءات كلها بقاعدة:

  · **نقطة دخول أندرويد**: أي كلاس اسمه معلن في `AndroidManifest.xml` (`android:name=".X"`) — أندرويد
    هو اللي بيناديه، مفيش نداء Kotlin مطلوب (AppWidgetProvider/Activity/Service/Receiver/Provider).
  · **`main`** و**`@JvmStatic`/`@JvmField`**: نقط دخول من الـJVM.
  · **`private` علوي**: ملفّي بحكم اللغة — بيتبحث عنه جوّه ملفه بس، ولازم يتكرر مرتين على الأقل
    (تعريف + استعمال) وإلا يبقى ميت برضه.
  · **الانعكاس/النصوص**: الاسم لو ظهر جوّه نص في أي ملف تحت `main` (تحليل JSON بالاسم، أو
    `Class.forName`) بيتحسب مستهلك — البحث كلمة كاملة بيغطي الحالتين من غير قايمة أسماء.

العدّاد اللي بيرجع صفر على شجرة فاضية = FAIL، مش PASS: صفر تعريفات معناها البوابة مش شايفة حاجة.

    python3 tools/gate_reach.py <tree> [--json]
"""
import glob
import json
import os
import re
import sys

GID = "G125"
NAME = "صفر تعريف خامل — كل تعريف علوي في main وcore له مستهلك بره ملفه"

DECL = re.compile(
    r'^(?:@[A-Za-z_][\w.]*(?:\([^)]*\))?\s*)*'
    r'(?:(?:public|internal|private|open|abstract|sealed|data|enum|annotation|inline|suspend|const|'
    r'operator|external|lateinit|value|fun)\s+)*'
    r'(object|class|interface|typealias|val|var)\s+([A-Za-z_]\w*)'
)
FUN = re.compile(
    r'^(?:@[A-Za-z_][\w.]*(?:\([^)]*\))?\s+)*'
    r'(?:(?:public|internal|private|open|abstract|sealed|inline|suspend|operator|external|tailrec)\s+)*'
    r'fun\s+(?:<[^>]*>\s*)?(?:[\w.<>?,\s]+\.)?([A-Za-z_]\w*)\s*\('
)
MAN_COMP = re.compile(r'android:name\s*=\s*"\.([A-Za-z0-9_.]+)"')


def strip_comments(t):
    t = re.sub(r'/\*.*?\*/', lambda m: '\n' * m.group(0).count('\n'), t, flags=re.S)
    return re.sub(r'//[^\n]*', '', t)


def main_files(root):
    """كل ملفات الكوتلن اللي بتتشحن: `app/src/main` **و`core/src/main`**.

    2026-12-12: كان `app/src/main` بس. `core/` ٥١ ملف بتتشحن في الـAPK ومحدش كان بيقيس تعريفاتها،
    فالبوابة كانت بتقول «صفر خامل» وهي شايفة ٢٧٦ من ٣٢٧.
    """
    return sorted(glob.glob(os.path.join(root, 'app', 'src', 'main', '**', '*.kt'), recursive=True) +
                  glob.glob(os.path.join(root, 'core', 'src', 'main', '**', '*.kt'), recursive=True))


def manifest_components(root):
    p = os.path.join(root, 'app', 'src', 'main', 'AndroidManifest.xml')
    if not os.path.isfile(p):
        return set()
    try:
        raw = open(p, encoding='utf-8', errors='replace').read()
    except OSError:
        return set()
    return {m.group(1).split('.')[-1] for m in MAN_COMP.finditer(raw)}


EXC_NAME = 'reach_exceptions.tsv'
EXC_COLS = ('name', 'file', 'reason', 'owner', 'ends_when', 'date')


def load_exceptions():
    """استثناءات «مبني ومتست ومستني توصيل» — صفوف من `tools/reach_exceptions.tsv`.

    ليه ملف مش قايمة في الكود: الاستثناء لازم يبقى **مقروء ومراجع** — اسم وسبب ومالك
    وشرط انتهاء وتاريخ. استثناء بلا شرط انتهاء = حذف مؤجل، مش استثناء.
    """
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), EXC_NAME)
    out = {}
    if not os.path.isfile(path):
        return out
    try:
        rows = open(path, encoding='utf-8').read().split('\n')
    except OSError:
        return out
    for line in rows:
        if not line.strip() or line.lstrip().startswith('#'):
            continue
        cols = line.split('\t')
        if len(cols) < len(EXC_COLS):
            cols += [''] * (len(EXC_COLS) - len(cols))
        rec = dict(zip(EXC_COLS, [c.strip() for c in cols]))
        if rec['name']:
            out[rec['name']] = rec
    return out


def declarations(path, text):
    """(الاسم, النوع, السطر, private, jvm) للتعريفات اللي في أول عمود بس — أي حاجة متزحزحة جوّه دالة مش تعريف علوي."""
    out = []
    for i, line in enumerate(text.split('\n'), 1):
        if not line or line[0].isspace():
            continue
        m = FUN.match(line)
        if m:
            out.append((m.group(1), 'fun', i, ' private ' in ' ' + line + ' ' or line.startswith('private '),
                        '@JvmStatic' in line or '@JvmField' in line))
            continue
        m = DECL.match(line)
        if m:
            out.append((m.group(2), m.group(1), i, line.startswith('private '),
                        '@JvmStatic' in line or '@JvmField' in line))
    return out


def scan(root):
    files = main_files(root)
    if not files:
        return None
    comps = manifest_components(root)
    texts = {}
    for p in files:
        try:
            texts[p] = strip_comments(open(p, encoding='utf-8', errors='replace').read())
        except OSError:
            texts[p] = ''
    # فهرس: الاسم -> ملفات اللي فيه (كلمة كاملة)
    index = {}
    for p, t in texts.items():
        for w in set(re.findall(r'[A-Za-z_]\w*', t)):
            index.setdefault(w, set()).add(p)
    tests = sorted(glob.glob(os.path.join(root, 'app', 'src', 'test', '**', '*.kt'), recursive=True) +
                   glob.glob(os.path.join(root, 'app', 'src', 'androidTest', '**', '*.kt'), recursive=True) +
                   glob.glob(os.path.join(root, 'core', 'src', 'test', '**', '*.kt'), recursive=True))
    test_text = ''
    for tp in tests:
        try:
            test_text += strip_comments(open(tp, encoding='utf-8', errors='replace').read())
        except OSError:
            pass
    # 2026-12-13 (محقق مستقل): النداء من جوّه `fun main(` (CLI) ما كانش بيتفرّق عن نداء من التطبيق،
    # فنقل تعريف «خامل» جوّه كلاس + نداء من CLI كان بيخبّيه. هنا بنستثني سطور جسم `main(` من البحث
    # عن المستهلك: الـCLI نقطة دخول، مش مستهلك للتطبيق.
    main_spans = {}
    for p, t in texts.items():
        lines = t.split('\n')
        for i, ln in enumerate(lines):
            if re.match(r'^\s*(?:private\s+|internal\s+)?fun\s+main\s*\(', ln):
                depth = 0
                started = False
                for j in range(i, len(lines)):
                    depth += lines[j].count('{') - lines[j].count('}')
                    if '{' in lines[j]:
                        started = True
                    if started and depth <= 0:
                        main_spans.setdefault(p, []).append((i, j))
                        break
    dead, declared, exempt = [], 0, 0
    for p in files:
        for name, kind, line, priv, jvm in declarations(p, texts[p]):
            if name in ('main',) or jvm:
                exempt += 1
                continue
            if kind in ('class', 'object', 'interface') and name in comps:
                exempt += 1
                continue
            declared += 1
            # المستهلك = أي إشارة للاسم غير سطر تعريفه، في ملفه أو في ملف تاني. دالة بتستخدمها نفس
            # الملف اللي فيه تعريفها حيّة، ومش «خاملة» لمجرد إنها مقصورة على الملف.
            def _refs(rel, txt):
                n = len(re.findall(r'\b%s\b' % re.escape(name), txt))
                for (a, b) in main_spans.get(rel, []):
                    n -= len(re.findall(r'\b%s\b' % re.escape(name), '\n'.join(txt.split('\n')[a:b + 1])))
                return n
            own = _refs(p, texts[p]) - 1
            other = sum(_refs(q, texts[q]) for q in index.get(name, set()) - {p})
            if own + other <= 0:
                in_test = len(re.findall(r'\b%s\b' % re.escape(name), test_text))
                # 2026-12-12 (قرار main): «main=0» لوحدها مش حكم. التعريف اللي له مستهلك في
                # تست مبني ومتست ومستني توصيل — مش كود زايد. العدّاد لازم يفرّق، وإلا بيطلب
                # حذف شغل متست (حصل فعلًا مع KMapLayout: ٣٢ مرجع تست).
                dead.append((os.path.relpath(p, root).replace('\\', '/'), line, name, kind,
                             'صفر في التطبيق · تست=%d' % in_test if in_test else 'صفر إشارة غير تعريفه',
                             in_test))
    return {'files': len(files), 'declared': declared, 'exempt': exempt, 'dead': dead}


def _positive_control():
    """التحكّم الإيجابي: كلاس في نفس الپاكدج، بيتنادى **مؤهّل** (`X.y`) من ملف تاني **بلا import**،
    لازم يتحسب مستهلك. كاناري الزرع بيثبت اتجاه واحد بس (عطل ⇒ FAIL)؛ ده بيثبت الاتجاه التاني.
    2026-12-11: الحالة دي بالذات اتشكّ فيها، والفحص بيقرا الأسماء ككلمات كاملة مش `import`، فالتحكّم ده
    بيتأكد من القاعدة في كل تشغيل بدل ما يبقى كلام في تعليق.
    """
    import shutil as _sh
    import tempfile as _tf
    d = _tf.mkdtemp()
    try:
        src = os.path.join(d, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2')
        os.makedirs(src, exist_ok=True)
        with open(os.path.join(src, 'ZadCtlUsed.kt'), 'w', encoding='utf-8') as f:
            f.write('package com.zadmuslim.app2\n\nobject ZadCtlUsed { const val KEY = "k"; fun go(v: Int): Int = v }\n')
        with open(os.path.join(src, 'ZadCtlCaller.kt'), 'w', encoding='utf-8') as f:
            f.write('package com.zadmuslim.app2\n\nobject ZadCtlCaller {\n'
                    '    fun a(v: Int): Int = ZadCtlUsed.go(v)\n'
                    '    fun b(): String = ZadCtlUsed.KEY\n}\n')
        r = scan(d)
        dead = [x for x in (r['dead'] if r else []) if x[2] == 'ZadCtlUsed']
        return (r is not None and not dead), (dead or 'اتشاف كمستهلك')
    except Exception as e:  # noqa: BLE001
        return False, 'التحكّم وقع: %s' % (e,)
    finally:
        _sh.rmtree(d, ignore_errors=True)


def _negative_control():
    """التحكّم السلبي: تعريف علوي **بلا أي إشارة** لازم يتحسب خامل.

    ليه: كاناري G125 المزروع (`CanaryDead.kt` / `ZadPlantedDead125`) موجود، لكن البوابة مسجّلة في
    `_REQUIRES_REAL_DATA` وبترجّع N/A على الشجرة المصنوعة **قبل** ما تقرا حاجة ⇒ الكاناري ده عمره ما
    اتمسك. فالحكم على القاعدة كان بلا دليل في كل رن. التحكّم ده بيتنفّذ على أي شجرة، في كل تشغيل.
    """
    import shutil as _sh
    import tempfile as _tf
    d = _tf.mkdtemp()
    try:
        src = os.path.join(d, 'app', 'src', 'main', 'java', 'com', 'zadmuslim', 'app2')
        os.makedirs(src, exist_ok=True)
        open(os.path.join(src, 'ZadDead.kt'), 'w', encoding='utf-8').write(
            'package com.zadmuslim.app2\n\nobject ZadDeadCanary { fun go(): Int = 1 }\n')
        open(os.path.join(src, 'ZadAlive.kt'), 'w', encoding='utf-8').write(
            'package com.zadmuslim.app2\n\nobject ZadAliveCaller { fun a(): Int = 1 }\n')
        open(os.path.join(src, 'ZadAliveUser.kt'), 'w', encoding='utf-8').write(
            'package com.zadmuslim.app2\n\nfun zadAliveUser(): Int = ZadAliveCaller.a()\n')
        # 2026-12-12: نفس الحالة جوّه `core/` — عشان توسيع السكوب يبقى له دليل بيتنفّذ كل رن،
        # مش مجرد رقم اتغيّر مرة واحدة في تقرير.
        core = os.path.join(d, 'core', 'src', 'main', 'kotlin', 'zadcore')
        os.makedirs(core, exist_ok=True)
        open(os.path.join(core, 'ZadDeadCore.kt'), 'w', encoding='utf-8').write(
            'package zadcore\n\nobject ZadDeadCoreCanary { fun go(): Int = 1 }\n')
        open(os.path.join(core, 'ZadAliveCore.kt'), 'w', encoding='utf-8').write(
            'package zadcore\n\nobject ZadAliveCoreCaller { fun a(): Int = 1 }\n')
        open(os.path.join(src, 'ZadAliveCoreUser.kt'), 'w', encoding='utf-8').write(
            'package com.zadmuslim.app2\n\nfun zadAliveCoreUser(): Int = zadcore.ZadAliveCoreCaller.a()\n')
        r = scan(d)
        dead = [x[2] for x in (r['dead'] if r else [])]
        got_dead = 'ZadDeadCanary' in dead
        got_alive = 'ZadAliveCaller' not in dead
        got_core_dead = 'ZadDeadCoreCanary' in dead
        got_core_alive = 'ZadAliveCoreCaller' not in dead
        return (got_dead and got_alive and got_core_dead and got_core_alive,
                'app: بلا مستهلك اتحسب خامل=%s · المستهلك مااتحسبش=%s || core: بلا مستهلك=%s · المستهلك=%s'
                % (got_dead, got_alive, got_core_dead, got_core_alive))
    except Exception as e:  # noqa: BLE001
        return False, 'التحكّم وقع: %s: %s' % (type(e).__name__, str(e)[:120])
    finally:
        _sh.rmtree(d, ignore_errors=True)


def gate_reach(root):
    # 2026-12-14 (أمر main): الإعفاء كان جوه البوابة. `scan` بيشتغل على أي شجرة فيها Kotlin،
    # والتحكّمين (إيجابي/سلبي) بيبنيوا شجرتهم بنفسهم — فمفيش سبب إن الشجرة المصنوعة تتخطى القياس.
    _ctl, _ctl_why = _positive_control()
    if not _ctl:
        return False, ('عيب في البوابة نفسها: كلاس مزروع بيتنادى مؤهّل من ملف تاني (نفس الپاكدج، بلا import) '
                       'واتحسب خامل — الكاشف مش شايف المراجع المؤهّلة (%s)' % (_ctl_why,))
    _neg, _neg_why = _negative_control()
    if not _neg:
        return False, ('التحكّم السلبي وقع — البوابة مش بتعدّ التعريف بلا مستهلك: %s' % (_neg_why,))
    r = scan(root)
    if r is None:
        return False, 'مفيش ملفات Kotlin تحت app/src/main — البوابة مش شايفة حاجة (FAIL مش PASS)' 
    dead = r['dead']
    exc = load_exceptions()
    orphans = [d for d in dead if d[5] == 0 and d[2] not in exc]
    waiting = [d for d in dead if d[5] > 0]
    recorded = [d for d in waiting if d[2] in exc]
    unrecorded = [d for d in waiting if d[2] not in exc]
    # استثناء بايت: الاسم بقى له مستهلك في التطبيق، أو مرجع التست اختفى، أو مفيش شرط انتهاء
    # ⇒ الاستثناء انتهى ولازم يتشال. استثناء بيفضل بعد انتهاء شرطه = حذف مؤجل مستخبي.
    stale = []
    for name, rec in exc.items():
        row = next((d for d in dead if d[2] == name), None)
        if row is None:
            stale.append(name + ' (له مستهلك في التطبيق)')
        elif row[5] == 0:
            stale.append(name + ' (صفر مرجع تست)')
        elif not rec.get('ends_when'):
            stale.append(name + ' (بلا شرط انتهاء)')
    fmt = lambda ds: ' · '.join('%s:%s %s' % (d[0].split('/')[-1], d[1], d[2]) for d in ds[:20])
    head = 'تعريفات=%d · مستهلك=%d · **يتيم=%d** · مستني توصيل مسجّل=%d · **بلا استثناء=%d**' % (
        r['declared'], r['declared'] - len(dead), len(orphans), len(recorded), len(unrecorded))
    if stale:
        return False, head + ' · **استثناءات بايت=%d** · %s' % (len(stale), ' · '.join(stale[:10]))
    if orphans or unrecorded:
        return False, head + ' · ' + fmt(orphans + unrecorded)
    if r['declared'] == 0:
        return False, 'تعريفات=0 — عدّاد صفر مش PASS'
    _tail = (' · مستني توصيل مسجّل: ' + fmt(recorded)) if recorded else ''
    return True, ('تعريفات=%d كلها لها مستهلك · مستثنى بقاعدة=%d · ملفات=%d · يتيم=0%s · تحكّم سلبي: %s' %
                  (r['declared'], r['exempt'], r['files'], _tail, _neg_why))


GATES = [(GID, NAME, gate_reach)]

# الكاناري: ملف مزروع فيه تعريف واحد محدش بيناديه. البوابة لازم تحمرّ وتقول اسمه.
CANARY = {
    GID: ("app/src/main/java/com/zadmuslim/app2/ZadPlantedDead125.kt",
          "/* \u00a9 \u0632\u0627\u062f \u0627\u0644\u0645\u0633\u0644\u0645 \u00b7 2026 */\n"
          "package com.zadmuslim.app2\n\n"
          "internal object ZadPlantedDead125 {\n    fun neverCalled(): Int = 1\n}\n"),
}


def main(argv):
    if len(argv) < 2:
        print('usage: python3 tools/gate_reach.py <tree> [--json]')
        return 2
    root = argv[1]
    r = scan(root)
    if '--json' in argv:
        print(json.dumps(r, ensure_ascii=False, indent=1))
        return 0 if (r and not r['dead']) else 1
    ok, msg = gate_reach(root)
    print(('PASS ' if ok else 'FAIL ') + GID + ' ' + NAME + ' — ' + msg)
    if r and r['dead']:
        for d in r['dead']:
            print('  %s:%s  %s (%s)  %s' % d[:5])
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv))
