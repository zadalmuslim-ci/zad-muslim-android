#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Word-level adjudication of spelling candidates (free providers, batched, resumable).

The candidate list repeats the same suspect word thousands of times, so the models judge each
distinct word once, with a real context sentence from the corpus, and the verdict is then applied
to every occurrence. Verdicts accumulate in /downloads/zad_spell/word_verdicts.json.
"""
import json, os, re, sys, threading, queue, collections, time
sys.path.insert(0, '/downloads/zad_spell')
import llm

CAND = '/downloads/zad_spell/candidates.jsonl'
VER = '/downloads/zad_spell/word_verdicts.json'
LOG = '/downloads/zad_spell/word_calls.log'
BATCH = int(os.environ.get('BATCH', '16'))
WORKERS = int(os.environ.get('WORKERS', '6'))

SYS = ("أنت مدقق إملائي عربي دقيق لنصوص تراثية مطبوعة. لكل بند كلمة وسياقها من كتاب مطبوع. "
       "احكم: هل الكلمة خطأ إملائي أو مطبعي، أم كلمة عربية صحيحة في موضعها؟ "
       "الكلمة صحيحة لو هي جمع أو مثنى أو مشتقة أو اسم علم أو صيغة قديمة مشهورة أو عليها ضمير أو سابقة. "
       "التصحيح بأقل تغيير في الحروف، بحروف عربية بلا تشكيل، وبنفس أول حرفين. "
       "لا تصحح النص القرآني بين {} أو ﴿﴾. لو مش متأكد تمامًا اجعل verdict=ok. ممنوع التخمين. "
       "أعد JSON فقط: [{\"i\":1,\"verdict\":\"error\"|\"ok\",\"fix\":\"...\",\"conf\":0.0}]")

MARKS = set('\u064b\u064c\u064d\u064e\u064f\u0650\u0651\u0652\u0670\u0640')


def strip_marks(t):
    return ''.join(c for c in (t or '') if c not in MARKS)


def edist(a, b):
    if abs(len(a) - len(b)) > 3:
        return 9
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]


def parse_arr(txt):
    if not txt:
        return None
    a, b = txt.find('['), txt.rfind(']')
    if a < 0 or b < a:
        return None
    try:
        return json.loads(txt[a:b + 1])
    except Exception:
        return None


def work(batch, out, lock):
    lines = []
    for n, (w, ctx) in enumerate(batch, 1):
        lines.append('%d) الكلمة: %s | السياق: %s' % (n, w, ctx[:200]))
    user = 'البند:\n' + '\n'.join(lines) + '\n\nأعد JSON فقط.'
    txt, prov, el = llm.call(SYS, user, max_tokens=900)
    got = parse_arr(txt)
    with lock:
        with open(LOG, 'a', encoding='utf-8') as lf:
            lf.write('%s\t%s\t%d\t%.1f\t%s\n' % (prov, 'ok' if got else 'unparsed', len(batch), el, (txt or '')[:80].replace('\n', ' ')))
        if not got:
            return
        byi = {o['i']: o for o in got if isinstance(o, dict) and isinstance(o.get('i'), int)}
        for n, (w, ctx) in enumerate(batch, 1):
            o = byi.get(n)
            if not o:
                continue
            v = str(o.get('verdict', '')).lower()
            fix = strip_marks((o.get('fix') or '').strip())
            try:
                conf = float(o.get('conf') or 0)
            except Exception:
                conf = 0.0
            ok = True
            if v.startswith('err'):
                if not fix or fix == w or len(fix) < 2 or fix[:2] != w[:2] or edist(w, fix) > 2:
                    ok = False
                if w.endswith('ا') and fix == w[:-1]:
                    ok = False   # tanwin
                if any(c in w for c in '{}'):
                    ok = False
            out[w] = {'verdict': 'error' if (v.startswith('err') and ok) else 'ok',
                      'fix': fix if (v.startswith('err') and ok) else '',
                      'conf': conf, 'provider': prov, 'raw': v}
        try:
            cur = json.load(open(VER, encoding='utf-8')) if os.path.exists(VER) else {}
            cur.update(out)
            json.dump(cur, open(VER, 'w', encoding='utf-8'), ensure_ascii=False)
        except Exception:
            pass


def main():
    budget = float(sys.argv[1]) if len(sys.argv) > 1 else 100.0
    verdicts = json.load(open(VER, encoding='utf-8')) if os.path.exists(VER) else {}
    first = collections.OrderedDict()
    for line in open(CAND, encoding='utf-8'):
        try:
            c = json.loads(line)
        except Exception:
            continue
        w = c['word']
        if w in verdicts or w in first:
            continue
        first[w] = c['ctx']
    print('distinct words pending:', len(first), 'already judged:', len(verdicts))
    if not first:
        return
    batches = [list(first.items())[i:i + BATCH] for i in range(0, len(first), BATCH)]
    q = queue.Queue()
    for b in batches:
        q.put(b)
    out, lock = {}, threading.Lock()
    end = time.time() + budget

    def run():
        while time.time() < end:
            try:
                b = q.get_nowait()
            except queue.Empty:
                return
            try:
                work(b, out, lock)
            except Exception as e:
                with open(LOG, 'a', encoding='utf-8') as lf:
                    lf.write('exc\t%s\t%d\t0\t\n' % (str(e)[:60], len(b)))

    ths = [threading.Thread(target=run, daemon=True) for _ in range(WORKERS)]
    for t in ths:
        t.start()
    for t in ths:
        t.join()
    with lock:
        verdicts.update(out)
        json.dump(verdicts, open(VER, 'w', encoding='utf-8'), ensure_ascii=False)
    err = sum(1 for v in verdicts.values() if v['verdict'] == 'error')
    print('judged now=%d total=%d errors=%d' % (len(out), len(verdicts), err))
    print('providers', json.dumps(llm.stats(), ensure_ascii=False))


if __name__ == '__main__':
    main()
