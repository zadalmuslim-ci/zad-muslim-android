"""بوابة المجلدات: كل مجلد على القرص شايفه القارئ، وكل مجلد في الفهرس له ملف.

المقارنة العمياء (عدد الملفات مقابل مدخلات `DB.oiIdx`) بتحمرّ على ٤٣ كتابًا و١١٤ مجلدًا كذبًا،
لأن `OiLib.volumes` بيبني القايمة من ملفات القرص (`ownVolumes`) وبيزوّد اللي الفهرس نسيه
(`extendWithFiles`). فالبوابة بتقيس اللي **المستخدم بيشوفه**:

  A) مجلد على القرص مش واصل للقارئ (ثقب قبل مجلد أعلى) = FAIL باسم الكتاب وأول مجلد مخفي.
  B) فهرس بيوعد بمجلد وملفه غايب = FAIL باسم الكتاب والمجلدات الناقصة.
     ده الاتجاه اللي بيخفي نصًا: القارئ بيعرض مجلدًا ملفه غايب فيطلع فاضي.
"""
import io, json, lzma, os, re

from gate_scanned import scanned

NAME = "كل مجلد على القرص شايفه القارئ، وكل مجلد في الفهرس له ملف — FAIL بالاسم والمجلد"


def gate(root):
    assets = os.path.join(root, 'app/src/main/assets')
    oi = os.path.join(assets, 'vol/data/oi_lz')
    if not os.path.isdir(oi):
        return False, 'مجلد oi_lz مش موجود'
    books = json.load(io.open(os.path.join(assets, 'oi_books.json'), encoding='utf-8'))['books']
    bundle = {}
    for cand in (os.path.join(root, 'corpus/oi_index.js'), os.path.join(assets, 'oi_index.js')):
        if os.path.isfile(cand):
            t = io.open(cand, encoding='utf-8').read()
            c = t.index('DB.oiIdx=') + len('DB.oiIdx=')
            bundle = json.loads(t[c:t.rindex('}') + 1])
            break
    disk, own = {}, {}
    for f in os.listdir(oi):
        if not f.endswith('.lzma'):
            continue
        if f.endswith('_idx.lzma'):
            k = f[:-9]
            try:
                txt = lzma.decompress(io.open(os.path.join(oi, f), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8', 'replace')
                m = re.search(r'\[', txt)
                obj = json.JSONDecoder().raw_decode(txt[m.start():])[0] if m else None
                own[k] = len(obj) if isinstance(obj, list) else 0
            except Exception:
                own[k] = -1
            continue
        m = re.match(r'^(.*?)(\d{2})\.lzma$', f)
        if m:
            disk.setdefault(m.group(1), set()).add(int(m.group(2)))
        else:
            disk.setdefault(f[:-5], set()).add(0)
    hidden, phantom, checked = [], [], 0
    for b in books:
        key = b.get('key') or ''
        if b.get('src') == 'direct' and b.get('files'):
            continue
        nums = sorted(disk.get(key, ()))
        if not nums and key not in own and key not in bundle:
            continue
        checked += 1
        if b.get('parts'):
            idxn = len(b['parts'])
        elif b.get('idx'):
            idxn = len(bundle.get(str(b['idx']).removeprefix('group:'), []) or [])
        elif key in own:
            idxn = max(0, own[key])
        else:
            idxn = len(bundle.get(key) or [])
        contig = 0
        for i, v in enumerate(nums):
            if v == i + 1:
                contig = v
            elif v == 0 and i == 0:
                contig = 1
            else:
                break
        reach = max(contig, idxn)
        far = [v for v in nums if v > reach]
        if far:
            hidden.append('%s: %d مجلدًا على القرص مش واصل (أولها %d)' % (key, len(far), far[0]))
        if idxn > len(nums):
            have = set(nums)
            miss = [v for v in range(1, idxn + 1) if v not in have]
            phantom.append('%s: الفهرس بيوعد %d ومفيش غير %d (ناقص %s)' % (key, idxn, len(nums), ','.join(str(x) for x in miss[:5])))
    if hidden:
        return False, 'مجلدات مخفية عن القارئ: %d كتابًا — %s · %s' % (len(hidden), ' · '.join(hidden[:6]), scanned(checked, 'books'))
    if phantom:
        return False, 'فهرس بيوعد بمجلد بلا ملف: %d كتابًا — %s · %s' % (len(phantom), ' · '.join(phantom[:6]), scanned(checked, 'books'))
    return True, 'المجلدات: 0 مخفي و0 موعود بلا ملف في %d كتابًا (قاعدة OiLib.volumes) · %s' % (checked, scanned(checked, 'books'))


run = gate


# كاناري البوابة: كتاب واحد بفهرس بيوعد بمجلدين وملف واحد ⇒ لازم تفشل.
CANARY = ("__files__", [
    ("app/src/main/assets/oi_books.json", '{"books":[{"key":"zz","name":"كتاب","src":"oi"}]}\n'),
    ("corpus/oi_index.js", 'window.DB={};DB.oiIdx={"zz": [{"id": 1, "secs": []}, {"id": 2, "secs": []}]};\n'),
    ("app/src/main/assets/vol/data/oi_lz/zz01.lzma", 'x'),
])
