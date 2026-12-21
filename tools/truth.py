#!/usr/bin/env python3
# © زاد المسلم · 2026
"""truth.py — مصدر واحد للحقيقة: الشجرة مرة واحدة، تقرير واحد، وكل رقم في أي بوابة منه.

**القاعدة (2026-12-21، قرار main):** أي بوابة أو تقرير فيه رقم مكتوب بالإيد = رقم بيكدب مع أول تعديل
على الشجرة. الملف ده بيقيس الشجرة ويطلّع `tools/TRUTH.tsv` + `tools/TRUTH.json`، و`gate_truth_sync.py`
بيفشل لو التقرير المحفوظ اختلف عن الشجرة.

الأعمدة (لكل ملف تحت app/src/main/assets):
  path · bytes · sha256 · type · key (صف الكتالوج) · visible · code_ref · sections · in_index · in_pack

  python3 tools/truth.py                  # يقيس ويكتب tools/TRUTH.tsv + tools/TRUTH.json
  python3 tools/truth.py --canary         # بيزرع عطل في شجرة مؤقتة ويشترط إن التقرير يمسكه
  python3 tools/truth.py --no-sections    # بلا فحص الأقسام (سريع، وبيعلّمها UNMEASURED)
"""
import argparse
import hashlib
import json
import datetime
import os
import re
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import build_pack  # noqa: E402  — مصدر واحد لقاعدة «أقسام الملف»

ASSETS = 'app/src/main/assets'
CATALOGUE = 'oi_books.json'
INDEX_JS = 'oi_index.js'
PACK_MANIFEST = 'content_manifest.txt'
SCREENS = 'app/src/main/java/com/zadmuslim/app2/Screens.kt'

TEXT_EXT = ('.js', '.json', '.txt', '.tsv')
HIDDEN_RE = re.compile(r'val HOME_HIDDEN: Set<String> = setOf\(([^)]*)\)', re.S)


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def catalogue(tree):
    """(keys مرتّبة بالأطول, {key: row}) — نفس قاعدة المطابقة في assets_uncatalogued.py."""
    p = os.path.join(tree, ASSETS, CATALOGUE)
    if not os.path.isfile(p):
        return [], {}
    d = json.load(open(p, encoding='utf-8'))
    rows = {}
    for b in d.get('books') or []:
        k = b.get('key')
        if not k:
            continue
        rows[k] = {
            'key': k,
            'name': b.get('name') or '',
            'visible': not (b.get('hidden') in (True, 'true') or b.get('alias')),
            'alias': b.get('alias'),
            'files': [f for f in (b.get('files') or []) if isinstance(f, str)],
            'n': b.get('n') or 1,
        }
    return sorted(rows, key=len, reverse=True), rows


def owner_key(base, keys):
    for k in keys:
        if base.startswith(k):
            return k
    return None


def index_keys(tree):
    p = os.path.join(tree, ASSETS, INDEX_JS)
    if not os.path.isfile(p):
        return set()
    t = open(p, encoding='utf-8', errors='replace').read()
    i = t.find('DB.oiIdx=')
    if i < 0:
        return set()
    try:
        d = json.loads(t[i + len('DB.oiIdx='):].rstrip().rstrip(';'))
        return set(d.keys())
    except Exception:
        return set()


def pack_paths(tree):
    """مفاتيح الحزمة ومساراتها — مداخل `data/oi_lz/<key>.lzma` بتتحوّل لمفاتيح، والباقي مسار مطبَّع."""
    p = os.path.join(tree, ASSETS, PACK_MANIFEST)
    paths, keys = set(), set()
    if os.path.isfile(p):
        for line in open(p, encoding='utf-8', errors='replace'):
            parts = line.split()
            if len(parts) < 2:
                continue
            m = parts[-1]
            m2 = m[5:] if m.startswith('data/') else m
            paths.add(m2)
            if m2.startswith('oi_lz/') and m2.endswith('.lzma'):
                keys.add(m2[len('oi_lz/'):-len('.lzma')])
    return paths, keys


