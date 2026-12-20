#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تست حتمية لـ`build_pack.py` — ثوانٍ، بلا شبكة، بلا أصول كبيرة.

بيغطي الحاجات اللي لو اتكسرت الحزمة بتتغيّر بصمتها بصمت:
  1. نفس المفاتيح + نفس المصدر ⇒ نفس sha256 (تشغيلين، مقارنة بايت-ببايت).
  2. مفتاح ناقص ⇒ كود خروج 2، ومفيش باك بيتكتب.
  3. ملف شكله مش معروف ⇒ كود خروج 4 (غير مقيس = بناء واقف).
  4. مفتاح ممنوع (had_) ⇒ كود خروج 7.
  5. استبعاد مجموعة كاملة ⇒ المفاتيح بتخرج من الحزمة وعدد المداخل بيقل.

الرقم اللي بيتحرس (مقيس على المصدر الصناعي اللي تحت، 2026-12-12):
  مانيفست الحزمة sha256 = a178230a6ab2f7292d4e2652b8ff3b7f8b100e08ee3d51b8d027336aeb1d6a1d
  (ده بصمة المحتوى: مسارات + بصمات المداخل — مستقلة عن إصدار liblzma، فبتتحرس في أي بيئة)
  بصمة الحزمة نفسها (v2، chunkSize=2MiB، preset=6، liblzma 5.6.1) =
  e72d5e5b49eb3ad5505821da12da7aadfe269857948f3e0ddf086e89d21df90c
  بصمة الحزمة بتعتمد على إصدار liblzma، فالمقارنة الحاكمة عبر البيئات هي مانيفست المحتوى + تطابق
  التشغيلين بايت-ببايت؛ وبصمة الحزمة بتتحرس لو الإصدار نفسه (وبتطبع دايمًا).

