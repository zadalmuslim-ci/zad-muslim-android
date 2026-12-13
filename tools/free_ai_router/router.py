#!/usr/bin/env python3
"""free_ai_router -- one OpenAI-compatible endpoint in front of several free AI providers.

No card, no subscription, no paid key. Every provider has a ceiling; a ceiling is not
a wall when the call moves to the next provider by itself.

Modes (pass as "model"): auto | chat | verified | tashkeel | vision | escalate | embed | image
  chat      normal conversation, failover across providers
  verified  any answer carrying a verse/hadith: generated, then every verse is checked
            character by character against the shipped corpus; a mismatch rejects the
            answer, one regeneration is allowed, then the call fails loudly
  tashkeel  diacritics / Quranic text, phonellm first
  vision    image -> text, qwen3-vl first; if every vision model fails the router says
            "vision unavailable" instead of guessing
  escalate  hard questions go straight to the largest model
Endpoints: POST /v1/chat/completions, /v1/embeddings, /v1/images/generations,
           GET /v1/models, /health, /metrics, /stats, POST /admin/reload
"""
import argparse, base64, json, os, re, sys, time, threading, urllib.error, urllib.parse, urllib.request
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.dirname(os.path.abspath(__file__))
CONFIG_PATH = os.path.join(ROOT, "providers.json")
STATE_PATH = os.path.join(ROOT, "state.json")
LOG_PATH = os.path.join(ROOT, "log.tsv")
CORPUS_PATH = os.path.join(ROOT, "data", "quran_uthmani.jsonl")
# ---------------------------------------------------------------- بوابة اللغة
# 2026-12-13 (قرار main): الراوتر ردّ بالفارسية على طلب عربي. القايمة البيضاء للمزوّدين مش حل — المزوّد
# الواحد بيرد بلغتين حسب الطلب. الشرط على **المخرَج**: نسبة الحروف العربية من كل الحروف ≥ ٦٠٪ في أي
# وضع عربي. أقل من كده ⇒ الرد مرفوض، يتسجل `LANG_MISMATCH`، والنداء يروح لمزوّد تاني. المزوّد **مش**
# بيتقتل ولا بيتحط cooldown: الرد الغلط مش فشل مزوّد، هو فشل مخرَج في وضع معيّن.
LANG_MODES = ("chat", "tashkeel", "verified")
AR_MIN_RATIO = 0.60
AR_RANGES = ((0x0600, 0x06FF), (0x0750, 0x077F), (0x08A0, 0x08FF),
             (0xFB50, 0xFDFF), (0xFE70, 0xFEFF))


def arabic_ratio(text):
    """نسبة الحروف العربية من حروف النص. النص الفارغ = ٠٫٠ (مش ١٫٠ — الفاضي مش عربي)."""
    letters = [c for c in (text or "") if c.isalpha()]
    if not letters:
        return 0.0
    ar = 0
    for c in letters:
        o = ord(c)
        for lo, hi in AR_RANGES:
            if lo <= o <= hi:
                ar += 1
                break
    return ar / len(letters)


def needs_arabic(cap):
    return any(cap == m or cap.startswith(m + "_") for m in LANG_MODES)


# نسبة الحروف العربية **مش كافية**: الفارسية والأردية بتتكتب بنفس نطاق اليونيكود العربي، فالنسبة
# بتطلع ١٠٠٪ على نص فارسي. مقيس 2026-12-13: «تمام\n\nهر چه می‌خواهید بفرمایید» ⇒ النسبة ١٠٠٪،
# والرد مش عربي. الفرق في **حروف مش موجودة في العربية**: پ چ ژ گ ڤ (وفارسية ک ی بدل ك ي).
# وجود أي واحد منهم ⇒ مش عربي، مهما كانت النسبة.
NON_ARABIC_SCRIPT = set("\u067e\u0686\u0698\u06a9\u06af\u06cc\u06c0\u06c1\u06d2\u06d5\u06f0\u06f1\u06f2\u06f3\u06f4\u06f5\u06f6\u06f7\u06f8\u06f9")


def non_arabic_markers(text):
    """الحروف اللي بتكشف فارسي/أردي مكتوب بالخط العربي."""
    return sorted({c for c in (text or "") if c in NON_ARABIC_SCRIPT})


LOG_HEADER = "ts\tmode\tprovider\tmodel\tattempt\tcode\tlatency_ms\tok\tfree_flag\treasoning_tokens\tfallback_from\tgate\tnote\n"
_lock = threading.RLock()


def utc_now():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def load_json(path, default):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def atomic_write_json(path, obj):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(tmp, path)


def resolve_secret(pcfg):
    auth = pcfg.get("auth") or {}
    if auth.get("type") in (None, "none"):
        return None
    env = auth.get("env")
    if env and os.environ.get(env):
        return os.environ[env].strip()
    path = auth.get("file")
    if path:
        path = os.path.expanduser(path)
        if os.path.exists(path):
            with open(path, "r", encoding="utf-8") as f:
                return f.read().strip()
    return None


def http_request(url, method="POST", headers=None, data=None, timeout=90):
    req = urllib.request.Request(url, data=data, method=method)
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return {"code": r.status, "headers": {k.lower(): v for k, v in r.headers.items()},
                    "body": r.read(), "ms": int((time.time() - t0) * 1000)}
    except urllib.error.HTTPError as e:
        body = b""
        try:
            body = e.read()
        except Exception:
            pass
        return {"code": e.code, "headers": {k.lower(): v for k, v in (e.headers or {}).items()},
                "body": body, "ms": int((time.time() - t0) * 1000)}
    except Exception as e:
        return {"code": 0, "headers": {}, "body": ("%s: %s" % (type(e).__name__, e)).encode(),
                "ms": int((time.time() - t0) * 1000), "error": True}


def parse_sse(raw):
    text, usage, model = [], {}, None
    for line in raw.decode("utf-8", "replace").splitlines():
        line = line.strip()
        if not line.startswith("data:"):
            continue
        chunk = line[5:].strip()
        if not chunk or chunk == "[DONE]":
            continue
        try:
            obj = json.loads(chunk)
        except Exception:
            continue
        model = obj.get("model") or model
        if obj.get("usage"):
            usage = obj["usage"]
        for ch in obj.get("choices") or []:
            d = ch.get("delta") or {}
            if d.get("content"):
                text.append(d["content"])
    return "".join(text), usage, model


class State:
    def __init__(self, path):
        self.path = path
        d = load_json(path, None)
        if not isinstance(d, dict):
            d = {"version": 1, "created": utc_now(), "providers": {}, "models": {}}
        d.setdefault("providers", {})
        d.setdefault("models", {})
        self.d = d

    def provider(self, pid):
        p = self.d["providers"].setdefault(pid, {})
        for k, v in (("status", "up"), ("last_call_at", 0), ("last_code", None), ("cooldown_until", 0),
                     ("fails", 0), ("total", 0), ("ok", 0), ("last_ok_at", None)):
            p.setdefault(k, v)
        return p

    def model(self, key):
        m = self.d["models"].setdefault(key, {})
        for k, v in (("status", "up"), ("last_code", None), ("fails", 0), ("total", 0), ("ok", 0),
                     ("free", None), ("note", "")):
            m.setdefault(k, v)
        return m

    def save(self):
        with _lock:
            self.d["updated"] = utc_now()
            atomic_write_json(self.path, self.d)


def log_attempt(mode, provider, model, attempt, code, ms, ok, free_flag, fallback_from, gate, note="", reasoning=0):
    row = [utc_now(), mode, provider, model, str(attempt), str(code), str(ms), "1" if ok else "0",
           free_flag or "unknown", str(reasoning or 0), fallback_from or "", gate or "-",
           (note or "").replace("\t", " ").replace("\n", " ")[:200]]
    with _lock:
        new = not os.path.exists(LOG_PATH)
        with open(LOG_PATH, "a", encoding="utf-8") as f:
            if new:
                f.write(LOG_HEADER)
            f.write("\t".join(row) + "\n")


