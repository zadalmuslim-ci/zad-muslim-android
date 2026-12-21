#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""master_defects.py — سجل واحد لكل عيب: خطأ · مشكلة · ثغرة.

ليه (2026-12-13، أمر محمد): كان فيه ٦ سجلات متفرقة، وكل واحد بيعدّ بمقامه. السجل ده بيجمعهم
بمقام واحد، وكل صف فيه مالك وحالة وبوابة. **صف بلا مالك مايختفيش — بيطلع في قايمة لوحده.**

الحالات: open (مفتوح) · root_fixed (اتصلح سببه وإثباته موجود) · closed_at_head (اتقفل على الرأس)
        · needs_run (مستني رن على الشجرة الحقيقية) · no_gate (مفيش بوابة تمنعه)

  python3 tools/master_defects.py [--out tools/MASTER_DEFECTS.tsv]
كود الخروج: 0 لو صفر صف open · 1 لو فيه.
"""
import argparse
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
TREE = os.path.dirname(HERE)
REGISTRY = os.path.join(TREE, 'docs', 'DEFECTS_REGISTRY.tsv')
PROOF = os.environ.get('ZAD_CANARY_PROOF') or os.path.join(HERE, 'CANARY_PROOF.tsv')
ERRORS = os.path.join(HERE, 'ERRORS.md')
CLAIMS = os.path.join(HERE, 'gate', 'gate_id_claims.tsv')

# اللي اتصلح النهاردة بإثبات رن (head 5551c07): البوابة + كاناريها حمرّت فعلًا.
ROOT_FIXED = {
    'G124': 'None ⇒ False+MISSING · كاناري أمسكت (__g107__)',
    'G165': 'N/A ⇒ False+MISSING · كاناري أمسكت',
    'G172': 'N/A ⇒ False+MISSING · كاناري أمسكت',
    'G200': 'أداة القرآن من الشجرة الحقيقية + MISSING · كاناري أمسكت',
    'G210': 'صفر موضع مقيس ⇒ MISSING · كاناري أمسكت ×٢',
}
# اللي لسه مفتوح بسبب مكتوب.
OPEN_WHY = {
    'G175': 'الماسح بيقرا ٢٣٩ ملف وبيطلّع 0 مخالفات على موبايل مصري مزروع — القاعدة نفسها مش بتمسك',
    'G201': 'كاناريها مقلوب بالتصميم: بترجّع PASS لما الكاناري يتمسك — محتاج نوع PROOF_GATE',
}


# عيوب حقيقية طلّعتها G302 (نظافة الأدوات) على head 5551c07 — مش كاناري، دي ملفات فيها العيب.
HYGIENE_DEFECTS = [
    ('H-apple', 'tools/apple_limits.py:252', 'بدائل regex بلا ترتيب بالأطول — بديل قصير ممكن يقطع طويل'),
    ('H-oi', 'tools/build_oi_part.py:100', 'بدائل regex بلا ترتيب بالأطول في مسار بناء الكتب'),
    ('H-g3969', 'tools/gates.py:3969', r'\b حوالين نص عربي — في JVM مابيمسكش عربي'),
    ('H-g3979', 'tools/gates.py:3979', r'\b حوالين نص عربي — في JVM مابيمسكش عربي'),
    ('H-carousel', 'tools/carousel/lib.py:147', r'\b على نص عربي — اتكشف على الشجرة المصنوعة في G302'),
]


def read_hygiene():
    return [dict(id=i, type='problem', title=t, owner='غير محدد', state='open',
                 evidence=e, gate='G302') for i, e, t in HYGIENE_DEFECTS]


def read_registry():
    rows = []
    if not os.path.isfile(REGISTRY):
        return rows
    lines = open(REGISTRY, encoding='utf-8', errors='replace').read().split('\n')
    head = lines[0].split('\t')
    for i, ln in enumerate(lines[1:], 2):
        c = ln.split('\t')
        if len(c) < 8:
            continue
        rid, test, symptom, cluster, root, fix, owner, status = c[:8]
        rows.append(dict(id=rid, type='error', title=('%s — %s' % (test, cluster))[:160],
                         owner=owner or 'غير محدد', state='open' if status.strip() == 'open' else status.strip(),
                         evidence='docs/DEFECTS_REGISTRY.tsv:%d' % i, gate=''))
    return rows


def read_proof():
    rows = []
    if not os.path.isfile(PROOF):
        return rows
    for ln in open(PROOF, encoding='utf-8', errors='replace').read().split('\n'):
        if not ln or ln.startswith('#'):
            continue
        c = ln.split('\t')
        if len(c) < 3 or c[0] == 'gid':
            continue
        gid, case, outcome = c[0], c[1], c[2]
        if outcome == 'NO_CANARY':
            rows.append(dict(id='C-%s' % gid, type='problem', title='بوابة بلا كاناري — مش بتتثبت',
                             owner='ci-agent', state='no_gate', evidence='tools/CANARY_PROOF.tsv', gate=gid))
        elif outcome == 'ALLOWED_MISS':
            rows.append(dict(id='R-%s' % gid, type='problem', title='كاناري مستني رن على بيانات حقيقية',
                             owner='غير محدد', state='needs_run', evidence='tools/CANARY_PROOF.tsv', gate=gid))
        elif outcome == 'MISSED':
            if gid in ROOT_FIXED:
                rows.append(dict(id='F-%s' % gid, type='problem', title='كاناري مامسكش: %s' % ROOT_FIXED[gid],
                                 owner='task-agent', state='root_fixed', evidence='ZAD_SELFTEST_ONLY=%s ⇒ أمسكت' % gid, gate=gid))
            else:
                rows.append(dict(id='F-%s' % gid, type='problem', title='كاناري مامسكش: %s' % OPEN_WHY.get(gid, 'بلا سبب مسجّل'),
                                 owner='task-agent', state='open', evidence='tools/CANARY_PROOF.tsv', gate=gid))
    return rows


def read_errors_md():
    rows = []
    if not os.path.isfile(ERRORS):
        return rows
    txt = open(ERRORS, encoding='utf-8', errors='replace').read().split('\n')
    for i, ln in enumerate(txt, 1):
        m = re.match(r'^##\s*\((\d+)\)\s*(.+)', ln)
        if not m:
            continue
        num, title = m.groups()
        gate = ''
        mg = re.search(r'G(\d{3})', title)
        if mg:
            gate = 'G%s' % mg.group(1)
        nogate = 'مفيش بوابة' in title or 'قاعدة مش بوابة' in title
        rows.append(dict(id='E-%s' % num, type='error', title=re.sub(r'\*+', '', title)[:160],
                         owner='غير محدد' if nogate else 'ci-agent',
                         state='no_gate' if nogate else 'root_fixed',
                         evidence='tools/ERRORS.md:%d' % i, gate=gate))
    return rows


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', default=os.path.join(HERE, 'MASTER_DEFECTS.tsv'))
    a = ap.parse_args()
    rows = read_registry() + read_proof() + read_errors_md() + read_hygiene()
    # مصدر مش في الشجرة — يتسجّل، مش يختفي.
    rows.append(dict(id='V-APK-REVERSE', type='vulnerability',
                     title='تقرير الهجوم العكسي على الـAPK (٥٠ دورة) — مش موجود في الشجرة، مفيش صف لكل ثغرة',
                     owner='غير محدد', state='no_gate', evidence='مصدر ٦ من أمر main — غير موجود', gate=''))
    seen = set()
    out = []
    for r in rows:
        k = (r['id'], r['gate'])
        if k in seen:
            continue
        seen.add(k)
        out.append(r)
    with open(a.out, 'w', encoding='utf-8') as f:
        f.write('# MASTER_DEFECTS — سجل واحد · head=%s\n' % _head())
        f.write('id\ttype\ttitle\towner\tstate\tevidence\tgate\n')
        for r in out:
            f.write('\t'.join([r['id'], r['type'], r['title'].replace('\t', ' '),
                               r['owner'], r['state'], r['evidence'], r['gate']]) + '\n')
    import collections
    c = collections.Counter(r['state'] for r in out)
    own = [r for r in out if r['owner'] == 'غير محدد']
    print('صفوف=%d · %s' % (len(out), dict(c)))
    print('بلا مالك=%d' % len(own))
    print('open=%d' % c.get('open', 0))
    return 1 if c.get('open', 0) else 0


def _head():
    import subprocess
    try:
        return subprocess.run(['git', '-C', TREE, 'rev-parse', '--short', 'HEAD'],
                              capture_output=True, text=True).stdout.strip() or '?'
    except Exception:
        return '?'


if __name__ == '__main__':
    sys.exit(main())