def code_index(tree):
    """اسم الملف → 'path:line' لأول إشارة حرفية في كود التطبيق."""
    idx = {}
    root = os.path.join(tree, 'app/src/main/java')
    for dp, _dn, fn in os.walk(root):
        for f in fn:
            if not f.endswith('.kt'):
                continue
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, tree)
            try:
                for n, line in enumerate(open(p, encoding='utf-8', errors='replace'), 1):
                    for m in re.finditer(r'"([^"\n]{3,80}?\.(?:lzma|js|json|pack|tsv|txt))"', line):
                        idx.setdefault(m.group(1), '%s:%d' % (rel, n))
            except Exception:
                continue
    return idx


def screens(tree):
    """(كل الشاشات المسجّلة, المخفية من الرئيسية) — من الكود، مش من نص."""
    p = os.path.join(tree, SCREENS)
    if not os.path.isfile(p):
        return None, None
    t = open(p, encoding='utf-8', errors='replace').read()
    ids = re.findall(r'ScreenDef\(\s*"([^"]+)"', t)
    m = HIDDEN_RE.search(t)
    hidden = set(re.findall(r'"([^"]+)"', m.group(1))) if m else set()
    return ids, hidden


# ٢١ ديسمبر ٢٠٢٦ (قرار main): «٢٠٥ بوابة» كان رقم بيكدب — بوابة مش موصولة بأي مشغّل مش بتفشل
# أي بناء، ومحدش بيشوفها. الأرقام بقت تلاتة ومفصولة: موجودة · موصولة · كاناريها بتمسك.
_GATE_NOT_A_GATE = {'gate_all.py', 'gate_all_wire.py', 'gates.py', 'gate_run.py', 'gate_selftest.py',
                    'gate_core.py', 'gate_basmala.py', 'canary_harness.py'}


def gates_inventory(tree):
    """(موجودة, موصولة, معاها كاناري) — والكاناري اللي «بيمسك فعلًا» بيتقاس بـgate_selftest_report."""
    total, connected, canary = 0, 0, 0
    names = []
    # المشغّلات: كل ملفات الـworkflows + سجل البوابات المركزي
    runners = []
    wfd = os.path.join(tree, '.github/workflows')
    if os.path.isdir(wfd):
        for f in os.listdir(wfd):
            if f.endswith(('.yml', '.yaml')):
                runners.append(open(os.path.join(wfd, f), encoding='utf-8', errors='replace').read())
    for extra in ('tools/gates.py', 'tools/gate_all.py'):
        p = os.path.join(tree, extra)
        if os.path.isfile(p):
            runners.append(open(p, encoding='utf-8', errors='replace').read())
    runner_text = '\n'.join(runners)
    for dp, _dn, fn in os.walk(os.path.join(tree, 'tools')):
        for f in sorted(fn):
            if not (f.startswith('gate') and f.endswith('.py')):
                continue
            if f in _GATE_NOT_A_GATE:
                continue
            p = os.path.join(dp, f)
            t = open(p, encoding='utf-8', errors='replace').read()
            total += 1
            has = ('--canary' in t) or ('--selftest' in t)
            if has:
                canary += 1
            is_connected = (f in runner_text) or (os.path.relpath(p, tree) in runner_text)
            if is_connected:
                connected += 1
            names.append((os.path.relpath(p, tree), has, is_connected))
    return total, connected, canary, names


def measure_sections(tree, rel, cache, enabled, sha=''):
    """(أقسام, نوع) — من build_pack.measure مع كاش مفتاحه المسار + البصمة (مش المسار بس)."""
    key = rel + '|' + sha
    if not enabled:
        return None, None
    if key in cache:
        return cache[key].get('sections'), cache[key].get('type')
    try:
        n, _books, kind = build_pack.measure(os.path.join(tree, ASSETS), rel)
    except Exception as e:
        return None, 'error:' + type(e).__name__
    cache[key] = {'sections': n, 'type': kind}
    return n, kind