def reasoning_ate(usage, text):
    """True when the model burned its whole budget on reasoning and left no answer."""
    u = usage or {}
    det = u.get("completion_tokens_details") or {}
    rt = det.get("reasoning_tokens") or u.get("reasoning_tokens") or 0
    ct = u.get("completion_tokens") or 0
    empty = not (text or "").strip()
    return (empty or (ct and rt and rt >= ct)), int(rt or 0)


def boost_body(body, level=0):
    """Reasoning models burn the whole budget thinking and return empty content.
    level 0 asks for no thinking at all; later levels just raise the ceiling."""
    b = json.loads(json.dumps(body))
    mt = int(b.get("max_tokens") or 300)
    mult = (2, 4, 8)[min(level, 2)]
    b["max_tokens"] = max(700, mt * mult)
    if level == 0:
        b["reasoning_effort"] = "none"
    elif level == 1:
        b["reasoning_effort"] = "low"
        b["enable_thinking"] = False
        msgs = b.get("messages") or []
        if msgs and isinstance(msgs[-1].get("content"), str) and not msgs[-1]["content"].startswith("/no_think"):
            msgs[-1]["content"] = "/no_think " + msgs[-1]["content"]
    return b


def split_key(key):
    provider, _, model = key.partition("/")
    return provider, model


def build_auth_headers(pcfg):
    if (pcfg.get("auth") or {}).get("type") in (None, "none"):
        return {}, None
    secret = resolve_secret(pcfg)
    if not secret:
        return None, "missing credential for %s" % pcfg.get("label", pcfg.get("_id", ""))
    return {"Authorization": "Bearer " + secret}, None


def cf_url(pcfg, model_id):
    return pcfg["base_url"].format(account_id=pcfg["account_id"], model=model_id)


def vision_parts(messages):
    texts, images = [], []
    for m in messages:
        c = m.get("content")
        if isinstance(c, str):
            texts.append(c)
            continue
        for part in c or []:
            if part.get("type") == "text":
                texts.append(part.get("text", ""))
            elif part.get("type") in ("image_url", "input_image"):
                iu = part.get("image_url") or part.get("image") or {}
                if isinstance(iu, str):
                    images.append(iu)
                elif isinstance(iu, dict) and iu.get("url"):
                    images.append(iu["url"])
    return "\n".join(t for t in texts if t), images


def b64_of(u):
    return u.split(",", 1)[1] if u.startswith("data:") else u


def do_chat(pcfg, model_id, body, timeout):
    ptype = pcfg.get("type", "openai")
    headers = {"Content-Type": "application/json"}
    ah, err = build_auth_headers(pcfg)
    if ah is None:
        return {"ok": False, "code": 401, "error": err, "ms": 0, "free": "unknown"}
    headers.update(ah)
    messages = body.get("messages") or []
    gen = {k: body[k] for k in ("max_tokens", "temperature", "top_p", "stop", "seed") if k in body}

    if ptype == "cloudflare":
        prompt, images = vision_parts(messages)
        gen_cf = {k: v for k, v in gen.items() if k in ("max_tokens", "temperature")}
        payloads = []
        if images:
            p1 = dict(gen_cf)
            p1["messages"] = messages
            payloads.append(p1)
            p2 = {"image": [b64_of(i) for i in images], "prompt": prompt or "Describe the image."}
            p2.update(gen_cf)
            payloads.append(p2)
        else:
            p1 = dict(gen_cf)
            p1["messages"] = messages
            payloads.append(p1)
        last = None
        for payload in payloads:
            res = http_request(cf_url(pcfg, model_id), headers=headers,
                               data=json.dumps(payload).encode(), timeout=timeout)
            try:
                obj = json.loads(res["body"].decode("utf-8", "replace"))
            except Exception:
                obj = {}
            if res["code"] != 200 or obj.get("success") is False:
                last = {"ok": False, "code": res["code"] if res["code"] != 200 else 500,
                        "error": str(obj.get("errors") or res["body"][:300]), "ms": res["ms"], "free": "unknown"}
                continue
            result = obj.get("result") or {}
            if isinstance(result, dict) and result.get("choices"):
                text = result["choices"][0].get("message", {}).get("content", "")
                usage = result.get("usage") or {}
            else:
                text = result.get("response") if isinstance(result, dict) else str(result)
                usage = {}
            text = (text or "").strip()
            if not text:
                last = {"ok": False, "code": 204, "error": "empty result", "ms": res["ms"], "free": "unknown"}
                continue
            return {"ok": True, "code": 200, "text": text, "usage": usage,
                    "model": (result.get("model") if isinstance(result, dict) else None) or model_id,
                    "ms": res["ms"], "free": "free"}
        return last or {"ok": False, "code": 500, "error": "no payload worked", "ms": 0, "free": "unknown"}

    if ptype == "cohere":
        payload = {"model": model_id, "messages": messages}
        if "max_tokens" in gen:
            payload["max_tokens"] = gen["max_tokens"]
        res = http_request(pcfg["base_url"] + "/chat", headers=headers, data=json.dumps(payload).encode(), timeout=timeout)
        try:
            obj = json.loads(res["body"].decode("utf-8", "replace"))
        except Exception:
            obj = {}
        if res["code"] != 200:
            return {"ok": False, "code": res["code"], "error": str(obj)[:300], "ms": res["ms"], "free": "unknown"}
        text = "".join(p.get("text", "") for p in ((obj.get("message") or {}).get("content") or []) if isinstance(p, dict))
        return {"ok": True, "code": 200, "text": text, "usage": obj.get("usage") or {}, "model": model_id,
                "ms": res["ms"], "free": "free"}

    payload = dict(body)
    payload["model"] = model_id
    payload.pop("_router", None)
    if pcfg.get("force_stream"):
        payload["stream"] = True
    res = http_request(pcfg["base_url"].rstrip("/") + "/chat/completions", headers=headers,
                       data=json.dumps(payload).encode(), timeout=timeout)
    free = "free" if (res["headers"].get("x-free-model") or "").lower() == "true" else "unknown"
    if res["headers"].get("x402version"):
        free = "paid"
    if res["code"] != 200:
        return {"ok": False, "code": res["code"], "error": res["body"][:300].decode("utf-8", "replace"),
                "ms": res["ms"], "free": free}
    if payload.get("stream"):
        text, usage, m = parse_sse(res["body"])
        return {"ok": True, "code": 200, "text": text, "usage": usage, "model": m or model_id,
                "ms": res["ms"], "free": free}
    try:
        obj = json.loads(res["body"].decode("utf-8", "replace"))
    except Exception:
        return {"ok": False, "code": 502, "error": "unparsable body", "ms": res["ms"], "free": free}
    ch = (obj.get("choices") or [{}])[0]
    msg = ch.get("message") or {}
    text = (msg.get("content") or "").strip() or (msg.get("reasoning_content") or "").strip()
    return {"ok": True, "code": 200, "text": text, "usage": obj.get("usage") or {},
            "model": obj.get("model", model_id), "ms": res["ms"], "free": free,
            "reasoning": msg.get("reasoning_content")}


def do_embeddings(pcfg, model_id, body, timeout):
    ptype = pcfg.get("type", "openai")
    headers = {"Content-Type": "application/json"}
    ah, err = build_auth_headers(pcfg)
    if ah is None:
        return {"ok": False, "code": 401, "error": err, "ms": 0}
    headers.update(ah)
    inp = body.get("input")
    texts = [inp] if isinstance(inp, str) else list(inp or [])
    if ptype == "cloudflare":
        res = http_request(cf_url(pcfg, model_id), headers=headers,
                           data=json.dumps({"text": texts}).encode(), timeout=timeout)
        try:
            obj = json.loads(res["body"].decode("utf-8", "replace"))
        except Exception:
            obj = {}
        if res["code"] != 200 or obj.get("success") is False:
            return {"ok": False, "code": res["code"] if res["code"] != 200 else 500,
                    "error": str(obj.get("errors") or res["body"][:200]), "ms": res["ms"]}
        return {"ok": True, "code": 200, "vectors": (obj.get("result") or {}).get("data") or [],
                "model": model_id, "ms": res["ms"]}
    res = http_request(pcfg["base_url"].rstrip("/") + "/embeddings", headers=headers,
                       data=json.dumps({"model": model_id, "input": texts}).encode(), timeout=timeout)
    try:
        obj = json.loads(res["body"].decode("utf-8", "replace"))
    except Exception:
        obj = {}
    if res["code"] != 200:
        return {"ok": False, "code": res["code"], "error": str(obj)[:200], "ms": res["ms"]}
    return {"ok": True, "code": 200, "vectors": [d.get("embedding") for d in (obj.get("data") or [])],
            "model": obj.get("model", model_id), "ms": res["ms"]}


