#!/usr/bin/env python3
"""G175: لا بيانات شخصية للمالك في أي ملف متتبَّع (اسم · تليفون · إيميل · عنوان).

القاعدة على القيمة مش على شكل السطر: النص بيتطبَّع الأول (تشكيل/تطويل/همزات/ياء/تاء مربوطة،
وأرقام متفرقة بمسافات أو شرطات) وبعدين يتقارن. «شركة الهند الشرقية الهولندية» مشيها لازم تعدّي،
وفاقوس في قائمة المدن لازم تعدّي كمان — الاسم والعنوان اللي جنب بعض هما اللي بيفشلوا.

2026-12-13 (قرار main): ممنوع حظر أسماء المدن على طولها — ١٢ اسم مدينة مشروع في كود التطبيق
(مكة المكرمة · المدينة المنورة · القدس · بغداد …) والبناية هتفشل على محتوى سليم. فالقواعد:
  (أ) أي رقم موبايل مصري في `app/src/main` غير رقم وهمي (كل أرقامه صفر أو رقم واحد مكرر) ⇒ FAIL.
  (ب) أي اسم مدينة من `cities.js` **جوه ±٢ سطر** من معرّف شخصي (اسم/رقم/إيميل) ⇒ FAIL.
"""
import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

AR_DIACRITICS = re.compile(r'[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]')
AR_LETTERS = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ٱ': 'ا', 'ى': 'ي', 'ئ': 'ي',
                            'ؤ': 'و', 'ة': 'ه', 'ﻻ': 'لا'})

NAMES = ['محمد غنيم', 'محمدغنيم', 'mohamed ghuniem', 'mohammed ghuniem', 'ghuniem']
PHONES = ['01006950062', '01558992121', '201558992121']
EMAILS = ['ghuniem777']
PLACES = ['فاقوس', 'الشرقية']
# فاقوس بلدة واحدة بعينها؛ «الشرقية» لوحدها بتطلع في «شركة الهند الشرقية» فمش بتفشل لوحدها.
PLACE_STRONG = ['فاقوس']
# مسار المعاينات: أي اسم مدينة هناك هو عنوان المالك في نموذج تصميم، مش محتوى.
PLACE_PATH = re.compile(r'(^|/)tools/preview/')
APP_MAIN = re.compile(r'(^|/)app/src/main/(java|res)/')
EGYPT_MOBILE = re.compile(r'(?<!\d)(?:0(1[0125]\d{8})|(?:\+?20|0020)1[0125]\d{8})(?!\d)')
WINDOW = 2


def normalize(text):
    text = AR_DIACRITICS.sub('', text).translate(AR_LETTERS)
    text = re.sub(r'[إأآ]', 'ا', text)
    text = re.sub(r'\s+', ' ', text)
    return text.strip().lower()


def digits(line):
    """كل مجموعة أرقام في السطر بعد شيل المسافات والشرطات والأقواس — عشان ٠١٠٠ ٦٩٥ ٠٠٦٢ تتقري."""
    runs = re.findall(r'[0-9\u0660-\u0669][0-9\u0660-\u0669\s\-+.()]{5,}', line)
    out = []
    for run in runs:
        western = run.translate(str.maketrans('٠١٢٣٤٥٦٧٨٩', '0123456789'))
        out.append(re.sub(r'\D', '', western))
    return out


def is_dummy_mobile(value):
    """رقم وهمي: بعد «01x» كله أصفار أو كله نفس الرقم (01000000000 · 01111111111)."""
    tail = value[-8:]
    return len(set(tail)) == 1


def city_names(root):
    path = Path(root) / 'app/src/main/assets/cities.js'
    if not path.is_file():
        return []
    text = path.read_text(encoding='utf-8', errors='replace')
    names = set()
    for raw in re.findall(r"\{n:'([^']+)'", text):
        head = raw.split(' - ')[0].strip()
        if len(head) >= 4:
            names.add(head)
    return sorted(names)


def city_regex(cities):
    """تعبير واحد لكل أسماء المدن بدل حلقة على ١٠٠٠ اسم لكل سطر (كان بيخلي الفحص يعدّي الدقيقة)."""
    if not cities:
        return None
    return re.compile('|'.join(re.escape(normalize(c)) for c in cities))


def line_findings(line, cities=(), city_rx=None):
    low = normalize(line)
    found = []
    for name in NAMES:
        if normalize(name) in low:
            found.append(('name', name))
    for phone in PHONES:
        if any(phone in run or run.endswith(phone) for run in digits(line)):
            found.append(('phone', phone))
    for email in EMAILS:
        if email in low:
            found.append(('email', email))
    for place in PLACES:
        if normalize(place) in low:
            found.append(('place', place))
    if cities:
        rx = city_rx if city_rx is not None else city_regex(cities)
        match = rx.search(low) if rx is not None else None
        if match:
            found.append(('city', match.group(0)))
    return found


