#!/usr/bin/env python3
# gate_prayer_times.py — بوابة مواقيت الصلاة (fail-closed)
# المرجع: جدول الهيئة المصرية العامة للمساحة — esa.gov.eg/praytimes.aspx (اليوم)
#          و esa.gov.eg/monthlymwaket.aspx (أي شهر من السنة الجارية)
# ⚠️ المرجع snapshot مثبّت على 2026-12-12 (شتوي) و 2026-07-15 (صيفي).
#    البوابة بتثبت إن المحرك ماانحرفش عن الـsnapshot — مش إنه مطابق للهيئة النهاردة.
#    بوابة بتقارن سنة عدّت بتفضل خضرا للأبد: المرجع لازم يتحدّث كل سنة أو يتولّد من مصدر حيّ.
# الاستخدام: python3 gate_prayer_times.py <app_times.tsv> [--canary]
#            PRAYER_REF=<path> مقبول فقط مع --canary
import sys, os

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_REF = os.path.join(HERE, 'data', 'prayer_reference_esa.tsv')
PRAYERS = ['fajr', 'dhuhr', 'asr', 'maghrib', 'isha']
WINTER, SUMMER = '2026-12-12', '2026-07-15'
MIN_REF_ROWS = 40
MIN_GOVS = 24
# ملاحظة مربوطة بحد القبول (لا تتشال):
# الخارجة (الوادي الجديد): 1.7 دقيقة فجر شتوي — مش عطل.
#   إحداثي التطبيق 25.441947/30.558091 مطابق لمصدرين مستقلين بـ 0.7 كم.
#   صف الهيئة محسوب على نقطة تانية (نحو 32 كم غرب). الحد 3 دقايق بيغطيها بقصد.
#   محدودية المرجع: الهيئة بتنشر دقايق صحيحة → دقة خط الطول ±0.125° (±13 كم).

def parse_hhmm(value):
    parts = value.strip().split(':')
    if len(parts) != 2:
        raise ValueError(value)
    h, m = int(parts[0]), int(parts[1])
    if h < 0 or h > 23 or m < 0 or m > 59:
        raise ValueError(value)
    return h * 60 + m

