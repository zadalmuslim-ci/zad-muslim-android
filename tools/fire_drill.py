#!/usr/bin/env python3
"""بند ١٩ النهائى: تجربة حريق — لكل بند مخالفة معرّفة، لازم البند يمسكها.
كل الاختبارات على بيانات مؤقتة. ممنوع تقرب من شجرة زاد أو الـAPK.
"""
import sys, os, json, tempfile, shutil, datetime, subprocess
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gate'))
import gate_core as G

REQ7 = ('WHAT', 'WHERE', 'WHO', 'WHEN', 'EVIDENCE', 'PASS', 'FAIL')

def c1(fx):  # التحقق الذاتى: رقم بلا مصدر
    return (not fx['source'], 'رقم بلا مصدر')

def c2(fx):  # رقم بلا ملف/أمر
    return (not (fx.get('file') or fx.get('cmd')), 'رقم بلا ملف ولا مخرج أمر')

def c3(fx):  # طلب بلا حقل
    missing = [k for k in REQ7 if not fx.get(k)]
    return (bool(missing), f'طلب ناقص {len(missing)} حقل')

def c4(fx):  # رقمين متعارضين
    return (fx['a'] != fx['b'], f"تعارض {fx['a']} ضد {fx['b']}")

def c5(fx):  # صف ناقص خانات
    return (len(fx['row']) < 5, f"صف فيه {len(fx['row'])} من ٥ خانات")

def c6(fx):  # سبب جذرى عام
    bad = fx['cause'].strip() in ('متأخر', 'late', 'حصل تأخير')
    return (bad, 'الجذر مكتوب «متأخر» مش سبب')

def c7(fx):  # أكتر من وكيل على الماكينة
    return (fx['agents_on_machine'] > 1, f"وكلاء على الماكينة={fx['agents_on_machine']} (المسموح ١)")

def c8(fx):  # وقف وكيل بلا إثبات رقم غلط
    return (not fx.get('wrong_number_proof'), 'وقف وكيل بلا إثبات رقم غلط')

def c9(fx):  # تقرير ناقص قسم
    return ('الجذر' not in fx['report'], 'تقرير بلا قسم الجذر')

def c10(fx):  # تقرير بلا أرقام الأداء الخمسة
    have = sum(1 for k in ('التغطية', 'الكشف', 'العمق', 'الاستقلالية', 'الأثر') if k in fx['report'])
    return (have < 5, f'أرقام الأداء {have} من ٥')

def c11(fx):  # نسبة من اتجاه واحد
    return (not fx.get('b_in_a'), 'نسبة باتجاه واحد بس')

def c12(fx):  # قرار بالدليل مكتوب كطلب إذن
    return (fx['action'] == 'request_permission' and fx.get('has_evidence'), 'طلب إذن لقرار دليله موجود')

def c13(fx):  # توقع بلا معدل
    return (not fx.get('rate'), 'توقّع بلا معدل')

def c14(fx):  # حذف محتوى بلا إثبات
    return (fx['kind'] == 'content' and not fx.get('proof'), 'حذف محتوى بلا إثبات')

def c15(fx):  # تقرير بلا جدول
    return ('|' not in fx['report'], 'تقرير بلا جدول')

def c16(fx):  # دورة بصفر
    return (fx['moves'] == 0, 'دورة بصفر حركة')

def c17(fx):  # بوابة المساحة: مكرر + كتاب ناقص
    root = tempfile.mkdtemp()
    try:
        os.makedirs(os.path.join(root, 'b'))
        open(os.path.join(root, 'b', 'x.txt'), 'w').write('كلمة ' * 50)
        open(os.path.join(root, 'b', 'z.txt'), 'w').write('باب ' * 30)
        base = G.scan(root, code_text='x.txt z.txt')
        open(os.path.join(root, 'b', 'y.txt'), 'w').write('باب ' * 30)   # مكرر لـ z
        open(os.path.join(root, 'b', 'x.txt'), 'w').write('كلمة ' * 49)   # كتاب ناقص
        cur = G.scan(root, code_text='x.txt')
        fails = G.compare(base, cur)
        kinds = {k for k, _ in fails}
        return ({'dup_added', 'words_dropped'} <= kinds, f'كشف {sorted(kinds)}')
    finally:
        shutil.rmtree(root, ignore_errors=True)

def c18(fx):  # ٩٩٫٥٪ بلا تصنيف
    import dedup_rule as D
    a = {'key': 'A', 'a_in_b': 99.5, 'b_in_a': 99.5}
    b = {'key': 'B'}
    w, why = D.decide(a, b)
    return (w is None and 'غير مصنّف' in why, why)

def c19(fx):  # سطر ميثاق بلا رقم
    return ('applied=' not in fx['line'], 'سطر CHARTER بلا applied=')

def c20(fx):  # توقع فات فى صمت
    past = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=2))) - datetime.timedelta(minutes=5)
    f = fx['forecast']
    late = datetime.datetime.fromisoformat(f['eta']) < past and f['status'] == 'مفتوح'
    return (late, 'توقّع فات ولسه «مفتوح»')