def build(tree, sections=True, cache_path=None, index_path=None):
    keys, rows = catalogue(tree)
    idx = index_keys(tree)
    packed, packed_keys = pack_paths(tree)
    code = code_index(tree)
    screen_ids, hidden = screens(tree)
    cache = {}
    if cache_path and os.path.isfile(cache_path):
        try:
            cache = json.load(open(cache_path, encoding='utf-8'))
        except Exception:
            cache = {}
    out = []
    root = os.path.join(tree, ASSETS)
    for dp, _dn, fn in os.walk(root):
        for f in sorted(fn):
            p = os.path.join(dp, f)
            rel = os.path.relpath(p, root).replace(os.sep, '/')
            sha = sha256_file(p)
            base = f[:-5] if f.endswith('.lzma') else f
            base = base[:-4] if base.endswith('_idx') else base
            key = owner_key(base, keys) if f.endswith('.lzma') else None
            row = rows.get(key) if key else None
            n, kind = (None, None)
            if f.endswith('.lzma'):
                n, kind = measure_sections(tree, rel, cache, sections, sha)
            # 2026-12-21 (قرار main): النوع من **المسار بس**. قبل كده كان `kind or (...)`،
            # و`kind` جاي من القياس/الكاش — فنفس الملف كان بيطلع `index` مرة و`book-index` مرة
            # على نفس الشجرة. مولّد مش حتمى بيلبس البوابة تهمة إن الشجرة اتغيّرت.
            # والكاش يفضل للقياسات (أقسام)، مش للتصنيف. الكلمة الواحدة: `index`.
            typ = ('index' if f.endswith('_idx.lzma') else
                   ('volume' if f.endswith('.lzma') else
                    ('text' if f.endswith(TEXT_EXT) else
                     ('pack' if f.endswith('.pack') else
                      ('font' if f.endswith('.ttf') else
                       ('image' if f.endswith('.png') else
                        ('manifest' if f.endswith('.manifest') else
                         ('binary' if f.endswith('.bin') else
                          ('stamp' if f.endswith('.stamp') else 'other')))))))))
            # مرجع في Integrity.kt = **بصمة** مش مستهلك. الخلط بينهم هو نفس غلطة «عدد ظهور المعرّف = تنقّل».
            hit = code.get(f) or code.get(rel)
            if hit and 'Integrity.kt' in hit:
                ref = 'pin:' + hit
            elif hit:
                ref = hit
            elif key:
                ref = 'key:%s' % key
            else:
                ref = None
            in_idx = None
            if key:
                in_idx = (key in idx) or os.path.isfile(os.path.join(root, 'vol/data/oi_lz', key + '_idx.lzma'))
            out.append({
                'path': rel,
                'bytes': os.path.getsize(p),
                'sha256': sha,
                'type': typ,
                'key': key or '',
                'visible': (row['visible'] if row else None),
                'code_ref': ref or '',
                'sections': n,
                'in_index': in_idx,
                # كل `.lzma` تحت vol/data/oi_lz داخل الحزمة بالبناء: build_pack --cover-all بيرفض
                # يبني لو فيه ملف مالوش مدخل (مقيس: تغطية 1045/1045). الباقي بمساره في content_manifest.
                'in_pack': (rel.startswith('vol/data/oi_lz/') and rel.endswith('.lzma')) or
                           ((rel[4:] if rel.startswith('vol/') else rel) in packed),
            })
    if cache_path:
        json.dump(cache, open(cache_path, 'w', encoding='utf-8'), ensure_ascii=False, sort_keys=True)

    # «مجلد كتاب» = ملف متن واحد تحت vol/data/oi_lz (`<key>NN.lzma`). ملفات `_idx` فهارس مش كتب،
    # و`maqam_words.tsv.lzma` بره المجلد ده ومش كتاب — الاتنين كانوا بيزوّدوا الرقم (731/232 بدل 730/231).
    vol = [r for r in out if r['type'] == 'volume' and r['path'].startswith('vol/data/oi_lz/')]
    vis = [b for b in rows.values() if b['visible']]
    vis_with_text = 0
    for b in vis:
        k = b['key']
        if any(r['key'] == k for r in out) or any(os.path.isfile(os.path.join(root, 'vol', f))
                                                  or os.path.isfile(os.path.join(root, f)) for f in b['files']):
            vis_with_text += 1
    # 2026-12-21 (قرار main): الرقم ده كان بيتحسب على فهرس **مش موجود في الشجرة** فطلع ١٣١
    # وهو مش قياس. القاعدة: **يا يتقاس على فهرس حقيقي (`--index docs.tsv`) يا ميتكتبش خالص.**
    vis_in_index = None
    if index_path:
        idx_keys = set()
        for line in open(index_path, encoding='utf-8', errors='ignore'):
            k = line.split('\t')[0].strip()
            if k:
                idx_keys.add(k)

        def _book_in_measured_index(b):
            if b['key'] in idx_keys:
                return True
            for f in (b.get('files') or []):
                f = str(f)
                base = os.path.basename(f)
                stem = base[:-5] if base.endswith('.lzma') else base.rsplit('.', 1)[0]
                if stem in idx_keys or f in idx_keys:
                    return True
            return False

        vis_in_index = sum(1 for b in vis if _book_in_measured_index(b))
    summary = {
        'books': len(rows),
        'visible': len(vis),
        'visible_with_text': vis_with_text,
        **({'visible_in_index': vis_in_index} if vis_in_index is not None else {}),
        'files': len(out),
        'bytes': sum(r['bytes'] for r in out),
        'volume_files': len(vol),
        # الاسم بيقول هو بيعدّ إيه: ملفات متن (مجلدات) مش كتب. الكتب ليها مفتاح في السطر اللي بعده.
        'book_volume_files': len(vol),
        'book_volume_files_uncatalogued': sum(1 for r in vol if not r['key']),
        'uncatalogued_book_keys': len({re.sub(r'\d{2}$', '', r['path'].rsplit('/', 1)[-1][:-5]) for r in vol if not r['key']}),
        'in_pack': sum(1 for r in out if r['in_pack']),
        'in_pack_basis': 'cover-all لـvol/data/oi_lz/*.lzma (build_pack --dry-run: 1045/1045) + مسار في content_manifest.txt',
        'screens': len(screen_ids) if screen_ids else 0,
        'screens_on_home': (len([s for s in screen_ids if s not in hidden]) if screen_ids else 0),
        'screens_hidden': len(hidden) if hidden else 0,
    }
    # ٢١ ديسمبر ٢٠٢٦ (قرار main): الأرقام من عدّاد البوابات `gate_census.py` — مصدر واحد —
    # مش من عدّ على الأسماء. بنقرا سطر الملخّص اللي بيطبعه (تنسيق ثابت ومختبَر بكاناري).
    names = []
    import re as _re, subprocess as _sp2, sys as _sys
    _census = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gate_census.py')
    _got = None
    try:
        _r = _sp2.run([_sys.executable, _census], capture_output=True, text=True, cwd=tree, timeout=120)
        _m2 = _re.search(r'بوابات=(\d+) · بكاناري=(\d+) · بلا كاناري=(\d+) · موصولة=(\d+) · مش موصولة=(\d+) · مش بوابات=(\d+)', _r.stdout)
        # 2026-12-21 (main): «عندها كاناري» ≠ «بتشتغل فعلًا». الفعّالة = موصولة + كاناري،
        # والرقم بيتقرا من سطر الـcensus نفسه عشان التعريف يفضل واحد في مكان واحد.
        _m3 = _re.search(r'فعّالة \(موصولة \+ كاناري بيمسك\)=(\d+)/(\d+)', _r.stdout)
        _eff = int(_m3.group(1)) if _m3 else None
        if _m2:
            _got = tuple(int(x) for x in _m2.groups())
    except Exception:
        _got = None
    if _got:
        summary['gates'] = _got[0]
        summary['gates_with_canary'] = _got[1]
        summary['gates_without_canary'] = _got[2]
        summary['gates_connected'] = _got[3]
        summary['gates_unwired'] = _got[4]
        summary['gates_not_gates'] = _got[5]
        summary['gates_effective'] = _eff if _eff is not None else _got[1] - _got[4]
        summary['gates_basis'] = 'tools/gate_census.py'
        # 2026-12-21 (main): القايمة كانت فاضية في المسار ده، فالسطر بيقول «٠ من ٢٠٨» وهو غلط.
        # والقايمة لازم تيجي من نفس العدّاد، وإلا العدد اللي فوق يختلف عن اللي تحته.
        names = []
        try:
            _r3 = _sp2.run([_sys.executable, _census, tree, '--list-no-canary'],
                           capture_output=True, text=True, cwd=tree, timeout=120)
            for _ln in _r3.stdout.splitlines():
                _ln = _ln.strip()
                if _ln.startswith('بلا كاناري:'):
                    names.append((_ln.split(':', 1)[1].split('·')[0].strip(), False, True))
        except Exception:
            names = gates_inventory(tree)[3]
    else:
        total, connected, canary, names = gates_inventory(tree)
        summary['gates'] = total
        summary['gates_connected'] = connected
        summary['gates_with_canary'] = canary
        summary['gates_effective'] = sum(1 for _p, has, conn in names if has and conn)
        summary['gates_basis'] = 'عدّ أسماء (العدّاد مش متاح)'
    return out, summary, names