def read_tsv(path):
    if not os.path.exists(path):
        return None
    with open(path, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split(chr(9))
        rows = []
        for line in f:
            line = line.rstrip('\n')
            if line:
                rows.append(dict(zip(head, line.split(chr(9)))))
        return rows

def evaluate(app_path, ref_path=None):
    """(rc, fails) — البوابة نفسها. اتفصلت عن قراءة الأركومنتات عشان الكاناري يقيسها."""
    fails = []
    ref_path = ref_path or DEFAULT_REF
    ref_rows = read_tsv(ref_path)
    if ref_rows is None:
        fails.append('REFERENCE ملف المرجع مش موجود: %s' % ref_path)
        ref_rows = []
    ref = {}
    badcell_ref = 0
    for r in ref_rows:
        if r.get('source') != 'ESA':
            continue
        key = (r.get('gov', ''), r.get('date', ''))
        try:
            ref[key] = dict((p, parse_hhmm(r[p + '_src'])) for p in PRAYERS)
            ref[key]['tz'] = float(r['tz_offset'])
        except (ValueError, KeyError):
            badcell_ref += 1
    if badcell_ref:
        fails.append('REFERENCE %d صف مرجع فيه خلية بايظة' % badcell_ref)
    if len(ref) < MIN_REF_ROWS:
        fails.append('REFERENCE صفوف مقروءة = %d (< %d) — مرجع مقطوع، مفيش تقييم' % (len(ref), MIN_REF_ROWS))
    govs = sorted(set(k[0] for k in ref))
    if len(govs) < MIN_GOVS:
        fails.append('REFERENCE محافظات = %d (< %d) — مرجع مقطوع' % (len(govs), MIN_GOVS))

    app_rows = read_tsv(app_path)
    if app_rows is None:
        print('ref=%s' % ref_path)
        print('GATE: FAIL')
        print('  - APP ملف التطبيق مش موجود: %s' % app_path)
        return 1, fails + ['APP ملف التطبيق مش موجود']
    app = {}
    for r in app_rows:
        key = (r.get('gov', ''), r.get('date', ''))
        try:
            entry = dict((p, parse_hhmm(r[p])) for p in PRAYERS)
        except (ValueError, KeyError):
            fails.append('BADCELL %s %s = قيمة مش HH:MM' % (key[0], key[1]))
            continue
        if r.get('tz_offset', '') == '':
            fails.append('TZ_MISSING %s %s — عمود tz_offset إلزامي' % (key[0], key[1]))
            continue
        entry['tz'] = float(r['tz_offset'])
        app[key] = entry

    compared = skipped = 0
    signed = dict((p, []) for p in PRAYERS)
    worst = dict((p, 0.0) for p in PRAYERS)
    for key, times in sorted(app.items()):
        if key not in ref:
            skipped += 1
            continue
        compared += 1
        r = ref[key]
        if times['tz'] != r['tz']:
            fails.append('TZ %s %s — %+.0f بدل %+.0f' % (key[0], key[1], times['tz'], r['tz']))
        for p in PRAYERS:
            d = times[p] - r[p]
            signed[p].append(d)
            worst[p] = max(worst[p], abs(d))
            if p == 'dhuhr' and abs(d) > 2:
                fails.append('DHUHR %s %s — فرق %+d دقيقة (> 2) = خطأ كود' % (key[0], key[1], d))
            if abs(d) > 3:
                fails.append('PRAYER %s %s %s — فرق %+d دقيقة (> 3)' % (key[0], key[1], p, d))
    for p in ('fajr', 'isha'):
        if signed[p]:
            bias = sum(signed[p]) / float(len(signed[p]))
            if abs(bias) > 2:
                fails.append('BIAS %s — متوسط الفرق %+.2f دقيقة (> 2) = زاوية غلط' % (p, bias))
    for g in govs:
        for d in (WINTER, SUMMER):
            if (g, d) in ref and (g, d) not in app:
                fails.append('MISSING %s %s — تاريخ إلزامي ومش موجود (SKIP = FAIL)' % (g, d))
    if compared == 0:
        fails.append('COMPARE عدد الصفوف اللي اتقارنت = 0 — مفيش تقييم')

    print('ref=%s | dates: %s + %s | ref_rows=%d | app_rows=%d | compared=%d | skipped=%d'
          % (ref_path, WINTER, SUMMER, len(ref), len(app), compared, skipped))
    for p in PRAYERS:
        print('  %-8s max|diff| = %.0f min' % (p, worst[p]))
    if fails:
        print('GATE: FAIL')
        for f in fails[:40]:
            print('  -', f)
        return 1, fails
    print('GATE: PASS')
    return 0, fails

REF_HEAD = ('gov_ar\tgov\tdate\ttz_offset\tlat_used\tlng_used\tsource\t'
            'fajr_src\tsunrise_src\tdhuhr_src\tasr_src\tmaghrib_src\tisha_src')
APP_HEAD = 'gov\tdate\tfajr\tdhuhr\tasr\tmaghrib\tisha\ttz_offset'
BASE_TIMES = {'fajr': '05:09', 'sunrise': '06:41', 'dhuhr': '11:49',
              'asr': '14:37', 'maghrib': '16:56', 'isha': '18:19'}


def _plus(hhmm, minutes):
    h, m = int(hhmm[:2]), int(hhmm[3:])
    t = (h * 60 + m + minutes) % (24 * 60)
    return '%02d:%02d' % (t // 60, t % 60)


def _fixture(base, name, shift_min=0, drop_app=(), tz_override=None, govs=24):
    """مرجع ESA مصنوع (٤٨ صف، ٢٤ محافظة) + جدول تطبيق. العطل المزروع بيغير حاجة واحدة بس."""
    d = os.path.join(base, name)
    os.makedirs(d, exist_ok=True)
    ref = [REF_HEAD]
    app = [APP_HEAD]
    for gi in range(govs):
        gov = 'G%02d' % gi
        for date, tz in ((WINTER, 2), (SUMMER, 3)):
            times = dict((p, _plus(BASE_TIMES[p], gi)) for p in BASE_TIMES)
            ref.append('\t'.join([gov, gov, date, str(tz), '30.0', '31.2', 'ESA']
                                 + [times[p] for p in ('fajr', 'sunrise', 'dhuhr', 'asr', 'maghrib', 'isha')]))
            if (gov, date) in drop_app:
                continue
            a = dict((p, times[p]) for p in PRAYERS)
            if shift_min:
                a['isha'] = _plus(a['isha'], shift_min)
            app.append('\t'.join([gov, date, a['fajr'], a['dhuhr'], a['asr'],
                                  a['maghrib'], a['isha'],
                                  str(tz if tz_override is None else tz_override)]))
    rp = os.path.join(d, 'ref.tsv')
    ap = os.path.join(d, 'app.tsv')
    open(rp, 'w', encoding='utf-8').write('\n'.join(ref) + '\n')
    open(ap, 'w', encoding='utf-8').write('\n'.join(app) + '\n')
    return ap, rp


def canary():
    """مرجع وجدول مصنوعان: كل عطل لازم البوابة تمسكه، والنظيف لازم يعدي.

    2026-12-21: `--canary` قبل كده كان مجرد «إذن» لتغيير مسار المرجع من متغير بيئة —
    مش بيزرع عطل ولا بيشترط فشل، يعني البوابة كانت بتقول إنها متحقَّقة وهي مش كذلك.
    """
    import shutil
    import tempfile
    sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    from canary_harness import run
    base = tempfile.mkdtemp(prefix='prayer-canary-')

    def verdict(**kw):
        ap, rp = _fixture(base, 'f%d' % len(os.listdir(base)), **kw)
        rc, fails = evaluate(ap, rp)
        return (rc == 0), 'rc=%d · %s' % (rc, fails[:2])

    try:
        return run('PRAYER-TIMES', [
            ("مرجع وجدول متطابقان ⇒ PASS", True, lambda: verdict()),
            ("صلاة متأخرة ٥ دقايق ⇒ FAIL", False, lambda: verdict(shift_min=5)),
            ("تاريخ إلزامي مش موجود ⇒ FAIL (MISSING)", False,
             lambda: verdict(drop_app=(('G00', WINTER),))),
            ("tz_offset غلط ⇒ FAIL", False, lambda: verdict(tz_override=9)),
            ("مرجع مقطوع (٥ محافظات) ⇒ FAIL", False, lambda: verdict(govs=5)),
        ])
    finally:
        shutil.rmtree(base, ignore_errors=True)


if __name__ == '__main__':
    flags = [a for a in sys.argv[1:] if a.startswith('--')]
    pos = [a for a in sys.argv[1:] if not a.startswith('--')]
    if '--canary' in flags or '--selftest' in flags:
        print('== كاناري gate_prayer_times')
        sys.exit(canary())
    if os.environ.get('PRAYER_REF'):
        print('GATE: FAIL')
        print('  - PRAYER_REF محدد من غير --canary — مرجع متغيّر بصمت مرفوض')
        sys.exit(1)
    if not pos:
        print('usage: gate_prayer_times.py <app_times.tsv> [--canary]')
        sys.exit(2)
    rc, _fails = evaluate(pos[0])
    sys.exit(rc)
