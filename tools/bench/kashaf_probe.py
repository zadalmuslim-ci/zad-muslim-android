#!/usr/bin/env python3
"""اختبار فكرة الكشاف على الورق: لكل سؤال فاشل، هل فيه عنوان في المكتبة — جوّه الكتاب
اللي فيه الإجابة — بيحتوي كلمة من كلمات السؤال؟ لو أيوه، مدخل كشاف على الكلمة دي هيوصّل
لباب في الكتاب الصح.

مداخل الكشاف الحقيقية (٣٩٢) مش في الشجرة، فالكلمات هنا مبنية من الأسئلة نفسها.
الرقم ده سقف: بيقول إن الطريق موجود، مش إن الباب اللي هيوصلك بيفيد السؤال فعلًا.
"""
import re
import sys

DIAC = re.compile('[\u064b-\u0652\u0670\u0640]')

WORDS = {
    1: ['الغنم', 'افتراق'], 3: ['الخلطه', 'خلطه'], 4: ['الحنث', 'حنث'],
    6: ['الزوجه', 'الطلاق'], 7: ['العاريه', 'استعار', 'ضمان'], 8: ['الدابه', 'استعار'],
    9: ['الحواله', 'انكار'], 10: ['المهر', 'الزياده'], 11: ['الطلاق', 'العده'],
    13: ['نكاح', 'الجواز'], 16: ['الربا', 'نسيئه'], 17: ['المشتري', 'البايع'],
    18: ['المصحف', 'السرقه'], 19: ['الذمي', 'الجزيه'], 20: ['الحج', 'التطوع'],
    22: ['الحيض', 'الاستحاضه'], 24: ['التمر', 'العجوه'], 25: ['الضرس', 'الاضراس', 'الاسنان'],
}


def norm(s):
    s = DIAC.sub('', s)
    for a, b in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ٱ', 'ا'), ('ى', 'ي'), ('ة', 'ه')):
        s = s.replace(a, b)
    return re.sub(r'\s+', ' ', re.sub(r'[^\w\s]', ' ', s)).strip()


def main():
    if len(sys.argv) < 3:
        print('usage: kashaf_probe.py pairs.tsv gold_27.tsv')
        return 2
    secs = []
    for line in open(sys.argv[1], encoding='utf-8'):
        p = line.rstrip('\n').split('\t')
        if len(p) >= 4:
            secs.append((p[0], p[0] + '#' + p[2], norm(p[3])))
    gold = {}
    for line in open(sys.argv[2], encoding='utf-8'):
        p = line.rstrip('\n').split('\t')
        if p and p[0].lower() != 'question':
            gold[len(gold) + 1] = (p[0], p[1], p[2])
    caught = 0
    for q in sorted(WORDS):
        _, bk, _ = gold[q]
        hit = [(w, k) for w in WORDS[q] for b, k, t in secs
               if b == bk and (' ' + norm(w) + ' ') in (' ' + t + ' ')]
        caught += bool(hit)
        print('Q%-3d %-8s %s' % (q, bk, ('OK ' + hit[0][0] + ' -> ' + hit[0][1]) if hit else 'NO'))
    print('KASHAF-PROXY %d/%d' % (caught, len(WORDS)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
