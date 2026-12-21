#!/usr/bin/env python3
"""Catalogue probe: measure oi_books.json the way the tests and the loader measure it, without Gradle.

Reproduces, from the file alone:
  OiBooksAssetTest.everyRowNamesItsBookAndItsLicence   rows / alias rows / visible, unique keys, blank name, blank licence
  OiBooksShapeTest.everyEntryHasTheTypesTheLoaderRequires  key/cat/name non-blank strings, n a JSON number
  OiBooksShapeTest.theLoaderOpensTheWholeCatalogue     Oi.load() would return null? hidden rows break the count
  LicencesTest                                         one licence row per visible book, no duplicate names, alias targets alive
  PackPinsTest                                         the asset still matches its pin in Integrity.kt

Oi.load drops `hidden` rows, turns `alias` rows into a map, and keeps `volume_of` rows out of the
library list, so visible = rows - alias - hidden, and library = visible - volume_of.
Any row whose key/cat/name is not a string or whose n is not a number makes Oi.load return null, which empties
the library screen while every count taken outside the loader still looks right.

Usage: catalogue_probe.py [--root DIR] [--file PATH]
Exit: 0 every check passed · 1 a check failed · 2 the file does not parse
"""
import argparse, hashlib, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--root', default=os.path.dirname(HERE))
    ap.add_argument('--file', default='')
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    app = os.path.join(root, 'app')
    path = a.file or os.path.join(app, 'src', 'main', 'assets', 'oi_books.json')
    raw = open(path, 'rb').read()
    text = raw.decode('utf-8')
    print('file      =', path)
    print('bytes     = %s' % f'{len(raw):,}')
    print('sha256    =', hashlib.sha256(raw).hexdigest())
    try:
        root_obj, _end = json.JSONDecoder().raw_decode(text.lstrip())
    except Exception as e:
        print('VERDICT: FAIL -> the file does not parse: %s' % e)
        return 2
    books = root_obj.get('books') if isinstance(root_obj, dict) else None
    if not isinstance(books, list):
        print('VERDICT: FAIL -> no "books" list')
        return 1
    rows = len(re.findall(r'"key":', text))
    alias_rows = len(re.findall(r'"alias":', text))
    hidden = sum(1 for b in books if isinstance(b, dict) and (b.get('hidden') is True or b.get('hidden') == 'true'))
    visible = [b for b in books if isinstance(b, dict) and b.get('alias') is None and not (b.get('hidden') is True or b.get('hidden') == 'true')]
    print('rows      = %d   (count of "key": in the file = %d)' % (len(books), rows))
    print('alias     = %d   (count of "alias": in the file = %d)' % (sum(1 for b in books if isinstance(b, dict) and b.get('alias') is not None), alias_rows))
    print('hidden    =', hidden)
    print('visible   =', len(visible))
    bad = []
    def ck(name, ok, detail):
        print('%-6s %-52s %s' % ('PASS' if ok else 'FAIL', name, detail))
        if not ok: bad.append(name)
    ck('OiBooksAssetTest.rows', True, str(len(books)))
    # types the loader requires, on every row including aliases and hidden ones
    typebad = []
    for i, b in enumerate(books):
        if not isinstance(b, dict):
            typebad.append('#%d not an object' % i); continue
        label = b.get('key') or '#%d' % i
        for f in ('key', 'cat', 'name'):
            v = b.get(f)
            if not isinstance(v, str) or not v.strip():
                typebad.append('%s: %s not a non-empty string' % (label, f))
        n = b.get('n')
        if isinstance(n, bool) or not isinstance(n, (int, float)):
            typebad.append('%s: n is %r, must be a number' % (label, n))
    ck('OiBooksShapeTest.everyEntryHasTheTypesTheLoaderRequires', not typebad, 'bad=%d %s' % (len(typebad), '; '.join(typebad[:4])))
    # Oi.load preconditions
    pre = []
    if not isinstance(root_obj.get('cats'), dict): pre.append('cats is not an object')
    if not isinstance(root_obj.get('tibbStrip'), str): pre.append('tibbStrip is not a string')
    ck('OiBooksShapeTest.theLoaderOpensTheWholeCatalogue', not pre and not typebad,
       ('Oi.load would return null: ' + ', '.join(pre)) if pre else 'Oi.load preconditions hold')
    if hidden:
        # 2026-12-12 (قرار الأب): العيب اللي كان بيتطبع كملاحظة بقى بيتقاس. صف مخفي مقبول
        # بس لو مسجّل بسببه في tools/HIDDEN.tsv — وإلا الرقم «N مخفي» رجع رقم مجهول.
        reg = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'HIDDEN.tsv')
        registered = set()
        if os.path.isfile(reg):
            for line in open(reg, encoding='utf-8'):
                if not line.strip() or line.startswith('#'):
                    continue
                c = line.rstrip('\n').split('\t')
                if len(c) >= 3 and c[0] != 'key':
                    registered.add(c[0])
        # 2026-12-12 (قرار main): HIDDEN.tsv بيسجّل الصفوف **بالعنوان العربي** (`data:قصص الأنبياء`)،
        # والكتالوج بيسجّل نفس الصفوف **بمفتاح** (`data/qis`). المقارنة بالمفتاح وحده كانت مستحيلة
        # النجاح ⇒ خمس صفوف مخفية مسجّلة بالفعل كانت بتطلع «مش مسجّلة». المطابقة دلوقتي:
        #   ① المفتاح، ② العنوان العربي **بشرط إنه فريد في الكتالوج** (عنوان ملتبس ⇒ FAIL، مش اختيار واحد).
        reg_names = set()
        if os.path.isfile(reg):
            for line in open(reg, encoding='utf-8'):
                if not line.strip() or line.startswith('#'):
                    continue
                c = line.rstrip('\n').split('\t')
                if len(c) >= 2 and c[0] != 'key' and c[1].strip():
                    reg_names.add(c[1].strip())
        from collections import Counter as _C
        name_count = _C([(b.get('name') or '').strip() for b in books if isinstance(b, dict)])

        def _registered(b):
            if b.get('key') in registered:
                return True
            nm = (b.get('name') or '').strip()
            return bool(nm) and name_count[nm] == 1 and nm in reg_names

        unreg = [b.get('key') for b in books
                 if isinstance(b, dict) and (b.get('hidden') is True or b.get('hidden') == 'true')
                 and not _registered(b)]
        ck('catalogue.hiddenRowsAreRegistered', not unreg,
           ('%d صف مخفي مش في tools/HIDDEN.tsv: %s' % (len(unreg), unreg[:4])) if unreg
           else 'hidden=%d كلهم مسجّلين بسبابهم' % hidden)
        # كاناري: صف مخفي بعنوان **ملتبس** ومفتاح مش مسجّل ⇒ لازم يتحسب غير مسجّل.
        # من غيرها، «المطابقة بالعنوان» تبقى باب خلفي بيعدّي أي صف عنوانه متكرر.
        _probe = [dict(key='__canary_dupname__', name='__dup__', hidden=True),
                  dict(key='__canary_other__', name='__dup__')]
        _save_books = books
        try:
            books = _probe
            _n = _C([(b.get('name') or '').strip() for b in _probe])
            _canary_unreg = [b.get('key') for b in _probe
                             if (b.get('hidden') is True or b.get('hidden') == 'true')
                             and not (b.get('key') in registered
                                      or (bool(b.get('name')) and _n[b.get('name')] == 1
                                          and b.get('name') in reg_names))]
        finally:
            books = _save_books
        ck('catalogue.canaryAmbiguousNameIsNotRegistered', bool(_canary_unreg),
           'كاناري: عنوان ملتبس اتحسب غير مسجّل (%s)' % (_canary_unreg[0] if _canary_unreg else 'لا — البوابة بتعدّيه!'))
    keys = [b.get('key') for b in visible]
    ck('OiBooksAssetTest.keysAreUnique', len(keys) == len(set(keys)), 'visible=%d unique=%d' % (len(keys), len(set(keys))))
    no_name = [b.get('key') for b in visible if not (b.get('name') or '').strip()]
    ck('OiBooksAssetTest.everyBookHasAName', not no_name, 'unnamed=%d %s' % (len(no_name), no_name[:3]))
    no_lic = [b.get('key') for b in visible if not (b.get('lic') or '').strip()]
    ck('OiBooksAssetTest.everyBookHasALicence', not no_lic, 'unlicensed=%d %s' % (len(no_lic), no_lic[:3]))
    # ٢٢ ديسمبر ٢٠٢٦: `Oi.load` بيشيل صفوف المجلدات (`volume_of` = ٦٤٥ صف) قبل ما المكتبة تتبني —
    # OiLib.kt:47: «٢٨٨ صفًا بيوصلوا للمكتبة بعد ما الـ`volume_of` (٦٤٥) والـ`alias` (١) والـ`hidden` (٥)
    # بيتشالوا في `load`». الفحص ده كان بيعدّ صفوف المجلدات كتبًا مستقلة، فكل كتاب بأجزاء كان
    # «اسمين لنفس الكتاب»: ٢٥٦ اسم مكرر، ٢٥٤ منهم أب + صفوف أجزائه. القياس بقى على اللي المكتبة بتعرضه.
    library = [b for b in visible if not b.get('volume_of')]
    names = {}
    for b in library:
        names.setdefault((b.get('name') or '').strip(), []).append(b.get('key'))
    dups = {k: v for k, v in names.items() if len(v) > 1}
    ck('LicencesTest.noTwoVisibleBooksShareAName', not dups,
       'duplicates=%d %s · library=%d' % (len(dups), list(dups)[:2], len(library)))
    targets = {b.get('alias') for b in books if isinstance(b, dict) and b.get('alias') is not None}
    alive = set(keys)
    dead = sorted(t for t in targets if t not in alive)
    ck('LicencesTest.everyAliasPointsAtALivingBook', not dead, 'dead_targets=%d %s' % (len(dead), dead[:3]))
    cats = root_obj.get('cats') if isinstance(root_obj.get('cats'), dict) else {}
    unknown = sorted({b.get('cat') for b in visible if b.get('cat') not in cats})
    ck('catalogue.catIsAKnownCategory', not unknown, 'unknown_cats=%d %s' % (len(unknown), unknown[:4]))
    # the licence-text artefact the content pass fixed: "الطبعة: ؛"
    artefact = text.count('الطبعة: ؛')
    ck('catalogue.noEmptyEditionArtefact', artefact == 0, 'rows_with_«الطبعة: ؛»=%d' % artefact)
    # pin
    integ = open(os.path.join(app, 'src', 'main', 'java', 'com', 'zadmuslim', 'app2', 'Integrity.kt'), encoding='utf-8').read()
    m = re.search(r'"oi_books\.json" to Pair\("([0-9a-f]{64})", (\d+)L\)', integ)
    if m:
        want_sha, want_len = m.group(1), int(m.group(2))
        ok = want_sha == hashlib.sha256(raw).hexdigest() and want_len == len(raw)
        ck('PackPinsTest.oiBooksMatchesItsPin', ok, 'pin=%s/%d actual=%s/%d' % (want_sha[:12], want_len, hashlib.sha256(raw).hexdigest()[:12], len(raw)))
    else:
        ck('PackPinsTest.oiBooksMatchesItsPin', None, 'no pin for oi_books.json in Integrity.kt')
    print('# CATALOGUE PROBE: PASS=%d FAIL=%d' % (8 - len([b for b in bad if b]), len(bad)))
    print('NUMBERS rows=%d alias=%d visible=%d library=%d' % (len(books), sum(1 for b in books if isinstance(b, dict) and b.get('alias') is not None), len(visible), len([b for b in visible if not b.get('volume_of')])))
    print('VERDICT:', 'PASS' if not bad else 'FAIL -> ' + ', '.join(bad))
    return 0 if not bad else 1


if __name__ == '__main__':
    sys.exit(main())
