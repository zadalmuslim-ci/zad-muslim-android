#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يبني سجل الصفوف المخفية tools/HIDDEN.tsv بسبب مكتوب لكل صف، ويطفي الإخفاء عن الصفوف
اللي متنها مشحون في الـAPK ومفيش توأم ليها.

تشغيل: python3 build_ledger.py [--write]
بلا --write بيطبع الأرقام بس.
"""
import json, os, re, sys

CAT = 'app/src/main/assets/oi_books.json'
LEDGER = 'tools/HIDDEN.tsv'
MAN = '/tmp/MAN.tsv'
ARCH = '/tmp/arch.txt'
VOLDATA = '/tmp/voldata.txt'

# صفوف متنها مشحون في الأصول، فريد، وشكلها ليها قارئ في Direct.kt ⇒ تظهر.
UNHIDE = {
    'data/qis': 'قصص الأنبياء — ابن كثير',
    'data/mutun': 'متون الحفظ',
    'data/arbaeen_sharh': 'شروح الأربعين النووية',
    'data/jazariyya': 'المقدمة الجزرية',
    'data/dp/burda_busiri': 'البردة',
}

# صفوف نسخة تانية: المفتاح اللي بيحمل الكتاب في المكتبة.
DUP = {
    'oih': ['ibnhs'],
    'data:أسباب النزول': ['asbab'],
    'dp:الفقه الأكبر': ['x063'],
    'dp:تهذيب التهذيب لابن حجر': ['taht'],
    'data:الأربعون النووية': ['arb40'],
    'data:صحيح البخاري': ['bk110', 'bk1681'],
    'data:صحيح مسلم': ['ms109', 'ms1727'],
    'data:سنن النسائي': ['nasi'],
    'data:المقدمة الجزرية في التجويد لابن الجزري (المتوفى ٨٣٣هـ)': ['data/jazariyya'],
    'data:أبواب الطهارة من «شرح العمدة في الفقه» لشيخ الإسلام ابن تيمية (ت ٧٢٨هـ': ['data/omda'],
    'dp:تقريب التهذيب لابن حجر': ['tqrb'],
    'x053': ['rwdat'],
    'ibnqywabil': ['okh'],
    'sham': ['shamjk'],
}

# صفوف متنها مشحون وبيقدّمه شاشة مستقلة (مش المكتبة) — الصف في المكتبة يبقى تكرار.
SCREEN = {
    'tqrb': ('vol/data/dp/rijal_taqrib_1.js', 'Rijal.kt'),
    'taht': ('vol/data/dp/rijal_tahdhib_1.js', 'Rijal.kt'),
    'data:تفسير الجلالين لجلال الدين المحلي (ت ٨٦٤هـ) وجلال الدين السيوطي (ت ٩١١': ('vol/data/tafsir_jalalayn.js', 'Tafsir.kt'),
    'mkht': ('vol/data/tafsir_mokhtasar.js', 'Tafsir.kt'),
    'mysr': ('vol/data/tafsir_muyassar.js', 'Tafsir.kt'),
    'hisn': ('vol/data/hisn106.js', 'Hisn.kt'),
}


def ishid(b):
    return b.get('hidden') is True or str(b.get('hidden')) == 'true'


def assets_set():
    out = set()
    for root, dirs, files in os.walk('app/src/main/assets'):
        for f in files:
            out.add(os.path.relpath(os.path.join(root, f), 'app/src/main/assets'))
    for line in open(VOLDATA):
        line = line.strip()
        pre = 'app/src/main/assets/'
        if line.startswith(pre):
            out.add(line[len(pre):])
    return out


def manifest():
    man = {}
    for line in open(MAN, encoding='utf-8'):
        if line.startswith('#'):
            continue
        p = line.rstrip('\n').split('\t')
        if len(p) == 3 and p[0] != 'pack':
            man[p[1]] = int(p[2])
    return man


def archive():
    return {os.path.basename(x) for x in open(ARCH).read().split()}


def volpaths(b):
    parts = b.get('parts') or []
    if parts:
        return ['vol/data/oi_lz/' + p.split('|')[0].strip() + '01.lzma' for p in parts]
    n = int(b.get('n') or 0)
    return ['vol/data/oi_lz/%s%02d.lzma' % (b['key'], i) for i in range(1, max(n, 1) + 1)]


def declared(b, assets):
    out = []
    for f in (b.get('files') or []):
        f = str(f)
        cands = [f, 'vol/data/' + f]
        if f.startswith('data/'):
            cands.append('vol/data/' + f[5:])
        for c in cands:
            if c in assets:
                out.append(c)
                break
    return out


def main():
    write = '--write' in sys.argv
    assets = assets_set()
    man = manifest()
    arch = archive()
    d = json.load(open(CAT, encoding='utf-8'))
    books = d['books']
    bykey = {b['key']: b for b in books}
    visible_keys = {b['key'] for b in books if not ishid(b)}

    # 1) إطفاء الإخفاء عن الصفوف اللي متنها مشحون وفريد
    changed = []
    for k in UNHIDE:
        b = bykey.get(k)
        if b is None:
            raise SystemExit('UNHIDE: مفتاح مش موجود: ' + k)
        if ishid(b):
            b.pop('hidden', None)
            changed.append(k)
    if write and changed:
        open(CAT, 'w', encoding='utf-8').write(json.dumps(d, ensure_ascii=False, indent=1))

    rows = []
    counts = {}
    for b in books:
        if not ishid(b):
            continue
        k = b['key']
        dec = declared(b, assets)
        vol = volpaths(b)
        shipped = [p for p in dec + vol if p in assets]
        packhits = [(p.replace('vol/data/', 'data/'), man[p.replace('vol/data/', 'data/')])
                    for p in vol if p.replace('vol/data/', 'data/') in man]
        archhits = [os.path.basename(p) for p in vol if os.path.basename(p) in arch]
        if b.get('alias'):
            reason = 'alias'
            src = 'alias→' + str(b['alias'])
            note = 'صف مرادف: اسم تاني لنفس الكتاب، محتواه في الصف المعتمد.'
        elif k in DUP:
            reason = 'second-copy'
            src = 'dup→' + ','.join(DUP[k])
            note = 'نسخة تانية من نفس الكتاب؛ الصف المعتمد في المكتبة: ' + ' · '.join(
                '%s (%s)' % (x, bykey[x]['name'][:40]) for x in DUP[k])
        elif k in SCREEN:
            f, reader = SCREEN[k]
            reason = 'screen'
            src = 'screen→%s@%s' % (f, reader)
            note = 'متنه مشحون لكن بيقدّمه قسمه المستقل (%s)، وصف المكتبة كان هيكرره.' % reader
        elif shipped:
            raise SystemExit('صف متنو مشحون وفريد ومفيش له سبب مسجّل: %s — لازم يظهر' % k)
        elif packhits:
            reason = 'corpus-only'
            src = 'pack→%s (%d B)' % packhits[0]
            note = 'متنه في zad_corpus.pack (حزمة المحتوى اللي المستخدم بيستوردها) مش في أصول الـAPK؛ المكتبة مش بتفتحه من غير استيراد.'
            if archhits:
                note += ' نسخة قديمة في corpus/archive/oi_lz/%s.' % archhits[0]
        elif archhits:
            reason = 'archive-only'
            src = 'archive→corpus/archive/oi_lz/' + archhits[0]
            note = 'متنه في أرشيف الكوربس جوّه الشجرة (حزمة قديمة مسحوبة من الأصول) ومش في أي باك؛ بيدخل فهرس البحث.'
        else:
            reason = 'no-reason'
            src = ''
            note = 'مفيش متن ولا مصدر متن — صف بلا محتوى، محتاج قرار.'
        counts[reason] = counts.get(reason, 0) + 1
        rows.append([k, str(b.get('name', ''))[:70], reason, src,
                     'yes' if shipped else 'no', ';'.join(shipped[:4]), note])

    if write:
        with open(LEDGER, 'w', encoding='utf-8') as fh:
            fh.write('# سجل الصفوف المخفية في oi_books.json — كل صف مخفي بسببِه المكتوب ودليله.\n')
            fh.write('# البوابة tools/gate_hidden.py بتقراه: صف مخفي بلا سبب مكتوب = FAIL.\n')
            fh.write('# reason: alias · second-copy · screen · corpus-only · archive-only\n')
            fh.write('# key\tname\treason\treason_source\tcontent\tcontent_files\tnote\n')
            for r in rows:
                fh.write('\t'.join(r) + '\n')
    print('hidden=%d visible=%d' % (len(rows), len(visible_keys) + len(changed)))
    print('reasons:', json.dumps(counts, ensure_ascii=False, sort_keys=True))
    print('unhidden:', changed)
    return counts


if __name__ == '__main__':
    main()
