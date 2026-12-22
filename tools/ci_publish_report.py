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


def _reported_count(path):
    """عدد الشاردات اللي التقرير ده اتكلم عنها فعلاً (0 لو مش معروف)."""
    try:
        d = json.load(open(path, encoding='utf-8'))
    except Exception:
        return 0
    if not isinstance(d, dict):
        return 0
    for k in ('shards_reported', 'shards_with_xml', 'total_shards'):
        v = d.get(k)
        if isinstance(v, int):
            return v
    sh = d.get('per_shard')
    if isinstance(sh, list):
        return len(sh)
    return 0


def _announced_count(path):
    try:
        d = json.load(open(path, encoding='utf-8'))
        v = d.get('shards_announced')
        return v if isinstance(v, int) else 0
    except Exception:
        return 0


def mirror(dest, files, run_id, sha, ref):
    """ينشر الملفات تحت `runs/<run_id>/` ويحدّث `latest.json` — ومايكتبش فوق رن تانى.

    2026-12-22 (عيب مقيس، أمر main): `ci/reports` كان ملف واحد بيتكتب من أى فرع،
    فرن فرع تجربة (٢ شارد، صفر XML) كتب فوق تقرير رن أساسى (٢٤ شارد) — وأى حد قرا
    `ci/reports` خد رقم رن تانى على إنه الحالى. ده تقرير بيكذب، مش تقرير ناقص.

    القواعد:
      1. كل رن ليه مجلده `runs/<run_id>/` — مفيش تصادم أبدًا.
      2. `latest.json` بيشاور على **أحدث رن كامل** (reported == announced)؛ ولو مفيش
         كامل، بيشاور على الأحدث ويقول `complete: false`.
      3. النسخة القديمة في جذر `ci/reports/` بتفضل للقرا **بس** ما بتتكتبش فوق تقرير
         عنده شاردات أكتر — الرن الجزئي ما بيمسحش رن كامل.
    """
    rdir = os.path.join(dest, 'runs', run_id or 'unknown')
    os.makedirs(rdir, exist_ok=True)
    for f in files:
        shutil.copy2(f, os.path.join(rdir, os.path.basename(f)))

    rep = max([_reported_count(f) for f in files] or [0])
    ann = max([_announced_count(f) for f in files] or [0])
    mirrored, kept = [], []
    for f in files:
        base = os.path.basename(f)
        root = os.path.join(dest, base)
        if os.path.isfile(root):
            old_rep = _reported_count(root)
            old_run = ''
            try:
                old_run = str(json.load(open(root, encoding='utf-8')).get('run_id') or '')
            except Exception:
                pass
            if old_run and old_run != run_id and old_rep > rep:
                kept.append('%s (قديم=%s شارد %d > جديد=%d)' % (base, old_run, old_rep, rep))
                continue
        shutil.copy2(f, root)
        mirrored.append(base)

    latest_path = os.path.join(dest, 'latest.json')
    prev = {}
    if os.path.isfile(latest_path):
        try:
            prev = json.load(open(latest_path, encoding='utf-8'))
        except Exception:
            prev = {}
    complete = bool(ann and rep >= ann)
    prev_complete = bool(prev.get('complete'))
    if (not prev) or complete or not prev_complete:
        payload = {'run_id': run_id, 'sha': sha, 'branch': ref,
                   'written_at': time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime()),
                   'complete': complete, 'shards_reported': rep, 'shards_announced': ann,
                   'files': mirrored, 'kept_root': kept,
                   # 2026-12-22 (قرار main): الجذر القديم (ci/reports/<name>) سايبه للقرا
                   # القديمة، بس مش المصدر. السطر ده بيقولها لللى بيقرا الملف نفسه.
                   'root_note': 'الجذر القديم صورة قديمة — اقرا من runs/<run_id>/ أو latest.json'}
        with open(latest_path, 'w', encoding='utf-8') as fh:
            json.dump(payload, fh, ensure_ascii=False, indent=1)
        print('LATEST run=%s sha=%s complete=%s reported=%d/%d' % (run_id, sha[:8], complete, rep, ann))
    else:
        print('LATEST_KEEP run=%s (الأحدث المسجل=%s كامل) — التقرير الجزئي مش بياخد العنوان'
              % (run_id, prev.get('run_id')))
    for k in kept:
        print('ROOT_KEEP %s' % k)
    print('RUN_DIR ci/reports/runs/%s — %d ملف' % (run_id or 'unknown', len(files)))
    return mirrored


