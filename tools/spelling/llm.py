#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Shared free-provider client: Cloudflare Workers AI, OVHcloud, BlockRun, pollinations.
No key is stored in code; the Cloudflare token is read from the vault file at run time."""
import json, os, threading, time, urllib.request, urllib.error

TOKFILE = '/home/sandbox/.vault/cloudflare-workers-ai-api-key-project-account-0da77f/password'
ACC = '8811fb9f91ea1e56fbe2c92a5dfa2099'
CF = 'https://api.cloudflare.com/client/v4/accounts/%s/ai/run/' % ACC

PROVIDERS = [
    {'name': 'blockrun-nemotron-120b', 'kind': 'oai', 'url': 'https://blockrun.ai/api/v1/chat/completions', 'model': 'nvidia/nemotron-3-super-120b'},
    {'name': 'pollinations-openai', 'kind': 'oai', 'url': 'https://text.pollinations.ai/openai', 'model': 'openai'},
    {'name': 'ovh-llama-3.3-70b', 'kind': 'oai', 'url': 'https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions', 'model': 'Meta-Llama-3_3-70B-Instruct'},
]

_lock = threading.Lock()
_state = {p['name']: {'down_until': 0.0, 'fails': 0, 'calls': 0, 'errors': 0} for p in PROVIDERS}


def _tok():
    return open(TOKFILE).read().strip()


def pick():
    """least-recently-used provider that is not cooling down; None if all are cooling."""
    now = time.time()
    with _lock:
        live = [p for p in PROVIDERS if _state[p['name']]['down_until'] <= now]
        if not live:
            return None
        live.sort(key=lambda p: (_state[p['name']]['calls'], _state[p['name']]['fails']))
        p = live[0]
        _state[p['name']]['calls'] += 1
        return p


def cooldown(name, secs):
    with _lock:
        s = _state[name]
        s['fails'] += 1
        s['errors'] += 1
        s['down_until'] = time.time() + secs


def stats():
    with _lock:
        return {k: dict(v) for k, v in _state.items()}


def _post(url, body, headers, timeout):
    req = urllib.request.Request(url, data=json.dumps(body).encode(),
                                 headers=dict({'Content-Type': 'application/json'}, **headers), method='POST')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, r.read().decode('utf-8', 'replace'), time.time() - t0
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')[:600], time.time() - t0
    except Exception as e:
        return -1, str(e)[:300], time.time() - t0


def call(system, user, max_tokens=700, timeout=90, tries=6):
    """returns (text, provider_name, secs) or (None, reason, secs)."""
    last = None
    for _ in range(tries):
        p = pick()
        if p is None:
            time.sleep(2)
            continue
        if p['kind'] == 'cf':
            body = {'messages': [{'role': 'system', 'content': system}, {'role': 'user', 'content': user}],
                    'max_tokens': max_tokens, 'temperature': 0}
            st, raw, el = _post(p['url'], body, {'Authorization': 'Bearer ' + _tok()}, timeout)
            if st == 200:
                d = json.loads(raw)
                res = d.get('result', {})
                txt = None
                if isinstance(res, dict):
                    if isinstance(res.get('choices'), list) and res['choices']:
                        txt = res['choices'][0].get('message', {}).get('content')
                    if not isinstance(txt, str) or not txt.strip():
                        txt = res.get('response')
                if not isinstance(txt, str):
                    txt = json.dumps(res, ensure_ascii=False)
                return txt, p['name'], el
            cooldown(p['name'], 20 if st in (429, 503) else 60)
            last = '%s http=%s %s' % (p['name'], st, raw[:120])
        else:
            body = {'model': p['model'], 'messages': [{'role': 'system', 'content': system},
                                                      {'role': 'user', 'content': user}],
                    'max_tokens': max_tokens, 'temperature': 0}
            st, raw, el = _post(p['url'], body, {}, timeout)
            if st == 200:
                try:
                    d = json.loads(raw)
                    txt = d['choices'][0]['message'].get('content') or ''
                    if not txt.strip():
                        raise ValueError('empty content')
                    return txt, p['name'], el
                except Exception as e:
                    cooldown(p['name'], 60)
                    last = '%s parse %s' % (p['name'], e)
                    continue
            # OVH closes the port for ~120s after a few calls
            cooldown(p['name'], 65 if st in (-1, 429, 503, 502, 504) else 45)
            last = '%s http=%s %s' % (p['name'], st, raw[:120])
    return None, last or 'no provider', 0.0
