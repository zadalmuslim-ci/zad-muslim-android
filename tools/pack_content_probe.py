#!/usr/bin/env python3
"""محتوى الباكات: مدخل نصّه رسالة خطأ أو بلا حرف عربي = عيب بيمر من كل بوابة تانية.

ليه البوابة دي: اتقاس 2026-12-10 إن ١٥ كتاب في الكوربس نصّهم الحرفي `[["", "404: Not Found"]]`
وصفر حرف عربي. التستات اللي بتعدّ الحروف شافتهم «صفر حرف» فعدّتهم فاضيين ومشحمرتش،
و`PackPinsTest` بيتحقق من البصمة مش من المعنى. فالنتيجة إن العيب كان بيوصل للمستخدم.

القواعد:
  · أي مدخل (غير `_idx`) فُكّ وفيه صفر حرف عربي  ⇒ عيب (stub).
  · أي مدخل فُكّ وأوله ٤٠٠ حرف فيه علامة من علامات فشل الشبكة ⇒ عيب.
  · المدخلات الصغيرة (< 8KB مضغوط) بس هي اللي بتتفك بالكامل: نص 404 مستحيل يكون أكبر من كده،
    وفكّ ٤٥٠ ميجا في بوابة مش عملي.
  · باك مشفّر (v3) بيتقرا زي التطبيق: keys.bin + بصمة الشهادة من الشجرة ⇒ DEK ⇒ فك كل chunk.
    لو المفتاح مش موجود، الباك ده يتحسب «غير مقيس» بصراحة، مش PASS ومش FAIL.

Usage:
  pack_content_probe.py PACK [PACK...] [--tree DIR]   فحص باكات
  pack_content_probe.py --root DIR [--tree DIR]       فحص كل *.pack تحت DIR (assets وأي مكان)
  pack_content_probe.py --selfcheck                   يبني باك صغير فيه عطل مزروع ويتأكد إنه أمسكه
  --tree: جذر الشجرة اللي فيها keys.bin و Security.kt (لو مش مذكور بيتخمّن من مسار الباك).
Exit: 0 = كل المدخلات سليمة · 1 = عيب · 2 = مفيش حاجة تتقاس
"""
import argparse, glob, lzma, os, struct, sys, tempfile, zlib, io

MAGIC = 0x314B505A
HEADER = 40
BAD_MARKERS = (b'404: Not Found', b'Not Found', b'Forbidden', b'Gateway Timeout',
               b'timed out', b'timeout', b'Bad Gateway', b'Internal Server Error')
SMALL = 8 * 1024


def _aesgcm():
    try:
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        return AESGCM
    except Exception:
        return None


def _guess_tree(path):
    """جذر الشجرة من مسار الباك: أول مجلد فيه app/src/main."""
    d = os.path.dirname(os.path.abspath(path))
    for _ in range(8):
        if os.path.isdir(os.path.join(d, 'app', 'src', 'main')):
            return d
        up = os.path.dirname(d)
        if up == d:
            break
        d = up
    return None


def load_keys(tree):
    """(deks: id→bytes, سبب). نفس الطريق اللي التطبيق بيمشي فيه: بصمة الشهادة ⇒ KEK ⇒ DEK."""
    if not tree:
        return {}, 'مفيش جذر شجرة (--tree) وبمش قادر أخمّنه'
    here = os.path.dirname(os.path.abspath(__file__))
    if here not in sys.path:
        sys.path.insert(0, here)
    try:
        import corpus_lz
    except Exception as e:
        return {}, 'corpus_lz مش موجود جانب الفحص: %s' % e
    return corpus_lz.load_deks(tree)


def pack_dek(path, deks):
    """DEK الباك بالقاعدة اللي في corpus_lz: اسم الملف بيبدأ بمعرّف الباك."""
    base = os.path.basename(path)
    if base.endswith('.pack'):
        base = base[:-5]
    cand = [k for k in (deks or {}) if base.startswith(k)]
    if not cand:
        return None
    return (deks)[max(cand, key=len)]


def read_index(f):
    f.seek(0)
    h = f.read(HEADER)
    if len(h) < HEADER:
        raise ValueError('short header')
    magic, ver, cs, cc, fc = struct.unpack('<IIIII', h[:20])
    if magic != MAGIC:
        raise ValueError('bad magic')
    io_off, total = struct.unpack('<QQ', h[20:36])
    size = os.fstat(f.fileno()).st_size
    f.seek(io_off)
    idx = f.read(size - io_off)
    chunks = [struct.unpack('<QII', idx[i * 16:(i + 1) * 16]) for i in range(cc)]
    ft = cc * 16
    pool = idx[ft + fc * 32:-4]
    files = {}
    for i in range(fc):
        po, pl, st, ln, crc, _z = struct.unpack('<IIQQII', idx[ft + i * 32:ft + (i + 1) * 32])
        files[pool[po:po + pl].decode('utf-8')] = (st, ln)
    return ver, cs, cc, total, chunks, files


