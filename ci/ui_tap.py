#!/usr/bin/env python3
"""Print the centre of the first UI node matching a resource-id suffix, content
description fragment, or exact text, from a uiautomator dump."""
import re
import sys
import xml.etree.ElementTree as ET

want = sys.argv[1]
path = sys.argv[2] if len(sys.argv) > 2 else "/tmp/u.xml"
for node in ET.parse(path).iter("node"):
    rid = node.get("resource-id") or ""
    desc = node.get("content-desc") or ""
    text = node.get("text") or ""
    if rid.endswith(want) or want in desc or want == text:
        bounds = re.findall(r"\d+", node.get("bounds") or "")
        if len(bounds) == 4:
            x1, y1, x2, y2 = map(int, bounds)
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
