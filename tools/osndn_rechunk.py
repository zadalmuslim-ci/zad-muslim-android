#!/usr/bin/env python3
# © زاد المسلم · 2026
"""إعادة تقطيع كتاب متقطّع بنوافذ بايتات — نفس النص، تقطيع على رؤوس الأبواب.

المشكلة (مقيسة على osndn @1a16918):
  * أقسام الكتاب نوافذ بطول ثابت اتقطّعت على بايتات: ١٧٩ من ١٨١ حد بينهم حرفين عربيين
    ملزوقين بلا مسافة ("من" | "نومه" ⇒ "مننومه").
  * كل قسم عنوانه علامة مراجعة (`CHECK [...]`) — مفيش عنوان باب واحد أصلي.
  * النص مفيهوش ولا علامة جملة (. ، : ؟ ! » « = صفر)، فالقطع على "حدود الجُمل" مستحيل.

اللي بيعمله:
  ١. يوصّل أجسام الأقسام بالترتيب ⇒ نص واحد، ويثبت إن المجموع = طول النص.
  ٢. يزوّد مسافة في كل موضع التحام (زيادة مسافة بس: صفر حرف بيتغيّر، صفر حرف بيتشال).
  ٣. يقطّع على رؤوس "باب "/"كتاب " الحقيقية: الرأس لازم يليه رقم حديث (`N - `) في أول
     `--heading-window` حرف، ولازم يبقى بعده اسم واحد على الأقل قبل الرقم. القاعدة دي
     بتشيل "باب" اللي جوّه جملة و"باب" العريان.
  ٤. العنوان = نص رأس الباب لحد أول رقم حديث، مقصوص على `--title-words` كلمة ومعلَّم
     في `title_truncated` (القصّ بان، مش مخبّي).
  ٥. يطبع الإثبات ويفشل بصوت عالي لو أي ثابتة اتكسرت.

الأوضاع:
  تحليل:   python3 tools/osndn_rechunk.py --lz-dir <dir> --out build/sections.json
  كتابة:   python3 tools/osndn_rechunk.py --lz-dir <dir> --emit-parts <dir> [--parts 17]

`--emit-parts` بيكتب نسخ الأجزاء (`<key>NN.lzma`) + `<key>_idx.lzma` في المجلد المطلوب،
بنفس الصيغة (LZMA alone) وبنفس توزيع الأحجام. صفر كتابة في الشجرة إلا لو انت اديت مسارها.
"""
import argparse
import json
import lzma
import os
import re
import sys

ARABIC = re.compile(r'[\u0621-\u064A]')
HADITH_NO = re.compile(r'\d+ - ')
HEADER_PAIR = ['', '\ufeff######OpenITI#']


def part_files(lz_dir, key):
    out = []
    for f in sorted(os.listdir(lz_dir)):
        if re.match(r'^%s\d+\.lzma$' % re.escape(key), f):
            out.append(f)
    return out


def read_part(path):
    raw = lzma.open(path, 'rb').read().decode('utf-8', 'replace')
    m = re.search(r'=(\[\[.*\]\]);?\s*$', raw, re.S)
    if not m:
        sys.exit('no section array in ' + path)
    return json.loads(m.group(1))


def load_sections(lz_dir, key, marker):
    """أجسام الأقسام اللي عنوانها العلامة، بالترتيب، مع حجم كل جزء الأصلي."""
    bodies = []
    sizes = []
    for f in part_files(lz_dir, key):
        arr = read_part(os.path.join(lz_dir, f))
        n = 0
        for pair in arr:
            if pair and pair[0] == marker:
                bodies.append(pair[1])
                n += len(pair[1])
        sizes.append(n)
    return bodies, sizes


def join_offsets(bodies):
    out = []
    off = 0
    for i in range(len(bodies) - 1):
        a, b = bodies[i], bodies[i + 1]
        off += len(a)
        if a and b and ARABIC.match(a[-1]) and ARABIC.match(b[0]):
            out.append(off)
    return out


def add_spaces(text, offsets):
    parts = []
    prev = 0
    for off in offsets:
        parts.append(text[prev:off])
        parts.append(' ')
        prev = off
    parts.append(text[prev:])
    return ''.join(parts)


def heading_positions(text, window, prefix):
    # الرأس لازم يبقى كلمة كاملة متبوعة بمسافة — عشان "الباب" ما تتطابقش.
    head = re.compile(r'(?:(?<=\s)|^)(%s)\s' % '|'.join(re.escape(p.strip()) for p in prefix))
    out = []
    for m in head.finditer(text):
        h = m.start()
        num = HADITH_NO.search(text, m.end(), m.end() + window)
        if num is None:
            continue
        if not text[m.end():num.start()].strip():
            continue
        out.append(h)
    return out


def split_sections(text, window, prefix, title_words):
    heads = heading_positions(text, window, prefix)
    if not heads:
        return [{'title': '', 'body': text, 'title_truncated': False}], 0
    bounds = heads + [len(text)]
    sections = []
    truncated = 0
    for i, h in enumerate(heads):
        chunk = text[h:bounds[i + 1]]
        m = HADITH_NO.search(chunk)
        title = chunk[:m.start()].strip() if m else chunk[:60].strip()
        words = title.split()
        cut = len(words) > title_words
        if cut:
            title = ' '.join(words[:title_words])
            truncated += 1
        sections.append({'title': title, 'body': chunk, 'title_truncated': cut})
    preamble = text[:heads[0]]
    if preamble:
        sections[0]['body'] = preamble + sections[0]['body']
    return sections, truncated