التشغيل: python3 tools/test_build_pack.py
"""
import hashlib, lzma, os, shutil, subprocess, sys, tempfile

EXPECT_MANIFEST = 'a178230a6ab2f7292d4e2652b8ff3b7f8b100e08ee3d51b8d027336aeb1d6a1d'
EXPECT_PACK = 'e72d5e5b49eb3ad5505821da12da7aadfe269857948f3e0ddf086e89d21df90c'

HERE = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(HERE, 'build_pack.py')


def run(args):
    p = subprocess.run([sys.executable, BUILD] + args, capture_output=True, text=True)
    return p.returncode, p.stdout + p.stderr


def make_src(root):
    """مصدر صناعي صغير: كتاب حديث + مجلدين OpenITI + فهرس + ملف مساعد."""
    os.makedirs(os.path.join(root, 'data/oi_lz'), exist_ok=True)
    had = ('window.HAD_A={"name":"كتاب أ","src":"م","kits":["ك1","ك2"],'
           '"babs":["ب1","ب2","ب3"],"h":[[1,0,0,"نص ١"],[2,1,2,"نص ٢"]]};')
    open(os.path.join(root, 'data/had_a.js'), 'w', encoding='utf-8').write(had)
    for i, n in ((1, 2), (2, 3)):
        body = 'DB.oi["z001"]=[' + ','.join('["ب%d","نص %d"]' % (j, j) for j in range(n)) + '];'
        open(os.path.join(root, 'data/oi_lz/z001%02d.lzma' % i), 'wb').write(
            lzma.compress(body.encode('utf-8'), format=lzma.FORMAT_ALONE))
    open(os.path.join(root, 'data/oi_lz/z001_idx.lzma'), 'wb').write(
        lzma.compress('DB.oi["z001_idx"]=[["فهرس","نص"]];'.encode('utf-8'),
                      format=lzma.FORMAT_ALONE))
    open(os.path.join(root, 'LIC.txt'), 'w', encoding='utf-8').write('رخصة\n')


def sha(path):
    return hashlib.sha256(open(path, 'rb').read()).hexdigest()


def main():
    fails = []
    tmp = tempfile.mkdtemp(prefix='test_build_pack.')
    src = os.path.join(tmp, 'src')
    make_src(src)

    keys = os.path.join(tmp, 'keys.txt')
    open(keys, 'w', encoding='utf-8').write(
        '# تست\nLIC.txt\n[oi]\nz001\n[hadith]\nhad_a\n')

    out1, out2 = os.path.join(tmp, 'a.pack'), os.path.join(tmp, 'b.pack')
    man1, man2 = os.path.join(tmp, 'a.manifest'), os.path.join(tmp, 'b.manifest')
    rc1, log1 = run(['--keys', keys, '--src', src, '--out', out1, '--manifest-out', man1])
    rc2, log2 = run(['--keys', keys, '--src', src, '--out', out2, '--manifest-out', man2])
    if rc1 or rc2:
        fails.append('البناء فشل: %s' % (log1 if rc1 else log2))
    elif sha(out1) != sha(out2) or open(out1, 'rb').read() != open(out2, 'rb').read():
        fails.append('البصمتين مختلفين: %s ≠ %s' % (sha(out1), sha(out2)))
    else:
        m1, m2 = sha(man1), sha(man2)
        if m1 != m2:
            fails.append('مانيفست المحتوى مختلف: %s ≠ %s' % (m1, m2))
        elif m1 != EXPECT_MANIFEST:
            fails.append('بصمة المحتوى %s ≠ المحروسة %s — المصدر الصناعي اتغيّر'
                         % (m1[:16], EXPECT_MANIFEST[:16]))
        p1 = sha(out1)
        if p1 != EXPECT_PACK:
            # مش فشل بحد ذاته: liblzma مختلف بيغيّر البايتات. الحاكم هو تطابق التشغيلين + المحتوى.
            print('تنبيه: بصمة الحزمة %s ≠ المحروسة %s (إصدار liblzma مختلف؟) — التشغيلين متطابقين'
                  % (p1[:16], EXPECT_PACK[:16]))
        print('OK  حتمية: تشغيلين ⇒ pack %s · manifest %s' % (p1[:16], m1[:16]))

    for token, want in (('أقسام: 8', 'أقسام ٣+٢+٣'),
                        ('مداخل: 5', '٥ مداخل'),
                        ('غير مقيس: 0', 'صفر غير مقيس'),
                        ('مجموعات: (بلا)=1 · hadith=1 · oi=1', 'تقسيم المجموعات')):
        if token not in log1:
            fails.append('ناقص في المخرج: %s (%s)' % (token, want))
    if not fails:
        print('OK  الأرقام: أقسام 8 · مداخل 5 · غير مقيس 0')

    # 2. مفتاح ناقص
    bad = os.path.join(tmp, 'bad.txt')
    open(bad, 'w', encoding='utf-8').write('z001\nz999\n')
    out3 = os.path.join(tmp, 'c.pack')
    rc3, log3 = run(['--keys', bad, '--src', src, '--out', out3])
    if rc3 != 2 or os.path.exists(out3):
        fails.append('مفتاح ناقص: المفروض exit 2 وبلا باك — طلع %d، باك=%s' % (rc3, os.path.exists(out3)))
    elif 'z999' not in log3:
        fails.append('مفتاح ناقص: الاسم الناقص مش مطبوع')
    else:
        print('OK  صفر فقدان: exit 2 ومفيش باك')

    # 3. ملف غير مقيس
    open(os.path.join(src, 'data/weird.bin'), 'wb').write(b'\x00\x01')
    k4 = os.path.join(tmp, 'k4.txt')
    # المفاتيح لازم تغطي الشجرة (z001)، وإلا حارس تغطية الشجرة (exit 9) بيسبق حارس
    # «غير مقيس» (exit 4) والحالة بتقيس القاعدة الغلط.
    open(k4, 'w', encoding='utf-8').write('z001\ndata/weird.bin\n')
    out4 = os.path.join(tmp, 'd.pack')
    rc4, log4 = run(['--keys', k4, '--src', src, '--out', out4])
    if rc4 != 4 or os.path.exists(out4):
        fails.append('غير مقيس: المفروض exit 4 — طلع %d' % rc4)
    else:
        print('OK  غير مقيس: exit 4')
    os.remove(os.path.join(src, 'data/weird.bin'))

    # 4. مفتاح ممنوع
    rc5, log5 = run(['--keys', keys, '--src', src, '--out', os.path.join(tmp, 'e.pack'),
                     '--forbid-prefix', 'had_'])
    if rc5 != 7:
        fails.append('مفتاح ممنوع: المفروض exit 7 — طلع %d' % rc5)
    else:
        print('OK  مفتاح ممنوع: exit 7')

    # 5. استبعاد مجموعة
    out6 = os.path.join(tmp, 'f.pack')
    rc6, log6 = run(['--keys', keys, '--src', src, '--out', out6, '--exclude-group', 'hadith'])
    if rc6 or 'مداخل: 4' not in log6:
        fails.append('استبعاد مجموعة: المفروض ٤ مداخل — %s' % log6.splitlines()[-1:])
    else:
        print('OK  استبعاد مجموعة: الحديث خرج، ٤ مداخل')

    # 6. اسم في أكتر من مسار
    os.makedirs(os.path.join(src, 'vol/data/oi_lz'), exist_ok=True)
    for n in ('z00101.lzma', 'z00102.lzma', 'z001_idx.lzma'):
        open(os.path.join(src, 'vol/data/oi_lz', n), 'wb').write(
            open(os.path.join(src, 'data/oi_lz', n), 'rb').read())
    rc7, log7 = run(['--keys', keys, '--src', src, '--out', os.path.join(tmp, 'g.pack')])
    if rc7 != 3:
        fails.append('مسار مكرر: المفروض exit 3 — طلع %d' % rc7)
    else:
        print('OK  مسار مكرر: exit 3 (يطلب --under)')
    shutil.rmtree(os.path.join(src, 'vol'))

    # 7. مجموعة مش موجودة
    rc8, log8 = run(['--keys', keys, '--src', src, '--out', os.path.join(tmp, 'h.pack'),
                     '--exclude-group', 'nope'])
    if rc8 != 5:
        fails.append('مجموعة مش موجودة: المفروض exit 5 — طلع %d' % rc8)
    else:
        print('OK  مجموعة مش موجودة: exit 5')

    # 8. مش مطابق للمتوقع
    out9 = os.path.join(tmp, 'i.pack')
    rc9, log9 = run(['--keys', keys, '--src', src, '--out', out9, '--expect-entries', '999'])
    if rc9 != 8:
        fails.append('مش مطابق للمتوقع: المفروض exit 8 — طلع %d' % rc9)
    elif 'متوقع 999' not in log9:
        fails.append('مش مطابق للمتوقع: الفرق مش مطبوع')
    else:
        print('OK  مش مطابق للمتوقع: exit 8')

    # 9. معايير القبول: مطابق / بيئة مختلفة ⇒ SKIP / نفس البيئة ومختلف ⇒ فشل
    envf = os.path.join(tmp, 'env.txt')
    out10 = os.path.join(tmp, 'j.pack')
    rc10, log10 = run(['--keys', keys, '--src', src, '--out', out10, '--write-env', envf])
    envnow = open(envf, encoding='utf-8').read().strip()
    if not envnow.startswith('liblzma='):
        fails.append('ملف البيئة مش مكتوب صح: %r' % envnow)
    out11 = os.path.join(tmp, 'k.pack')
    rc11, log11 = run(['--keys', keys, '--src', src, '--out', out11,
                       '--expect-sha256', EXPECT_PACK, '--expect-env', envf])
    if rc11 or ('مطابق للمتوقع: أيوه' not in log11 and 'SKIP حجم/بصمة الحزمة' not in log11):
        fails.append('معيار مطابق: المفروض PASS أو SKIP بسبب البيئة — %s' % log11[-200:])
    else:
        print('OK  معيار البصمة: %s' % ('PASS' if 'مطابق للمتوقع' in log11 else 'SKIP بسبب البيئة'))
    wrong = os.path.join(tmp, 'env_other.txt')
    open(wrong, 'w', encoding='utf-8').write('liblzma=0.0.0 chunk=2097152 preset=6\n')
    out12 = os.path.join(tmp, 'l.pack')
    rc12, log12 = run(['--keys', keys, '--src', src, '--out', out12,
                       '--expect-sha256', 'deadbeef' * 8, '--expect-env', wrong])
    if rc12 != 0 or 'SKIP حجم/بصمة الحزمة' not in log12:
        fails.append('بيئة مختلفة: المفروض SKIP (exit 0) — طلع %d' % rc12)
    else:
        print('OK  بيئة مختلفة: SKIP بسبب مكتوب، مش فشل')
    out13 = os.path.join(tmp, 'm.pack')
    rc13, log13 = run(['--keys', keys, '--src', src, '--out', out13,
                       '--expect-sha256', 'deadbeef' * 8, '--expect-env', envf])
    if rc13 != 8:
        fails.append('نفس البيئة ومحتوى مختلف: المفروض exit 8 — طلع %d' % rc13)
    else:
        print('OK  نفس البيئة وبصمة مختلفة: exit 8')

    # 10. حراسة المانيفست (مستقلة عن البيئة)
    out14 = os.path.join(tmp, 'n.pack')
    rc14, log14 = run(['--keys', keys, '--src', src, '--out', out14,
                       '--manifest-out', os.path.join(tmp, 'n.manifest'),
                       '--expect-manifest', EXPECT_MANIFEST])
    if rc14:
        fails.append('حراسة المانيفست: المفروض تعدّي — %s' % log14[-200:])
    else:
        print('OK  حراسة المانيفست: مطابق')
    out15 = os.path.join(tmp, 'o.pack')
    rc15, log15 = run(['--keys', keys, '--src', src, '--out', out15,
                       '--manifest-out', os.path.join(tmp, 'o.manifest'),
                       '--expect-manifest', 'deadbeef' * 8])
    if rc15 != 8:
        fails.append('حراسة المانيفست: المفروض exit 8 — طلع %d' % rc15)
    else:
        print('OK  حراسة المانيفست: محتوى مختلف ⇒ exit 8')

    if fails:
        for f in fails:
            sys.stderr.write('FAIL %s\n' % f)
        return 1
    print('كل التستات نجحت')
    return 0


if __name__ == '__main__':
    sys.exit(main())
