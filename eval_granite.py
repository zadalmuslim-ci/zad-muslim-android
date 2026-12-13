#!/usr/bin/env python3
"""Measure granite-4.0-h-3b-ar diacritization on Tanzil verses with llama-server.

Stdlib only. Same Diacritization Accuracy (DA) definition as the local mishkal
baseline so the two numbers are comparable:
  DA  = correct marks / reference marks (mark = the harakat string on a letter,
        canonical order: shadda first, then the vowel/tanween/sukun)
  DAnl= same, ignoring the mark on the last letter of each word (i'rab)
"""
import argparse, json, os, random, re, subprocess, sys, time, urllib.request, urllib.error

MARKS = set('\u064B\u064C\u064D\u064E\u064F\u0650\u0651\u0652\u0653\u0654\u0655\u0670\u06D6')
ORDER = {'\u0651': 0, '\u064E': 1, '\u064F': 2, '\u0650': 3, '\u0652': 4,
         '\u064B': 5, '\u064C': 6, '\u064D': 7, '\u0670': 8}
TATWEEL = '\u0640'
AR_LETTER = re.compile(r'[\u0621-\u063A\u0641-\u064A\u0671-\u06D3]')


def canon(m):
    return ''.join(sorted(m, key=lambda c: ORDER.get(c, 9)))


def parse(word):
    out = []
    for ch in word:
        if ch in MARKS or ch == TATWEEL:
            if out:
                out[-1][1] += ch
        else:
            out.append([ch, ''])
    return [(b, canon(m)) for b, m in out]


def strip_marks(s):
    return ''.join(c for c in s if c not in MARKS and c != TATWEEL)


def norm(s):
    s = s.replace('\u0671', '\u0627')          # alef wasla -> alef
    s = re.sub(r'[\u200b-\u200f\u202a-\u202e]', '', s)
    return ' '.join(s.split())


def score(ref, hyp):
    rw, hw = norm(ref).split(), norm(hyp).split()
    tot = ok = totnl = oknl = 0
    buckets = {'exact': 0, 'mark_mismatch': 0, 'missing_marks': 0, 'letters_differ': 0, 'extra_word': 0}
    for i in range(max(len(rw), len(hw))):
        if i >= len(rw):
            buckets['extra_word'] += 1
            continue
        if i >= len(hw):
            buckets['missing_marks'] += 1
            tot += sum(1 for _, m in parse(rw[i]) if m)
            continue
        r, h = parse(rw[i]), parse(hw[i])
        if [b for b, _ in r] != [b for b, _ in h]:
            buckets['letters_differ'] += 1
            tot += sum(1 for _, m in r if m)
            totnl += sum(1 for j, (_, m) in enumerate(r) if m and j != len(r) - 1)
            continue
        marks_r = [(j, m) for j, (_, m) in enumerate(r) if m]
        if not marks_r:
            buckets['exact'] += 1
            continue
        allgood = all(m == hm for (j, m), (_, hm) in zip(marks_r, [(j, h[j][1]) for j, _ in marks_r]))
        if allgood:
            buckets['exact'] += 1
        elif any(hm == '' for (j, m), (_, hm) in zip(marks_r, [(j, h[j][1]) for j, _ in marks_r])):
            buckets['missing_marks'] += 1
        else:
            buckets['mark_mismatch'] += 1
        for j, (_, m) in enumerate(r):
            if m:
                tot += 1
                ok += 1 if h[j][1] == m else 0
                if j != len(r) - 1:
                    totnl += 1
                    oknl += 1 if h[j][1] == m else 0
    return dict(DA=100 * ok / tot if tot else 0.0, DAnl=100 * oknl / totnl if totnl else 0.0,
                marks=tot, words=len(rw), buckets=buckets,
                letters_identical=strip_marks(norm(ref)) == strip_marks(norm(hyp)),
                exact_identical=norm(ref) == norm(hyp))


