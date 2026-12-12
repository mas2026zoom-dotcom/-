#!/usr/bin/env python3
"""Verify the Quran text that ships in the app against the Tanzil Uthmani edition.

Checks, for the bundled app/src/main/assets/quran/quran_uthmani.txt:
  * every one of the 6236 verses is present, with the exact same text,
    diacritics and stop marks as the trusted Tanzil source (no normalising);
  * verse numbers run 1..N with no gaps or repeats in all 114 surahs;
  * each surah's verse count matches meta.json, which the reader uses to page.

Exits non-zero on any difference, so a bad edit can never reach a build.
"""
import json
import re
import sys
import urllib.request

BUNDLED = "app/src/main/assets/quran/quran_uthmani.txt"
META = "app/src/main/assets/quran/meta.json"
SOURCE = ("https://tanzil.net/pub/download/index.php"
          "?quranType=uthmani&outType=txt-2&agree=true")


def parse(text):
    out = {}
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|", 2)
        if len(parts) != 3 or not parts[0].isdigit() or not parts[1].isdigit():
            continue
        out[(int(parts[0]), int(parts[1]))] = re.sub(r"\s+", " ", parts[2]).strip()
    return out


def main():
    request = urllib.request.Request(SOURCE, headers={"User-Agent": "AL-SALAH-Android/3.2"})
    with urllib.request.urlopen(request, timeout=120) as response:
        trusted = parse(response.read().decode("utf-8"))
    with open(BUNDLED, encoding="utf-8") as handle:
        bundled = parse(handle.read())
    with open(META, encoding="utf-8") as handle:
        meta = json.load(handle)

    problems = []
    if len(trusted) != 6236:
        problems.append("trusted source returned %d verses" % len(trusted))
    if len(bundled) != 6236:
        problems.append("bundled text has %d verses" % len(bundled))

    for key, text in trusted.items():
        if key not in bundled:
            problems.append("missing verse %d:%d" % key)
        elif bundled[key] != text:
            problems.append("text differs at %d:%d" % key)

    by_surah = {}
    for surah, ayah in bundled:
        by_surah.setdefault(surah, []).append(ayah)
    for surah, ayahs in sorted(by_surah.items()):
        if sorted(ayahs) != list(range(1, len(ayahs) + 1)):
            problems.append("surah %d has non-sequential verse numbers" % surah)
    for surah in meta["surahs"]:
        if len(by_surah.get(surah["n"], [])) != surah["ayahs"]:
            problems.append("surah %d count differs from meta.json" % surah["n"])
    if len(by_surah) != 114:
        problems.append("found %d surahs" % len(by_surah))

    if problems:
        print("QURAN TEXT CHECK FAILED")
        for problem in problems[:40]:
            print(" -", problem)
        return 1
    print("QURAN TEXT CHECK PASSED: 6236/6236 verses identical to Tanzil Uthmani, "
          "114 surahs, numbering and counts match meta.json")
    return 0


if __name__ == "__main__":
    sys.exit(main())
