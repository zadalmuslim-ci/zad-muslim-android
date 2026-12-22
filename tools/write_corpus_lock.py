#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""write_corpus_lock.py — يكتب حقول الهوية في `corpus.lock` من الباك اللي اتبني في **نفس الرن**.

ليه (قرار main · ٢٠٢٦-١٢-٢٢): اللوك كان فيه `sha256` **متوقّع مكتوب بالإيد** محدش يعرفه —
الباك بيتغيّر مع الشجرة، والرقم المكتوب بيفضل قديم، فبوابة الهوية كانت بتفشل على كل رن
(وفي `apk-only` بتوقف الجوب **قبل** الترجمة، الخطوة ١٩).

القاعدة الجديدة:
  · الباك اللي اتبني من الشجرة في نفس الرن هو اللي يكتب اللوك (sha256 · bytes · entries ·
    tree.files · tree.bytes · tree.identity).
  · البوابة (`tools/gate_corpus_identity.py`) تفضل تعمل شغلها: تقارن اللوك بالشجرة، **وبالـAPK**
    (`--apk`). يعني لو الـAPK شال كوربس غير اللي اتبنى، أو الشجرة اتغيّرت بعد الكتابة، بتحمرّ.
    فالبوابة ما بقتش تقارن رقم مكتوب بالإيد، وبقت تقارن حقيقة الباك اللي اتشحن.

الاستخدام (من جذر الشجرة):
  python3 tools/write_corpus_lock.py                       # يكتب
  python3 tools/write_corpus_lock.py --check               # يقارن بس (كود خروج 1 لو مختلف)
"""
import argparse
import hashlib
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gate_corpus_identity as gi  # noqa: E402  (نفس قياس الهوية، مش نسخة تانية)

LOCK = 'corpus.lock'
FIELDS = ('version', 'asset', 'sha256', 'bytes', 'entries',
          'tree.files', 'tree.bytes', 'tree.identity')


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def measure(pack, manifest, root):
    if not os.path.isfile(pack):
        raise SystemExit('مفيش باك: ' + pack)
    entries = 0
    if os.path.isfile(manifest):
        with open(manifest, encoding='utf-8', errors='replace') as f:
            entries = sum(1 for ln in f if ln.strip())
    if entries == 0:
        raise SystemExit('مانيفست الباك فاضي أو مش موجود: ' + manifest)
    tree = gi.measure_tree(root)
    if tree is None:
        raise SystemExit('مفيش مجلد vol في الشجرة — مفيش هوية تتحسب')
    return {
        'sha256': sha256_file(pack),
        'bytes': str(os.path.getsize(pack)),
        'entries': str(entries),
        'tree.files': str(tree[0]),
        'tree.bytes': str(tree[1]),
        'tree.identity': tree[2],
    }


def render(text, values):
    """يستبدل قيم الحقول في نص اللوك ويحافظ على التعليقات وترتيب السطور وكل قسم تاني (units.*)."""
    out = []
    for ln in text.splitlines():
        raw = ln.strip()
        if raw and not raw.startswith('#') and '=' in raw:
            k = raw.split('=', 1)[0].strip()
            if k in values:
                out.append('%s=%s' % (k, values[k]))
                continue
        out.append(ln)
    return '\n'.join(out) + ('\n' if text.endswith('\n') else '')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--pack', default='final_pack/zad_corpus.pack')
    ap.add_argument('--manifest', default='final_pack/zad_corpus.manifest')
    ap.add_argument('--root', default='.')
    ap.add_argument('--lock', default=LOCK)
    ap.add_argument('--check', action='store_true', help='ما تكتبش — قارن بس')
    a = ap.parse_args()

    values = measure(a.pack, a.manifest, a.root)
    old = open(a.lock, encoding='utf-8').read() if os.path.isfile(a.lock) else ''
    new = render(old, values)

    print('LOCK_MEASURED ' + ' '.join('%s=%s' % (k, values[k]) for k in FIELDS if k in values))
    if new == old:
        print('LOCK_UNCHANGED')
        return 0
    if a.check:
        for ln in new.splitlines():
            k = ln.split('=', 1)[0].strip()
            if k in values and ln not in old.splitlines():
                print('LOCK_DIFF ' + ln)
        return 1
    open(a.lock, 'w', encoding='utf-8').write(new)
    print('LOCK_WRITTEN ' + a.lock)
    return 0


if __name__ == '__main__':
    sys.exit(main())