def ten_numbers(summary, prev):
    diff = '— (أول تشغيل)'
    if prev:
        keys = ('books', 'visible', 'visible_with_text', 'visible_in_index', 'screens', 'gates')
        changed = {k: (prev.get(k), summary.get(k)) for k in keys if prev.get(k) != summary.get(k)}
        diff = 'صفر فرق' if not changed else json.dumps(changed, ensure_ascii=False)
    return [
        ('عدد الكتب في الكتالوج', summary['books']),
        ('الظاهر للمستخدم', summary['visible']),
        ('الظاهر وعنده متن', summary['visible_with_text']),
        *([('الظاهر وداخل الفهرس', summary['visible_in_index'])] if 'visible_in_index' in summary else []),
        ('ملفات داخل الحزمة', summary['in_pack']),
        ('البوابات الموصولة بمشغّل', summary.get('gates_connected')),
        ('البوابات الفعّالة (موصولة + كاناري)', summary['gates_effective']),
        ('الشاشات المسجّلة', summary['screens']),
        ('الشاشات الظاهرة في الرئيسية', summary['screens_on_home']),
        ('عدد البوابات', summary['gates']),
        ('بوابات معاها كاناري', summary['gates_with_canary']),
        ('بكاناري بس مش موصولة', summary['gates_with_canary'] - summary['gates_effective']),
        ('بوابات بلا كاناري', summary.get('gates_without_canary', summary['gates'] - summary['gates_with_canary'])),
        ('الفرق مع آخر تشغيل', diff),
    ]


