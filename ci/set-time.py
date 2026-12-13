#!/usr/bin/env python3
"""Set the platform time picker to HH:MM through its own controls.

Two routes, tried in order:
  1. the clock face: tap the hour on the dial, then tap the minute angle;
  2. text entry: switch the dialog to text entry and type into its fields.
Each step is read back from the dump, so a value that did not land is retried
and then reported, never assumed.

Usage: ci/set-time.py HH MM
"""
import math
import re
import subprocess
import sys
import time

ARABIC = str.maketrans("٠١٢٣٤٥٦٧٨٩", "0123456789")


def adb(*args):
    return subprocess.run(["adb"] + list(args), capture_output=True, text=True)


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
    adb("pull", "/sdcard/u.xml", "/tmp/u.xml")
    with open("/tmp/u.xml", encoding="utf-8") as fh:
        return fh.read()


def nodes(xml):
    out = []
    for match in re.finditer(r"<node[^>]*>", xml):
        node = match.group(0)

        def field(key):
            hit = re.search(key + r'="([^"]*)"', node)
            return hit.group(1) if hit else ""

        bounds = list(map(int, re.findall(r"\d+", field("bounds"))))
        if len(bounds) != 4:
            continue
        out.append({
            "rid": field("resource-id"),
            "cls": field("class"),
            "text": field("text"),
            "desc": field("content-desc"),
            "b": bounds,
            "cx": (bounds[0] + bounds[2]) // 2,
            "cy": (bounds[1] + bounds[3]) // 2,
        })
    return out


def digits(text):
    return "".join(ch for ch in text.translate(ARABIC) if ch.isdigit())


def value_is(text, want):
    return digits(text) != "" and str(int(digits(text))) == str(int(want))


def tap(node):
    adb("shell", "input", "tap", str(node["cx"]), str(node["cy"]))


def tap_at(x, y):
    adb("shell", "input", "tap", str(int(x)), str(int(y)))


def by_desc(ns, desc):
    for node in ns:
        if node["desc"] == desc:
            return node
    return None


def header_value(ns, which):
    """The hour or minute as the dialog currently shows it."""
    suffixes = ("input_hour", "hours") if which == "hour" else ("input_minute", "minutes")
    for suffix in suffixes:
        for node in ns:
            if node["rid"].endswith(suffix):
                return digits(node["text"])
    return ""


def dial(ns):
    for node in ns:
        if node["rid"].endswith("radial_picker"):
            b = node["b"]
            return ((b[0] + b[2]) / 2.0, (b[1] + b[3]) / 2.0)
    return None


def clock_face(hour, minute):
    ns = nodes(dump())
    centre = dial(ns)
    if not centre:
        return False
    # hour: the dial carries one node per hour, labelled with its number
    hour_node = by_desc(ns, str(int(hour))) or by_desc(ns, "%02d" % int(hour))
    if not hour_node:
        print("dial has no hour node %s" % hour, flush=True)
        return False
    tap(hour_node)
    time.sleep(1.5)
    ns = nodes(dump())
    print("after the hour tap the dialog reads %s" % header_value(ns, "hour"), flush=True)
    if not value_is(header_value(ns, "hour"), hour):
        return False
    # minute: the dial is now in minute mode. The labels sit somewhere on the
    # track, so try the measured radius first and then fractions of the dial box
    # until the header reads the minute we want.
    ns = nodes(dump())
    centre = dial(ns) or centre
    radii = []
    ref = by_desc(ns, "00") or by_desc(ns, "0")
    if ref:
        radii.append(centre[1] - ref["cy"])
    for node in ns:
        if node["rid"].endswith("radial_picker"):
            b = node["b"]
            half = min((b[2] - b[0]) / 2.0, (b[3] - b[1]) / 2.0)
            radii += [half * 0.95, half * 0.8, half * 0.65, half * 0.5]
    theta = math.radians(int(minute) / 60.0 * 360.0)
    tried = set()
    for radius in radii:
        if radius <= 0 or round(radius) in tried:
            continue
        tried.add(round(radius))
        tap_at(centre[0] + radius * math.sin(theta), centre[1] - radius * math.cos(theta))
        time.sleep(1.5)
        shown = header_value(nodes(dump()), "minute")
        print("minute tap at radius %d -> the dialog reads %s" % (radius, shown), flush=True)
        if value_is(shown, minute):
            return True
    return False


def text_entry(hour, minute):
    ns = nodes(dump())
    editable = [n for n in ns if n["cls"].endswith("EditText")]
    if len(editable) < 2:
        toggle = None
        for node in ns:
            if node["rid"].endswith("toggle_mode"):
                toggle = node
        if not toggle:
            print("no mode toggle to reach text entry", flush=True)
            return False
        print("switching the dialog to text entry", flush=True)
        tap(toggle)
        time.sleep(1.5)
        ns = nodes(dump())
    ok = True
    for which, want in (("hour", hour), ("minute", minute)):
        for attempt in range(1, 4):
            ns = nodes(dump())
            node = None
            for suffix in (("input_hour", "hours") if which == "hour" else ("input_minute", "minutes")):
                for cand in ns:
                    if cand["rid"].endswith(suffix):
                        node = cand
                        break
                if node:
                    break
            if not node:
                print("no %s field" % which, flush=True)
                return False
            tap(node)
            time.sleep(1.0)
            adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
            adb("shell", "input", "keyevent", "67")
            adb("shell", "input", "keyevent", "67")
            adb("shell", "input", "text", want)
            time.sleep(1.2)
            shown = header_value(nodes(dump()), which)
            print("%s field shows %r, want %s, attempt %d" % (which, shown, want, attempt), flush=True)
            if value_is(shown, want):
                break
            # tapping does not always move the caret in this dialog; step focus
            # to the next field and try again
            adb("shell", "input", "keyevent", "KEYCODE_TAB")
            time.sleep(0.8)
            adb("shell", "input", "text", want)
            time.sleep(1.2)
            shown = header_value(nodes(dump()), which)
            print("%s field after focus step shows %r, want %s" % (which, shown, want), flush=True)
            if value_is(shown, want):
                break
            ok = False
        else:
            return False
        ok = True
    return ok


def main():
    hour, minute = sys.argv[1], sys.argv[2]
    if clock_face(hour, minute):
        print("TIME_SET %s:%s by the clock face" % (hour, minute))
        return 0
    print("clock face did not take it, trying text entry", flush=True)
    if text_entry(hour, minute):
        print("TIME_SET %s:%s by text entry" % (hour, minute))
        return 0
    ns = nodes(dump())
    print("TIME_NOT_SET hour=%r minute=%r" % (header_value(ns, "hour"), header_value(ns, "minute")))
    return 1


if __name__ == "__main__":
    sys.exit(main())
