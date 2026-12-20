#!/usr/bin/env python3
"""Word-containment test between a direct book and its OpenITI counterpart, both read from the packs."""
import sys, os, json, re, lzma
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import book_export as BE
from zpk_index import Pack

APK = ['/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack', '/downloads/oi_new6.pack']
IDX = {}
for p in APK:
    if not os.path.exists(p):
        continue
    k = Pack(p)
    for e in k.entries:
        IDX.setdefault(e, k)
BE.PACKS = ['/downloads/zad_corpus.pack', '/downloads/oi_new6.pack', '/downloads/zadlib.pack']
CORE = BE.open_pack()[1]

AR = re.compile(r'[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]+')
DIA = re.compile('[\u064B-\u0652\u0670\u0640]')

def words(text):
    text = DIA.sub('', text)
    out = set()
    for w in AR.findall(text):
        if len(w) < 2:
            continue
        w = w.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
        out.add(w)
    return out

def direct_text(files):
    parts = []
    for f in files:
        k = IDX.get(f)
        if k is None:
            continue
        t = k.read(f).decode('utf-8', 'replace')
        t = re.sub(r'/\*.*?\*/', ' ', t, flags=re.S)
        parts.append(t)
    return ' '.join(parts)

def oi_text(key):
    try:
        secs = BE.sections(CORE, key)
    except SystemExit:
        return ''
    return ' '.join((s[1] if isinstance(s, (list, tuple)) and len(s) > 1 else '') for s in secs)

def run(pairs):
    db = {b['key']: b for b in json.load(open('/tmp/direct_books3.json'))['books']}
    db['fat'] = dict(key='fat', name='مجموع فتاوى ابن تيمية', files=['data/fat_v%02d.js' % i for i in range(1, 36)])
    rows = []
    for dk, ok in pairs:
        d = db[dk]
        dt = direct_text(d['files'])
        ot = oi_text(ok)
        dw, ow = words(dt), words(ot)
        rows.append(dict(direct=dk, oi=ok, dw=len(dw), ow=len(ow),
                         d_minus_o=len(dw - ow), o_minus_d=len(ow - dw),
                         d_chars=len(dt), o_chars=len(ot)))
        r = rows[-1]
        print(f"{dk[:26]:28s} {ok:8s} D={r['dw']:>7} O={r['ow']:>7}  D-O={r['d_minus_o']:>6}  O-D={r['o_minus_d']:>6}  chars {r['d_chars']:>9}/{r['o_chars']:>9}")
    json.dump(rows, open('/tmp/contain2.json', 'w'), ensure_ascii=False, indent=1)

PAIRS = [
    ('data:صحيح البخاري', 'bk110'), ('data:صحيح مسلم', 'ms109'), ('data:سنن الترمذي', 'tm140'),
    ('data:سنن النسائي', 'nasi'), ('data:سنن ابن ماجه', 'maja'), ('data:سنن أبي داود', 'daud'),
    ('data:سنن الدارمي', 'darm'), ('data:صحيح ابن حبان', 'olf'), ('data:صحيح ابن خزيمة', 'khuz'),
    ('data:الأدب المفرد', 'admuf'), ('dp:السيرة النبوية لابن هشام', 'oih'), ('dp:السيرة النبوية لابن هشام', 'ibnhs'),
    ('data:أسباب النزول', 'asbab'), ('data:بداية المجتهد ونهاية المقتصد', 'bidaya'),
    ('dp:العقيدة الواسطية', 'x057'), ('dp:الفقه الأكبر', 'x063'), ('dp:تهذيب التهذيب لابن حجر', 'taht'),
    ('data:قصص الأنبياء لابن كثير', 'oiq'),
]
if __name__ == '__main__':
    run(PAIRS)
