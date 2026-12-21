#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ci_publish_report.py — ينشر ملفات تقارير على فرع `ci/reports` عشان تتقري بلا توكن.

ليه (٢١ ديسمبر ٢٠٢٦): خطوة «سجّل سبب الفشل» في `apk-only.yml` كانت بتبدّل فرع مساحة العمل
(`git checkout -B ci/reports`) وبعدها `git push` بلا `permissions: contents: write`،
فالدفع كان بيفشل بهدوء والخطوة تطلع `success` و`failure.log` مايوصلش. القناة الوحيدة
اللي بتتقري بلا توكن كانت بتكدب.

القاعدة: التقارير ما تفشّلش البناء — لكن ما تنجحش وهي فاشلة. أي عطل بيطلع `::error::`
على الستيب مع سبب مقروء، والستيب بتكمل (خروج ٠) عشان الـAPK يفضل مخرج البناء الوحيد.

الاستخدام:
  python3 tools/ci_publish_report.py --src ci/reports/failure.log --src ci/reports/index_pin.json
  python3 tools/ci_publish_report.py --src x.json --branch ci/reports --retries 3
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time


def _token():
    return os.environ.get('GH_TOKEN') or os.environ.get('GITHUB_TOKEN') or ''


def _repo_url():
    """رابط الريبو بالتوكن جوه الـURL.

    2026-12-21 (مقاس): `actions/checkout` بيحط بيانات الاعتماد في `.git/config` بتاع
    مساحة العمل بس. الـclone المؤقت هنا مش وارثها، فالدفع كان بيفشل ٣ مرات بلا اعتماد
    والستيب تطلع success. التوكن لازم يبقى جوه الـURL نفسه.
    """
    server = os.environ.get('GITHUB_SERVER_URL', 'https://github.com').rstrip('/')
    repo = os.environ.get('GITHUB_REPOSITORY', '')
    tok = _token()
    if tok:
        scheme, _, host = server.partition('://')
        return '%s://x-access-token:%s@%s/%s' % (scheme or 'https', tok, host or 'github.com', repo)
    return '%s/%s' % (server, repo)


def redact(s):
    tok = _token()
    if tok and len(tok) > 6:
        s = s.replace(tok, '***')
    return s


def _report_sha(files):
    """الشا اللي التقرير بيتكلم عنه — من جوه الملف نفسه، مش من البيئة.

    2026-12-21 (أمر main): رنّة قديمة خلصت بعد ٢٤ دقيقة وكتبت `ci_status.json` بتاعها
    فوق الأحدث، فبقى فى نفس المجلد `ci_status.json` بيقول 5d8d5737 و`apk_pin.json`
    بيقول 6d543041. الشا لازم يتقري من التقرير نفسه عشان المقارنة تبقى على الحقيقة.
    """
    for f in files:
        if not f.lower().endswith('.json'):
            continue
        try:
            d = json.load(open(f, encoding='utf-8'))
        except Exception:
            continue
        if isinstance(d, dict):
            v = d.get('sha')
            if isinstance(v, str) and v:
                return v
    return ''


def _tip(url, ref):
    """رأس الفرع الحالي، أو '' لو مش معروف (شبكة/فرع مش موجود)."""
    if not ref:
        return ''
    rc, out = run(['git', 'ls-remote', url, 'refs/heads/%s' % ref])
    if rc != 0:
        return ''
    want = 'refs/heads/%s' % ref
    for line in out.splitlines():
        parts = line.split()
        if len(parts) == 2 and parts[1] == want:
            return parts[0]
    return ''


def run(cmd, cwd=None):
    p = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True)
    return p.returncode, redact((p.stdout or '') + (p.stderr or ''))


def err(msg):
    print('::error::%s' % msg)


def warn(msg):
    print('::warning::%s' % msg)


