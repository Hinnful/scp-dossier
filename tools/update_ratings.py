#!/usr/bin/env python3
"""Refreshes model/src/main/assets/en-ratings.json with upvotes from the English wiki.

Run on the computer (downloads about 60 MB), then rebuild the app:
    python3 tools/update_ratings.py [output file]
"""
import json
import pathlib
import sys
import urllib.request

BASE = "https://raw.githubusercontent.com/scp-data/scp-api/main/docs/data/scp/{}/index.json"
OUT = pathlib.Path(__file__).resolve().parent.parent / "model/src/main/assets/en-ratings.json"

ratings = {}
for part in ("items", "tales", "goi"):
    with urllib.request.urlopen(BASE.format(part), timeout=120) as r:
        data = json.load(r)
    pages = data.values() if isinstance(data, dict) else data
    for page in pages:
        if page.get("link") and isinstance(page.get("rating"), int):
            ratings[page["link"]] = page["rating"]
    print(part, len(ratings))

if len(ratings) < 15000:
    sys.exit("Слишком мало страниц, файл не изменён")
out = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else OUT
out.write_text(json.dumps(dict(sorted(ratings.items())), separators=(",", ":")))
print("Записано:", out)
