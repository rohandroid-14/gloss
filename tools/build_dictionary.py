"""Builds the offline dictionary (SQLite) that ships inside Gloss.

Source: English Wiktionary, extracted by kaikki.org. Text licence: CC BY-SA 4.0.

    python tools/build_dictionary.py --words tools/sample_words.txt --out app/src/main/assets/dictionary.db

Schema: entry(id, word, key, pos, data), where data is zlib-compressed JSON:
    i: IPA strings, e: etymology, s: senses [{g: gloss, t: tags, x: examples}], y: synonyms
`key` must match dictionaryKey() in the app.
"""
import argparse
import json
import os
import re
import sqlite3
import urllib.error
import urllib.parse
import urllib.request
import zlib
from concurrent.futures import ThreadPoolExecutor

SKIP_POS = {"name", "symbol", "character", "punct"}
# Cross-references that the extractor files under examples.
NOT_EXAMPLE = re.compile(r"^(near-|coordinate |alternative |related )?(synonym|antonym|term|hypernym|hyponym|form)s?\b[^:]{0,20}:", re.I)


def key(word):
    return re.sub(r"\s+", " ", word.replace("\u2019", "'")).strip().lower()


def compact(e):
    """Returns (word, key, pos, data) or None when the entry has nothing worth showing."""
    if e.get("pos") in SKIP_POS:
        return None
    senses = []
    for s in e.get("senses", []):
        if not s.get("glosses") or s.get("form_of") or s.get("alt_of"):
            continue
        # Prefer short usage examples over long literary quotations.
        ex = sorted((x for x in s.get("examples", []) if x.get("text") and not NOT_EXAMPLE.match(x["text"])),
                    key=lambda x: (x.get("type") == "quotation", len(x["text"])))
        senses.append({"g": s["glosses"][-1], "t": s.get("tags", [])[:4],
                       "x": [x["text"] for x in ex if len(x["text"]) <= 220][:2]})
    if not senses:
        return None
    ipa = list(dict.fromkeys(x["ipa"] for x in e.get("sounds", []) if x.get("ipa", "").startswith("/")))
    data = {"i": ipa[:2], "e": (e.get("etymology_text") or "").strip()[:900], "s": senses[:8],
            "y": [x["word"] for x in e.get("synonyms", []) if x.get("word")][:8]}
    raw = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode()
    return e["word"], key(e["word"]), e.get("pos", ""), zlib.compress(raw, 9)


def fetch_word(word):
    q = urllib.parse.quote
    url = f"https://kaikki.org/dictionary/English/meaning/{q(word[:1])}/{q(word[:2])}/{q(word)}.jsonl"
    req = urllib.request.Request(url, headers={"User-Agent": "gloss-dictionary-builder"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return [json.loads(line) for line in r.read().decode("utf-8").splitlines() if line.strip()]
    except urllib.error.HTTPError as err:
        if err.code != 404:
            raise
        print(f"not found: {word}")
        return []


def write_db(rows, out):
    tmp = out + ".tmp"
    if os.path.exists(tmp):
        os.remove(tmp)
    db = sqlite3.connect(tmp)
    db.execute("CREATE TABLE entry(id INTEGER PRIMARY KEY, word TEXT NOT NULL, key TEXT NOT NULL,"
               " pos TEXT NOT NULL, data BLOB NOT NULL)")
    db.executemany("INSERT INTO entry(word, key, pos, data) VALUES(?,?,?,?)", rows)
    db.execute("CREATE INDEX entry_key ON entry(key)")
    db.commit()
    db.execute("VACUUM")
    n = db.execute("SELECT count(*), count(DISTINCT key) FROM entry").fetchone()
    db.close()
    os.replace(tmp, out)
    print(f"{n[0]} entries, {n[1]} words, {os.path.getsize(out) / 1024:.0f} KB -> {out}")


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--words", required=True, help="text file, one word per line")
    p.add_argument("--out", required=True)
    a = p.parse_args()
    with open(a.words, encoding="utf-8") as f:
        words = [w.strip() for w in f if w.strip()]
    with ThreadPoolExecutor(6) as pool:
        entries = [e for es in pool.map(fetch_word, words) for e in es]
    write_db([r for r in map(compact, entries) if r], a.out)
