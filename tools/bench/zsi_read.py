#!/usr/bin/env python3
# © زاد المسلم · 2026
"""قارئ ZSI1 + BM25 في بايثون — هارنس تجارب الترتيب.

الصيغة (من `core/src/main/kotlin/zadcore/SearchIndex.kt`):
  رأس: MAGIC(4) · version(4) · docs(4) · termCount(4) · sparseStep(4) · 7×long (bookOff · docOff ·
        dictOff · postOff · sparseOff · docSparseOff · cpsCount) · avgChars(double)
  جدول الكتب @bookOff: int n · لكل كتاب: vint-string key · vint-string name
  جدول الأقسام @docOff: int n · لكل قسم: int bookIdx · int ordinal · int chars · vint-string title
  البوستنجز @postOff · القاموس @dictOff: vint-string term · vint df · vlong postingOff
                                 البوستنج كل قسم: vint(doc-last) · vint(tf)

الاستخدام:
  zsi_read.py <index> --search "سؤال" [--limit 10]
  zsi_read.py <index> --info
"""
import math
import struct
import sys


class Reader:
    def __init__(self, path):
        self.data = open(path, 'rb').read()
        d = self.data
        magic, ver, ndocs, nterms, sparse, = struct.unpack_from('>5I', d, 0)
        if magic != 0x5A534931:
            raise SystemExit('مش ZSI1')
        self.version = ver
        self.doc_count = ndocs
        self.term_count = nterms
        self.sparse_step = sparse
        (self.book_off, self.doc_off, self.dict_off, self.post_off,
         self.sparse_off, self.doc_sparse_off, self.cps_count) = struct.unpack_from('>7Q', d, 20)
        self.avg_chars = struct.unpack_from('>d', d, 76)[0]
        self._read_books()
        self._read_docs()

    # --- قراءة أساسية ---
    def vint(self, p):
        shift = 0
        r = 0
        while True:
            b = self.data[p]
            p += 1
            r |= (b & 0x7f) << shift
            if not (b & 0x80):
                return r, p
            shift += 7

    def vstr(self, p):
        n, p = self.vint(p)
        return self.data[p:p + n].decode('utf-8', 'replace'), p + n

    def _read_books(self):
        p = self.book_off
        n, = struct.unpack_from('>I', self.data, p)
        p += 4
        self.book_keys = []
        self.book_names = []
        for _ in range(n):
            kl, = struct.unpack_from('>I', self.data, p); p += 4
            k = self.data[p:p + kl].decode('utf-8', 'replace'); p += kl
            nl, = struct.unpack_from('>I', self.data, p); p += 4
            nm = self.data[p:p + nl].decode('utf-8', 'replace'); p += nl
            self.book_keys.append(k)
            self.book_names.append(nm)

    def _read_docs(self):
        p = self.doc_off
        n, = struct.unpack_from('>I', self.data, p)
        p += 4
        self.doc_book = []
        self.doc_ord = []
        self.doc_chars = []
        self.doc_title = []
        for _ in range(n):
            b, o, c, tl = struct.unpack_from('>4I', self.data, p)
            p += 16
            t = self.data[p:p + tl].decode('utf-8', 'replace')
            p += tl
            self.doc_book.append(b)
            self.doc_ord.append(o)
            self.doc_chars.append(c)
            self.doc_title.append(t)

    def load_terms(self):
        """القاموس كله في الذاكرة: term -> (df, offset)."""
        p = self.dict_off
        end = self.sparse_off
        terms = {}
        while p < end:
            t, p = self.vstr(p)
            df, p = self.vint(p)
            off, p = self.vint(p)
            terms[t] = (df, off)
        return terms

    def postings(self, off, df):
        p = self.post_off + off
        out = []
        doc = 0
        for _ in range(df):
            delta, p = self.vint(p)
            doc += delta
            tf, p = self.vint(p)
            out.append((doc, tf))
        return out

    def info(self):
        return ('ZSI1 v%d · docs=%d · terms=%d · avgChars=%.1f · books=%d'
                % (self.version, self.doc_count, self.term_count, self.avg_chars,
                   len(self.book_keys)))


def norm_word(w):
    return w


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    r = Reader(sys.argv[1])
    if '--info' in sys.argv:
        print(r.info())
        t = r.load_terms()
        print('terms loaded', len(t))
        return 0
    q = sys.argv[sys.argv.index('--search') + 1]
    limit = int(sys.argv[sys.argv.index('--limit') + 1]) if '--limit' in sys.argv else 10
    terms = r.load_terms()
    words = [w for w in q.split() if w]
    n = r.doc_count
    avg = r.avg_chars or 1.0
    k1, b = 1.2, 0.75
    scores = {}
    for w in words:
        hit = terms.get(w)
        if not hit:
            continue
        df, off = hit
        idf = math.log(1 + (n - df + 0.5) / (df + 0.5))
        for doc, tf in r.postings(off, df):
            dl = r.doc_chars[doc] or 1
            s = idf * (tf * (k1 + 1)) / (tf + k1 * (1 - b + b * dl / avg))
            scores[doc] = scores.get(doc, 0.0) + s
    top = sorted(scores.items(), key=lambda kv: -kv[1])[:limit]
    for doc, s in top:
        print('%.3f\t%s#%d\t%s' % (s, r.book_keys[r.doc_book[doc]], r.doc_ord[doc],
                                   r.doc_title[doc][:60]))
    return 0


if __name__ == '__main__':
    sys.exit(main())
