#!/usr/bin/env python3
import sys, os, json, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from zpk_index import Pack
PACKS = ['/downloads/zadlib_apk_new.pack', '/downloads/gap252_new.pack', '/downloads/zadlib_vol2.pack', '/downloads/oi_new6.pack']
IDX = {}
for p in PACKS:
    if not os.path.exists(p): continue
    k = Pack(p)
    for e in k.entries: IDX.setdefault(e, k)
books = json.load(open('/tmp/direct_books3.json'))['books']
want = ['data:أسباب النزول','data:بداية المجتهد ونهاية المقتصد','data:دليل حياة المسلم الموسع','data:دليل أحكام الأطعمة والمعاملات','data:غريب القرآن','data:مسار الهجرة وغزوات السيرة','data:إعراب القرآن لأبي جعفر النحاس (ت 338هـ)','data:المقدمة الجزرية في التجويد لابن الجزري (المتوفى ٨٣٣هـ)','data:معجم المصطلحات الشرعية','data:متون الحفظ: الأربعون النووية وتحفة الأطفال','data:أبواب الطهارة من «شرح العمدة في الفقه» لشيخ الإسلام ابن تيمية (ت ٧٢٨هـ','data:مقارنة القراءات المتواترة','data:قصص الأنبياء لابن كثير','data:السراج في غريب القرآن','data:معالم التنزيل للبغوي (ت 516هـ): الحسين بن مسعود الفراء. المصدر: نص Ope','data:تفسير الجلالين لجلال الدين المحلي (ت ٨٦٤هـ) وجلال الدين السيوطي (ت ٩١١']
for b in books:
    if b['key'] not in want: continue
    f = b['files'][0]
    txt = IDX[f].read(f).decode('utf-8','replace')
    # strip leading comments
    body = re.sub(r'/\*.*?\*/', '', txt, flags=re.S).strip()
    print('==', b['key'][:40], '| file', f, '| bytes', len(txt))
    print('   ', body[:330].replace('\n',' '))
