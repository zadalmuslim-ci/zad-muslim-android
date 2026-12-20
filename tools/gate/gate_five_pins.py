#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G711 — الملفات الخمسة لازم تكون مخرَج المولّد الواحد، وكل فرق بيتسمّى بالملف والسطر والقيمتين.

**السبب (أمر main 2026-12-14، مقاس على bd9cf87):** البصمة مكتوبة في خمسة مواضع:
  · `app/src/main/java/com/zadmuslim/app2/Integrity.kt`
  · `tools/assets_sha256.txt`
  · `app/src/main/assets/content_manifest.txt`
  · `tools/oi_search.idx.md5`
  · `app/src/main/assets/oi_search.stamp`
وكان ليهم أكتر من كاتب: `sync_pins.py` · `zsi_keys_pins.py --repin` · بايثون مكتوب جوّه
`verify.yml` و`apk-only.yml` · `pin_pack.py` · `add_pack_pins.py`. واتنين من الخمسة (stamp وmd5)
مكانش ليهم مولّد أصلًا. النتيجة: `screens_snap.json` اتغيّر في كوميت ومااتجددش، فالتطبيق قال
«ملف تالف» على ملف سليم — والبصمة كانت متأخرة في تلات مخازن في نفس الوقت.

**القاعدة:** المولّد الوحيد هو `tools/sync_pins.py` (دالة `generate()`)، وبينده من
`tools/seal_and_record.py`. البوابة بتقيس حاجتين:

  ١. **القيم:** بتحسب الخمسة من القرص بنفس الدالة اللي بتكتبهم، وتقارن سطر بسطر مع الشجرة.
     كل فرق بيطلع بسطر واحد فيه: الملف:السطر · اسم المدخل · اللي في الشجرة · اللي المولّد بيطلعه.
     البصمة اللي مش مقاسة من بايتات (الفهرس مش في الشجرة) بتطلع `UNMEASURED` بالاسم — مش PASS.
  ٢. **الكاتب:** مفيش ملف تاني بيكتب أي واحد من الخمسة. أي ملف بيستورد `pin_write_guard`
     مسموح (بيبعت الكتابة للخطوة الواحدة)، وأي كتابة من بره بتطلع `FOREIGN_WRITER` بالملف والسطر.

    python3 tools/gate/gate_five_pins.py <tree> [--index-work DIR]
كود الخروج: ٠ = الخمسة مخرَج المولّد ومفيش كاتب تاني · ١ = فيه فرق أو كاتب تاني.
"""
import os
import re
import sys

GID = 'G711'
NAME = 'الملفات الخمسة = مخرَج المولّد الواحد · صفر كاتب تاني · كل فرق بالملف والسطر والقيمتين'

FIVE_NAMES = ('Integrity.kt', 'assets_sha256.txt', 'content_manifest.txt',
              'oi_search.idx.md5', 'oi_search.stamp')
# كتّاب مسموحين، كل واحد بسبب مكتوب — وأي ملف تاني بيكتب واحد من الخمسة = FAIL بالاسم.
WRITERS_OK = {
    'tools/sync_pins.py': 'المولّد الوحيد (generate)',
    'tools/gate/gate_five_pins.py': 'البوابة نفسها — بتقرا بس',
    'tools/pin_sync.py': 'post-pass بينده المولّد في آخر تشغيله، مش بيتندى لوحده',
    'tools/search_index_build.py': 'بيكتب oi_search.stamp في مجلد البناء (--work)، مش في الشجرة',
    'tools/stage_packs.py': 'ختم الباكات بيكتب بصمة الباك في Integrity.kt',
    'tools/pin_pack.py': 'ختم الباك الواحد — نفس مسار stage_packs',
    'tools/gates.py': 'كاناري/سيلفتست بيكتبوا في شجرة مؤقتة (build(b2))',
    'tools/gate/gate_generated_files.py': 'سيلفتست بيكتب في شجرة مؤقتة',
    'tools/gate_content_hash_parity.py': 'سيلفتست بيكتب في شجرة مؤقتة',
    'tools/gate/gate_loadability.py': 'سيلفتست بيكتب في شجرة مؤقتة',
}

OPEN_W = re.compile(r"""open\s*\(\s*([^,()]+?)\s*,[^)]*?['"](?:w|wb|w\+|a|ab)['"]""")
BOUND = re.compile(r"""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.+)$""")


