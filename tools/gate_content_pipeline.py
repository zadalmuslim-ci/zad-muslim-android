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
import hashlib, json, os, subprocess, sys

REL = 'app/src/main/assets/vol/data/oi_lz'
STAMP = 'tools/CONTENT_PIPELINE.stamp'
PIPE = 'tools/content_pipeline'


def _sha(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def _last_commit(root, path):
    """آخر كوميت لمس المسار ده — دليل من git، مش تخمين."""
    try:
        out = subprocess.run(["git", "log", "-1", "--format=%h %ad", "--date=short", "--", path],
                             cwd=root, capture_output=True, text=True, timeout=30)
        return out.stdout.strip() if out.returncode == 0 else ''
    except Exception:
        return ''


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
        # 2026-12-12 (قرار main): الرسالة القديمة كانت بتشاور على المتهم الغلط («تعديل بالإيد؟»).
        # التشخيص المقاس على 89fb4ab: ٦٢٥ ملف oi_lz قبل وبعد · صفر blob مختلف · وقيمة الختم مطابقة
        # لـd15f643 ⇒ الختم نفسه اتولّد على شجرة تانية، والمحتوى بريء. رسالة البوابة هي اللي بتوجّه
        # الوكيل اللي بعدها، فلو شاورت على المتهم الغلط الشغل كله بيروح مكان غلط.
        bad.append('الختم المدفوع مش من الشجرة دي (الختم=%s · الحالي=%s)'
                   % (str(st.get('corpus'))[:12], cur[:12]))
        d = os.path.join(root, REL)
        n_now = len([x for x in os.listdir(d) if x.endswith('.lzma')])
        bad.append('ملفات oi_lz: دلوقتي=%d · الختم بيقول books=%s' % (n_now, st.get('books', '?')))
        stamp_c = _last_commit(root, STAMP)
        cont_c = _last_commit(root, REL)
        if stamp_c or cont_c:
            bad.append('آخر تغيير: الختم في %s · المحتوى في %s' % (stamp_c or '?', cont_c or '?'))
        bad.append('يا الختم اتولّد على شجرة تانية (المحتوى سليم)، يا حد عدّل .lzma بالإيد — '
                   'والفرق بينهم بيتشوف من الكوميتين فوق، مش من التخمين')
    if bad:
        return False, ' · '.join(bad[:4])
    return True, f'الخط اتشغّل · {st.get("books", "?")} كتاب · {cur[:12]}'


if __name__ == '__main__':
    ok, why = gate(sys.argv[1] if len(sys.argv) > 1 else '.')
    print(('PASS' if ok else 'FAIL'), '-', why)
    sys.exit(0 if ok else 1)
