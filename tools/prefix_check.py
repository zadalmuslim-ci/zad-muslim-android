#!/usr/bin/env python3
"""Prefix test: for every pack entry, is the tree text a prefix of the shipped pack text, or the reverse?

The writer that produced the 14:39 batch resolved anchors by text search, so a cut shows up as one entry whose tree
text stops inside the shipped text. Per entry the verdict is one of:
  equal        tree bytes == pack bytes
  tree_prefix  tree is a prefix of pack  -> the tree CUT content  -> take the pack
  pack_prefix  pack is a prefix of tree  -> the tree EXTENDS it   -> keep the tree
  neither      they diverge in the middle -> stop by name, print both diffs
Entries are keyed by their title (first string of the pair); order is kept per file.
"""
import argparse, json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import v17_pack_noregress as V

PAIR = re.compile(r'\[\s*"((?:[^"\\]|\\.)*)"\s*,\s*"((?:[^"\\]|\\.)*)"\s*\]')
OBJ = re.compile(r'"t"\s*:\s*"((?:[^"\\]|\\.)*)"\s*,\s*"m"\s*:\s*"((?:[^"\\]|\\.)*)"')
KEYV = re.compile(r'"([^"\\]{1,24})"\s*:\s*"((?:[^"\\]|\\.)*)"')
ANY = re.compile(r'"((?:[^"\\]|\\.)*)"')
BODY = re.compile(r'/\*.*?\*/', re.S)


class UnknownFormat(Exception):
    pass


def entries_of(text):
    pairs = PAIR.findall(text)
    if not pairs:
        pairs = OBJ.findall(text)
    if not pairs:
        pairs = KEYV.findall(text)
    if not pairs:
        # flat string array: ["...","...",...] -> each element is an entry, its position is the key
        bare = ANY.findall(BODY.sub(' ', text))
        if len(bare) >= 2:
            return [(str(i), v) for i, v in enumerate(bare)]
    if not pairs:
        raise UnknownFormat('no entry shape matched')
    return [(t, b) for t, b in pairs]


def verdict(a, b):
    if a == b:
        return 'equal'
    if a.startswith(b):
        return 'tree_prefix'
    if b.startswith(a):
        return 'pack_prefix'
    return 'neither'


def first_diff(a, b):
    n = min(len(a), len(b))
    i = 0
    while i < n and a[i] == b[i]:
        i += 1
    return i


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--packs', nargs='+', required=True)
    ap.add_argument('--root', default='/tmp/packtree')
    ap.add_argument('--json-out', default='')
    a = ap.parse_args()
    keys = V.load_keys('app/src/main/assets/keys.bin')
    total = {}
    files = {}
    for pk in a.packs:
        pid = os.path.basename(pk).replace('.pack', '')
        p = V.Pack(pk, keys, V.PIN)
        p.path_id = pid
        for path in sorted(p.entries):
            fp = os.path.join(a.root, path)
            if not os.path.isfile(fp):
                files.setdefault(path, {'pack': pid, 'verdict': 'missing_in_tree'})
                continue
            pb = p.read(path)
            tb = open(fp, 'rb').read()
            if pb == tb:
                total['equal_files'] = total.get('equal_files', 0) + 1
                continue
            try:
                pe = entries_of(pb.decode('utf-8', 'replace'))
                te = entries_of(tb.decode('utf-8', 'replace'))
            except UnknownFormat:
                # an unparsed shape must fail loudly: "zero verdicts" is not "clean"
                total['UNKNOWN_FORMAT'] = total.get('UNKNOWN_FORMAT', 0) + 1
                files[path] = {'pack': pid, 'verdict': 'UNKNOWN_FORMAT'}
                continue
            per = {'equal': 0, 'tree_prefix': 0, 'pack_prefix': 0, 'neither': 0,
                   'missing_in_tree': 0, 'missing_in_pack': 0}
            pcount = {}
            for t, b in pe:
                pcount[t] = pcount.get(t, 0) + 1
            seen = {}
            bad = []
            for t, b in te:
                i = seen.get(t, 0)
                seen[t] = i + 1
                key = (t, i)
                if key not in pcount and i == 0 and t not in pcount:
                    per['missing_in_pack'] += 1
                    bad.append({'title': t[:80], 'verdict': 'missing_in_pack'})
                    continue
                cands = [bb for tt, bb in pe if tt == t]
                if i >= len(cands):
                    per['missing_in_pack'] += 1
                    bad.append({'title': t[:80], 'verdict': 'missing_in_pack'})
                    continue
                v = verdict(b, cands[i])
                per[v] += 1
                if v == 'neither':
                    k = first_diff(b, cands[i])
                    bad.append({'title': t[:80], 'verdict': v, 'diverge_at': k,
                                'tree': b[max(0, k - 60):k + 60], 'pack': cands[i][max(0, k - 60):k + 60],
                                'tree_len': len(b), 'pack_len': len(cands[i])})
            tcount = {}
            for t, _b in te:
                tcount[t] = tcount.get(t, 0) + 1
            for t, n in pcount.items():
                if tcount.get(t, 0) < n:
                    per['missing_in_tree'] += n - tcount.get(t, 0)
            for k, v in per.items():
                total[k] = total.get(k, 0) + v
            files[path] = {'pack': pid, 'per': per, 'samples': bad[:3],
                           'tree_bytes': len(tb), 'pack_bytes': len(pb)}
    out = {'total': total, 'files': files}
    if a.json_out:
        json.dump(out, open(a.json_out, 'w'), ensure_ascii=False, indent=1)
    print(json.dumps(total))
    if total.get('UNKNOWN_FORMAT'):
        print('FAIL: %d entries with an unrecognised shape — measure them, do not pass them' % total['UNKNOWN_FORMAT'])
    for path, d in sorted(files.items(), key=lambda kv: -(kv[1].get('per', {}).get('tree_prefix', 0) + kv[1].get('per', {}).get('neither', 0))):
        per = d.get('per', {})
        print('%-46s %-12s tp %-4d pp %-3d neither %-3d mit %-3d mip %-3d' % (
            path, d['pack'], per.get('tree_prefix', 0), per.get('pack_prefix', 0), per.get('neither', 0),
            per.get('missing_in_tree', 0), per.get('missing_in_pack', 0)))


if __name__ == '__main__':
    main()
