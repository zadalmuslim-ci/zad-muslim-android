#!/usr/bin/env python3
"""Per-book fingerprints for the app text: normalized word count, 1000-word window hashes (step 500), sha256.
State file makes it resumable. The normalization below is the contract shared with the hadith agent."""
import sys, os, json, hashlib, re, unicodedata
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import book_export as BE
from zpk_index import Pack

TASHKEEL = re.compile('[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]')
AR = re.compile('[\u0621-\u064A]')
WIN, STEP = 1000, 500

def norm_words(text):
    """1) drop tashkeel and tatweel 2) alef forms -> ا 3) ى -> ي 4) ة -> ه 5) ؤ -> و 6) ئ -> ي 7) Arabic letters only 8) word list."""
    t = TASHKEEL.sub('', text)
    t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
    t = t.replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
    words = []
    for chunk in re.split(r'[^\u0621-\u064A]+', t):
        if chunk:
            words.append(chunk)
    return words

def win_hash(ws):
    h = 0xcbf29ce484222325
    for w in ws:
        for b in w.encode('utf-8'):
            h ^= b
            h = (h * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF
        h ^= 0x20
        h = (h * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF
    return '%016x' % h

PACKS = ['/downloads/zad_corpus.pack', '/downloads/oi_new6.pack']
STATE = '/tmp/fp_state.json'

def main():
    lib = json.load(open('/tmp/kt/zad2/app/src/main/assets/oi_books.json', encoding='utf-8'))['books']
    keys = [b['key'] for b in lib if not b.get('alias')]
    done = json.load(open(STATE)) if os.path.exists(STATE) else {}
    packs = {}
    out = {}
    for k in keys:
        if k in done:
            out[k] = done[k]; continue
        rec = None
        for pk in PACKS:
            p = packs.get(pk) or Pack(pk); packs[pk] = p
            if BE.vol_names(p, k):
                secs = BE.sections(p, k)
                text = '\n'.join(x for _t, x in secs)
                ws = norm_words(text)
                hs = [win_hash(ws[i:i + WIN]) for i in range(0, max(0, len(ws) - WIN + 1), STEP)]
                rec = dict(words=len(ws), win=len(hs), sha=hashlib.sha256(' '.join(ws).encode('utf-8')).hexdigest(), hashes=hs)
                break
        if rec is None:
            rec = dict(error='not in packs')
        out[k] = rec; done[k] = rec
        if len(done) % 20 == 0:
            json.dump(done, open(STATE, 'w'))
    json.dump(done, open(STATE, 'w'))
    json.dump({'norm_words_src': norm_words.__doc__ + ' (window 1000, step 500, FNV-1a 64 over utf-8 bytes with 0x20 separator)',
               'window': WIN, 'step': STEP, 'books': out}, open('/downloads/apptexts/fingerprints.json', 'w'), ensure_ascii=False)
    print('books', len(out), 'with_hashes', sum(1 for v in out.values() if v.get('win')),
          'errors', sum(1 for v in out.values() if v.get('error')),
          'total_hashes', sum(v.get('win') or 0 for v in out.values()),
          'bytes', os.path.getsize('/downloads/apptexts/fingerprints.json'))

if __name__ == '__main__':
    main()