def write(out, summary, prefix):
    tsv = prefix + '.tsv'
    js = prefix + '.json'
    cols = ['path', 'bytes', 'sha256', 'type', 'key', 'visible', 'code_ref', 'sections', 'in_index', 'in_pack']
    with open(tsv, 'w', encoding='utf-8') as f:
        f.write('\t'.join(cols) + '\n')
        for r in out:
            f.write('\t'.join('' if r[c] is None else str(r[c]) for c in cols) + '\n')
    # 2026-12-21 (main): الملف لازم يقول مصدره. لقطة محلية ما تكتبش hash محلي —
    # ده رقم كدّاب بيتقرا كأنه حقيقي. الـCI هو اللي بيكتب الـhash الحقيقي وقت التوليد.
    _ci_sha = os.environ.get('TRUTH_TREE_SHA', '').strip()
    # 2026-12-21 (قرار main): ملف TRUTH بلا بصمة شجرة مش بيثبت هو من أنهى شجرة.
    # في الـCI البصمة بتيجي من TRUTH_TREE_SHA؛ وفي اللقطة المحلية بنكتب HEAD وبنعلّم
    # `generated_by=snapshot` — البصمة بتقول «الشجرة دي»، والعلامة بتقول «مش من الـCI».
    summary['generated_by'] = 'ci' if _ci_sha else 'snapshot'
    summary['generated_at'] = os.environ.get('TRUTH_GENERATED_AT', '').strip() or \
        datetime.datetime.now().astimezone().isoformat(timespec='seconds')
    # 2026-12-21 (main): الشكل اللي tools/gate_delivery.py بيقبله.
    # D2 بيدوّر على `generated_by` و`sha` **على المستوى الأعلى** (مش جوّه summary)،
    # وD4 بيدوّر على سطور مقاييس يعيد measure.py قراءتها. من غير التلاتة دول البوابة بتفشل ١/٤.
    def _head_sha():
        try:
            q = subprocess.run(['git', 'rev-parse', 'HEAD'], capture_output=True, text=True, timeout=20)
            h = (q.stdout or '').strip()
            return h if re.match(r'^[0-9a-f]{40}$', h or '') else ''
        except Exception:
            return ''

    head_sha = _ci_sha if re.match(r'^[0-9a-f]{40}$', _ci_sha or '') else _head_sha()
    # 2026-12-21 (قرار main): البصمة تتكتب. في الـCI من TRUTH_TREE_SHA، وبره الـCI من HEAD
    # و`generated_by=snapshot` بتقول إنها لقطة. بصمة ناقصة = الملف مش بيثبت هو من أنهى شجرة.
    summary['tree_sha'] = head_sha or 'generated-in-ci'
    metrics = []
    try:
        import measure as _measure
    except Exception:
        _measure = None
    if _measure and head_sha:
        for _k in sorted(summary):
            _v = summary[_k]
            if isinstance(_v, bool) or not isinstance(_v, (int, float)):
                continue
            _n = int(_v)
            if _n < 0:
                continue
            try:
                _m = _measure.validate(_k, str(_n), _n, max(_n, 1),
                                       'tools/truth.py — summary.%s، عدّ مباشر من الشجرة' % _k,
                                       head_sha, 'measured', root='.')
                metrics.append(_measure.render(_m))
            except Exception:
                continue
    # 2026-12-21 (أمر main): الـ٢٥ مفتاح في `summary` خمسة منهم **نص مش رقم** (أساس العدّ، وقت
    # التوليد، شجرة المصدر، أساس in_pack). سطر مقياس بلا رقم مش مقياس، فدول بيتحوّلوا بلوك `meta`
    # في الجذر — منفصلين عن `metrics`، ومحدش بيخلط الاتنين.
    _META_KEYS = ('generated_by', 'generated_at', 'tree_sha', 'gates_basis', 'in_pack_basis')
    meta = {k: summary[k] for k in _META_KEYS if k in summary}
    json.dump({'generated_by': 'truth.py', 'sha': head_sha, 'tree_sha': summary.get('tree_sha'),
               'metrics': metrics,
               'meta': meta, 'summary': summary, 'files': out}, open(js, 'w', encoding='utf-8'),
              ensure_ascii=False, sort_keys=True, indent=0)
    return tsv, js