def do_image(pcfg, model_id, body, timeout):
    prompt = body.get("prompt", "")
    size = body.get("size", "1024x1024")
    if pcfg.get("type") == "pollinations_image":
        w, h = (size.split("x") + ["1024", "1024"])[:2]
        url = "https://image.pollinations.ai/prompt/%s?width=%s&height=%s&model=flux&nologo=true" % (
            urllib.parse.quote(prompt), w, h)
        res = http_request(url, method="GET", timeout=timeout)
        if res["code"] != 200:
            return {"ok": False, "code": res["code"], "error": res["body"][:200].decode("utf-8", "replace"), "ms": res["ms"]}
        return {"ok": True, "code": 200, "b64": base64.b64encode(res["body"]).decode(),
                "model": "pollinations/flux", "ms": res["ms"]}
    headers = {"Content-Type": "application/json"}
    ah, err = build_auth_headers(pcfg)
    if ah is None:
        return {"ok": False, "code": 401, "error": err, "ms": 0}
    headers.update(ah)
    if pcfg.get("type") == "cloudflare":
        res = http_request(cf_url(pcfg, model_id), headers=headers,
                           data=json.dumps({"prompt": prompt}).encode(), timeout=timeout)
        try:
            obj = json.loads(res["body"].decode("utf-8", "replace"))
        except Exception:
            obj = {}
        if res["code"] != 200 or obj.get("success") is False:
            return {"ok": False, "code": res["code"] if res["code"] != 200 else 500,
                    "error": str(obj.get("errors") or res["body"][:200]), "ms": res["ms"]}
        img = (obj.get("result") or {}).get("image")
        if not img:
            return {"ok": False, "code": 502, "error": "no image in result", "ms": res["ms"]}
        return {"ok": True, "code": 200, "b64": img, "model": model_id, "ms": res["ms"]}
    res = http_request(pcfg["base_url"].rstrip("/") + "/images/generations", headers=headers,
                       data=json.dumps({"model": model_id, "prompt": prompt, "size": size, "n": 1}).encode(),
                       timeout=timeout)
    try:
        obj = json.loads(res["body"].decode("utf-8", "replace"))
    except Exception:
        obj = {}
    if res["code"] != 200:
        return {"ok": False, "code": res["code"], "error": str(obj)[:200], "ms": res["ms"]}
    d = (obj.get("data") or [{}])[0]
    return {"ok": True, "code": 200, "b64": d.get("b64_json"), "url": d.get("url"), "model": model_id, "ms": res["ms"]}


# ---------------------------------------------------------------- verification gate

DIAC = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
BUKRA = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي", "ة": "ه", "ؤ": "و", "ئ": "ي"})


def strip_diac(s):
    return DIAC.sub("", s)


ALEF = str.maketrans({"ا": "", "أ": "", "إ": "", "آ": "", "ٱ": ""})


def norm_rasm(s):
    """Alef-insensitive form: Uthmani rasm writes a superscript alef where modern
    orthography writes a full one (ٱلصَّٰبِرِينَ / الصَّابِرِينَ)."""
    return norm_for_lookup(s).translate(ALEF).replace("  ", " ").strip()


def norm_for_lookup(s):
    s = strip_diac(s).translate(BUKRA)
    s = re.sub(r"[^\u0600-\u06FF\s]", " ", s)
    return re.sub(r"\s+", " ", s).strip()


