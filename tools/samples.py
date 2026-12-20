#!/usr/bin/env python3
"""300 evenly spaced 10-word windows per book, from the SAME text the exporter ships."""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fingerprints as FP
import book_export as BE
import gzip
import direct_export as DE
from zpk_index import Pack

OUT = '/downloads/apptexts/samples'
PACKS = ['/downloads/zad_corpus.pack', '/downloads/oi_new6.pack', '/downloads/zadlib_apk_new.pack', '/downloads/zadlib_vol2.pack', '/downloads/gap252_new.pack']
STATE = '/tmp/samples_state.json'
N, W = 300, 10

def main():
    lib = json.load(open('/tmp/kt/zad2/app/src/main/assets/oi_books.json', encoding='utf-8'))['books']
    keys = [b['key'] for b in lib if not b.get('alias')]
    done = json.load(open(STATE)) if os.path.exists(STATE) else {}
    os.makedirs(OUT, exist_ok=True)
    files = {b['key']: (b.get('files') or []) for b in lib if not b.get('alias')}
    packs = {}
    for k in keys:
        if k in done:
            continue
        rec = None
        for pk in PACKS:
            p = packs.get(pk) or Pack(pk); packs[pk] = p
            if BE.vol_names(p, k):
                text = '\n'.join(x for _t, x in BE.sections(p, k))
                ws = FP.norm_words(text)
                n = len(ws)
                if n < W:
                    rec = dict(words=n, samples=0, error='shorter than one window')
                    break
                last = n - W
                lines = []
                for j in range(N):
                    i = 0 if N == 1 else round(j * last / (N - 1))
                    pos = i / n
                    lines.append('%.3f\t%s' % (pos, ' '.join(ws[i:i + W])))
                open(os.path.join(OUT, k + '.tsv'), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
                rec = dict(words=n, samples=len(lines))
                break
        if rec is None and files.get(k):
            try:
                r = DE.export(k.replace('/', '_').replace(':', '_'), files[k], outdir='/tmp/direct_txt')
                if r.get('path') and os.path.exists(r['path']):
                    text = gzip.open(r['path'], 'rt', encoding='utf-8').read()
                    ws = FP.norm_words(text)
                    n = len(ws)
                    if n >= W:
                        last = n - W
                        lines = []
                        for j in range(N):
                            i = 0 if N == 1 else round(j * last / (N - 1))
                            lines.append('%.3f\t%s' % (i / n, ' '.join(ws[i:i + W])))
                        open(os.path.join(OUT, k + '.tsv'), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
                        rec = dict(words=n, samples=len(lines))
                    else:
                        rec = dict(words=n, samples=0, error='shorter than one window')
            except Exception as e:
                rec = dict(words=0, samples=0, error='direct export failed: %s' % type(e).__name__)
        if rec is None:
            rec = dict(words=0, samples=0, error='not in packs')
        done[k] = rec
        json.dump(done, open(STATE, 'w'))
    man = ['book_key\tnorm_words\tsample_count']
    for k in keys:
        r = done.get(k, {})
        man.append('%s\t%s\t%s' % (k, r.get('words', ''), r.get('samples', '')))
    open(os.path.join(OUT, 'manifest.tsv'), 'w', encoding='utf-8').write('\n'.join(man) + '\n')
    tot = sum(os.path.getsize(os.path.join(OUT, f)) for f in os.listdir(OUT))
    print('books', len(keys), 'done', len(done), 'files', len(os.listdir(OUT)), 'bytes', tot)

if __name__ == '__main__':
    main()
