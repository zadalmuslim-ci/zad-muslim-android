#!/usr/bin/env bash
# © زاد المسلم · 2026 — خط أنابيب المحتوى: حتمي، صفر حذف، بيكتب ختم.
# الاستخدام: bash tools/content_pipeline/runall.sh [<tree>]
set -euo pipefail
ROOT="${1:-.}"
cd "$ROOT"
D=app/src/main/assets/vol/data/oi_lz
P=tools/content_pipeline
python3 "$P/strip_markers.py" 600
python3 "$P/fix_format.py" 600
python3 "$P/restore_headings.py"
python3 "$P/apply49.py" 600
python3 "$P/apply49b.py" 600
python3 "$P/split3.py" 120 600
python3 "$P/split3.py" 40 600
python3 "$P/filltitles.py" "$D" 600
python3 "$P/fixcheck.py" "$D"
python3 "$P/gen_derived_titles.py"
# الفهرس: دمج الأصول الموجودة، وبعدها توليد اللي فهرسه فاضي من متنه
python3 "$P/refresh_index.py"
python3 "$P/merge_index.py"
python3 "$P/gen_index.py"
python3 tools/gen_tree_manifest.py --tree . --out tools/TREE_MANIFEST.txt
python3 - <<'PY'
import hashlib, json, os
REL='app/src/main/assets/vol/data/oi_lz'; P='tools/content_pipeline'
def sha(p):
    h=hashlib.sha256()
    with open(p,'rb') as f:
        for b in iter(lambda: f.read(1<<20), b''): h.update(b)
    return h.hexdigest()
ch=hashlib.sha256(); n=0
for f in sorted(os.listdir(REL)):
    if f.endswith('.lzma'):
        ch.update(f.encode()); ch.update(sha(os.path.join(REL,f)).encode()); n+=1
st={'scripts':{f: sha(os.path.join(P,f)) for f in sorted(os.listdir(P)) if f.endswith(('.py','.sh'))},
    'corpus': ch.hexdigest(), 'books': n}
json.dump(st, open('tools/CONTENT_PIPELINE.stamp','w'), ensure_ascii=False, indent=1)
print('ختم:', st['corpus'][:12], '·', n, 'ملف')
PY
python3 tools/gate_content_pipeline.py .
python3 "$P/gate_empty_index.py" .
python3 "$P/gate_no_markers.py" .
python3 "$P/gate_index_sync.py" .
python3 tools/gate_source_ratio.py .
python3 "$P/gate_source_anchors.py" .
python3 tools/gate_no_outside_paths.py .
