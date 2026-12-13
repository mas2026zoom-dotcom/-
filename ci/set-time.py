#!/usr/bin/env python3
"""Set the platform time picker to HH:MM through its own fields.

The dialog swaps its field ids when it moves between the clock face and text
entry, so this finds the editable fields in whatever layout is showing, taps
each one, types, and reads the field back to confirm the value landed. Prints
one line per attempt and a final verdict.

Usage: ci/set-time.py HH MM   (both two digits)
"""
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
            "b": bounds,
            "cx": (bounds[0] + bounds[2]) // 2,
            "cy": (bounds[1] + bounds[3]) // 2,
        })
    return out


def digits(text):
    plain = text.translate(ARABIC)
    return "".join(ch for ch in plain if ch.isdigit())


def tap(node):
    adb("shell", "input", "tap", str(node["cx"]), str(node["cy"]))


def find(ns, rid_suffixes, cls_suffix):
    for suffix in rid_suffixes:
        for node in ns:
            if node["rid"].endswith(suffix):
                return node
    for node in ns:
        if node["cls"].endswith(cls_suffix) and node["b"][2] > node["b"][0]:
            return node
    return None


def fill(node, value, label):
    want = str(int(value))
    for attempt in range(1, 5):
        tap(node)
        time.sleep(1.2)
        adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
        adb("shell", "input", "keyevent", "67")
        adb("shell", "input", "keyevent", "67")
        adb("shell", "input", "text", value)
        time.sleep(1.2)
        now = nodes(dump())
        same = [n for n in now if n["rid"] == node["rid"]] if node["rid"] else []
        shown = same[0]["text"] if same else ""
        print("field %s (%s) shows %r, want %s, attempt %d" % (label, node["rid"], shown, value, attempt), flush=True)
        if digits(shown) and str(int(digits(shown))) == want:
            return True
        # the layout may have changed under us; re-find the field
        again = find(now, [node["rid"].split("/")[-1]] if node["rid"] else [], "EditText")
        if again:
            node = again
    return False


def main():
    hour, minute = sys.argv[1], sys.argv[2]
    ns = nodes(dump())
    editable = [n for n in ns if n["cls"].endswith("EditText")]
    if len(editable) < 2:
        toggle = find(ns, ["toggle_mode"], "ImageButton")
        if toggle:
            print("switching the dialog to text entry", flush=True)
            tap(toggle)
            time.sleep(1.5)
            ns = nodes(dump())
    hour_node = find(ns, ["input_hour", "hours"], "EditText")
    minute_node = find(ns, ["input_minute", "minutes"], "EditText")
    if hour_node and not hour_node["cls"].endswith("EditText"):
        # the clock face is showing: its header is not editable until the dialog
        # is switched to text entry
        toggle = find(ns, ["toggle_mode"], "ImageButton")
        if toggle:
            print("switching the dialog to text entry", flush=True)
            tap(toggle)
            time.sleep(1.5)
            ns = nodes(dump())
            hour_node = find(ns, ["input_hour", "hours"], "EditText")
            minute_node = find(ns, ["input_minute", "minutes"], "EditText")
    if not hour_node or not minute_node:
        print("DIALOG_FIELDS_NOT_FOUND")
        for n in ns:
            if n["rid"] or n["cls"].endswith("EditText"):
                print("  node", n["rid"], n["cls"], repr(n["text"]), n["b"])
        return 1
    print("hour field", hour_node["rid"], hour_node["b"], "minute field", minute_node["rid"], minute_node["b"], flush=True)
    ok_h = fill(hour_node, hour, "hour")
    ns = nodes(dump())
    minute_node = find(ns, ["input_minute", "minutes"], "EditText") or minute_node
    ok_m = fill(minute_node, minute, "minute")
    if ok_h and ok_m:
        print("TIME_SET %s:%s" % (hour, minute))
        return 0
    print("TIME_NOT_SET hour=%s minute=%s" % (ok_h, ok_m))
    return 1


if __name__ == "__main__":
    sys.exit(main())