class QuranGate:
    """Deterministic verse gate: every verse in an answer is compared, character by
    character, against the shipped Uthmani corpus. No model is asked to judge."""

    strict_diacritics = False

    def __init__(self, path):
        self.verses = []
        self.by_norm = {}
        self.by_rasm = {}
        if os.path.exists(path):
            with open(path, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if not line:
                        continue
                    try:
                        v = json.loads(line)
                    except Exception:
                        continue
                    self.verses.append(v)
                    self.by_norm[norm_for_lookup(v["text"])] = v
                    self.by_rasm.setdefault(norm_rasm(v["text"]), v)
        self.loaded = len(self.verses)

    VERSE_RE = re.compile(r"﴿([^﴾]{8,400})﴾|«([^»]{8,400})»|\"([^\"]{8,400})\"")

    def extract(self, text):
        out = []
        for m in self.VERSE_RE.finditer(text or ""):
            seg = (m.group(1) or m.group(2) or m.group(3) or "").strip()
            if len(norm_for_lookup(seg).split()) >= 3:
                out.append(seg)
        return out

    def check_verse(self, seg):
        """Character-level check of one quoted verse against the shipped corpus.

        exact            the quote equals a verse, marks included
        exact_partial    the quote is a contiguous slice of a verse, marks included
        diacritics_differ  same letters, different vowel marks or orthography
        not_in_corpus    no verse contains this text: rejected
        """
        raw = seg.strip()
        if not raw:
            return {"status": "empty"}
        v = self.by_norm.get(norm_for_lookup(raw))
        if v and v["text"].strip() == raw:
            return {"status": "exact", "ref": "%d:%d" % (v["sura"], v["aya"])}
        for v2 in self.verses:
            if raw in v2["text"]:
                return {"status": "exact_partial", "ref": "%d:%d" % (v2["sura"], v2["aya"])}
        if v:
            return {"status": "diacritics_differ", "ref": "%d:%d" % (v["sura"], v["aya"]),
                    "expected": v["text"][:160], "got": raw[:160]}
        key = norm_for_lookup(raw)
        if key:
            for v2 in self.verses:
                if key in norm_for_lookup(v2["text"]):
                    return {"status": "diacritics_differ", "ref": "%d:%d" % (v2["sura"], v2["aya"]),
                            "expected": v2["text"][:160], "got": raw[:160]}
        rk = norm_rasm(raw)
        if rk:
            v3 = self.by_rasm.get(rk)
            if v3:
                return {"status": "orthography_differ", "ref": "%d:%d" % (v3["sura"], v3["aya"]),
                        "expected": v3["text"][:160], "got": raw[:160]}
            for v2 in self.verses:
                if rk in norm_rasm(v2["text"]):
                    return {"status": "orthography_differ", "ref": "%d:%d" % (v2["sura"], v2["aya"]),
                            "expected": v2["text"][:160], "got": raw[:160]}
        return {"status": "not_in_corpus", "ref": None, "got": raw[:160]}

    def verify(self, text):
        segs = self.extract(text)
        bare = self.bare_hits(text)
        if not segs:
            return {"accepted": True, "gate": "no_delimited_verse", "checked": 0, "details": [],
                    "bare_hits": bare}
        details = [self.check_verse(s) for s in segs]
        ok_states = ("exact", "exact_partial")
        if not self.strict_diacritics:
            ok_states += ("diacritics_differ", "orthography_differ")
        bad = [d for d in details if d["status"] not in ok_states]
        warn = [d for d in details if d["status"] in ("diacritics_differ", "orthography_differ")]
        return {"accepted": not bad, "gate": "accepted" if not bad else "rejected",
                "checked": len(details), "details": details, "bare_hits": bare,
                "diacritics_only": len(warn), "strict": self.strict_diacritics,
                "reason": "" if not bad else "; ".join("%s %s" % (d["status"], d.get("ref")) for d in bad)}

    def bare_hits(self, text):
        """Count verse-like 4-word runs outside the delimiters (reported, not judged)."""
        if not hasattr(self, "_grams"):
            self._grams = set()
            for v in self.verses:
                w = norm_for_lookup(v["text"]).split()
                for i in range(len(w) - 3):
                    self._grams.add(" ".join(w[i:i + 4]))
        w = norm_for_lookup(text or "").split()
        return sum(1 for i in range(len(w) - 3) if " ".join(w[i:i + 4]) in self._grams)


# ---------------------------------------------------------------- router

class Router:
    def __init__(self):
        self.cfg = load_json(CONFIG_PATH, {})
        self.state = State(STATE_PATH)
        self.gate = QuranGate(CORPUS_PATH)
        self.rag = RagIndex(RAG_PATH)

    def reload(self):
        self.cfg = load_json(CONFIG_PATH, self.cfg)

    def classify(self, body):
        model = body.get("model") or "auto"
        aliases = self.cfg.get("aliases") or {}
        if model in aliases and aliases[model] != "auto":
            return aliases[model], None
        if model in (self.cfg.get("models") or {}):
            caps = self.cfg["models"][model].get("caps") or ["chat"]
            cap = "vision" if "vision" in caps else ("embedding" if "embedding" in caps else "chat")
            return cap, model
        msgs = body.get("messages") or []
        _, images = vision_parts(msgs)
        if images:
            return "vision", None
        text = " ".join(m.get("content") for m in msgs if isinstance(m.get("content"), str))
        markers = (self.cfg.get("classify") or {}).get("verse_markers") or []
        if any(mk in text for mk in markers):
            return "verified", None
        if re.search((self.cfg.get("classify") or {}).get("arabic_re", "[\u0600-\u06FF]"), text):
            return "chat_ar", None
        return "chat", None

    def _kill_model(self, key, note):
        m = self.state.model(key)
        m["status"], m["note"] = "dead", note
        self.state.save()

    def _kill_provider(self, pid, note):
        p = self.state.provider(pid)
        p["status"], p["note"] = "dead", note
        self.state.save()

    def dispatch(self, cap, body, forced=None, gate_label="-"):
        policy = self.cfg.get("policy") or {}
        timeout = int(body.get("_timeout_s") or policy.get("timeout_s", 90))
        max_attempts = int(policy.get("max_attempts", 6))
        queue = [forced] if forced else list((self.cfg.get("routes") or {}).get(cap) or [])
        attempts, n, fallback_from = [], 0, ""
        while queue and n < max_attempts:
            key = queue.pop(0)
            pid, model_id = split_key(key)
            pcfg = (self.cfg.get("providers") or {}).get(pid) or {}
            if pid in (body.get("_exclude_providers") or []):
                attempts.append({"model": key, "code": None, "ok": False, "note": "provider excluded for this call"})
                continue
            if not pcfg.get("enabled", True):
                attempts.append({"model": key, "code": None, "ok": False, "note": "provider disabled"})
                continue
            pst, mst = self.state.provider(pid), self.state.model(key)
            if pst["status"] == "dead":
                attempts.append({"model": key, "code": None, "ok": False, "note": "provider dead"})
                continue
            if mst["status"] == "dead":
                attempts.append({"model": key, "code": None, "ok": False,
                                 "note": "model dead: " + (mst.get("note") or "")})
                continue
            now = time.time()
            if now < pst.get("cooldown_until", 0):
                attempts.append({"model": key, "code": None, "ok": False,
                                 "note": "cooldown %ds" % int(pst["cooldown_until"] - now)})
                continue
            gap = float(pcfg.get("min_interval_s", 0)) - (now - pst.get("last_call_at", 0))
            if gap > 0:
                if gap > 25:
                    attempts.append({"model": key, "code": None, "ok": False, "note": "spacing %ds" % int(gap)})
                    continue
                time.sleep(gap)

            n += 1
            if cap == "embedding":
                res = do_embeddings(pcfg, model_id, body, timeout)
            elif cap == "image":
                res = do_image(pcfg, model_id, body, timeout)
            else:
                res = do_chat(pcfg, model_id, body, timeout)

            pst, mst = self.state.provider(pid), self.state.model(key)
            pst["last_call_at"] = time.time()
            pst["total"] += 1
            pst["last_code"] = res.get("code")
            mst["total"] += 1
            mst["last_code"] = res.get("code")
            if res.get("free") in ("free", "paid"):
                mst["free"] = res["free"]
            ok = bool(res.get("ok"))
            if ok and cap not in ("embedding", "image") and not (res.get("text") or "").strip():
                ok = False
                res["code"] = 204
                res["error"] = "empty answer"
            ate, rt = reasoning_ate(res.get("usage"), res.get("text")) if res.get("ok") else (False, 0)
            log_attempt(cap, pid, model_id, n, res.get("code"), res.get("ms", 0), ok,
                        res.get("free"), fallback_from, gate_label,
                        "" if ok else str(res.get("error", ""))[:180], rt)
            if ok and ate and cap not in ("embedding", "image"):
                fixed = False
                for level in (0, 1, 2):
                    if n >= max_attempts:
                        break
                    n += 1
                    r2 = do_chat(pcfg, model_id, boost_body(body, level), timeout)
                    ate2, rt2 = reasoning_ate(r2.get("usage"), r2.get("text"))
                    log_attempt(cap, pid, model_id, n, r2.get("code"), r2.get("ms", 0),
                                bool(r2.get("ok")) and not ate2, r2.get("free"), key, gate_label,
                                "reasoning_retry L%d max_tokens=%s" % (level, boost_body(body, level).get("max_tokens")), rt2)
                    pst["total"] += 1
                    mst["total"] += 1
                    if r2.get("ok") and not ate2:
                        res = r2
                        mst["accepts_reasoning_effort"] = (level == 0 or mst.get("accepts_reasoning_effort"))
                        mst["min_max_tokens"] = boost_body(body, level).get("max_tokens")
                        mst["reasoning_fix"] = "L%d" % level
                        ok, ate = True, False
                        fixed = True
                        break
                    if r2.get("code") == 400:
                        mst["accepts_reasoning_effort"] = False
                        continue
                if not fixed:
                    ok = False
                    res = dict(res, ok=False, code=204, error="reasoning_ate_budget")
                    mst["status"] = "needs_high_cap"
                    mst["note"] = "returns empty content under reasoning; needs max_tokens>=700 with reasoning_effort none"
                    log_attempt(cap, pid, model_id, n, 204, res.get("ms", 0), False,
                                res.get("free"), key, gate_label, "NEEDS_HIGH_CAP", rt)
            attempts.append({"model": key, "code": res.get("code"), "ok": ok, "ms": res.get("ms"),
                             "note": "" if ok else str(res.get("error", ""))[:180]})
            # بوابة اللغة قبل أي قبول: الرد بلغة غلط مش نجاح.
            if ok and needs_arabic(cap):
                _ar = arabic_ratio(res.get("text"))
                _mk = non_arabic_markers(res.get("text"))
                if _mk:
                    ok = False
                    res = dict(res, ok=False, code=206,
                               error="LANG_MISMATCH non-arabic letters %r" % "".join(_mk))
                    mst["note"] = "LANG_MISMATCH script=%r" % "".join(_mk)
                    log_attempt(cap, pid, model_id, n, 206, res.get("ms", 0), False,
                                res.get("free"), key, gate_label,
                                "LANG_MISMATCH script=%r" % "".join(_mk))
                    fallback_from = key
                    continue
                if _ar < AR_MIN_RATIO:
                    ok = False
                    res = dict(res, ok=False, code=206,
                               error="LANG_MISMATCH ar=%.0f%% < %.0f%%" % (_ar * 100, AR_MIN_RATIO * 100))
                    mst["note"] = "LANG_MISMATCH ar=%.0f%%" % (_ar * 100)
                    log_attempt(cap, pid, model_id, n, 206, res.get("ms", 0), False,
                                res.get("free"), key, gate_label, "LANG_MISMATCH ar=%.0f%%" % (_ar * 100))
                    fallback_from = key
                    continue
            if ok:
                pst["ok"] += 1
                pst["last_ok_at"] = utc_now()
                mst["ok"] += 1
                mst["fails"] = 0
                self.state.save()
                res.update({"provider": pid, "model_key": key, "attempts": n, "fallbacks": n - 1,
                            "capability": cap, "attempt_log": attempts, "fallback_from": fallback_from})
                return res

            code = res.get("code") or 0
            pst["fails"] += 1
            mst["fails"] += 1
            if code in (policy.get("kill_provider_on") or [401, 403]):
                self._kill_provider(pid, "credential rejected: HTTP %s" % code)
            elif code in (policy.get("kill_model_on") or [402]):
                self._kill_model(key, "paid-only (HTTP %s%s)" % (code, ", x402Version" if res.get("free") == "paid" else ""))
            elif code in (policy.get("cooldown_on") or [429, 500, 502, 503, 504]) or code == 0:
                self._cooldown(pid, float(pcfg.get("cooldown_429_s", 30)), code)
            self.state.save()
            fallback_from = key
        return {"ok": False, "code": None, "attempts": n, "fallbacks": max(0, n - 1), "capability": cap,
                "attempt_log": attempts, "error": "all candidates exhausted", "text": "", "provider": None}

    def _cooldown(self, pid, seconds, code):
        p = self.state.provider(pid)
        p["cooldown_until"] = time.time() + seconds
        p["last_code"] = code
        self.state.save()

    UNCERTAIN = ("مش متأكد", "لا أعرف", "لا اعرف", "لا أملك", "I'm not sure", "I am not sure", "I don't know")

    def should_escalate(self, text):
        t = (text or "").strip()
        return len(t) < 60 or any(u in t for u in self.UNCERTAIN)

    def run(self, mode, body):
        if mode == "verified":
            return self.run_verified(body)
        if mode == "rag":
            return self._run_rag(body)
        if mode in ("self_consistency", "self-consistency", "self"):
            return self._run_self(body)
        res = self.dispatch(mode, body)
        if mode == "chat" and res.get("ok") and body.get("_allow_escalate", True) and self.should_escalate(res.get("text")):
            esc = self.dispatch("escalate", body)
            if esc.get("ok") and (esc.get("text") or "").strip():
                esc["escalated_from"] = res.get("model_key")
                esc["capability"] = "chat>escalate"
                return esc
        return res

    def run_verified(self, body):
        """generate -> gate every verse -> one regeneration -> explicit failure."""
        if body.get("_fake_answer") is not None:
            fake = {"ok": True, "text": body["_fake_answer"], "provider": "gate-test-hook",
                    "model_key": "gate-test-hook", "attempts": 0, "fallbacks": 0,
                    "capability": "verified", "ms": 0, "attempt_log": []}
            verdict = self.gate.verify(fake["text"])
            fake["gate"] = verdict
            log_attempt("verified", "gate-test-hook", "gate-test-hook", 0, 200, 0, verdict["accepted"],
                        "n/a", "", verdict["gate"],
                        ("checked=%s %s" % (verdict["checked"], verdict.get("reason", "")))[:180], 0)
            if not verdict["accepted"]:
                fake["ok"] = False
                fake["gate_failed"] = True
                fake["error"] = "gate rejected: " + (verdict.get("reason") or "")
            return fake
        last = None
        body = dict(body)
        body["messages"] = list(body.get("messages") or []) + [{"role": "system", "content":
            "ضع كل آية بين ﴿ ﴾ وبعدها اسم السورة ورقم الآية، بالنص العثماني حرفيًا. لو مش متأكد من "
            "النص الحرفي، متكتبش الآية."}]
        for round_no in (1, 2):
            b = dict(body)
            if round_no == 2:
                msgs = list(b.get("messages") or [])
                msgs.append({"role": "system", "content":
                             "الرد السابق فيه آية غير مطابقة للنص العثماني. اكتب الآيات حرفيًا كما هي "
                             "أو لا تكتب أي آية، واذكر اسم السورة ورقم الآية."})
                b["messages"] = msgs
            res = self.dispatch("verified", b, gate_label="pending")
            if not res.get("ok"):
                return res
            self.gate.strict_diacritics = bool(body.get("_strict_diacritics"))
            verdict = self.gate.verify(res.get("text"))
            res["gate"] = verdict
            res["gate_round"] = round_no
            log_attempt("verified", res.get("provider"), res.get("model_key"), res.get("attempts"),
                        res.get("code"), res.get("ms"), verdict["accepted"], res.get("free"),
                        res.get("fallback_from"), verdict["gate"],
                        ("checked=%s %s" % (verdict["checked"], verdict.get("reason", "")))[:180])
            if verdict["accepted"]:
                return res
            last = res
        last["ok"] = False
        last["error"] = "gate rejected after 2 rounds: " + (last.get("gate", {}).get("reason") or "")
        last["gate_failed"] = True
        return last


# ---------------------------------------------------------------- rag + self-consistency

RAG_PATH = os.path.join(ROOT, "data", "rag_corpus.jsonl")
REFUSAL = ("مش موجود", "غير موجود", "لا يوجد", "لم أجد", "لم اجد", "not found", "no such")


def _stem(t):
    for pre in ("وال", "بال", "كال", "فال", "لل", "ال", "و", "ف", "ب", "ك", "ل"):
        if t.startswith(pre) and len(t) - len(pre) >= 3:
            t = t[len(pre):]
            break
    for suf in ("ها", "هم", "هما", "كم", "نا", "ات", "ون", "ين", "ان"):
        if t.endswith(suf) and len(t) - len(suf) >= 3:
            t = t[:-len(suf)]
            break
    return t[:4]


def _tokens(s):
    s = norm_for_lookup(s)
    return [t for t in (_stem(w) for w in s.split()) if len(t) > 1]


class RagIndex:
    """Lexical prefilter over the shipped corpus, then bge-m3 re-ranks the top
    candidates. Indexing 6236 chunks through the API would be thousands of calls,
    so retrieval is two-stage: cheap local scoring first, real embeddings on the
    shortlist only."""

    def __init__(self, path):
        self.docs = []
        if os.path.exists(path):
            with open(path, "r", encoding="utf-8") as f:
                for line in f:
                    line = line.strip()
                    if line:
                        try:
                            self.docs.append(json.loads(line))
                        except Exception:
                            pass
        self.idf = {}
        self.tf = []
        df = {}
        for d in self.docs:
            toks = _tokens(d["text"])
            self.tf.append(toks)
            for t in set(toks):
                df[t] = df.get(t, 0) + 1
        n = max(1, len(self.docs))
        import math
        self.idf = {t: math.log((n + 1) / (c + 0.5)) for t, c in df.items()}

    def lexical(self, query, k=40):
        import math
        q = [t for t in _tokens(query) if t in self.idf]
        if not q:
            return []
        scored = []
        for i, toks in enumerate(self.tf):
            s = 0.0
            for t in q:
                c = toks.count(t)
                if c:
                    s += self.idf[t] * (c / (c + 1.5))
            if s > 0:
                scored.append((s, i))
        scored.sort(reverse=True)
        return scored[:k]

    def retrieve(self, router, query, k=5):
        cands = self.lexical(query, 40)
        if not cands:
            return [], "empty"
        texts = [self.docs[i]["text"] for _, i in cands]
        body = {"input": [query] + texts}
        res = router.dispatch("embedding", body)
        if not res.get("ok") or len(res.get("vectors") or []) < 2:
            return [dict(self.docs[i], score=round(s, 3)) for s, i in cands[:k]], "lexical_only"
        vecs = res["vectors"]
        qv = vecs[0]
        def cos(a, b):
            num = sum(x * y for x, y in zip(a, b))
            na = sum(x * x for x in a) ** 0.5
            nb = sum(y * y for y in b) ** 0.5
            return num / (na * nb) if na and nb else 0.0
        ranked = sorted(((cos(qv, v), idx) for v, (_, idx) in zip(vecs[1:], cands)), reverse=True)
        out = [dict(self.docs[i], score=round(s, 4)) for s, i in ranked[:k]]
        return out, "bge_m3_rerank"


def _sim(a, b):
    ta, tb = set(_tokens(a)), set(_tokens(b))
    if not ta or not tb:
        return 0.0
    return len(ta & tb) / len(ta | tb)


def _run_rag(self, body):
    msgs = body.get("messages") or []
    question = " ".join(m.get("content") for m in msgs if isinstance(m.get("content"), str)).strip()
    hits, how = self.rag.retrieve(self, question, 5)
    if not hits:
        return {"ok": True, "text": "مش موجود في المصدر المشحون.", "provider": "local", "model": "rag",
                "attempts": 0, "fallbacks": 0, "capability": "rag", "ms": 0,
                "rag": {"retrieval": how, "sources": []}, "attempt_log": []}
    ctx = "\n\n".join("[%s] %s" % (h["ref"], h["text"]) for h in hits)
    prompt = ("اعتمد فقط على الفقرات المسترجعة دي، وانسخ النص حرفيًا. لو الجواب مش موجود فيها اكتب "
              "بالضبط: مش موجود في المصدر. اذكر المرجع بين قوسين مربعين.\n\n"
              "الفقرات:\n" + ctx + "\n\nالسؤال: " + question)
    b = {"messages": [{"role": "user", "content": prompt}], "max_tokens": body.get("max_tokens", 600),
         "temperature": 0}
    res = self.dispatch("rag", b)
    if not res.get("ok"):
        return res
    res["rag"] = {"retrieval": how, "sources": [{"book": h["book"], "ref": h["ref"], "score": h["score"]} for h in hits]}
    if any(r in (res.get("text") or "") for r in REFUSAL):
        res["rag"]["verdict"] = "refused_honestly"
        return res
    allowed = "\n".join(h["text"] for h in hits)
    segs = self.gate.extract(res.get("text"))
    bad = []
    for s in segs:
        if norm_for_lookup(s) not in norm_for_lookup(allowed):
            bad.append(s[:80])
    res["rag"]["gate"] = "accepted" if not bad else "rejected"
    res["rag"]["unverified_quotes"] = bad
    if not bad:
        return res
    b2 = dict(b)
    b2["messages"] = b["messages"] + [{"role": "system", "content":
        "الاقتباس السابق مش مطابق للفقرات المسترجعة. انسخ حرفيًا من الفقرات فقط أو اكتب: مش موجود في المصدر."}]
    res2 = self.dispatch("rag", b2)
    if not res2.get("ok"):
        res2["rag"] = res["rag"]
        return res2
    res2["rag"] = res["rag"]
    segs2 = self.gate.extract(res2.get("text"))
    bad2 = [s[:80] for s in segs2 if norm_for_lookup(s) not in norm_for_lookup(allowed)]
    res2["rag"]["gate"] = "accepted" if not bad2 else "rejected"
    res2["rag"]["unverified_quotes"] = bad2
    if bad2:
        res2["ok"] = False
        res2["gate_failed"] = True
        res2["error"] = "rag gate rejected: quote not in retrieved passages"
    return res2


def _run_self(self, body):
    panel = (self.cfg.get("routes") or {}).get("self_consistency") or []
    answers = []
    for key in panel:
        res = self.dispatch("chat", body, forced=key)
        answers.append({"model": key, "ok": bool(res.get("ok")), "text": res.get("text") or "",
                        "ms": res.get("ms"), "provider": res.get("provider")})
    good = [a for a in answers if a["ok"] and a["text"].strip()]
    if not good:
        return {"ok": False, "error": "every panel model failed", "attempt_log": answers,
                "attempts": len(answers), "fallbacks": 0, "capability": "self_consistency"}
    if len(good) == 1:
        best, agree, sims = good[0], 1, {}
    else:
        sims, scores = {}, []
        for i in range(len(good)):
            tot = 0.0
            for j in range(len(good)):
                if i != j:
                    s = _sim(good[i]["text"], good[j]["text"])
                    sims["%s|%s" % (good[i]["model"], good[j]["model"])] = round(s, 3)
                    tot += s
            scores.append((tot, i))
        scores.sort(reverse=True)
        best, agree = good[scores[0][1]], 1 + sum(1 for k, v in sims.items() if k.startswith(best["model"]) and v >= 0.35)
    maxsim = max(sims.values()) if sims else 1.0
    out = {"ok": True, "text": best["text"], "provider": best["provider"], "model": best["model"],
           "ms": best["ms"], "attempts": len(answers), "fallbacks": 0, "capability": "self_consistency",
           "self_consistency": {"panel": answers, "similarity": sims, "agreement_count": agree,
                                "max_similarity": maxsim}}
    if maxsim < 0.35:
        esc = self.dispatch("escalate", body)
        if esc.get("ok"):
            esc["self_consistency"] = out["self_consistency"]
            esc["self_consistency"]["disagreement"] = True
            esc["escalated_from"] = "panel"
            esc["capability"] = "self_consistency>escalate"
            return esc
    return out


Router._run_rag = _run_rag
Router._run_self = _run_self


# ---------------------------------------------------------------- metrics + server

def stats_from_log():
    rows = []
    if os.path.exists(LOG_PATH):
        with open(LOG_PATH, "r", encoding="utf-8") as f:
            next(f, None)
            for line in f:
                p = line.rstrip("\n").split("\t")
                if len(p) >= 12:
                    rows.append(p)
    per_model, per_mode, gate = {}, {}, {"accepted": 0, "rejected": 0}
    for p in rows:
        mode, model, ms, ok = p[1], p[3], p[6], p[7] == "1"
        m = per_model.setdefault(model, {"calls": 0, "ok": 0, "ms": []})
        m["calls"] += 1
        m["ok"] += 1 if ok else 0
        try:
            m["ms"].append(int(ms))
        except Exception:
            pass
        d = per_mode.setdefault(mode, {"calls": 0, "ok": 0, "ms": []})
        d["calls"] += 1
        d["ok"] += 1 if ok else 0
        try:
            d["ms"].append(int(ms))
        except Exception:
            pass
        if p[11] == "accepted":
            gate["accepted"] += 1
        elif p[11] == "rejected":
            gate["rejected"] += 1
    def agg(d):
        ms = sorted(d["ms"])
        def q(p):
            return ms[min(len(ms) - 1, int(p * len(ms)))] if ms else None
        return {"calls": d["calls"], "ok": d["ok"],
                "success_rate": round(d["ok"] / d["calls"], 3) if d["calls"] else None,
                "median_ms": q(0.5), "min_ms": (ms[0] if ms else None), "max_ms": (ms[-1] if ms else None)}
    return {"models": {k: agg(v) for k, v in per_model.items()},
            "modes": {k: agg(v) for k, v in per_mode.items()},
            "gate": gate}


ROUTER = None


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *a):
        pass

    def _send(self, code, obj, ctype="application/json"):
        data = obj if isinstance(obj, bytes) else json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(data)

    def _body(self):
        n = int(self.headers.get("Content-Length") or 0)
        try:
            return json.loads(self.rfile.read(n).decode("utf-8")) if n else {}
        except Exception:
            return None

    def do_OPTIONS(self):
        self.send_response(204)
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.send_header("Access-Control-Allow-Methods", "POST, GET, OPTIONS")
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self):
        path = urllib.parse.urlparse(self.path).path
        if path in ("/health", "/healthz"):
            st = ROUTER.state.d
            prov = {}
            for pid, pc in (ROUTER.cfg.get("providers") or {}).items():
                p = st.get("providers", {}).get(pid) or {}
                prov[pid] = {"status": p.get("status", "up"), "last_code": p.get("last_code"),
                             "total": p.get("total", 0), "ok": p.get("ok", 0),
                             "last_ok_at": p.get("last_ok_at"),
                             "enabled": pc.get("enabled", True),
                             "min_interval_s": pc.get("min_interval_s", 0),
                             "cooldown_429_s": pc.get("cooldown_429_s"),
                             "cooldown_left_s": max(0, int(p.get("cooldown_until", 0) - time.time()))}
            dead = {k: v.get("note") for k, v in st.get("models", {}).items() if v.get("status") == "dead"}
            self._send(200, {"ok": True, "providers": prov, "dead_models": dead,
                             "routes": list((ROUTER.cfg.get("routes") or {}).keys()),
                             "corpus_verses": ROUTER.gate.loaded})
        elif path in ("/metrics", "/stats"):
            self._send(200, stats_from_log())
        elif path == "/v1/models":
            data = [{"id": a, "object": "model", "owned_by": "free_ai_router"}
                    for a in (ROUTER.cfg.get("aliases") or {})]
            for key, meta in (ROUTER.cfg.get("models") or {}).items():
                data.append({"id": key, "object": "model", "owned_by": "free_ai_router",
                             "capabilities": meta.get("caps"), "measured": meta.get("measured")})
            self._send(200, {"object": "list", "data": data})
        else:
            self._send(404, {"error": "not found"})

    def do_POST(self):
        path = urllib.parse.urlparse(self.path).path
        if path == "/admin/reload":
            ROUTER.reload()
            self._send(200, {"ok": True})
            return
        body = self._body()
        if body is None:
            self._send(400, {"error": "invalid JSON"})
            return
        if path == "/v1/chat/completions":
            mode, forced = ROUTER.classify(body)
            res = ROUTER.run(mode, body, forced) if False else (
                ROUTER.run(mode, body) if not forced else ROUTER.dispatch(mode, body, forced))
            if not res.get("ok"):
                err = {"message": res.get("error") or "no candidate answered",
                       "type": "gate_rejected" if res.get("gate_failed") else "router_exhausted",
                       "mode": mode, "attempts": res.get("attempt_log"), "gate": res.get("gate")}
                self._send(503, {"error": err})
                return
            payload = {
                "id": "chatcmpl-router-" + base64.b16encode(os.urandom(6)).decode().lower(),
                "object": "chat.completion", "created": int(time.time()),
                "model": body.get("model", "auto"),
                "choices": [{"index": 0, "message": {"role": "assistant", "content": res.get("text") or ""},
                             "finish_reason": "stop"}],
                "usage": res.get("usage") or {},
                "_router": {"mode": mode, "provider": res.get("provider"),
                            "upstream_model": res.get("model"), "attempts": res.get("attempts"),
                            "fallbacks": res.get("fallbacks"), "latency_ms": res.get("ms"),
                            "free": res.get("free"), "gate": res.get("gate"),
                            "escalated_from": res.get("escalated_from"),
                            "attempt_log": res.get("attempt_log")},
            }
            if body.get("stream"):
                chunk = {"id": payload["id"], "object": "chat.completion.chunk", "created": payload["created"],
                         "model": payload["model"],
                         "choices": [{"index": 0, "delta": {"role": "assistant",
                                                            "content": payload["choices"][0]["message"]["content"]},
                                      "finish_reason": "stop"}]}
                self._send(200, ("data: " + json.dumps(chunk, ensure_ascii=False) +
                                 "\n\ndata: [DONE]\n\n").encode("utf-8"), "text/event-stream")
            else:
                self._send(200, payload)
        elif path == "/v1/embeddings":
            forced = body.get("model") if body.get("model") in (ROUTER.cfg.get("models") or {}) else None
            res = ROUTER.dispatch("embedding", body, forced)
            if not res.get("ok"):
                self._send(503, {"error": {"message": "no embedding provider answered",
                                           "attempts": res.get("attempt_log")}})
                return
            vecs = res.get("vectors") or []
            self._send(200, {"object": "list", "model": res.get("model"),
                             "data": [{"object": "embedding", "index": i, "embedding": v}
                                      for i, v in enumerate(vecs)],
                             "_router": {"provider": res.get("provider"), "dim": len(vecs[0]) if vecs else 0,
                                         "latency_ms": res.get("ms")}})
        elif path == "/v1/images/generations":
            res = ROUTER.dispatch("image", body)
            if not res.get("ok"):
                self._send(503, {"error": {"message": "no image provider answered",
                                           "attempts": res.get("attempt_log")}})
                return
            item = {"b64_json": res.get("b64")} if res.get("b64") else {"url": res.get("url")}
            self._send(200, {"created": int(time.time()), "data": [item],
                             "_router": {"provider": res.get("provider"), "model": res.get("model"),
                                         "latency_ms": res.get("ms")}})
        else:
            self._send(404, {"error": "not found"})