def scan_text(path, text, cities=()):
    """يرجّع [(سطر، نوع، القيمة)] — الاسم/التليفون/الإيميل يفشل لوحده، والمكان يفشل مع قرين أو في مسار المعاينات."""
    rel = str(path).replace('\\', '/')
    lines = text.splitlines()
    hits = []
    # تمريرة أولى: هل الملف فيه أي معرّف شخصي؟ أسماء المدن بتتقارن بس في الملفات اللي فيها معرّف،
    # لأن القاعدة (ب) هي «مدينة جنب معرّف» — ومفيش داعي نمرّ على ألف اسم في كل ملف في الشجرة.
    city_rx = city_regex(cities)
    plain = [line_findings(line) for line in lines]
    has_identity = any(kind in ('name', 'phone', 'email') for items in plain for kind, _v in items)
    findings = [line_findings(line, cities, city_rx) if has_identity else items
                for line, items in zip(lines, plain)]
    for index, items in enumerate(findings):
        for kind, value in items:
            if kind in ('name', 'phone', 'email'):
                hits.append((index + 1, kind, value))
            elif kind == 'place':
                pass  # المكان بيتحاكم مع القرين أو مسار المعاينات تحت
    # (أ) أي موبايل مصري في app/src/main غير الوهمي
    if APP_MAIN.search(rel):
        for index, line in enumerate(lines):
            for run in digits(line):
                for match in EGYPT_MOBILE.finditer(run):
                    if not is_dummy_mobile(match.group(0)):
                        hits.append((index + 1, 'app-mobile', match.group(0)))
    # (ب) اسم مدينة جوه ±٢ سطر من معرّف شخصي
    for index, items in enumerate(findings):
        identity = any(kind in ('name', 'phone', 'email') for kind, _v in items)
        near = identity or any(
            kind in ('name', 'phone', 'email')
            for offset in range(-WINDOW, WINDOW + 1)
            if 0 <= index + offset < len(findings)
            for kind, _v in findings[index + offset])
        for kind, value in items:
            if kind == 'city' and near:
                hits.append((index + 1, 'city-near-identity', value))
            if kind == 'place':
                if near:
                    hits.append((index + 1, 'address-near-identity', value))
                elif PLACE_PATH.search(rel):
                    strong = [v for k, v in items if k == 'place' and v in PLACE_STRONG]
                    if strong or len([v for k, v in items if k == 'place']) > 1:
                        hits.append((index + 1, 'address-in-preview', value))
    return sorted(set(hits))


def tracked_files(root):
    """ملفات الشجرة المتتبَّعة. المصدر git لو الشجرة مستودع، وإلا مشي على الشجرة.

    2026-12-13: `git ls-files` بيفشل (exit 128) على شجرة مصنوعة، فالبوابة كانت **تقع** على
    الـfixture بدل ما تقيس — والكاناري ما كانش يقدر يثبت إنها بتمسك. المصدر بيتطبع في سطر
    النتيجة (files_source=git|walk) عشان «بيقرا من المشي» يبان، مش يتخفى.
    """
    # 2026-12-13 (عيب مقيس): `git ls-files` في مجلد **جوّه** مستودع بيرجع ملفات المستودع كله
    # مش ملفات الجذر اللي بنقيسه — فكاناري مزروع في شجرة مصنوعة كان بيتخطّى، والبوابة تقول
    # «0 مخالفات» وهي قارئة شجرة تانية. الشرط بقى: git مسموح بس لو جذر المستودع = جذر القياس،
    # والملفات غير المتتبَّعة بتتضم (الملف المزروع مش متتبَّع).
    try:
        top = subprocess.run(['git', 'rev-parse', '--show-toplevel'], cwd=str(root), check=True,
                             capture_output=True).stdout.decode('utf-8', 'replace').strip()
        if os.path.realpath(top) != os.path.realpath(str(root)):
            raise subprocess.CalledProcessError(128, 'git')
        out = subprocess.run(['git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard'],
                             cwd=str(root), check=True, capture_output=True).stdout
        names = [n for n in out.decode('utf-8', 'replace').split('\0') if n]
        if names:
            return [root / n for n in names], 'git'
    except (subprocess.CalledProcessError, OSError):
        pass
    skip_dirs = {'.git', 'build', '__pycache__', '.gradle', '.kotlin', '.idea'}
    found = []
    for base, dirs, files in os.walk(root):
        dirs[:] = [d for d in dirs if d not in skip_dirs]
        for f in files:
            found.append(Path(base) / f)
    return found, 'walk'


