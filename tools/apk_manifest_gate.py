#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""المرحلة التانية من بوابة الـAPK: فحص الـmanifest نفسه (ثابت على النسخة اللى هتتوزع).
الاستخدام:
  python3 apk_manifest_gate.py app.apk            # APK حقيقى (AXML ثنائى)
  python3 apk_manifest_gate.py --xml Manifest.xml # ملف XML نصى
  python3 apk_manifest_gate.py --selftest         # اختبار البوابة على حالات فشل معروفة
"""
import sys, re, zipfile, struct

BLACK = ['android.permission.INTERNET', 'android.permission.READ_EXTERNAL_STORAGE',
         'android.permission.WRITE_EXTERNAL_STORAGE', 'android.permission.RECORD_AUDIO',
         'android.permission.CAMERA', 'android.permission.ACCESS_FINE_LOCATION']
MAX_EXPORTED = 2

def read_manifest(apk):
    with zipfile.ZipFile(apk) as z:
        return z.read('AndroidManifest.xml')

def axml_to_text(b):
    """يستخرج النصوص من AXML: أسماء السمات والقيم النصية (كافى للفحوص)."""
    # AXML: سلسلة النصوص فى chunk من نوع 0x0001
    if len(b) < 8 or struct.unpack_from('<H', b, 0)[0] != 0x0003:
        return None
    off = 8
    strings = []
    while off < len(b):
        t, hsz, sz = struct.unpack_from('<HHI', b, off)
        if sz <= 0:
            break
        if t == 0x0001:
            cnt, _, flags = struct.unpack_from('<III', b, off + 8)
            utf8 = (flags & 0x100) != 0
            p = off + hsz
            offs = struct.unpack_from('<%dI' % cnt, b, p)
            base = p + 4 * cnt
            for o in offs:
                q = base + o
                if utf8:
                    n = b[q]; q += 1
                    if n & 0x80:
                        n = ((n & 0x7f) << 8) | b[q]; q += 1
                    n2 = b[q]; q += 1
                    if n2 & 0x80:
                        n2 = ((n2 & 0x7f) << 8) | b[q]; q += 1
                    strings.append(b[q:q + n2].decode('utf-8', 'replace'))
                else:
                    n = struct.unpack_from('<H', b, q)[0]; q += 2
                    strings.append(b[q:q + n * 2].decode('utf-16-le', 'replace'))
        off += sz
    return '\n'.join(strings)

def checks(manifest_text):
    t = manifest_text or ''
    res = []
    def add(name, val, ok, limit):
        res.append((name, val, limit, 'PASS' if ok else 'FAIL'))
    add('debuggable', bool(re.search(r'debuggable', t)), not re.search(r'debuggable', t), 'غايب/false')
    add('allowBackup', 'غايب' if 'allowBackup' not in t else ('false' if re.search(r'allowBackup\s*=\s*"?false', t) else 'true'), bool(re.search(r'allowBackup\s*=\s*"?false', t)), 'false صريح (الغياب = true افتراضيًا)')
    exp = len(re.findall(r'exported="true"', t))
    add('exported المعلنة', exp, exp <= MAX_EXPORTED, '≤ ٢')
    for p in BLACK:
        short = p.split('.')[-1]
        add('صلاحية %s' % short, short in t, short not in t, 'غايبة')
    return res

def selftest():
    good = 'MainActivity android:exported="true" ZadWidget android:exported="true" android:allowBackup="false" POST_NOTIFICATIONS SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED'
    absent = good.replace(' android:allowBackup="false"', '')
    bad1 = good + ' debuggable=true'
    bad2 = good.replace('allowBackup="false"', 'allowBackup="true"')
    bad3 = good + ' INTERNET'
    bad4 = good + ' RECORD_AUDIO'
    bad5 = good + ' BootReceiver android:exported="true"'
    cases = [('سليم', good, 0), ('debuggable', bad1, 1), ('allowBackup', bad2, 1), ('allowBackup غايب', absent, 1),
             ('إنترنت', bad3, 1), ('ميكروفون', bad4, 1), ('٣ exported', bad5, 1)]
    ok = True
    for name, txt, want_fail in cases:
        r = checks(txt)
        fails = sum(1 for x in r if x[3] == 'FAIL')
        verdict = 'PASS' if fails == want_fail else 'FAIL(الأداة)'
        if fails != want_fail:
            ok = False
        print('  %-14s فشل=%d متوقع=%d ⇒ %s' % (name, fails, want_fail, verdict))
    print('SELFTEST:', 'PASS' if ok else 'FAIL')


EXPECT_PERMS = ['POST_NOTIFICATIONS', 'SCHEDULE_EXACT_ALARM', 'RECEIVE_BOOT_COMPLETED']

def perms_check(manifest_text):
    t = manifest_text or ''
    # الصلاحيات المطلوبة فعلاً: جوه <uses-permission> بس (مش android:permission على مكوّن)
    found = sorted(set(re.findall(r'<uses-permission[^>]*android:name="android\.permission\.([A-Z_]+)"', t)))
    res = [('عدد الصلاحيات', len(found), '= ٣', 'PASS' if len(found) == 3 else 'FAIL')]
    for p in EXPECT_PERMS:
        res.append(('صلاحية %s' % p, p in found, 'موجودة', 'PASS' if p in found else 'FAIL'))
    extra = [f for f in found if f not in EXPECT_PERMS]
    res.append(('صلاحيات زايدة', ','.join(extra) or 'لا شىء', '= ٠', 'PASS' if not extra else 'FAIL'))
    return res

def apk_zip_check(apk):
    out = []
    try:
        with zipfile.ZipFile(apk) as z:
            names = z.namelist()
            packs = [n for n in names if n.endswith('.pack')]
            out.append(('عدد الملفات', len(names), 'معلوم', 'PASS'))
            out.append(('باكات .pack', len(packs), '>= 1', 'PASS' if packs else 'FAIL'))
            for n in packs:
                info = z.getinfo(n)
                out.append(('حجم %s' % n, info.file_size, '> 0', 'PASS' if info.file_size > 0 else 'FAIL'))
    except Exception as e:
        out.append(('فتح APK', type(e).__name__, 'يفتح', 'FAIL'))
    return out

# ---------- AXML حقيقى: تحليل بالـresource-id مش بمطابقة نص ----------
RES_DEBUGGABLE = 0x0101000f
RES_ALLOWBACKUP = 0x01010280
RES_EXPORTED = 0x01010010
RES_NAME = 0x01010003


def _pool(b, off, hsz):
    cnt, _styles, flags = struct.unpack_from('<III', b, off + 8)
    utf8 = bool(flags & 0x100)
    p = off + hsz
    offs = struct.unpack_from('<%dI' % cnt, b, p)
    base = p + 4 * cnt
    out = []
    for o in offs:
        q = base + o
        if utf8:
            n = b[q]; q += 1
            if n & 0x80:
                n = ((n & 0x7f) << 8) | b[q]; q += 1
            n2 = b[q]; q += 1
            if n2 & 0x80:
                n2 = ((n2 & 0x7f) << 8) | b[q]; q += 1
            out.append(b[q:q + n2].decode('utf-8', 'replace'))
        else:
            n = struct.unpack_from('<H', b, q)[0]; q += 2
            out.append(b[q:q + n * 2].decode('utf-16-le', 'replace'))
    return out


def axml_elements(b):
    """[(اسم العنصر, {res_id أو '@اسم': القيمة})] لكل START_ELEMENT فى AXML."""
    if len(b) < 8 or struct.unpack_from('<H', b, 0)[0] != 0x0003:
        return None
    strings, resmap, out, off = [], [], [], 8
    while off + 8 <= len(b):
        t, hsz, sz = struct.unpack_from('<HHI', b, off)
        if sz <= 0:
            break
        if t == 0x0001:
            strings = _pool(b, off, hsz)
        elif t == 0x0180:
            n = (sz - hsz) // 4
            resmap = list(struct.unpack_from('<%dI' % n, b, off + hsz))
        elif t == 0x0102:
            name = struct.unpack_from('<I', b, off + 20)[0]
            astart, asize, acount = struct.unpack_from('<HHH', b, off + 24)
            attrs = {}
            for i in range(acount):
                p = off + 16 + astart + i * asize
                _ans, aname, raw = struct.unpack_from('<III', b, p)
                _dsz, _r0, dtype, data = struct.unpack_from('<HBBI', b, p + 12)
                if raw != 0xFFFFFFFF and raw < len(strings):
                    val = strings[raw]
                elif dtype == 0x12:
                    val = 'true' if data != 0 else 'false'
                elif dtype == 0x03 and data < len(strings):
                    val = strings[data]
                else:
                    val = str(data)
                rid = resmap[aname] if aname < len(resmap) else 0
                key = rid if rid else '@' + (strings[aname] if aname < len(strings) else '?')
                attrs[key] = val
            out.append((strings[name] if name < len(strings) else '?', attrs))
        off += sz
    return out


def checks_axml(els):
    res = []
    def add(name, val, limit, verdict):
        res.append((name, val, limit, verdict))
    dbg = [a[RES_DEBUGGABLE] for _e, a in els if RES_DEBUGGABLE in a]
    add('debuggable', dbg[0] if dbg else 'غايب', 'غايب/false', 'PASS' if all(v == 'false' for v in dbg) else 'FAIL')
    ab = [a[RES_ALLOWBACKUP] for _e, a in els if RES_ALLOWBACKUP in a]
    add('allowBackup=true', ab[0] if ab else 'غايب', 'false', 'PASS' if (ab and all(v == 'false' for v in ab)) else 'FAIL')
    exp = sum(1 for _e, a in els if a.get(RES_EXPORTED) == 'true')
    add('exported="true"', exp, '= %d' % MAX_EXPORTED, 'PASS' if exp == MAX_EXPORTED else 'FAIL')
    raw = sorted({a[RES_NAME] for e, a in els
                  if e in ('uses-permission', 'uses-permission-sdk-23') and RES_NAME in a})
    # AGP/androidx-core inject <pkg>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION; it is not a user permission
    def _short(f):
        return f.split('.')[-1] if '.' in f else f
    own = [f for f in raw if not f.startswith('android.permission.') and '.' in f
           and not f.endswith('.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION')]
    found = sorted({_short(f) for f in raw if f.startswith('android.permission.') or '.' not in f})
    add('عدد الصلاحيات', len(found), '= %d' % len(EXPECT_PERMS), 'PASS' if len(found) == len(EXPECT_PERMS) else 'FAIL')
    for p in EXPECT_PERMS:
        res.append(('صلاحية %s' % p, p in found, 'موجودة', 'PASS' if p in found else 'FAIL'))
    extra = [f for f in found if f not in EXPECT_PERMS]
    add('صلاحيات زايدة', ','.join(extra) or 'لا شىء', '= ٠', 'PASS' if not extra else 'FAIL')
    add('صلاحيات التطبيق نفسه', ','.join(own) or 'لا شىء', 'معلومة', 'PASS')
    return res


# ---------- كاتب AXML مصغّر: عشان البوابة تتجرّب على حالات فشل حقيقية ----------
ATTRS = [('debuggable', RES_DEBUGGABLE), ('allowBackup', RES_ALLOWBACKUP),
         ('exported', RES_EXPORTED), ('name', RES_NAME)]


def _pool_chunk(strings):
    offs, data = [], b''
    for s in strings:
        offs.append(len(data))
        u = s.encode('utf-16-le')
        data += struct.pack('<H', len(s)) + u + b'\x00\x00'
    head = 28
    body = struct.pack('<III', len(strings), 0, 0) + struct.pack('<I', head + 4 * len(strings)) + struct.pack('<I', 0)
    body += struct.pack('<%dI' % len(offs), *offs) + data
    return struct.pack('<HHI', 0x0001, head, 8 + len(body)) + body


def _el(name_i, attrs, strings):
    body = struct.pack('<II', 0, 0) + struct.pack('<II', 0xFFFFFFFF, name_i) + struct.pack('<HHH', 20, 20, len(attrs)) + struct.pack('<HHH', 0, 0, 0)
    for name_idx, val in attrs:
        vi = strings.index(val) if val in strings else 0
        body += struct.pack('<III', 0xFFFFFFFF, name_idx, vi) + struct.pack('<HBBI', 8, 0, 0x03, vi)
    return struct.pack('<HHI', 0x0102, 16, 8 + len(body)) + body


def make_axml(elements):
    """elements = [(اسم العنصر, [(اسم السمة, القيمة)])]"""
    strings = [a for a, _r in ATTRS]
    for ename, attrs in elements:
        if ename not in strings:
            strings.append(ename)
        for a, v in attrs:
            for s in (ename, a, v):
                if s not in strings:
                    strings.append(s)
    idx = {s: i for i, s in enumerate(strings)}
    resmap = struct.pack('<HHI', 0x0180, 8, 8 + 4 * len(ATTRS)) + struct.pack('<%dI' % len(ATTRS), *[r for _a, r in ATTRS])
    rid_of = dict(ATTRS)
    chunks = b''.join(_el(idx[ename], [(idx[a], v) for a, v in attrs], strings) for ename, attrs in elements)
    body = _pool_chunk(strings) + resmap + chunks
    return struct.pack('<HHI', 0x0003, 8, 8 + len(body)) + body


def selftest_axml():
    P = 'android.permission.'
    ok = [(P + 'POST_NOTIFICATIONS', [(P + 'POST_NOTIFICATIONS', 'x')])]
    clean = [('manifest', []),
             ('application', [('allowBackup', 'false')]),
             ('activity', [('exported', 'true'), ('name', '.Main')]),
             ('activity', [('exported', 'true'), ('name', '.Widget')]),
             ('activity', [('exported', 'false'), ('name', '.Hidden')])] + \
            [('uses-permission', [('name', p)]) for p in EXPECT_PERMS]
    cases = [('نظيف', clean, 0),
             ('debuggable=true', clean[:1] + [('application', [('debuggable', 'true'), ('allowBackup', 'false')])] + clean[2:], 1),
             ('allowBackup=true', clean[:1] + [('application', [('allowBackup', 'true')])] + clean[2:], 1),
             ('allowBackup غايب', clean[:1] + [('application', [])] + clean[2:], 1),
             ('3 exported', clean + [('activity', [('exported', 'true'), ('name', '.X')])], 1),
             ('صلاحية زايدة', clean + [('uses-permission', [('name', P + 'INTERNET')])], 2),
             ('صلاحية ناقصة', clean[:-1], 2)]
    bad = 0
    for label, els, want in cases:
        got = [r for r in checks_axml(axml_elements(make_axml(els))) if r[3] == 'FAIL']
        good = len(got) == want
        print('%-18s FAIL=%d متوقع=%d %s' % (label, len(got), want, 'PASS' if good else 'FAIL-CASE'))
        bad += 0 if good else 1
    print('AXML SELFTEST:', 'PASS (7/7)' if bad == 0 else 'FAIL (%d)' % bad)
    return bad


def main():
    if '--selftest' in sys.argv:
        return selftest()
    if '--selftest-axml' in sys.argv:
        return selftest_axml()
    if '--axml' in sys.argv:
        path = sys.argv[sys.argv.index('--axml') + 1]
        els = axml_elements(open(path, 'rb').read())
        if els is None:
            print('FAIL · مش AXML صالح:', path)
            return
        res = checks_axml(els)
        for n, v, lim, verdict in res:
            print('%-26s %-34s %-8s %s' % (n, v, lim, verdict))
        bad = [r for r in res if r[3] == 'FAIL']
        print('GATE:', 'PASS' if not bad else 'FAIL (%d)' % len(bad))
        return
    if '--xml' in sys.argv:
        txt = open(sys.argv[sys.argv.index('--xml') + 1], encoding='utf-8').read()
        res = checks(txt) + perms_check(txt)
    else:
        # المسار الافتراضى للـAPK: تحليل AXML بالـresource-id، مش مطابقة نص
        apk = sys.argv[1]
        els = axml_elements(read_manifest(apk))
        if els is None:
            print('FAIL · manifest مش AXML صالح')
            return
        with open(apk, 'rb') as f:
            blob = f.read()
        print('توقيع APK Signing Block (v2/v3):', 'موجود' if b'APK Sig Block 42' in blob else 'غايب')
        res = checks_axml(els) + apk_zip_check(apk)
    for n, v, lim, verdict in res:
        print('%-26s %-34s %-10s %s' % (n, v, lim, verdict))
    bad = [r for r in res if r[3] == 'FAIL']
    print('GATE:', 'PASS' if not bad else 'FAIL (%d)' % len(bad))

if __name__ == '__main__':
    main()