def publish(files, branch, retries, label, sha=None, tip_ref=None):
    missing = [f for f in files if not (os.path.isfile(f) and os.path.getsize(f) > 0)]
    if missing:
        err('%s: ملفات مش موجودة أو فاضية: %s — مفيش حاجة تتنشر' % (label, ', '.join(missing)))
        return False

    # 2026-12-21 (أمر main): SKIP_STALE_SHA — تقرير شا مش رأس الفرع ميجوزش يكتب فوق الأحدث.
    # والقيد: لو الشا مش معروف، **بننشر** ونكتب SHA_UNVERIFIED. الشك مش سبب لمنع النشر.
    sha = (sha or _report_sha(files) or '').strip()
    tip_ref = (tip_ref if tip_ref is not None else os.environ.get('GITHUB_REF_NAME', '')).strip()
    url = _repo_url()
    tip = _tip(url, tip_ref)
    if sha and tip:
        if sha != tip:
            print('SKIP_STALE_SHA report=%s tip=%s ref=%s — الرنّة دي على شا مش رأس الفرع، '
                  'مش هتكتب فوق الأحدث' % (sha[:8], tip[:8], tip_ref))
            return True
        print('SHA_MATCH %s ref=%s — التقرير لرأس الفرع' % (sha[:8], tip_ref))
    else:
        print('SHA_UNVERIFIED report_sha=%s tip=%s ref=%s — بننشر (الشك مش سبب لمنع النشر)'
              % (sha or '-', tip or '-', tip_ref or '-'))

    tmp = tempfile.mkdtemp(prefix='ci-reports-')
    wt = os.path.join(tmp, 'wt')
    if not _token():
        warn('%s: مفيش GH_TOKEN/GITHUB_TOKEN في البيئة — الدفع غالبًا هيفشل' % label)
    rc, out = run(['git', 'clone', '--depth=1', '--branch', branch, '--single-branch', url, wt])
    if rc != 0:
        # الفرع مش موجود؟ نعمله orphan من الصفر.
        warn('%s: استنساخ %s فشل، هحاول أعمله فرع جديد (%s)' % (label, branch, out.strip().splitlines()[-1:]))
        os.makedirs(wt, exist_ok=True)
        for c in (['git', 'init', '-q'], ['git', 'checkout', '-q', '-b', branch],
                  ['git', 'remote', 'add', 'origin', url]):
            rc, out = run(c, cwd=wt)
            if rc != 0:
                err('%s: %s فشل: %s' % (label, ' '.join(c), out.strip()))
                shutil.rmtree(tmp, ignore_errors=True)
                return False

    dest = os.path.join(wt, 'ci', 'reports')
    os.makedirs(dest, exist_ok=True)
    for f in files:
        shutil.copy2(f, os.path.join(dest, os.path.basename(f)))

    for c in (['git', 'config', 'user.name', 'ci-reports'],
              ['git', 'config', 'user.email', 'ci-reports@users.noreply.github.com'],
              ['git', 'add', 'ci/reports']):
        rc, out = run(c, cwd=wt)
        if rc != 0:
            err('%s: %s فشل: %s' % (label, ' '.join(c), out.strip()))
            shutil.rmtree(tmp, ignore_errors=True)
            return False

    rc, out = run(['git', 'commit', '-m', '%s %s' % (label, os.environ.get('GITHUB_SHA', 'local'))], cwd=wt)
    if rc != 0:
        if 'nothing to commit' in out or 'no changes added' in out:
            print('%s: مفيش تغيير — الملفات مطابقة للمنشور' % label)
            shutil.rmtree(tmp, ignore_errors=True)
            return True
        err('%s: الكوميت فشل: %s' % (label, out.strip()))
        shutil.rmtree(tmp, ignore_errors=True)
        return False

    last = ''
    for attempt in range(1, retries + 1):
        rc, out = run(['git', 'push', 'origin', 'HEAD:%s' % branch], cwd=wt)
        if rc == 0:
            # 2026-12-21 (أمر main): «اتنشر» من غير ما نتأكد إنه موجود = نفس عيب || echo.
            rc2, _ = run(['git', 'fetch', '--depth=1', 'origin', branch], cwd=wt)
            absent = []
            for f in files:
                rc3, _ = run(['git', 'cat-file', '-e', 'FETCH_HEAD:ci/reports/%s' % os.path.basename(f)], cwd=wt)
                if rc3 != 0:
                    absent.append(os.path.basename(f))
            if absent:
                err('%s: الدفع رجع ٠ بس الملفات دي مش على %s: %s' % (label, branch, ', '.join(absent)))
                shutil.rmtree(tmp, ignore_errors=True)
                return False
            print('%s: اتنشر على %s (محاولة %d) — متأكد: %s' % (
                label, branch, attempt, ', '.join(os.path.basename(f) for f in files)))
            shutil.rmtree(tmp, ignore_errors=True)
            return True
        last = out.strip()
        # 2026-12-21 (مقاس): الاستنساخ بيحصل مرة واحدة، فكل المحاولات كانت بتعيد نفس
        # الدفع المرفوض (non-fast-forward) وتفشل. لازم نعيد المزامنة ونعيد نسخ الملفات.
        rc5, _ = run(['git', 'fetch', '--depth=1', 'origin', branch], cwd=wt)
        if rc5 == 0:
            run(['git', 'reset', '--hard', 'FETCH_HEAD'], cwd=wt)
            for f in files:
                shutil.copy2(f, os.path.join(dest, os.path.basename(f)))
            run(['git', 'add', 'ci/reports'], cwd=wt)
            run(['git', 'commit', '-m', '%s %s resync %d' % (label, os.environ.get('GITHUB_SHA', 'local'), attempt)], cwd=wt)
        time.sleep(2 * attempt)

    err('%s: الدفع على %s فشل بعد %d محاولات: %s' % (label, branch, retries, last))
    shutil.rmtree(tmp, ignore_errors=True)
    return False


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', action='append', default=[], help='ملف تقرير (يتكرر)')
    ap.add_argument('--branch', default='ci/reports')
    ap.add_argument('--retries', type=int, default=3)
    ap.add_argument('--label', default='report')
    ap.add_argument('--sha', default='', help='شا التقرير (افتراضي: من جوه ملف JSON)')
    ap.add_argument('--tip-ref', default=None,
                    help='الفرع اللي بيتقاس عليه رأس الفرع (افتراضي: GITHUB_REF_NAME)')
    a = ap.parse_args()
    if not a.src:
        err('مفيش --src — مفيش حاجة تتنشر')
        return 0
    publish(a.src, a.branch, max(1, a.retries), a.label, sha=a.sha, tip_ref=a.tip_ref)
    return 0  # التقارير ما تفشّلش البناء أبدًا


if __name__ == '__main__':
    sys.exit(main())
