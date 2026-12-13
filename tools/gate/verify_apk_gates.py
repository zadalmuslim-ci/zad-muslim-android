#!/usr/bin/env python3
# © زاد المسلم · 2026
"""Registry of the gates that measure a shipped APK from its own bytes.

The code lives in tools/verify_apk.sh (G630-G638) and tools/gate_apk_raw.py (G639);
this module is the registration the id register reads, so a number cannot be taken twice.

Why these gates exist (2026-12-13): every failure that day came from a number produced by the
process instead of the file — a book measured 20/20 on a build that was never shipped, a gate
that passed because it ran zero tests, a commit that became "unknown" from an env var. Each gate
below reads the shipped bytes and fails on a difference.
"""

GATES = [
    ("G630", "APK identity: bytes and sha256 measured from the file, compared with the written values", "apk.bytes, apk.sha256"),
    ("G631", "APK signature v2/v3 verified from the bytes: signature over signed data plus the APK content digest", "sig.verified"),
    ("G632", "No camera and no microphone permission in the shipped manifest", "perms.camera, perms.microphone"),
    ("G633", "Every volume a book declares resolves to a shipped entry through the path rule the app itself uses", "books.state_missing, books.state_missing_volume, books.state_unreachable, books.state_read_error, books.state_bad_parse"),
    ("G634", "Sections parsed from each volume equal the count the book's own _idx table declares", "books.state_section_mismatch"),
    ("G635", "No oi_lz content file that no book row claims", "books.orphan_content_files"),
    ("G636", "MISSING_BOOKS.txt agrees with what the APK actually carries", "books.missing_list_stale, books.missing_list_undeclared"),
    ("G637", "versionCode above the floor and above the previous APK, both read from their manifests", "version.code_floor, version.code_increase"),
    ("G638", "sha256 of the shipped keys.bin is one of the 64-hex constants inside the same APK's dex", "keys.pin_in_dex"),
    ("G639", "raw resources counted from resources.arsc and every one resolves to a file inside the APK", "tools/gate_apk_raw.py"),
]

if __name__ == "__main__":
    for g in GATES:
        print("%s  %s" % (g[0], g[1]))