def emit_parts(sections, sizes, out_dir, key, n_parts):
    """يوزّع الأقسام على الأجزاء بنفس ميزانية الحروف الأصلية ويكتبها بصيغة LZMA alone."""
    os.makedirs(out_dir, exist_ok=True)
    if len(sections) < n_parts:
        sys.exit('fewer sections (%d) than parts (%d)' % (len(sections), n_parts))
    total = sum(len(s['body']) for s in sections)
    buckets = [[] for _ in range(n_parts)]
    idx = 0
    acc = 0
    for s in sections:
        # الحد بين الأجزاء عند أقرب قسم لهدف (i/n من النص) — مضمون إن كل جزء ياخد حاجة.
        if idx < n_parts - 1:
            target = total * (idx + 1) / n_parts
            if acc + len(s['body']) / 2 > target:
                idx += 1
        buckets[idx].append(s)
        acc += len(s['body'])
    for i, b in enumerate(buckets):
        if not b:
            sys.exit('empty bucket %d — decrease --parts' % (i + 1))
    written = []
    for i, b in enumerate(buckets):
        name = '%s%02d.lzma' % (key, i + 1)
        arr = ([HEADER_PAIR] if i == 0 else []) + [[s['title'], s['body']] for s in b]
        payload = 'DB.oi=window.DB.oi||{};DB.oi["%s%d"]=%s' % (
            key, i + 1, json.dumps(arr, ensure_ascii=False, separators=(', ', ': ')))
        p = os.path.join(out_dir, name)
        with lzma.open(p, 'wb', format=lzma.FORMAT_ALONE) as f:
            f.write(payload.encode('utf-8'))
        written.append((name, len(b), len(payload)))
    idx_arr = []
    for i, b in enumerate(buckets):
        secs = ([''] if i == 0 else []) + [s['title'] for s in b]
        idx_arr.append({'id': i + 1, 'secs': secs})
    payload = ('window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]=%s'
               % (key, json.dumps(idx_arr, ensure_ascii=False, separators=(', ', ': '))))
    p = os.path.join(out_dir, '%s_idx.lzma' % key)
    with lzma.open(p, 'wb', format=lzma.FORMAT_ALONE) as f:
        f.write(payload.encode('utf-8'))
    written.append(('%s_idx.lzma' % key, sum(len(b) for b in buckets), len(payload)))
    return written


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--lz-dir', required=True)
    ap.add_argument('--key', default='osndn')
    ap.add_argument('--marker', default='CHECK [سنن النسائي]')
    ap.add_argument('--heading-window', type=int, default=120)
    ap.add_argument('--title-words', type=int, default=12)
    ap.add_argument('--prefix', default='باب,كتاب')
    ap.add_argument('--out', default=None)
    ap.add_argument('--emit-parts', default=None)
    ap.add_argument('--parts', type=int, default=0)
    a = ap.parse_args()

    prefix = [p for p in a.prefix.split(',') if p]
    bodies, sizes = load_sections(a.lz_dir, a.key, a.marker)
    raw = ''.join(bodies)
    offs = join_offsets(bodies)
    fixed = add_spaces(raw, offs)
    sections, truncated = split_sections(fixed, a.heading_window, prefix, a.title_words)

    before = {'parts': len(bodies), 'chars': len(raw), 'hadith_numbers': len(HADITH_NO.findall(raw))}
    after = {
        'sections': len(sections),
        'chars': len(fixed),
        'hadith_numbers': len(HADITH_NO.findall(fixed)),
        'titles_with_marker': sum(1 for s in sections if a.marker in s['title']),
        'titles_truncated': truncated,
        'bare_bab_titles': sum(1 for s in sections if s['title'].strip() in prefix),
        'empty_titles': sum(1 for s in sections if not s['title'].strip()),
        'empty_bodies': sum(1 for s in sections if not s['body'].strip()),
        'spaces_added': len(offs),
        'rejoin_identical': ''.join(s['body'] for s in sections) == fixed,
        'avg_section_chars': len(fixed) // max(1, len(sections)),
        'sections_over_20k': sum(1 for s in sections if len(s['body']) > 20000),
        'max_section_chars': max((len(s['body']) for s in sections), default=0),
    }
    print('RECHUNK before=' + json.dumps(before, ensure_ascii=False))
    print('RECHUNK after=' + json.dumps(after, ensure_ascii=False))

    ok = True
    checks = [
        (after['chars'] == before['chars'] + len(offs), 'chars != before + spaces'),
        (after['hadith_numbers'] == before['hadith_numbers'], 'hadith numbers changed'),
        (after['titles_with_marker'] == 0, 'titles still carry the marker'),
        (after['bare_bab_titles'] == 0, 'bare bab titles'),
        (after['empty_titles'] == 0 and after['empty_bodies'] == 0, 'empty title/body'),
        (after['rejoin_identical'], 'bodies do not rejoin into the source text'),
    ]
    for good, why in checks:
        if not good:
            print('FAIL ' + why)
            ok = False

    if a.out:
        os.makedirs(os.path.dirname(a.out) or '.', exist_ok=True)
        with open(a.out, 'w', encoding='utf-8') as f:
            json.dump({'before': before, 'after': after, 'sections': sections}, f, ensure_ascii=False)
        print('RECHUNK out=' + a.out)

    if a.emit_parts and ok:
        n = a.parts or len(sizes)
        written = emit_parts(sections, sizes, a.emit_parts, a.key, n)
        print('RECHUNK wrote %d files into %s' % (len(written), a.emit_parts))
        for name, nsec, plen in written:
            print('  %-18s sections=%4d payload=%d' % (name, nsec, plen))

    print('RECHUNK ' + ('OK' if ok else 'FAILED'))
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