def entry_bytes(f, cs, total, cc, chunks, st, ln):
    buf = bytearray()
    first, last = st // cs, (st + ln - 1) // cs
    for i in range(first, last + 1):
        co, cl, _crc = chunks[i]
        f.seek(co)
        want = total - i * cs if i == cc - 1 else cs
        raw = lzma.LZMADecompressor(format=lzma.FORMAT_RAW,
                                    filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': cs}]).decompress(f.read(cl), want)
        base = i * cs
        a = max(st, base) - base
        b = min(st + ln, base + len(raw)) - base
        buf += raw[a:b]
    return bytes(buf[:ln])


def arabic_letters(b):
    n = 0
    for ch in b.decode('utf-8', 'replace'):
        if '\u0600' <= ch <= '\u06ff' and not ('\u064b' <= ch <= '\u0652' or ch == '\u0640') and ch.isalpha():
            n += 1
    return n


TEXTISH = ('.lzma', '.js', '.json', '.txt')
NOT_CONTENT = ('_idx.lzma', 'manifest.js', '_counts.json')


def is_content(name):
    """مدخل كتاب: ملف نص عربي متوقع. فهارس البحث وإحصاءاتها مش محتوى ومش المفروض فيها عربي."""
    if '/search/' in name or name.endswith(NOT_CONTENT):
        return False
    return name.endswith('.lzma') or (name.startswith('data/') and name.endswith('.js'))
LIMIT = 262144      # 256KB من المدخل تكفي: رسالة 404 أصغر من ١٠٠ بايت
HEAD_AR = 8192      # أول ٨KB من النص لازم تحتوي حروف عربية


def scan(path, deks=None):
    """يرجّع (عدد_المدخلات_المفحوصة, عدد_الصغيرة, [عيوب], مشفّر_بلا_مفتاح؟) — بيفك كل chunk مرة واحدة."""
    with open(path, 'rb') as f:
        ver, cs, cc, total, chunks, files = read_index(f)
        dek = None
        if ver == 3:
            # الباك المختوم بيتقرا: من غير مفتاحه مفيش قياس، ومعاه بيبقى قياس كامل
            dek = pack_dek(path, deks)
            if dek is None or _aesgcm() is None:
                return 0, 0, [], True
            pid = os.path.basename(path)[:-5].split('-')[0]
        need = {}                       # chunk -> [(name, st, ln)]
        for name, (st, ln) in files.items():
            if not name.endswith(TEXTISH):
                continue
            upto = min(ln, LIMIT)
            need.setdefault(st // cs, []).append((name, st, ln))
        bad = []; n = 0; small = 0; unmeasured = []
        for i in sorted(need):
            co, cl, _crc = chunks[i]
            f.seek(co)
            blob = f.read(cl)
            if ver == 3:
                aad = ('v3|%s|%d|%08x' % (pid, i, _crc & 0xffffffff)).encode('ascii')
                blob = _aesgcm()(dek).decrypt(blob[:12], blob[12:], aad)
            want = total - i * cs if i == cc - 1 else cs
            raw = lzma.LZMADecompressor(format=lzma.FORMAT_RAW,
                                        filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': cs}]).decompress(blob, want)
            base = i * cs
            for name, st, ln in need[i]:
                a = max(st, base) - base
                if a >= len(raw):
                    continue
                part = raw[a:a + min(ln, LIMIT)]
                if len(part) < min(ln, LIMIT):
                    continue            # المدخل بيمتد لـ chunk جاي؛ الجزء ده مش كفاية
                if name.endswith('.lzma'):
                    # max_length بيوقف الفك عند أول ٨KB قبل ما يوصل لآخر جزء مقطوع،
                    # فالمدخل الكبير مايتحسبش «تالف» لمجرد إننا قرينا أوله بس.
                    try:
                        txt = lzma.LZMADecompressor().decompress(part, HEAD_AR)
                    except Exception:
                        txt = b''
                    if not txt:
                        if ln <= SMALL:
                            bad.append((name, 'فك الضغط فشل — المدخل صغير ومش ملف lzma سليم')); continue
                        unmeasured.append(name); continue
                else:
                    txt = part
                n += 1
                if ln <= SMALL:
                    small += 1
                head = txt[:400]
                hit = [m.decode() for m in BAD_MARKERS if m in head]
                if hit:
                    bad.append((name, 'نص رسالة خطأ: ' + hit[0])); continue
                if not is_content(name):
                    continue
                if arabic_letters(txt[:HEAD_AR]) == 0:
                    bad.append((name, 'صفر حرف عربي في أول ٨KB'))
        if unmeasured:
            print('   غير مقيس (مدخل كبير مالوش نص مفكوك): %d — %s' % (len(unmeasured), ', '.join(unmeasured[:3])))
        return n, small, bad, False


# ---------- selfcheck: باك صغير بعطل مزروع ----------
def build_pack(path, entries):
    """يكتب باك ZPK1 v2 بسيط (chunk واحد) من قائمة (اسم, بايت)."""
    cs = 1 << 21
    body = b''.join(b for _n, b in entries)
    comp = lzma.compress(body, format=lzma.FORMAT_RAW, filters=[{'id': lzma.FILTER_LZMA2, 'dict_size': cs}])
    chunks = [(HEADER, len(comp), zlib.crc32(body) & 0xffffffff)]
    pool = b''
    ftab = b''
    off = 0
    for name, b in entries:
        po = len(pool)
        pool += name.encode('utf-8')
        ftab += struct.pack('<IIQQII', po, len(name.encode('utf-8')), off, len(b), 0, 0)
        off += len(b)
    io_off = HEADER + len(comp)
    ctab = b''.join(struct.pack('<QII', *c) for c in chunks)
    idx = ctab + ftab + pool
    idx += struct.pack('<I', zlib.crc32(idx) & 0xffffffff)
    head = struct.pack('<IIIII', MAGIC, 2, cs, len(chunks), len(entries)) + struct.pack('<QQ', io_off, len(body))
    head += struct.pack('<I', zlib.crc32(head) & 0xffffffff)
    with open(path, 'wb') as f:
        f.write(head + comp + idx)


def selfcheck():
    d = tempfile.mkdtemp()
    p = os.path.join(d, 'planted.pack')
    good = lzma.compress('DB.oi["x1"]=[["باب", "نص عربي سليم"]];'.encode())
    stub = lzma.compress('DB.oi["ojc1"]=[["", "404: Not Found"]];'.encode())
    empty = lzma.compress('DB.oi["y1"]=[["", ""]];'.encode())
    stubjs = lzma.compress(b'DB.omda=[["", "Forbidden"]];')
    build_pack(p, [('data/oi_lz/x01.lzma', good), ('data/oi_lz/ojc01.lzma', stub),
                   ('data/oi_lz/y01.lzma', empty), ('data/omda.js', stubjs)])
    n, small, bad, sealed = scan(p)
    names = sorted(b[0] for b in bad)
    ok = names == ['data/oi_lz/ojc01.lzma', 'data/oi_lz/y01.lzma', 'data/omda.js']
    print('SELFCHECK scanned=%d small=%d caught=%s' % (n, small, names))
    print('VERDICT: %s' % ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('packs', nargs='*')
    ap.add_argument('--root')
    ap.add_argument('--tree')
    ap.add_argument('--selfcheck', action='store_true')
    a = ap.parse_args()
    if a.selfcheck:
        return selfcheck()
    packs = list(a.packs)
    if a.root:
        packs += [p for p in glob.glob(os.path.join(a.root, '**', '*.pack'), recursive=True) if '/build/' not in p]
    if not packs:
        print('NOTHING TO MEASURE: مفيش باكات'); return 2
    # src/app سيملينك لـ../app: نفس الملف بيتحسب مرتين وبيضاعف كل عدّ
    uniq, seen, dups = [], set(), 0
    for p in packs:
        rp = os.path.realpath(p)
        if rp in seen:
            dups += 1
            continue
        seen.add(rp)
        uniq.append(p)
    packs = uniq
    if dups:
        print('مسارات مكررة (سيملينك لنفس الملف، متعدّتش): %d' % dups)
    tree = a.tree or _guess_tree(packs[0])
    deks, why = load_keys(tree)
    print('مفاتيح: شجرة=%s · DEKs=%d [%s]%s' % (tree, len(deks), ', '.join(sorted(deks)),
                                              '' if why is None else ' · ' + str(why)))
    total_bad = 0; measured = 0; sealed = []
    for p in packs:
        try:
            n, small, bad, is_sealed = scan(p, deks)
        except Exception as e:
            print('FAIL %s — مقروش: %s' % (os.path.basename(p), e)); total_bad += 1; continue
        if is_sealed:
            sealed.append(os.path.basename(p)); continue
        measured += n
        print('%s: مدخلات_صغيرة=%d مفكوكة=%d عيوب=%d' % (os.path.basename(p), small, n, len(bad)))
        for name, why in bad[:20]:
            print('   BAD %s — %s' % (name, why))
        total_bad += len(bad)
    if sealed:
        print('غير مقيس (باك مشفّر، مفتاحه مش هنا): %s' % ', '.join(sealed))
    # السطر الأخير هو اللي الناس بتقراه. باك مشفّر ما اتقريش ⇒ «غير مقيس»، مش PASS.
    if total_bad:
        print('VERDICT: FAIL')
        return 1
    if not measured:
        print('VERDICT: NOT MEASURED — %d باك%s مش مقروء%s (مفتاح الختم مش هنا)'
              % (len(sealed), '' if len(sealed) == 1 else 'ات', '' if len(sealed) == 1 else 'ين'))
        return 2
    print('VERDICT: PASS')
    return 0


if __name__ == '__main__':
    sys.exit(main())