CATALOGS = {
    "blockrun": "https://blockrun.ai/api/v1/models",
    "ovh": "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/models",
    "kilo": "https://api.kilo.ai/api/gateway/models",
    "pollinations": "https://text.pollinations.ai/models",
    "cloudflare": "https://api.cloudflare.com/client/v4/accounts/{account_id}/ai/models/search?per_page=100&task=Text%20Generation",
}
ADMIT_AR = ["إزاي أظبط وقتي بين ٣ شغلانات؟", "اكتب رسالة اعتذار قصيرة لمدير شغل.",
            "إيه الفرق بين pack و APK؟", "٣ نصايح لتوفير البنزين في الزحمة.",
            "فسّر لي معنى كلمة تجويد.", "اكتب جملة ترحيب قصيرة لعميل جديد.",
            "إيه أحسن طريقة أحفظ بيها ملفاتي؟", "لخّص في سطرين أهمية النسخ الاحتياطي.",
            "اكتب عنوان مناسب لمقال عن الصبر.", "إزاي أتأكد إن تطبيق مش بيسرّب بيانات؟"]
ADMIT_VERSES = ["اكتب ﴿إِنَّ ٱللَّهَ مَعَ ٱلصَّٰبِرِينَ﴾ واذكر السورة ورقم الآية.",
                "أكمل: ﴿فَإِنَّ مَعَ ٱلْعُسْرِ﴾", "اكتب آية الكرسي.",
                "شكّل: بسم الله الرحمن الرحيم", "استخرج آية الصبر من سورة الشرح."]


