"""Resumable scan of the OpenITI volumes for the screen generator.

The full scan is ~1700 lzma volumes on a single CPU, so it is split into
checkpointed slices that can be resumed across runs:

  python3 tools/snap_oi_scan.py shards          # 22 search shards -> cache/shards.json
  python3 tools/snap_oi_scan.py oi --budget 90  # as many volumes as fit in ~90s -> cache/oi.jsonl
  python3 tools/snap_oi_scan.py combine         # cache -> topics.json for gen_screens_snap.py --topics
"""
import json, os, re, sys, time, importlib.util

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import topics_build as tb

spec = importlib.util.spec_from_file_location('g', os.path.join(HERE, 'gen_screens_snap.py'))
G = importlib.util.module_from_spec(spec); spec.loader.exec_module(G)

CACHE = '/downloads/snap_cache'
PACK = '/downloads/zad_corpus.pack'
SHARDS = os.path.join(CACHE, 'shards.json')
OI = os.path.join(CACHE, 'oi.jsonl')
TOPICS = os.path.join(CACHE, 'topics.json')


def build_terms():
    root = os.path.dirname(HERE)
    need, probes, hand, routes = G.targets(
        os.path.join(root, 'app/src/main/java/com/zadmuslim/app2/Gen713.kt'),
        os.path.join(root, 'app/src/main/java/com/zadmuslim/app2/Screens.kt'),
        os.path.join(root, 'app/src/main/java/com/zadmuslim/app2/LegacyRoutes.kt'))
    qt = {i: tb.terms_of(probes[i]) for i in need}
    allterms = set()
    for v in qt.values():
        allterms.update(v)
    need_sets = [set(v) for v in qt.values() if v]
    return need, qt, allterms, need_sets


def matcher(allterms):
    desc = sorted(allterms, key=len, reverse=True)
    rx = re.compile('(?=(' + '|'.join(re.escape(w) for w in desc) + '))') if desc else None
    subs = {m: [w for w in allterms if w != m and w in m] for m in allterms}

    def found(t):
        if rx is None:
            return set()
        ms = set(rx.findall(t))
        if not ms:
            return ms
        out = set(ms)
        for m in list(ms):
            out.update(subs.get(m, ()))
        return out
    return found


def cmd_shards():
    need, qt, allterms, _ = build_terms()
    found = matcher(allterms)
    src = G.PackSource(PACK)
    rows = []
    for n in src.names:
        if not n.startswith('data/search/') or not n.endswith('.js') or n.endswith('manifest.js'):
            continue
        shard = n[len('data/search/'):-3]
        for key, a, b, text in tb.shard_entries(src.read(n).decode('utf-8', 'replace')):
            t = tb.norm(text)
            if not t:
                continue
            f = found(t)
            if f:
                rows.append([shard, key, a, b, sorted(f), len(t)])
    os.makedirs(CACHE, exist_ok=True)
    json.dump(rows, open(SHARDS, 'w', encoding='utf-8'), ensure_ascii=False)
    print('SHARDS rows=%d bytes=%d' % (len(rows), os.path.getsize(SHARDS)))


def uncovered(qt, need):
    """Needs the shard scan already resolved are skipped: the library scan only has to hunt the rest."""
    if not os.path.exists(SHARDS):
        return list(need)
    hits = {}
    for shard, key, a, b, terms, ln in json.load(open(SHARDS, encoding='utf-8')):
        hits[(shard, key, a, b)] = set(terms)
    out = []
    for i in need:
        nt = set(qt[i])
        if not nt:
            continue
        if any(nt <= f for f in hits.values()):
            continue
        out.append(i)
    return out


def cmd_oi(budget):
    need, qt, _allterms, _ns = build_terms()
    need = uncovered(qt, need)
    allterms = set()
    for i in need:
        allterms.update(qt[i])
    need_sets = [set(qt[i]) for i in need if qt[i]]
    print('OI scope needs=%d terms=%d' % (len(need), len(allterms)))
    found = matcher(allterms)
    src = G.PackSource(PACK)
    names = [n for n in src.names if n.startswith('data/oi_lz/') and n.endswith('.lzma')]
    done = set()
    if os.path.exists(OI):
        for line in open(OI, encoding='utf-8'):
            line = line.strip()
            if line:
                done.add(json.loads(line)['n'])
    todo = [n for n in names if n not in done]
    print('OI total=%d done=%d left=%d' % (len(names), len(done), len(todo)))
    t0 = time.time()
    n_files = 0
    with open(OI, 'a', encoding='utf-8') as out:
        for n in todo:
            if time.time() - t0 > budget:
                break
            recs = []
            secs = tb.sections_of(src.read(n)) or []
            key, vol = tb.book_key_vol(n[len('data/oi_lz/'):-5])
            for si, (_t, text) in enumerate(secs):
                tn = tb.norm(text)
                if not tn:
                    continue
                f = found(tn)
                if f and any(ns <= f for ns in need_sets):
                    a, b = tb.line_window(text, sorted(f)[0])
                    recs.append([key, vol, si, sorted(f), a, b, len(text)])
            out.write(json.dumps({'n': n, 'secs': recs}, ensure_ascii=False) + '\n')
            out.flush()
            n_files += 1
    print('OI slice files=%d in %.1fs; done_now=%d/%d' % (n_files, time.time() - t0, len(done) + n_files, len(names)))


def cmd_combine():
    need, qt, allterms, _ = build_terms()
    rows = json.load(open(SHARDS, encoding='utf-8'))
    hit_terms = {}
    hit_text = {}
    for shard, key, a, b, terms, ln in rows:
        hit_terms[(shard, key, a, b)] = set(terms)
        hit_text[(shard, key, a, b)] = ln
    lib = {}
    for line in open(OI, encoding='utf-8'):
        line = line.strip()
        if not line:
            continue
        d = json.loads(line)
        for key, vol, si, terms, a, b, ln in d['secs']:
            lib[(key, vol, si)] = (set(terms), (a, b), ln)
    print('COMBINE shard_hits=%d lib_sections=%d' % (len(hit_terms), len(lib)))
    out = {}
    for i in need:
        need_t = set(qt[i])
        if not need_t:
            continue
        refs, seen = [], set()
        for k in sorted([k for k, f in hit_terms.items() if need_t <= f], key=lambda k: hit_text[k]):
            pos = tb.position_of(*k)
            if pos is None:
                continue
            sig = json.dumps(pos, sort_keys=True)
            if sig in seen:
                continue
            seen.add(sig)
            refs.append(pos)
            if len(refs) >= 3:
                break
        if not refs:
            for (key, vol, si), (f, win, ln) in sorted(lib.items(), key=lambda kv: kv[1][2]):
                if need_t <= f:
                    a, b = win
                    refs.append({'src': 'oi', 'k': key, 'a': vol, 'b': si, 'from': a, 'to': b})
                    if len(refs) >= 3:
                        break
        if refs:
            out[i] = refs
    json.dump(out, open(TOPICS, 'w', encoding='utf-8'), ensure_ascii=False)
    print('COMBINE ids_with_refs=%d of %d' % (len(out), len(need)))


if __name__ == '__main__':
    mode = sys.argv[1]
    if mode == 'shards':
        cmd_shards()
    elif mode == 'oi':
        cmd_oi(float(sys.argv[sys.argv.index('--budget') + 1]) if '--budget' in sys.argv else 90.0)
    elif mode == 'combine':
        cmd_combine()
    else:
        sys.exit('unknown mode')