def read_tanzil(path):
    verses = []
    for line in open(path, encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or line.startswith('#'):
            continue
        parts = line.split('|')
        if len(parts) < 3:
            continue
        verses.append({'sura': parts[0], 'aya': parts[1], 'text': parts[2]})
    return verses


def post(url, payload, timeout=600):
    data = json.dumps(payload).encode()
    req = urllib.request.Request(url, data=data, headers={'Content-Type': 'application/json'})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.load(r)


def wait_health(port, proc, timeout=300):
    t0 = time.time()
    while time.time() - t0 < timeout:
        if proc.poll() is not None:
            raise SystemExit('llama-server exited with code %s' % proc.returncode)
        try:
            with urllib.request.urlopen('http://127.0.0.1:%d/health' % port, timeout=5) as r:
                if r.status == 200:
                    return time.time() - t0
        except Exception:
            pass
        time.sleep(2)
    raise SystemExit('llama-server did not become healthy in %ss' % timeout)


def peak_rss_mb(pid):
    try:
        for line in open('/proc/%d/status' % pid):
            if line.startswith('VmHWM:'):
                return round(int(line.split()[1]) / 1024)
    except Exception:
        return None
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--model', required=True)
    ap.add_argument('--server', default='./llama-server')
    ap.add_argument('--verses', default='tanzil-uthmani.txt')
    ap.add_argument('--n', type=int, default=300)
    ap.add_argument('--threads', type=int, default=4)
    ap.add_argument('--ctx', type=int, default=1024)
    ap.add_argument('--max-tokens', type=int, default=160)
    ap.add_argument('--port', type=int, default=8099)
    ap.add_argument('--seed', type=int, default=20261213)
    ap.add_argument('--out', default='granite-eval.json')
    a = ap.parse_args()

    verses = read_tanzil(a.verses)
    if not verses:
        raise SystemExit('no verses parsed from %s' % a.verses)
    random.Random(a.seed).shuffle(verses)
    sample = verses[:a.n]

    log = open('llama-server.log', 'w')
    proc = subprocess.Popen([a.server, '-m', a.model, '-c', str(a.ctx), '-t', str(a.threads),
                             '--host', '127.0.0.1', '--port', str(a.port), '-np', '1'],
                            stdout=log, stderr=subprocess.STDOUT)
    boot = wait_health(a.port, proc)
    print('server healthy after %.1fs' % boot, flush=True)

    instr = ('شكّل هذا النص العربي بالحركات الكاملة وأعد النص مشكولًا فقط '
             'دون أي شرح أو إضافة:')
    url = 'http://127.0.0.1:%d/v1/chat/completions' % a.port
    rows, examples = [], []
    thinking_kwarg_ok = None
    t_start = time.time()
    for i, v in enumerate(sample):
        plain = strip_marks(v['text'])
        payload = {'messages': [{'role': 'user', 'content': instr + '\n' + plain}],
                   'temperature': 0, 'max_tokens': a.max_tokens, 'stream': False,
                   'chat_template_kwargs': {'enable_thinking': False}}
        t0 = time.time()
        try:
            r = post(url, payload)
            thinking_kwarg_ok = True
        except urllib.error.HTTPError:
            payload.pop('chat_template_kwargs', None)
            payload['messages'][0]['content'] = '/no_think\n' + payload['messages'][0]['content']
            r = post(url, payload)
            thinking_kwarg_ok = False
        dt = time.time() - t0
        out = (r['choices'][0]['message']['content'] or '').strip()
        out = out.split('\n')[0].strip().strip('«»"')
        s = score(v['text'], out)
        s.update({'sura': v['sura'], 'aya': v['aya'], 'sec': round(dt, 2),
                  'out_tokens': r.get('usage', {}).get('completion_tokens'),
                  'ref': v['text'], 'out': out})
        rows.append(s)
        if len(examples) < 5:
            examples.append({'ref': v['text'], 'out': out})
        if (i + 1) % 25 == 0:
            print('  %d/%d  running DA=%.1f%%' % (i + 1, len(sample),
                  sum(x['DA'] for x in rows) / len(rows)), flush=True)

    total = time.time() - t_start
    n = len(rows)
    agg = {
        'model': os.path.basename(a.model),
        'model_sha256': os.environ.get('MODEL_SHA256'),
        'verses': n,
        'threads': a.threads,
        'thinking_disabled_via_chat_template_kwargs': thinking_kwarg_ok,
        'DA': round(sum(x['DA'] for x in rows) / n, 2),
        'DAnl': round(sum(x['DAnl'] for x in rows) / n, 2),
        'letters_identical': sum(1 for x in rows if x['letters_identical']),
        'exact_identical': sum(1 for x in rows if x['exact_identical']),
        'words_total': sum(x['words'] for x in rows),
        'word_exact': sum(x['buckets']['exact'] for x in rows),
        'word_mark_mismatch': sum(x['buckets']['mark_mismatch'] for x in rows),
        'word_missing_marks': sum(x['buckets']['missing_marks'] for x in rows),
        'word_letters_differ': sum(x['buckets']['letters_differ'] for x in rows),
        'sec_per_verse': round(total / n, 2),
        'peak_rss_mb': peak_rss_mb(proc.pid),
        'wall_seconds': round(total, 1),
    }
    agg['word_exact_pct'] = round(100 * agg['word_exact'] / max(1, agg['words_total']), 2)
    json.dump({'summary': agg, 'examples': examples, 'rows': rows}, open(a.out, 'w'), ensure_ascii=False, indent=1)

    print('\n===== RESULT =====')
    for k in ('model', 'model_sha256', 'verses', 'threads', 'DA', 'DAnl', 'letters_identical',
              'exact_identical', 'words_total', 'word_exact_pct', 'word_mark_mismatch',
              'word_missing_marks', 'word_letters_differ', 'sec_per_verse', 'peak_rss_mb',
              'thinking_disabled_via_chat_template_kwargs'):
        print('%-46s %s' % (k, agg[k]))
    print('\n5 examples:')
    for e in examples:
        print('  ref:', e['ref'])
        print('  out:', e['out'])
    proc.terminate()
    try:
        proc.wait(timeout=30)
    except Exception:
        proc.kill()


if __name__ == '__main__':
    main()