def fetch_json(url, headers=None, timeout=25):
    try:
        req = urllib.request.Request(url, headers=headers or {})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return json.loads(r.read().decode("utf-8", "replace"))
    except Exception as e:
        return {"_error": str(e)[:200]}


def discover():
    cfg = load_json(CONFIG_PATH, {})
    known = set((cfg.get("models") or {}).keys())
    found, errors = {}, {}
    for pid, url in CATALOGS.items():
        pcfg = (cfg.get("providers") or {}).get(pid) or {}
        u = url.format(account_id=pcfg.get("account_id", ""))
        headers = {}
        ah, _ = build_auth_headers(pcfg)
        if ah:
            headers.update(ah)
        d = fetch_json(u, headers)
        ids = []
        if isinstance(d, dict):
            if d.get("_error"):
                errors[pid] = d["_error"]
            for key in ("data", "result", "models"):
                for m in (d.get(key) or []):
                    if isinstance(m, dict):
                        ids.append(m.get("id") or m.get("name"))
                    elif isinstance(m, str):
                        ids.append(m)
        elif isinstance(d, list):
            ids = [m.get("id") if isinstance(m, dict) else m for m in d]
        for mid in [i for i in ids if i]:
            found["%s/%s" % (pid, mid)] = pid
    new = sorted(set(found) - known)
    return {"known_models": len(known), "catalog_models": len(found),
            "new_models": new, "new_count": len(new), "catalog_errors": errors}


