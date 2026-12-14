"""Quran mushaf page identification from (bad) OCR text.

Reference: the 604 mushaf pages (Uthmani text, mushaf page numbers).
Score: containment - the fraction of the OCR's character 3-grams that also occur on
that page (|G_ocr & G_page| / |G_ocr|). Containment is used instead of Jaccard because
Jaccard collapses when the OCR is short (a 2-line photo against a 500-letter page).
Jaccard is reported alongside for reference.

The identifier refuses to answer when the text is too short or when the top two pages
are too close: a wrong page means showing the user a different page's text.
"""
import json
DIAC = set(chr(c) for c in list(range(0x0610, 0x061B)) + list(range(0x064B, 0x0660)) +
           [0x0670] + list(range(0x06D6, 0x06EE)))

def bare(s):
    return ''.join(c for c in s if '\u0600' <= c <= '\u06FF' and c not in DIAC)

def grams(s, n=3):
    return set(s[i:i+n] for i in range(max(0, len(s)-n+1)))

class QuranIndex:
    def __init__(self, quran_json='/tmp/quran_full.json', n=3):
        d = json.load(open(quran_json, encoding='utf-8'))
        self.pages, self.meta = {}, {}
        for s in d['data']['surahs']:
            for a in s['ayahs']:
                self.pages.setdefault(a['page'], []).append(a)
                self.meta.setdefault(a['page'], (s['name'], s['englishName']))
        self.n = n
        self.text = {p: ' '.join(a['text'] for a in ay) for p, ay in self.pages.items()}
        self.g = {p: grams(bare(t), n) for p, t in self.text.items()}
        self.order = sorted(self.pages)

    def first_words(self, p, k=5):
        return ' '.join(self.pages[p][0]['text'].split()[:k])

    def rank(self, ocr_text, topk=5):
        G = grams(bare(ocr_text), self.n)
        scored = []
        for p in self.order:
            g = self.g[p]
            inter = len(G & g)
            contain = inter / len(G) if G else 0.0
            jac = inter / max(len(G | g), 1)
            scored.append((contain, jac, p))
        scored.sort(reverse=True)
        top = [{'page': p, 'contain': round(c, 4), 'jaccard': round(j, 4),
                'surah': self.meta[p][0], 'surah_en': self.meta[p][1],
                'first_words': self.first_words(p)} for c, j, p in scored[:topk]]
        return top, len(G)

# Calibrated on 30 degraded-page runs (see ocrfix_SWEEP.md): 24 confident answers, all
# rank 1 and correct, lowest top1/top2 ratio 1.51; 6 refusals, highest ratio among them
# 1.14. The thresholds sit in that empty gap. Fitted on rendered pages with simulated
# degradation, not on phone photos: re-fit on real photos before shipping.
MIN_GRAMS  = 40     # fewer OCR trigrams than this is not enough evidence
MIN_CONTAIN = 0.25  # top page must contain at least this share of the OCR trigrams
MIN_RATIO  = 1.30   # top1/top2 containment ratio; below this the answer is ambiguous

def identify(ocr_text, index=None, topk=5, min_grams=MIN_GRAMS,
             min_contain=MIN_CONTAIN, min_ratio=MIN_RATIO):
    idx = index or QuranIndex()
    top, ng = idx.rank(ocr_text, topk)
    s1 = top[0]['contain']
    s2 = top[1]['contain'] if len(top) > 1 else 0.0
    ratio = (s1 / s2) if s2 > 0 else float('inf')
    if ng < min_grams or s1 < min_contain:
        decision = 'unknown'
    elif ratio < min_ratio:
        decision = 'ambiguous'
    else:
        decision = 'confident'
    return {'decision': decision,
            'page': top[0]['page'] if decision == 'confident' else None,
            'top1': top[0], 'top2': top[1] if len(top) > 1 else None,
            'ratio': (round(ratio, 2) if ratio != float('inf') else None),
            'ocr_grams': ng, 'candidates': top}

if __name__ == '__main__':
    import sys
    idx = QuranIndex()
    txt = open(sys.argv[1], encoding='utf-8').read()
    r = identify(txt, idx)
    print(f"decision {r['decision']} | page {r['page']} | top1/top2 {r['ratio']} | ocr grams {r['ocr_grams']}")
    for c in r['candidates']:
        print(f"  page {c['page']:>3}  contain {c['contain']:.3f}  jaccard {c['jaccard']:.3f}  {c['surah']} / {c['surah_en']}  ({c['first_words']})")