def scan_tree(root):
    # 2026-12-13: الماسح لازم يعرف القيم عشان يمسكها، فالقيم موجودة في **تعريفاته** هنا.
    # من غير التخطّي ده، البوابة بتحمر على نفسها ٣٩ مرة والملف الوحيد اللي فيه بيانات المالك
    # هو الملف اللي بيحرسها. التخطّي بيخص ملف الماسح بالظبط (بالـpath المحلول)، وبيتطبع
    # في سطر النتيجة (skipped_self) عشان يبان مش يتخفى، والكاناري بيثبت إن القيمة لو
    # اتزرعت في أي ملف تاني بتمسك.
    scanned = skipped_binary = skipped_self = 0
    violations = []
    self_path = Path(__file__).resolve()
    cities = city_names(root)
    files, files_source = tracked_files(root)
    for path in files:
        if path.resolve() == self_path:
            skipped_self += 1
            continue
        try:
            blob = path.read_bytes()
        except OSError:
            continue
        if b'\0' in blob[:8192]:
            skipped_binary += 1
            continue
        try:
            text = blob.decode('utf-8')
        except UnicodeDecodeError:
            skipped_binary += 1
            continue
        scanned += 1
        for line_no, kind, value in scan_text(path.relative_to(root), text, cities):
            violations.append((path.relative_to(root), line_no, kind, value))
    return scanned, skipped_binary, violations, len(cities), skipped_self, files_source


def selftest():
    clean = ['شركة الهند الشرقية الهولندية تأسست سنة ١٦٠٢',
             "  {n:'فاقوس - الشرقية',lat:30.729,lng:31.793,tz:'EG'},",
             'مسجد المستخدم في فاقوس، والمدينة فيها ٨ مساجد',
             'val defaultCity = "القاهرة"  // اسم مدينة مشروع',
             'val dummy = "01000000000"']
    dirty = {'محمد غنيم · فاقوس، الشرقية': 'name',
             'V2Text("محمد  غنيّم")': 'name',
             'Mohamed Ghuniem': 'name',
             'هاتف 0100 695 0062': 'phone',
             'call +20 155 899 2121': 'phone',
             'mail ghuniem777@example.com': 'email',
             'الاسم: محمد غنيم': 'name'}
    for line in clean:
        assert not [h for h in line_findings(line, ['القاهرة']) if h[0] not in ('place', 'city')], line
        print('G175 selftest: نظيف -> PASS', line[:48])
    for line, kind in dirty.items():
        kinds = [h[0] for h in line_findings(line)]
        assert kind in kinds, (line, kinds)
        print('G175 selftest: %s -> FAIL as expected' % kind)
    address = 'محمد غنيم\n' + 'x\n' + 'فاقوس، الشرقية'
    assert 'address-near-identity' in [k for _l, k, _v in scan_text('app/note.txt', address)]
    print('G175 selftest: عنوان جنب الاسم في ملف عادي -> FAIL as expected')
    assert 'address-in-preview' in [k for _l, k, _v in scan_text('tools/preview/X.kt', 'فاقوس، الشرقية')]
    print('G175 selftest: عنوان في مسار المعاينات -> FAIL as expected')
    assert not scan_text('tools/preview/X.kt', 'شركة الهند الشرقية الهولندية')
    print('G175 selftest: شركة الهند الشرقية في المعاينات -> PASS')
    # (أ) كاناري: موبايل مصري في app/src/main يفشل، والوهمي يعدّي
    real = 'val contact = "01123456789"'
    assert 'app-mobile' in [k for _l, k, _v in scan_text('app/src/main/java/A.kt', real)]
    print('G175 selftest: موبايل مصري في app/src/main -> FAIL as expected')
    assert not scan_text('app/src/main/java/A.kt', 'val dummy = "01000000000"')
    print('G175 selftest: رقم وهمي في app/src/main -> PASS')
    # (ب) كاناري: اسم مدينة مشروع لوحده يعدّي، وجنب معرّف شخصي يفشل
    cities = ['القاهرة']
    assert not scan_text('app/src/main/java/A.kt', 'val defaultCity = "القاهرة"', cities)
    print('G175 selftest: اسم مدينة لوحده -> PASS')
    near = 'val who = "محمد غنيم"\nval defaultCity = "القاهرة"'
    assert 'city-near-identity' in [k for _l, k, _v in scan_text('app/src/main/java/A.kt', near, cities)]
    print('G175 selftest: اسم مدينة جنب معرّف شخصي -> FAIL as expected')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=None)
    parser.add_argument('--selftest', action='store_true')
    opts = parser.parse_args()
    if opts.selftest:
        selftest()
        if opts.root is None:
            return 0
    root = (opts.root or Path('.')).resolve()
    scanned, skipped_binary, violations, cities, skipped_self, files_source = scan_tree(root)
    for path, line_no, kind, value in violations:
        print('G175 FAIL %s:%d [%s] %s' % (path, line_no, kind, value))
    print('G175 %s scanned=%d files binary_skipped=%d detector_skipped=%d city_names=%d '
          'files_source=%s violations=%d'
          % ('FAIL' if violations else 'PASS', scanned, skipped_binary, skipped_self, cities,
             files_source, len(violations)))
    return 1 if violations else 0


if __name__ == '__main__':
    sys.exit(main())