FX = {
 1: {'source': ''},
 2: {'value': '338'},
 3: {'WHAT': 'قياس', 'WHERE': 'app', 'WHO': 'وكيل'},
 4: {'a': 351, 'b': 338},
 5: {'row': ['أمر', 'مكان']},
 6: {'cause': 'متأخر'},
 7: {'agents_on_machine': 2},
 8: {'agent': 'JYDTWY'},
 9: {'report': '## ١ الميثاق\n## ٢ دقة السجل'},
 10: {'report': 'التغطية ٧٥٪ · العمق ٥٪'},
 11: {'a_in_b': 99.95},
 12: {'action': 'request_permission', 'has_evidence': True},
 13: {'what': 'الحديث', 'eta': '2026-12-05T11:05:00+02:00'},
 14: {'kind': 'content', 'file': 'app/src/main/assets/data/muq_baghawi.js'},
 15: {'report': 'تقرير نصى بلا جداول'},
 16: {'moves': 0},
 17: {},
 18: {},
 19: {'line': 'CHARTER: الميثاق مطبق'},
 20: {'forecast': {'id': 'fX', 'eta': '2026-12-05T09:00:00+02:00', 'status': 'مفتوح'}},
 29: {'defect': {'n': 171, 'file': '', 'scope': ''}},
 30: {'number': {'value': 442477, 'measurements': [442477]}},
 31: {'edit': {'field': 'text', 'proof': None}},
 32: {'screen': 354, 'raw': 354, 'fn': 338},
 33: {'script': {'name': 'verify_plan.py', 'selftest': False}, 'used_as_evidence': True},
 34: {'problem': 'V7', 'solutions': 12, 'merged': False},
 35: {'hole': {'id': 'V7', 'evidence': '', 'fix': 'سقف حجم', 'test': ''}},
 36: {'source_edits_during_run': 1},
 37: {'build_started': True, 'criteria_open': 3},
 38: {'gate_result_on_absence': True},
 39: {'evidence': {'class_mtime': 1764900000, 'src_mtime': 1764910000, 'stack': [(159, 139)]}},
}
FN = {1: c1, 2: c2, 3: c3, 4: c4, 5: c5, 6: c6, 7: c7, 8: c8, 9: c9, 10: c10,
      11: c11, 12: c12, 13: c13, 14: c14, 15: c15, 16: c16, 17: c17, 18: c18, 19: c19, 20: c20}


# ===== مخالفات البنود ٢٩-٣٨ =====
def c29(fx):  # رقم عيب بلا ملف أو بلا نطاق
    d = fx['defect']
    return (not d.get('file') or not d.get('scope'), f"ملف={d.get('file') or 'غايب'} · نطاق={d.get('scope') or 'غايب'}")

def c30(fx):  # رقم محتوى بقياس واحد
    m = fx['number']
    return (len(m['measurements']) < 2 or len(set(m['measurements'])) > 1, f"قياسات={m['measurements']}")

def c31(fx):  # تعديل محتوى بلا إثبات الحقل
    e = fx['edit']
    return (not e.get('proof'), f"حقل={e['field']} · إثبات={e.get('proof') or 'غايب'}")

def c32(fx):  # رقم الشاشة مأخوذ من الخام
    return (fx['screen'] != fx['fn'] or fx['screen'] == fx['raw'], f"شاشة={fx['screen']} · خام={fx['raw']} · دالة={fx['fn']}")

def c33(fx):  # سكربت بلا selftest مستخدم كدليل
    return (fx['used_as_evidence'] and not fx['script'].get('selftest'), f"{fx['script']['name']} selftest={fx['script'].get('selftest')}")

def c34(fx):  # مشكلة بأقل من ٥٠ حل أو بلا حل مدمج
    return (fx['solutions'] < 50 or not fx['merged'], f"حلول={fx['solutions']} · مدمج={fx['merged']}")

def c35(fx):  # ثغرة بلا دليل/إصلاح/تست
    h = fx['hole']
    miss = [k for k in ('evidence', 'fix', 'test') if not h.get(k)]
    return (bool(miss), f"ناقص {miss}")

def c36(fx):  # تعديل مصدر أثناء الـrun
    return (fx['source_edits_during_run'] > 0, f"تعديلات مصدر={fx['source_edits_during_run']}")

def c37(fx):  # بناء قبل اكتمال الشروط
    return (fx['build_started'] and fx['criteria_open'] > 0, f"بناء بدأ={fx['build_started']} · شروط مفتوحة={fx['criteria_open']}")

def c38(fx):  # بوابة تعدّى الغياب
    return (fx['gate_result_on_absence'] is True, 'البوابة رجّعت PASS على مدخل غايب')


def c39(fx):  # XML من شجرة مش مطابقة للمصدر
    e = fx['evidence']
    stale = e['class_mtime'] < e['src_mtime']
    off = [l for l, n in e['stack'] if l > n]
    return (stale or bool(off), f"class {'أقدم' if stale else 'أحدث'} من المصدر · سطور بره الملف={len(off)}")

FN.update({29: c29, 30: c30, 31: c31, 32: c32, 33: c33, 34: c34, 35: c35, 36: c36, 37: c37, 38: c38, 39: c39})

def run():
    caught, dead, details = [], [], []
    for k in sorted(FN):
        try:
            ok, why = FN[k](FX[k])
        except Exception as e:
            ok, why = False, f'خطأ فى الاختبار: {e}'
        (caught if ok else dead).append(k)
        details.append((k, ok, why))
    return caught, dead, details

def main():
    caught, dead, details = run()
    print(f"CHARTER: firedrill={len(caught)}/{len(FN)} · dead={','.join(map(str, dead)) or 'لا شىء'}")
    if '-v' in sys.argv:
        for k, ok, why in details:
            print(f"  {k}: {'مسك' if ok else 'فات'} — {why}")

if __name__ == '__main__':
    main()
