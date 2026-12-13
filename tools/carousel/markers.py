# -*- coding: utf-8 -*-
"""نقل حرفي لمنطق `Markers.kt` — نفس الخريطة، نفس أسماء الأنبياء، نفس القاعدة:
أي وسم خارج الخريطة يُترك كما هو ويُسجَّل، والنص لا يُمسّ أبدًا."""
import re

MAP = {
    "صل": "صلى الله عليه وسلم",
    "بسملة": "بسم الله الرحمن الرحيم",
    "نثر": "",
}

PROPHETS = {
    "موسى", "عيسى", "إبراهيم", "نوح", "يوسف", "داود", "داوود", "سليمان", "هارون", "يحيى",
    "زكريا", "يعقوب", "إسحاق", "اسحاق", "إسماعيل", "اسماعيل", "أيوب", "ايوب", "يونس", "لوط",
    "صالح", "هود", "شعيب", "آدم", "ادم", "إلياس", "الياس", "اليسع", "ذو", "الكفل", "إدريس", "ادريس",
}

MARKER = re.compile(r"\{\{([^{}]{0,80})\}\}")
WORD = re.compile(r"[\u0621-\u064A]+")


def resolve(text, log=None, stats=None):
    """نفس `Markers.resolve`. `stats` قاموس اختياري يتجمّع فيه العدّ."""
    if "{{" not in text:
        return text
    if stats is None:
        stats = {}
    out = []
    last = 0
    for m in MARKER.finditer(text):
        out.append(text[last:m.start()])
        key = m.group(1).strip()
        if key == "صل":
            before = text[:m.start()]
            ws = WORD.findall(before)
            lastw = ws[-1] if ws else None
            if lastw is not None and lastw in PROPHETS:
                out.append("عليه السلام")
                stats["as"] = stats.get("as", 0) + 1
                stats.setdefault("as_at", []).append(lastw)
            else:
                out.append(MAP["صل"])
                stats["sall"] = stats.get("sall", 0) + 1
        elif key in MAP:
            out.append(MAP[key])
            stats["map_" + key] = stats.get("map_" + key, 0) + 1
        else:
            if log is not None:
                log.append(key)
            stats["outside"] = stats.get("outside", 0) + 1
            out.append(m.group(0))
        last = m.end()
    out.append(text[last:])
    return "".join(out)


def markers_in(text):
    """كل وسم في نص بعدّاده — بلا تفكيك."""
    out = {}
    for m in MARKER.finditer(text):
        k = m.group(1).strip()
        out[k] = out.get(k, 0) + 1
    return out