def _scan_dirs(root):
    for sub in ('tools', os.path.join('tools', 'gate'), os.path.join('.github', 'workflows')):
        d = os.path.join(root, sub)
        if not os.path.isdir(d):
            continue
        for fn in sorted(os.listdir(d)):
            if fn.endswith(('.py', '.yml', '.yaml', '.sh')):
                yield os.path.join(sub, fn), os.path.join(d, fn)


def foreign_writers(root):
    """كل سطر بيكتب واحد من الخمسة من بره المولّد — بالملف والسطر."""
    bad = []
    for rel, full in _scan_dirs(root):
        relu = rel.replace(os.sep, '/')
        try:
            text = open(full, encoding='utf-8').read()
        except (UnicodeDecodeError, OSError):
            continue
        hits = [n for n in FIVE_NAMES if n in text]
        if not hits:
            continue
        if relu in WRITERS_OK:
            continue
        # أسماء محلية مربوطة بملف من الخمسة (زي mp = 'app/src/main/assets/content_manifest.txt')
        bound = {}
        for line in text.split('\n'):
            m = BOUND.match(line)
            if not m:
                continue
            for n in FIVE_NAMES:
                if n in m.group(2):
                    bound[m.group(1)] = n
                    break
        for i, line in enumerate(text.split('\n'), 1):
            target = None
            m = OPEN_W.search(line)
            if m:
                expr = m.group(1)
                for n in FIVE_NAMES:
                    if n in expr:
                        target = n
                        break
                if target is None and expr.strip() in bound:
                    target = bound[expr.strip()]
            if target is None and OPEN_W.search(line):
                # سطر طويل فيه الكتابة والمسار مع بعض (زي الـrun الملفوف في apk-only.yml)
                for n in FIVE_NAMES:
                    if n in line:
                        target = n
                        break
            if target is None:
                # إعادة توجيه شل: > path / >> path
                for n in FIVE_NAMES:
                    if re.search(r'>>?\s*\S*' + re.escape(n), line):
                        target = n
                        break
            if target:
                bad.append('FOREIGN_WRITER %s:%d بيكتب %s — الكتابة من tools/sync_pins.py بس'
                           % (relu, i, target))
    return bad


def check(root, index_work=None):
    """(ok, message) — القيم من نفس دالة المولّد، والكاتب من مسح ثابت."""
    root = os.path.abspath(root)
    tools = os.path.join(root, 'tools')
    if tools not in sys.path:
        sys.path.insert(0, tools)
    try:
        import sync_pins
    except Exception as e:                                     # noqa: BLE001
        return False, 'BROKEN — مش قادر أستورد المولّد tools/sync_pins.py: %s' % e
    try:
        gen = sync_pins.generate(root, index_work=index_work)
    except SystemExit as e:
        return False, 'BROKEN — المولّد رفض يطلّع الخمسة: %s' % e
    except Exception as e:                                     # noqa: BLE001
        return False, 'BROKEN — المولّد وقع: %s: %s' % (type(e).__name__, e)
    problems = sync_pins.compare(root, gen) + foreign_writers(root)
    unmeasured = [k for k, v in sorted(gen['measured'].items()) if not v]
    scanned = 5
    n_stale = len([p for p in problems if p.startswith('STALE')])
    n_foreign = len([p for p in problems if p.startswith('FOREIGN_WRITER')])
    head = 'SCANNED=%d · خمسة_ملفات=5 · فروق=%d · كُتّاب_أجانب=%d · UNMEASURED=%d' % (
        scanned, n_stale, n_foreign, len(unmeasured))
    if unmeasured:
        head += ' (' + ', '.join(unmeasured[:4]) + ')'
    if problems:
        return False, head + ' || ' + ' · '.join(problems[:8]) + (
            '' if len(problems) <= 8 else ' · ...و%d فرق تاني' % (len(problems) - 8))
    return True, head


def main(argv):
    args = [a for a in argv if not a.startswith('-')]
    root = args[0] if args else '.'
    index_work = argv[argv.index('--index-work') + 1] if '--index-work' in argv else None
    ok, msg = check(root, index_work)
    print(('PASS ' if ok else 'FAIL ') + msg)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