def canary():
    """تقريرين بالتوالي: لازم مجلدين، والأول يفضل، والجزئي مايمسحش الكامل."""
    d = tempfile.mkdtemp(prefix='reports-canary-')
    dest = os.path.join(d, 'ci', 'reports')
    os.makedirs(dest)

    def write(name, run, rep, ann):
        p = os.path.join(d, name)
        with open(p, 'w', encoding='utf-8') as fh:
            json.dump({'sha': 'sha-' + run, 'run_id': run,
                       'shards_reported': rep, 'shards_announced': ann}, fh)
        return p

    ok = True
    full = write('tests-full.json', '111', 24, 24)
    mirror(dest, [full], '111', 'sha-111', 'integration/fix-all')
    part = write('tests-part.json', '222', 0, 24)
    mirror(dest, [part], '222', 'sha-222', 'ci/fork-isolation')

    if not os.path.isdir(os.path.join(dest, 'runs', '111')):
        print('CANARY_FAIL — مجلد الرن الأول مش موجود'); ok = False
    if not os.path.isdir(os.path.join(dest, 'runs', '222')):
        print('CANARY_FAIL — مجلد الرن التانى مش موجود'); ok = False
    root = os.path.join(dest, 'tests-full.json')
    try:
        kept = json.load(open(root, encoding='utf-8'))
    except Exception:
        kept = {}
    if kept.get('run_id') != '111':
        print('CANARY_FAIL — الرن الجزئي كتب فوق الرن الكامل (root=%s)' % kept.get('run_id')); ok = False
    latest = json.load(open(os.path.join(dest, 'latest.json'), encoding='utf-8'))
    if latest.get('run_id') != '111' or not latest.get('complete'):
        print('CANARY_FAIL — latest لازم يفضل على الرن الكامل: %s' % latest); ok = False
    if ok:
        print('CANARY_OK — مجلدين + الرن الكامل محفوظ + latest على الكامل (الجزئي ما مسحوش)')
    shutil.rmtree(d, ignore_errors=True)
    return 0 if ok else 1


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
    # 2026-12-22: النشر بقى بالـrun_id — ملفات في `runs/<run_id>/` + `latest.json`،
    # والجذر بيتحدّث بس لو التقرير الجديد مش أقل من الموجود (الجزئي ما بيمسحش الكامل).
    run_id = (os.environ.get('GITHUB_RUN_ID') or '').strip()
    if not run_id:
        for f in files:
            try:
                run_id = str(json.load(open(f, encoding='utf-8')).get('run_id') or '')
                if run_id:
                    break
            except Exception:
                continue
    if not run_id:
        run_id = 'local-%d' % int(time.time())
    mirrored = mirror(dest, files, run_id, sha or '', tip_ref or '')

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
                rc3, _ = run(['git', 'cat-file', '-e', 'FETCH_HEAD:ci/reports/runs/%s/%s'
                              % (run_id, os.path.basename(f))], cwd=wt)
                if rc3 != 0:
                    absent.append('runs/%s/%s' % (run_id, os.path.basename(f)))
            rc4, _ = run(['git', 'cat-file', '-e', 'FETCH_HEAD:ci/reports/latest.json'], cwd=wt)
            if rc4 != 0:
                absent.append('latest.json')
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
    ap.add_argument('--canary', action='store_true',
                    help='يثبت إن تقريرين ما بيمسحوش بعض (بلا شبكة وبلا دفع)')
    a = ap.parse_args()
    if a.canary:
        return canary()
    if not a.src:
        err('مفيش --src — مفيش حاجة تتنشر')
        return 0
    publish(a.src, a.branch, max(1, a.retries), a.label, sha=a.sha, tip_ref=a.tip_ref)
    return 0  # التقارير ما تفشّلش البناء أبدًا


if __name__ == '__main__':
    sys.exit(main())
