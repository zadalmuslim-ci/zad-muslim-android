"""بوابة العناوين المولّدة: مفيش عنوان معروض يبدأ بماركر آلي (AUTO / EDITOR / CHECK).

السبب (2026-12-13): ملف `x104` المشحون عناوين أقسامه كلها مبدوءة بـ`AUTO `، و`corpus/oi_index.js`
فيه `EDITOR` جوّه ٧٨ عنوانًا في ١٠ كتب. المستخدم بيقرا «AUTO باب كذا» — ده ماركر خط أنابيب
وصل لشاشة القارئ. الماركر يتشال، والعنوان يفضل.
"""
import io, json, os, re

from gate_scanned import scanned

NAME = "صفر عنوان معروض يبدأ بماركر آلي (AUTO · EDITOR · CHECK)"
MARK = re.compile(r'^\s*(AUTO|EDITOR|CHECK)\s*[|\]:\-]?\s*')


def titles_of(root):
    assets = os.path.join(root, 'app/src/main/assets')
    books = json.load(io.open(os.path.join(assets, 'oi_books.json'), encoding='utf-8'))['books']
    out = [(b.get('key') or '', 'name', b.get('name') or '') for b in books]
    for cand in (os.path.join(root, 'corpus/oi_index.js'), os.path.join(assets, 'oi_index.js')):
        if os.path.isfile(cand):
            t = io.open(cand, encoding='utf-8').read()
            c = t.index('DB.oiIdx=') + len('DB.oiIdx=')
            idx = json.loads(t[c:t.rindex('}') + 1])
            for k, vols in idx.items():
                for v in (vols or []):
                    for s in (v.get('secs') or []):
                        out.append((k, 'sec', s))
            break
    return out


def gate(root):
    bad = []
    n = 0
    for k, kind, s in titles_of(root):
        n += 1
        if MARK.match(s or ''):
            bad.append('%s/%s: %s' % (k, kind, (s or '')[:40]))
    if bad:
        return False, 'عناوين بماركر آلي: %d من %d — %s · %s' % (len(bad), n, ' · '.join(bad[:6]), scanned(n, 'titles'))
    return True, 'عناوين بماركر آلي: 0 من %d عنوانًا معروضًا · %s' % (n, scanned(n, 'titles'))


run = gate

CANARY = ("__files__", [
    ("app/src/main/assets/oi_books.json", '{"books":[{"key":"zz","name":"كتاب","src":"oi"}]}\n'),
    ("corpus/oi_index.js", 'window.DB={};DB.oiIdx={"zz": [{"id": 1, "secs": ["AUTO باب"]}]};\n'),
])
