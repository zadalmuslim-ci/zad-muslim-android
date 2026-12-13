#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""يخلي بايتات `quran.js` مطابقة لملف مجمع الملك فهد: U+0020 عادية بدل U+00A0.

**القرار (محمد · 2026-12-13):** النص يتخزن ببايتات المصدر بالحرف. منع كسر السطر بعد علامة الحزب
شغل الريندرر، مش شغل النص. كان في ١٩٩ آية فيها «۞ U+00A0» — والاستبدال ده **مطابقة للمصدر**،
مش تعديل على النص: الحرف اللي بيتغيّر هو المسافة، ومفيش حرف من النص بيتلمس.

  python3 tools/fix_quran_nbsp.py --tree . --check   # فحص فقط: يقول هيتغيّر إيه، ومش بيكتب

⛔ **الأداة متقاعدة في وضع الكتابة (2026-12-14).** الكتابة كانت بتحوّل U+00A0 لمسافة، وده عكس
المصدر الرسمي: مجمع الملك فهد فيه ١٩٩ موضع U+00A0 في المصحف، والصح إنهم يفضلوا.
آخر مرة اشتغلت رجّعت ١٩٩ موضع وحوّلت `quran.js` من `6bf16474…/1368557` لـ`20a02bf2…/1368358`.
البصمات بتتولّد بـ`tools/gen_quran_pins.py`، والكتابة في الأصول اتشالت من هنا.

كود الخروج: ٠ = مطابق أو اتصلح · ١ = الشكل مش مفهوم (مش هيلمس حاجة).
"""
import argparse, hashlib, io, json, os, re, sys

QURAN = os.path.join('app', 'src', 'main', 'assets', 'quran.js')
PINS = os.path.join('tools', 'QURAN_PINS.tsv')
NBSP = b'\xc2\xa0'   # U+00A0 في UTF-8
SP = b' '


def counts(raw):
    s = raw.decode('utf-8')
    m = re.search(r'=\s*(\[.*\])\s*;?\s*$', s, re.S)
    if not m:
        return None
    data = json.loads(m.group(1))
    return len(data), sum(len(x.get('v') or []) for x in data), s.count('\u00a0')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--check', action='store_true')
    a = ap.parse_args()
    p = os.path.join(a.tree, QURAN)
    if not os.path.isfile(p):
        print('FAIL: %s مش موجود — صفر مدخلات ≠ نجاح' % QURAN)
        return 1
    raw = open(p, 'rb').read()
    c0 = counts(raw)
    if c0 is None:
        print('FAIL: quran.js مفيهوش مصفوفة سور — مش هلمس حاجة')
        return 1
    suras, verses, nbsp = c0
    print('قبل: سور=%d · آيات=%d · U+00A0=%d · بايتات=%d' % (suras, verses, nbsp, len(raw)))
    if not nbsp:
        print('مطابق أصلًا: صفر U+00A0')
        return 0
    new = raw.replace(NBSP, SP)
    c1 = counts(new)
    if c1 is None or c1[1] != verses or c1[0] != suras:
        print('FAIL: الاستبدال غيّر العدّ (سور=%s آيات=%s) — اتلغى' % (c1[:2] if c1 else None))
        return 1
    if a.check:
        print('هيتغيّر: %d بايت · الحجم %d ← %d' % (len(raw) - len(new), len(raw), len(new)))
        print('(فحص فقط — الأداة مش بتكتب)')
        return 0
    print('RETIRED: الأداة دي متقاعدة — آخر مرة اشتغلت رجّعت ١٩٩ موضع U+00A0 وحوّلت quran.js من '
          '6bf16474… لـ20a02bf2… . الكتابة في الأصول اتشالت؛ البصمات بتتولّد بـgen_quran_pins.py.',
          file=sys.stderr)
    return 3
    open(p, 'wb').write(new)
    sha = hashlib.sha256(new).hexdigest()
    if os.path.isfile(os.path.join(a.tree, PINS)):
        pp = os.path.join(a.tree, PINS)
        lines = io.open(pp, encoding='utf-8').read().splitlines(True)
        out = []
        for ln in lines:
            f = ln.rstrip('\n').split('\t')
            if len(f) == 3 and f[2] == QURAN.replace(os.sep, '/'):
                out.append('%s\t%d\t%s\n' % (sha, len(new), f[2]))
            else:
                out.append(ln)
        io.open(pp, 'w', encoding='utf-8').writelines(out)
    print('بعد: سور=%d · آيات=%d · U+00A0=%d · بايتات=%d · sha256=%s' % (
        c1[0], c1[1], c1[2], len(new), sha))
    return 0


if __name__ == '__main__':
    sys.exit(main())