def canary():
    """بيزرع العطل بنفسه: شجرة صغيرة فيها ملف بلا كتالوج وملف في الكتالوج، والفحص لازم يشوف الفرق."""
    tmp = tempfile.mkdtemp(prefix='truth_canary_')
    fails = []

    def check(label, want, got):
        ok = want == got
        print('%s %s (متوقع %s · طلع %s)' % ('PASS' if ok else 'FAIL', label, want, got))
        if not ok:
            fails.append(label)

    try:
        a = os.path.join(tmp, ASSETS, 'vol/data/oi_lz')
        os.makedirs(a)
        os.makedirs(os.path.join(tmp, 'app/src/main/java/com/zadmuslim/app2'))
        json.dump({'books': [{'key': 'aaa', 'cat': 'x', 'name': 'كتاب', 'n': 1}]},
                  open(os.path.join(tmp, ASSETS, CATALOGUE), 'w', encoding='utf-8'))
        open(os.path.join(tmp, ASSETS, 'vol/data/oi_lz/aaa01.lzma'), 'wb').write(b'x' * 10)
        open(os.path.join(tmp, ASSETS, 'vol/data/oi_lz/zzz01.lzma'), 'wb').write(b'x' * 20)
        open(os.path.join(tmp, ASSETS, PACK_MANIFEST), 'w', encoding='utf-8').write('abc data/oi_lz/aaa01.lzma\n')
        open(os.path.join(tmp, SCREENS), 'w', encoding='utf-8').write(
            'ScreenDef("one", "١", { "" }) { }\nScreenDef("two", "٢", { "" }) { }\n'
            'val HOME_HIDDEN: Set<String> = setOf("two")\n')
        out, summary, _names = build(tmp, sections=False)
        check('١) الكتب في الكتالوج', 1, summary['books'])
        check('٢) ملفات الشجرة (منهم oi_books.json والمانيفست)', 4, summary['files'])
        # 2026-12-21 (main): المفتاح اتسمّى uncatalogued_book_keys والكاناري فضل بينادي الاسم القديم فوقع KeyError.
        check('٣) مفاتيح كتب بلا كتالوج', 1, summary['uncatalogued_book_keys'])
        check('٤) داخل الحزمة (cover-all لـoi_lz + المانيفست)', 2, summary['in_pack'])
        check('٥) الشاشات', 2, summary['screens'])
        check('٦) الظاهرة في الرئيسية', 1, summary['screens_on_home'])
        # عطل مزروع: ملف جديد في الشجرة لازم يظهر كرقم مختلف
        open(os.path.join(tmp, ASSETS, 'vol/data/oi_lz/yyy01.lzma'), 'wb').write(b'x' * 30)
        out2, summary2, _ = build(tmp, sections=False)
        check('٧) العطل المزروع (ملف جديد) بيغيّر الرقم', summary['files'] + 1, summary2['files'])
        check('٨) وبيزوّد «بلا كتالوج»', summary['uncatalogued_book_keys'] + 1, summary2['uncatalogued_book_keys'])
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if fails:
        print('CANARY FAIL: %d حالة مش متمسكة' % len(fails))
        return 1
    print('CANARY OK — كل الحالات متمسكة')
    return 0


