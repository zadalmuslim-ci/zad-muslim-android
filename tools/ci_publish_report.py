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
import os
import shutil
import subprocess
import sys
import tempfile
import time


def run(cmd, cwd=None):
    p = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True)
    return p.returncode, (p.stdout or '') + (p.stderr or '')


def err(msg):
    print('::error::%s' % msg)


def warn(msg):
    print('::warning::%s' % msg)


def publish(files, branch, retries, label):
    missing = [f for f in files if not (os.path.isfile(f) and os.path.getsize(f) > 0)]
    if missing:
        err('%s: ملفات مش موجودة أو فاضية: %s — مفيش حاجة تتنشر' % (label, ', '.join(missing)))
        return False

    tmp = tempfile.mkdtemp(prefix='ci-reports-')
    wt = os.path.join(tmp, 'wt')
    rc, out = run(['git', 'clone', '--depth=1', '--branch', branch, '--single-branch',
                   os.environ.get('GITHUB_SERVER_URL', 'https://github.com') + '/' +
                   os.environ.get('GITHUB_REPOSITORY', ''), wt])
    if rc != 0:
        # الفرع مش موجود؟ نعمله orphan من الصفر.
        warn('%s: استنساخ %s فشل، هحاول أعمله فرع جديد (%s)' % (label, branch, out.strip().splitlines()[-1:]))
        os.makedirs(wt, exist_ok=True)
        url = os.environ.get('GITHUB_SERVER_URL', 'https://github.com') + '/' + os.environ.get('GITHUB_REPOSITORY', '')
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
            print('%s: اتنشر على %s (محاولة %d)' % (label, branch, attempt))
            shutil.rmtree(tmp, ignore_errors=True)
            return True
        last = out.strip()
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
    a = ap.parse_args()
    if not a.src:
        err('مفيش --src — مفيش حاجة تتنشر')
        return 0
    publish(a.src, a.branch, max(1, a.retries), a.label)
    return 0  # التقارير ما تفشّلش البناء أبدًا


if __name__ == '__main__':
    sys.exit(main())