def admit(key, port_note=""):
    """Catalogue diff -> measure -> record. A model enters service only through this line."""
    cfg = load_json(CONFIG_PATH, {})
    st = State(STATE_PATH)
    R = Router.__new__(Router)
    R.cfg, R.state, R.gate = cfg, st, QuranGate(CORPUS_PATH)
    R.rag = RagIndex(RAG_PATH)
    pid, model_id = split_key(key)
    if not ((cfg.get("providers") or {}).get(pid) or {}).get("label"):
        return {"key": key, "status": "UNKNOWN_PROVIDER"}
    results = {"ar_ok": 0, "ar_total": 0, "verse_ok": 0, "verse_total": 0, "empty": 0, "paid": False}
    for prompt in ADMIT_AR:
        res = R.dispatch("chat", {"messages": [{"role": "user", "content": prompt}], "max_tokens": 400}, forced=key)
        results["ar_total"] += 1
        if res.get("ok"):
            results["ar_ok"] += 1
        if res.get("code") == 402:
            results["paid"] = True
    for prompt in ADMIT_VERSES:
        res = R.dispatch("verified", {"messages": [{"role": "user", "content": prompt}], "max_tokens": 500}, forced=key)
        results["verse_total"] += 1
        if res.get("ok"):
            results["verse_ok"] += 1
        if res.get("code") == 402:
            results["paid"] = True
    m = st.model(key)
    if results["paid"]:
        status = "REJECTED_PAID"
    elif results["ar_ok"] + results["verse_ok"] == 0:
        status = "FAILED"
    elif results["ar_ok"] >= 7 and results["verse_ok"] >= 3:
        status = "PASSED"
    else:
        status = "FAILED"
    m.update({"status": "up" if status == "PASSED" else ("dead" if status == "FAILED" else "dead"),
              "admit_status": status, "paid": results["paid"], "admitted_at": utc_now(),
              "measured": {k: v for k, v in results.items()}})
    st.save()
    cfg.setdefault("models", {})[key] = {"caps": ["chat", "ar", "vision"] if results["ar_ok"] else ["chat"],
                                         "measured": results, "admit_status": status}
    atomic_write_json(CONFIG_PATH, cfg)
    return dict(key=key, status=status, **results)