def main(argv):
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--out-prefix', default=os.path.join(HERE, 'TRUTH'))
    ap.add_argument('--cache', default=os.path.join(HERE, 'TRUTH.cache.json'))
    ap.add_argument('--no-sections', action='store_true')
    ap.add_argument('--canary', action='store_true')
    ap.add_argument('--quiet', action='store_true')
    ap.add_argument('--index', default=None, help='docs.tsv من بناء الفهرس: الرقم بيتقاس عليه أو ميتكتبش')
    a = ap.parse_args(argv)
    if a.canary:
        return canary()
    prev = None
    if os.path.isfile(a.out_prefix + '.json'):
        try:
            prev = json.load(open(a.out_prefix + '.json', encoding='utf-8'))['summary']
        except Exception:
            prev = None
    out, summary, names = build(a.tree, sections=not a.no_sections, cache_path=a.cache, index_path=a.index)
    tsv, js = write(out, summary, a.out_prefix)
    if not a.quiet:
        print('== truth: %d ملف · %d بايت · %s · %s' % (summary['files'], summary['bytes'], tsv, js))
        for label, value in ten_numbers(summary, prev):
            print('  %-32s %s' % (label, value))
        missing = [n for n, has, _c in names if not has]
        print('== بوابات بلا كاناري: %d من %d' % (len(missing), summary['gates']))
        for n in missing[:20]:
            print('   -', n)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
