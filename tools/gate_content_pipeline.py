#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_CONTENT_PIPELINE: الشجرة لازم تكون مولّدة بخط أنابيب المحتوى، مش معدّلة بالإيد.

الخطوة `tools/content_pipeline/runall.sh` بتكتب ختم `tools/CONTENT_PIPELINE.stamp` فيه:
  - sha256 لكل سكربت في الخط
  - عدد الكتب اللي عدّت
  - بصمة مجمّعة لمحتوى oi_lz
البوابة بتفشل لو:
  1) الختم مش موجود (البناء اتبنى من غير الخطوة).
  2) بصمة سكربت اتغيّرت بعد الختم (الخط اتغيّر والمحتوى لأ).
  3) بصمة المحتوى الحالية ≠ البصمة المختمة (حد عدّل .lzma بالإيد).
"""
import hashlib, json, os, sys

REL = 'app/src/main/assets/vol/data/oi_lz'
STAMP = 'tools/CONTENT_PIPELINE.stamp'
PIPE = 'tools/content_pipeline'


def _sha(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def corpus_hash(root):
    d = os.path.join(root, REL)
    h = hashlib.sha256()
    for f in sorted(os.listdir(d)):
        if f.endswith('.lzma'):
            h.update(f.encode())
            h.update(_sha(os.path.join(d, f)).encode())
    return h.hexdigest()


def gate(root='.'):
    sp = os.path.join(root, STAMP)
    if not os.path.exists(sp):
        return False, 'مفيش ختم خط الأنابيب — المحتوى مش مولّد بالخطوة'
    st = json.load(open(sp, encoding='utf-8'))
    bad = []
    for name, sha in st.get('scripts', {}).items():
        p = os.path.join(root, PIPE, name)
        if not os.path.exists(p):
            bad.append(f'{name}: مش موجود')
        elif _sha(p) != sha:
            bad.append(f'{name}: اتغيّر بعد الختم')
    cur = corpus_hash(root)
    if cur != st.get('corpus'):
        bad.append('محتوى oi_lz اتغيّر بعد الختم (تعديل بالإيد؟)')
    if bad:
        # 2026-12-14 (إصلاح): كان بيقصّ القايمة على 4، فخمس أعطال بتختفي والعطل الحقيقي
        # (بصمة المحتوى) كان بيغيب عن الشاشة. القاعدة: العدّاد الكامل + أول 6 أسماء.
        return False, '%d عطل · ' % len(bad) + ' · '.join(bad[:6])
    rs = st.get('resealed') or {}
    note = (' · معاد الختم: %s' % rs.get('at')) if rs else ''
    return True, f'الخط اتشغّل · {st.get("books", "?")} كتاب · {cur[:12]}' + note


def canary() -> int:
    """كاناري في الاتجاهين: ختم طازج يعدّي، وتغيير سكريبت أو محتوى بعد الختم يحمر."""
    import tempfile
    ok = True
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(os.path.join(d, PIPE))
        os.makedirs(os.path.join(d, REL))
        script = os.path.join(d, PIPE, 'runall.sh')
        vol = os.path.join(d, REL, 'aaa01.lzma')
        open(script, 'w', encoding='utf-8').write('#!/bin/sh\necho canary\n')
        open(vol, 'wb').write(b'canary-corpus')
        stamp = os.path.join(d, STAMP)

        def seal():
            json.dump({'scripts': {'runall.sh': _sha(script)}, 'corpus': corpus_hash(d), 'books': 1},
                      open(stamp, 'w', encoding='utf-8'))

        def run(label, want_rc):
            nonlocal ok
            good, why = gate(d)
            rc = 0 if good else 1
            hit = (rc == want_rc)
            ok = ok and hit
            print('CANARY gate_content_pipeline %-16s rc=%d متوقع=%d %s · %s'
                  % (label, rc, want_rc, 'OK' if hit else 'FAIL — اتجاه غلط', why[:70]))

        seal(); run('ختم طازج', 0)
        open(script, 'a', encoding='utf-8').write('# تغيير بعد الختم\n')
        run('سكريبت اتغيّر', 1)
        open(script, 'w', encoding='utf-8').write('#!/bin/sh\necho canary\n')
        open(vol, 'wb').write(b'canary-corpus-EDITED')
        run('محتوى اتغيّر', 1)
        os.remove(stamp)
        run('مفيش ختم', 1)
    print('CANARY gate_content_pipeline %s' % ('OK' if ok else 'FAIL'))
    return 0 if ok else 1


if __name__ == '__main__':
    if '--canary' in sys.argv:
        sys.exit(canary())
    ok, why = gate(sys.argv[1] if len(sys.argv) > 1 else '.')
    print(('PASS' if ok else 'FAIL'), '-', why)
    sys.exit(0 if ok else 1)