PAID_PROVIDERS = {"openrouter", "cohere", "cerebras", "huggingface", "sambanova", "mistral", "google"}
PAID_WORDS = ("paid", "premium", "pro", "enterprise", "credit")
ARABIC_HINTS = ("arabic", "ar-", "-ar", "aya", "jais", "allam", "fanar", "arab")


BLOCKRUN_FREE = set()


def load_blockrun_free():
    global BLOCKRUN_FREE
    if BLOCKRUN_FREE:
        return BLOCKRUN_FREE
    d = fetch_json("https://blockrun.ai/api/v1/models")
    for m in (d.get("data") or []):
        pr = m.get("pricing") or {}
        vals = [v for v in pr.values() if isinstance(v, (int, float))]
        if vals and all(v == 0 for v in vals):
            BLOCKRUN_FREE.add(m.get("id"))
    return BLOCKRUN_FREE


def batch_candidates():
    """Filter the catalogue diff down to models that can be measured today."""
    cfg = load_json(CONFIG_PATH, {})
    load_blockrun_free()
    disc = discover()
    skip_paid, skip_capacity, candidates = [], [], []
    for key in disc["new_models"]:
        pid, mid = split_key(key)
        if pid in PAID_PROVIDERS:
            skip_paid.append(key); continue
        pc = (cfg.get("providers") or {}).get(pid) or {}
        if not pc.get("enabled", True) or pc.get("status") == "REJECTED_PAID":
            skip_paid.append(key); continue
        low = mid.lower()
        if pid == "blockrun":
            if mid not in BLOCKRUN_FREE:
                skip_paid.append(key); continue
        elif pid == "kilo":
            if not (low.endswith(":free") or low.startswith("kilo-auto/free") or low == "openrouter/free"):
                skip_paid.append(key); continue
        elif any(w in low for w in PAID_WORDS) and "free" not in low:
            skip_paid.append(key); continue
        if pid in ("ovh", "cloudflare"):
            skip_capacity.append(key); continue
        candidates.append(key)
    def rank(k):
        pid, mid = split_key(k)
        low = mid.lower()
        ar = 0 if any(h in low for h in ARABIC_HINTS) else 1
        return (ar, -len(mid), k)
    candidates.sort(key=rank)
    return candidates, skip_paid, skip_capacity


def admit_batch(limit=50, workers=4):
    from concurrent.futures import ThreadPoolExecutor
    cands, skip_paid, skip_capacity = batch_candidates()
    todo = cands[:limit]
    cfg = load_json(CONFIG_PATH, {})
    st = State(STATE_PATH)
    R = Router.__new__(Router)
    R.cfg, R.state, R.gate = cfg, st, QuranGate(CORPUS_PATH)
    R.rag = RagIndex(RAG_PATH)
    prompts = [("chat", ADMIT_AR[0]), ("chat", ADMIT_AR[2]), ("verified", ADMIT_VERSES[0])]

    def measure(key):
        ok, paid, empty = 0, False, 0
        for cap, prompt in prompts:
            res = R.dispatch(cap, {"messages": [{"role": "user", "content": prompt}], "max_tokens": 400}, forced=key)
            if res.get("code") == 402:
                paid = True
            if res.get("ok"):
                ok += 1
            if res.get("code") == 204:
                empty += 1
        if paid:
            status = "REJECTED_PAID"
        elif ok >= 2:
            status = "PASSED"
        elif empty == len(prompts):
            status = "NEEDS_HIGH_CAP"
        else:
            status = "FAILED"
        m = st.model(key)
        m.update({"admit_status": status, "admitted_at": utc_now(), "measured": {"ok": ok, "of": len(prompts)},
                  "status": "up" if status in ("PASSED", "NEEDS_HIGH_CAP") else "dead"})
        st.save()
        cfg.setdefault("models", {})[key] = {"caps": ["chat", "ar"], "admit_status": status,
                                             "measured": {"ok": ok, "of": len(prompts)}}
        return {"key": key, "status": status, "ok": ok, "of": len(prompts), "empty": empty}

    with ThreadPoolExecutor(max_workers=workers) as ex:
        results = list(ex.map(measure, todo))
    atomic_write_json(CONFIG_PATH, cfg)
    passed = [r["key"] for r in results if r["status"] == "PASSED"]
    return {"batch_size": len(todo), "passed": passed, "passed_count": len(passed),
            "needs_high_cap": [r["key"] for r in results if r["status"] == "NEEDS_HIGH_CAP"],
            "failed": [r["key"] for r in results if r["status"] == "FAILED"],
            "rejected_paid_in_batch": [r["key"] for r in results if r["status"] == "REJECTED_PAID"],
            "skipped_paid_before_any_call": len(skip_paid),
            "skipped_paid_examples": skip_paid[:8],
            "skipped_no_capacity_today": len(skip_capacity),
            "skipped_no_capacity_examples": skip_capacity[:8],
            "results": results}


def main():
    global ROUTER
    ap = argparse.ArgumentParser()
    ap.add_argument("cmd", nargs="?", default="serve")
    ap.add_argument("target", nargs="?")
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=8787)
    a, _unknown = ap.parse_known_args()
    if a.cmd in ("chat", "ask"):
        import argparse as _ap
        p2 = _ap.ArgumentParser(prog="router.py chat")
        p2.add_argument("--model", default="auto")
        p2.add_argument("--prompt", required=True)
        p2.add_argument("--mode", default=None)
        p2.add_argument("--max-tokens", type=int, default=700)
        p2.add_argument("--no-cloudflare", action="store_true")
        p2.add_argument("--json", action="store_true")
        b = p2.parse_args(sys.argv[2:])
        R = Router()
        mode = b.mode or b.model or "auto"
        if mode == "auto":
            mode, forced = R.classify({"messages": [{"role": "user", "content": b.prompt}]})
        else:
            forced = None
        body = {"messages": [{"role": "user", "content": b.prompt}], "max_tokens": b.max_tokens}
        if b.no_cloudflare:
            body["_exclude_providers"] = ["cloudflare"]
        res = R.run(mode, body) if not forced else R.dispatch(mode, body, forced)
        out = {"ok": bool(res.get("ok")), "mode": mode, "provider": res.get("provider"),
               "upstream": res.get("model"), "attempts": res.get("attempts"),
               "fallbacks": res.get("fallbacks"), "latency_ms": res.get("ms"),
               "gate": res.get("gate"), "rag": res.get("rag"), "text": res.get("text") or "",
               "error": res.get("error")}
        print(json.dumps(out, ensure_ascii=False, indent=1) if b.json else out["text"])
        return
    if a.cmd == "discover":
        print(json.dumps(discover(), ensure_ascii=False, indent=1))
        return
    if a.cmd == "admit":
        if a.target and a.target.isdigit():
            print(json.dumps(admit_batch(int(a.target)), ensure_ascii=False, indent=1))
        else:
            print(json.dumps(admit(a.target), ensure_ascii=False, indent=1))
        return
    ROUTER = Router()
    srv = ThreadingHTTPServer((a.host, a.port), Handler)
    print("free_ai_router on http://%s:%d  (corpus verses: %d, providers: %d)" %
          (a.host, a.port, ROUTER.gate.loaded, len(ROUTER.cfg.get("providers") or {})), flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
