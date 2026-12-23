"""Builds the offline dictionary (SQLite) that ships inside Gloss.

Source: English Wiktionary, extracted by kaikki.org. Text licence: CC BY-SA 4.0. Needs only Python 3.11+.

Sample, committed to git, so that a fresh clone builds and its tests pass:
    python tools/build_dictionary.py --words tools/sample_words.txt --out app/dictionary/sample/dictionary.db

Full dictionary, about 90 MB, too large for git (about 15 minutes and 2 GB of memory, a 530 MB download that is not stored):
    python tools/build_dictionary.py --full --work <temporary folder> --out app/dictionary/full/dictionary.db

app/dictionary/full/ is ignored by git. When dictionary.db is in it, Gradle packs that file instead of the
sample; nothing else has to change. The trimmed download stays in <temporary folder>/entries.jsonl.gz, so
running the command again only repeats the second step. Delete it to fetch the latest Wiktionary.

Tables. Ids run from the commonest word to the rarest, so ordering by id is ordering by commonness.
    entry(id, word, data)       One headword. data: raw deflate with the preset dictionary meta.zdict, of JSON
                                [{p: part of speech, i: IPA, e: etymology, s: [{g: gloss, t: tags, x: examples,
                                y: synonyms}], y: synonyms that Wiktionary does not tie to one meaning}],
                                usual meanings first. Empty fields are left out.
    term(key, kind, id, word)   Everything that can be looked up. key must match dictionaryKey() in the app.
                                kind 0: the headword itself; 1: its standard spelling in some countries (colour);
                                2: an inflected form or other spelling; 3: a headword which is better known as a
                                form of another word (obfuscated).
                                word: the spelling to show when it is not the headword's (colour for color).
    sound(code, id)             Headwords by sound. meta.sound_rules turns a word into its code.
    spelling(id, data)          All headwords in id order, one per line as plain_letters(), deflated, in chunks.
                                Lines "text<TAB>id" at the end hold other spellings.
    quiz(pos, id)               Ordinary words whose first meaning suits a wrong quiz answer.
    meta(name, value)           dump_date, zdict, sound_rules, entries.
PRAGMA user_version is a fingerprint of the content: the app copies the file again when it changes.
"""
import argparse
import collections
import gzip
import hashlib
import json
import math
import os
import random
import re
import sqlite3
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
import zlib
from concurrent.futures import ThreadPoolExecutor

SITE = "https://kaikki.org/dictionary/English/"
DUMP = SITE + "kaikki.org-dictionary-English.jsonl.gz"
AGENT = {"User-Agent": "gloss-dictionary-builder"}

# ---- Step 1: download, keeping only the fields that may be needed ----


def dump_date():
    with urllib.request.urlopen(urllib.request.Request(SITE + "index.html", headers=AGENT), timeout=60) as r:
        text = re.sub(r"<[^>]*>", "", r.read().decode("utf-8"))
    return re.search(r"enwiktionary dump dated (\d{4}-\d\d-\d\d)", text)[1]


def dump_lines():
    """Lines of the compressed dump, over one connection. A lost connection resumes where it stopped."""
    done, tail, etag, failures = 0, b"", None, 0
    unzip = zlib.decompressobj(31)
    shown = 0
    while True:
        try:
            headers = dict(AGENT)
            if done:
                headers |= {"Range": f"bytes={done}-", "If-Range": etag}
            with urllib.request.urlopen(urllib.request.Request(DUMP, headers=headers), timeout=60) as r:
                if done and r.status != 206:
                    raise SystemExit("The dump changed during the download. Start again.")
                etag, total = r.headers["ETag"], done + int(r.headers["Content-Length"])
                while done < total:
                    block = r.read(min(1 << 18, total - done))
                    if not block:
                        raise OSError("connection closed early")
                    done, failures = done + len(block), 0
                    if done - shown > 5e7:
                        shown = done
                        print(f"  {done / 1e6:.0f} of {total / 1e6:.0f} MB", flush=True)
                    *lines, tail = (tail + unzip.decompress(block)).split(b"\n")
                    yield from lines
            if not unzip.eof:
                raise SystemExit("The dump is incomplete.")
            yield tail
            return
        except OSError as err:
            failures += 1
            if failures > 8:
                raise
            print("  retrying:", err, flush=True)
            time.sleep(min(60, 2 ** failures))


def trim(e):
    """The fields used in step 2, or None for proper names."""
    def words(items, limit):
        return [x["word"] for x in items or [] if x.get("word")][:limit]

    def languages(x):
        return len({t.get("lang_code") for t in x.get("translations", [])})

    if e["pos"] == "name":
        return None
    out = {
        "w": e["word"], "p": e["pos"], "e": e.get("etymology_text", ""),
        "f": [[f["form"], f.get("tags", [])] for f in e.get("forms", []) if f.get("form")],
        "i": [[s["ipa"], s.get("tags", [])] for s in e.get("sounds", []) if s.get("ipa")][:8],
        "y": words(e.get("synonyms"), 20), "tr": languages(e),
        "d": len(e.get("derived", [])) + len(e.get("related", [])), "s": [],
    }
    for s in e.get("senses", []):
        o = {"g": s.get("glosses", []), "t": s.get("tags", [])}
        for source, target in (("form_of", "fo"), ("alt_of", "ao"), ("synonyms", "y")):
            if s.get(source):
                o[target] = words(s[source], 10)
        if s.get("topics"):
            o["o"] = s["topics"][:6]
        if n := languages(s):
            o["tr"] = n
        # Usage examples before quotations.
        x = sorted(([x["text"], int(x.get("type") == "quotation")] for x in s.get("examples", [])
                    if x.get("text") and len(x["text"]) <= 300), key=lambda x: x[1])[:10]
        if x:
            o["x"] = x
        if s.get("examples"):
            o["nx"] = len(s["examples"])
        out["s"].append(o)
    return out


def fetch_all(work):
    """Path of the trimmed dump, downloading it when it is not there yet."""
    path = os.path.join(work, "entries.jsonl.gz")
    if not os.path.exists(path):
        os.makedirs(work, exist_ok=True)
        date = dump_date()
        with gzip.open(path + ".part", "wt", encoding="utf-8", compresslevel=5) as f:
            f.write(json.dumps({"dump_date": date}) + "\n")
            for line in dump_lines():
                if line.strip() and (e := trim(json.loads(line))):
                    f.write(json.dumps(e, ensure_ascii=False, separators=(",", ":")) + "\n")
        os.replace(path + ".part", path)
    return path


def fetch_word(word):
    q = urllib.parse.quote
    url = f"{SITE}meaning/{q(word[:1])}/{q(word[:2])}/{q(word)}.jsonl"
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=30) as r:
            return [t for line in r.read().decode("utf-8").splitlines() if line.strip() and (t := trim(json.loads(line)))]
    except urllib.error.HTTPError as err:
        if err.code != 404:
            raise
        print(f"not found: {word}")
        return []


# ---- Step 2: choose, shorten and order ----

SKIP_POS = {"name", "symbol", "character", "punct"}
# Senses that only stand for another word are still worth reading when they are abbreviations.
ABBREVIATION = {"abbreviation", "initialism", "acronym", "clipping", "ellipsis", "contraction"}
# The labels worth showing, most important first.
LABELS = ("slur offensive derogatory vulgar obsolete archaic dated historical rare uncommon nonstandard proscribed misspelling "
          "slang informal colloquial childish humorous euphemistic endearing formal literary poetic idiomatic "
          "figuratively broadly dialectal regional UK British US American Ireland Scotland Australia New-Zealand Canada India "
          "South-Africa Internet neologism plural-only in-plural transitive intransitive ambitransitive reflexive "
          "auxiliary modal attributive collective abbreviation initialism acronym").split()
LABEL_ORDER = {t: i for i, t in enumerate(LABELS)}
OLD = {"obsolete", "archaic"}
CRUDE = {"slur", "offensive", "vulgar", "derogatory"}
LATER = OLD | {"slur", "offensive", "vulgar", "rare", "nonstandard", "misspelling", "dialectal", "Internet", "proscribed"}
UNFIT_FOR_QUIZ = LATER | CRUDE | {"dated", "historical", "uncommon", "slang", "abbreviation", "initialism", "acronym", "regional"}
REGIONS = {"UK", "US", "British", "American", "Commonwealth", "Canada", "Australia", "New-Zealand", "Ireland", "India", "South-Africa"}
NOT_STANDARD = {"obsolete", "archaic", "dated", "misspelling", "nonstandard", "pronunciation-spelling", "rare", "uncommon", "dialectal",
                "deliberate", "slang", "Internet", "eye-dialect", "proscribed", "abbreviation", "informal", "colloquial", "humorous"}
NOT_FORMS = {"table-tags", "inflection-template", "canonical", "class", "uppercase", "lowercase", "letter", "romanization", "auxiliary"}
# Cross-references that the extractor files under examples.
NOT_EXAMPLE = re.compile(
    r"^((near[- ]?|coordinate |alternative |related |rough |approximate )?(synonym|antonym|hypernym|hyponym|holonym|meronym|troponym|"
    r"term|form|spelling|cohyponym)s?\b[^:]{0,20}:|(for|see|compare|usage note|note|pitch contour|examples?|citations?)\b.{0,40}"
    r"(quotation|citation|thesaurus|:|also)|https?:|\W*$)", re.I)
# Cross-references that the extractor did not mark as such, for example "British standard spelling of colored."
SPELLING_OF = re.compile(r"^((?:[\w/-]+,? ){0,7}(?:mis)?spelling|variant form) of ([^.;,:(\u201c\u201d]+)", re.I)
REGIONAL = re.compile(r"\b(standard|commonwealth|british|uk|us|american|canad\w+|australian|oxford|irish)\b", re.I)
SYNONYM_OF = re.compile(r"^Synonym of ([^.;,:(]+)\.?$")
CRUDE_WORDS = re.compile(r"\b(\w*fuck\w*|cunts?|\w*nigg\w+|fag(got)?s?|\w*shit\w*|kikes?|spics?|chinks?|whores?|sluts?|retard(ed|s)?|cocks?|pussy|"
                         r"pussies|dicks?|tits?|cum|blowjobs?|trann(y|ies)|rap(ed?|ist|ing))\b", re.I)
TRANSPARENT = re.compile(r"^((not|without|in an?|one who|someone who|that which|the (state|quality|condition|property|process|act) of|"
                         r"of,? (or )?(relating|pertaining)|relating|pertaining|able|capable|between|within)\b.{0,45})$", re.I)
SPECIALIST = {"natural-sciences", "physical-sciences", "chemistry", "medicine", "mathematics", "computing", "organic-chemistry", "biochemistry",
              "microbiology", "mineralogy", "pathology", "pharmacology", "genetics", "surgery", "programming"}
DATE_LINE = re.compile(r"^(\[?(a|c|ca|circa|between|ante)?\.?\s?\d{4}\b)", re.I)


# How a form relates to its word, strongest first. Regional and other current spellings are shown as the reader met them (colour,
# judgement); inflected forms and old or nonstandard spellings lead to the usual spelling.
REGIONAL_SPELLING, INFLECTED, OLD_SPELLING, OTHER_SPELLING = range(4)


def spelling_kind(tags):
    return OLD_SPELLING if tags & NOT_STANDARD else REGIONAL_SPELLING if tags & REGIONS else OTHER_SPELLING


def key(word):
    return re.sub(r"\s+", " ", word.replace("\u2019", "'")).strip().lower()


def fold(text):
    """Without accents."""
    text = text.replace("æ", "ae").replace("œ", "oe").replace("ø", "o").replace("ß", "ss")
    return "".join(c for c in unicodedata.normalize("NFD", text) if not unicodedata.combining(c))


def plain_letters(text):
    """What closest() compares. Must match plainLetters() in the app."""
    return re.sub(r"[\s'.-]", "", fold(text))


def shorten(text, limit):
    if len(text) <= limit:
        return text
    cut = text[:limit]
    end = max(cut.rfind(". "), cut.rfind(".\u201d ") + 1)
    if end > limit * 0.4:
        return cut[:end + 1]
    return cut[:max(cut.rfind(" "), limit // 2)].rstrip(" ,;:(") + "\u2026"


def etymology(text, word, limit):
    text = re.sub(r"\bPIE word\n[^\n]*\n?", "", text)
    before, tree, after = text.partition("Etymology tree\n")
    if tree:
        # The tree is one ancestor per line and ends with the word itself.
        lines = after.split("\n")
        last = max((i for i, l in enumerate(lines) if l.startswith("English " + word)), default=len(lines))
        text = before + "\n".join(lines[last + 1:])
    text = re.split(r"\n\W*cognates\b", "\n" + text, maxsplit=1, flags=re.I)[0]
    text = re.sub(r"\s+", " ", text).strip()
    text = re.sub(r"(?:(?<=[.;)\u201d])\s|^)(?:\w+ )?cognates? (?:with|to|include)\b(?:[^.]|\.(?! [A-Z]|$))*\.", "", text, flags=re.I).strip()
    return shorten(text, limit)


def example(text, quotation):
    """The text to show, or None."""
    if DATE_LINE.match(text):  # Year, author and title, then the quotation on the next lines.
        text = text.partition("\n")[2]
    text = re.sub(r"\s*\n\s*", " / " if quotation else " ", text.strip())
    text = re.sub(r"\s+", " ", text)
    if len(text) < 3 or len(text) > 220 or NOT_EXAMPLE.match(text) or re.search("ſ|→|Thesaurus:|^;", text):
        return None
    return text


def pick_ipa(sounds):
    """One British and one American pronunciation where they are labelled, otherwise the first two."""
    good = [(i, set(t)) for i, t in sounds if re.fullmatch(r"/[^/]+/", i)]
    uk = [i for i, t in good if t & {"Received-Pronunciation", "UK", "British", "Standard-Southern-British"}]
    us = [i for i, t in good if t & {"General-American", "US", "Canada"}]
    return list(dict.fromkeys(uk[:1] + us[:1] if uk and us else [i for i, _ in good]))[:2]


def similar(synonyms, word):
    return [y for y in dict.fromkeys(synonyms) if y != word and len(y) < 40 and not re.search("[,:]", y)][:6]


def compact(e):
    """Returns (data for the app, facts for ranking, links to other words)."""
    if e["p"] in SKIP_POS:
        return None
    links, senses, glosses = [], [], {s["g"][-1] for s in e["s"] if s["g"]}
    for order, s in enumerate(e["s"]):
        tags = set(s["t"])
        if "fo" in s or ("ao" in s and not tags & ABBREVIATION):
            for target in s.get("fo") or s["ao"]:
                links.append((e["w"], target, INFLECTED if "fo" in s else spelling_kind(tags), order == 0))
            continue
        gloss = re.sub(r"\s+", " ", s["g"][-1]).strip() if s["g"] else ""
        if not re.search(r"\w", gloss) or "no-gloss" in tags:
            continue
        if m := SPELLING_OF.match(gloss):
            standard = REGIONAL.search(m[1]) and not re.search("dated|obsolete|archaic", m[1], re.I)
            links.append((e["w"], m[2].strip(), REGIONAL_SPELLING if standard else OLD_SPELLING, order == 0))
            continue
        # A group heading such as "Any of various fishes:" is needed to understand the meaning under it.
        if len(s["g"]) > 1 and s["g"][-2].endswith(":") and len(s["g"][-2]) <= 90 and s["g"][-2] not in glosses:
            gloss = s["g"][-2] + " " + gloss
        crude = tags & CRUDE or CRUDE_WORDS.search(e["w"])
        found = [(x, q) for text, q in s.get("x", []) if (x := example(text, q)) and (crude or not CRUDE_WORDS.search(x))]
        # Whole sentences first, then collocations such as "a laconic reply".
        found.sort(key=lambda x: (x[1], len(x[0]) < 25, len(x[0]) > 140))
        labels = sorted((t for t in tags if t in LABEL_ORDER), key=LABEL_ORDER.get)[:4]
        senses.append({"g": shorten(gloss, 420), "t": [t.replace("-", " ") for t in labels],
                       "x": list(dict.fromkeys(x for x, _ in found))[:2], "y": similar(s.get("y", []), e["w"]), "_tags": tags, "_nx": s.get("nx", 0),
                       "_special": bool(SPECIALIST & set(s.get("o", [])))})
    for form, tags in e["f"]:
        tags = set(tags)
        # The app finds "hot dogs" by itself.
        if " " in form and form in (e["w"] + "s", e["w"] + "es"):
            continue
        if tags & NOT_FORMS or form == e["w"] or len(form) < 2 or form.startswith(("more ", "most ")) or not re.search(r"\w", form):
            continue
        links.append((form, e["w"], spelling_kind(tags) if "alternative" in tags else INFLECTED, False))
    if not senses:
        return None, None, links
    senses.sort(key=lambda s: bool(s["_tags"] & LATER))
    usual = sum(not s["_tags"] & LATER for s in senses)
    tied = {y for s in e["s"] for y in s.get("y", [])}
    facts = {"word": e["w"], "pos": e["p"], "tr": e["tr"] + max((s.get("tr", 0) for s in e["s"]), default=0), "d": e["d"],
             "nx": sum(s["_nx"] for s in senses), "n": len(senses), "usual": usual, "tags": senses[0]["_tags"],
             "special": all(s["_special"] for s in senses)}
    data = {"p": e["p"], "i": pick_ipa(e["i"]), "e": etymology(e["e"], e["w"], 480), "s": senses[:10],
            "y": similar([y for y in e["y"] if y not in tied], e["w"])}
    data = {k: v for k, v in data.items() if v}
    data["s"] = [{k: v for k, v in s.items() if v and k[0] != "_"} for s in data["s"]]
    return data, facts, links


def score(entries):
    """How likely a reader is to need the word. Wiktionary has no word counts, so this uses how many languages
    translate it, how many words come from it, and how much its editors recorded about it."""
    facts = [f for _, f in entries]
    word = facts[0]["word"]
    value = (2.0 * math.log2(1 + max(f["tr"] for f in facts)) + 0.8 * math.log2(1 + sum(f["d"] for f in facts))
             + 1.0 * math.log2(1 + sum(f["nx"] for f in facts)) + 0.7 * math.log2(1 + sum(f["usual"] for f in facts))
             + 1.5 * any("i" in d for d, _ in entries) + 0.7 * any("e" in d for d, _ in entries))
    if not any(f["usual"] for f in facts):
        value -= 1.5
    if " " in word:
        value -= 1.0
    if word != word.lower():
        value -= 1.5
    if len(word) > 3 and re.search(r"\d", word):
        value -= 3
    if all(f["special"] for f in facts):
        value -= 1.0
    if all(f["tags"] & ABBREVIATION for f in facts):
        value -= 2.5
    return value


def worth(entries, value):
    """Which words to keep when not all fit. Old and rare words that someone wrote down are what readers look up.
    Words that explain themselves (nonflaky: not flaky) are not."""
    if not any(f["usual"] for _, f in entries):
        value += 3 if any(f["nx"] for _, f in entries) else 1.5
    if len(entries) == 1 and TRANSPARENT.match(entries[0][0]["s"][0]["g"]) and len(entries[0][0]["s"]) == 1:
        value -= 1.5
    return value


def group(source):
    """All entries of a word become one headword: {key: [(data, facts)]}, usual words first; and the links."""
    words, links = collections.defaultdict(list), []
    for e in source:
        if not (c := compact(e)):
            continue
        links += c[2]
        if c[0]:
            words[key(e["w"])].append(c[:2])
    for entries in words.values():
        # Stable, so Wiktionary's order decides between similar entries.
        entries.sort(key=lambda x: (x[1]["usual"] == 0, x[1]["word"] != x[1]["word"].lower(), -(int(math.log2(1 + x[1]["tr"])) // 2)))
    return words, links


def explain_synonyms(words):
    """"Synonym of X." alone explains nothing, so X's meaning is added when X has only one."""
    meaning = {k: v[0][0]["s"][0]["g"] for k, v in words.items() if len(v) == 1 and len(v[0][0]["s"]) == 1}
    for entries in words.values():
        for data, _ in entries:
            for s in data["s"]:
                if (m := SYNONYM_OF.match(s["g"])) and (g := meaning.get(key(m[1]))) and not SYNONYM_OF.match(g):
                    s["g"] = shorten(f"Synonym of {m[1]}: {g[0].lower() + g[1:] if g[1:2].islower() else g}", 300)


def resolve(links, words, scores):
    """Follows links to headwords. Returns {key: {headword key: (kind, spelling to show or None)}} and the keys of
    headwords which are better known as a form of another word."""
    direct = collections.defaultdict(dict)
    first_sense, spelling = set(), {}
    for form, target, relation, is_first in links:
        k, t = key(form), key(target)
        if k != t and k and t:
            direct[k][t] = min(direct[k].get(t, OTHER_SPELLING), relation)
            if is_first:
                first_sense.add((k, t))
            if relation in (REGIONAL_SPELLING, OTHER_SPELLING) and (k not in spelling or form == form.lower()):
                spelling[k] = form

    out, weak = {}, set()
    for k, targets in direct.items():
        found = {}
        for target, relation in targets.items():
            steps, seen = [relation], {k}
            show = spelling.get(k) if relation in (REGIONAL_SPELLING, OTHER_SPELLING) else None
            # "colours" is the plural of "colour", which is a spelling of "color".
            while target not in words and target not in seen and direct.get(target):
                seen.add(target)
                following = max(direct[target], key=lambda t: scores.get(t, -99))
                steps.append(direct[target][following])
                if steps[-1] in (REGIONAL_SPELLING, OTHER_SPELLING):
                    show = show or spelling.get(target)
                target = following
            if target in words and target != k:
                # "deja vu" and "snow flake" are better shown as the dictionary writes them.
                if show and relation != REGIONAL_SPELLING and plain_letters(key(show)) == plain_letters(target):
                    show = None
                found.setdefault(target, (max(steps), len(steps), show))
        if not found:
            continue
        best = max(scores[t] for t in found)
        if k in words:
            # "obfuscated" has a small entry of its own, but the reader wants "obfuscate".
            own = max(f["tr"] for _, f in words[k])
            capital = all(f["word"] != f["word"].lower() for _, f in words[k])
            if any((k, t) in first_sense for t in found) and best > scores[k] + 1.5 and (own < 3 or capital):
                weak.add(k)
            else:
                # "a" is also a careless spelling of "to", which only gets in the way.
                found = {t: f for t, f in found.items() if f[0] in (REGIONAL_SPELLING, INFLECTED)}
                best = max(best, scores[k])
        # "ran" is a form of "run", and of "rin", which nobody means.
        out[k] = {t: (1 if relation == REGIONAL_SPELLING and steps == 1 else 2, show)
                  for t, (relation, steps, show) in found.items() if scores[t] > best - 6}
    return out, weak


# Applied in order to the folded word without spaces. Python and Java read these patterns the same way.
SOUND_RULES = [
    [r"[^a-z]", ""], [r"^(kn|gn|pn|mn)", "n"], [r"^ps", "s"], [r"^pt", "t"], [r"^wr", "r"], [r"^x", "s"], [r"^wh", "w"],
    [r"rh", "r"], [r"mb$", "m"], [r"mn$", "m"], [r"tch", "X"], [r"sch", "sk"], [r"ch(?=[rlt]|or|ol|ao|em|ym|ar)", "k"],
    [r"[cs]h", "X"], [r"[tsc]i(?=[aou])", "X"], [r"(?<=[aeiou])gh(?=t|$|[^aeiou])", ""], [r"gh", "g"], [r"ph", "f"], [r"dg(?=[eiy])", "j"],
    [r"sc(?=[eiy])", "s"], [r"c(?=[eiy])", "s"], [r"g(?=[eiy])", "j"], [r"[cq]", "k"], [r"x", "ks"], [r"z", "s"], [r"v", "f"],
    [r"th", "t"], [r"(?<=.)[hwy]", ""], [r"^[aeiouy]+", "a"], [r"(?<=.)[aeiou]", ""], [r"(.)\1+", "$1"],
]


def sound(text):
    text = fold(key(text))
    for pattern, new in SOUND_RULES:
        text = re.sub(pattern, new.replace("$", "\\"), text)
    return text[:12]


def fits_quiz(entry, facts, rank):
    gloss = entry["s"][0]["g"]
    word = facts["word"]
    return (re.fullmatch(r"[a-z]{3,14}", word) and facts["tr"] >= 8 and rank <= 20000 and not facts["special"]
            and not facts["tags"] & UNFIT_FOR_QUIZ
            and not any(set(s.get("t", [])) & CRUDE for s in entry["s"]) and 15 <= len(gloss) <= 130
            and not re.search(r"\b(sex|sexual|sexually|genital|penis|vagina|breasts?|prostitute|racial|ethnic|excrement|feces|rape|suicide)\b", gloss, re.I)
            and word[:max(4, len(word) - 3)] not in gloss.lower() and not gloss.endswith(":"))


def pack(entries):
    return json.dumps([d for d, _ in entries], ensure_ascii=False, separators=(",", ":")).encode()


def preset_dictionary(samples, segment=64, piece=8):
    """32 KB of text that is common in entries. Short entries compress far better when they can refer to it.
    Takes, from each stretch of the samples, the segment whose pieces occur in most entries and are not covered yet."""
    count = collections.Counter()
    for raw in samples:
        count.update({raw[i:i + piece] for i in range(len(raw) - piece + 1)})
    text, rounds = b"".join(samples), 32768 // segment
    stretch, width, chosen = max(segment, len(text) // rounds), segment - piece + 1, []
    for start in range(0, len(text) - segment, stretch):
        part = text[start:start + stretch]
        best, best_at, now, inside = -1, 0, 0, collections.Counter()
        for i in range(len(part) - piece + 1):
            new = part[i:i + piece]
            inside[new] += 1
            if inside[new] == 1:
                now += count[new]
            if i >= width:
                old = part[i - width:i - width + piece]
                inside[old] -= 1
                if not inside[old]:
                    now -= count[old]
            if i >= width - 1 and now > best:
                best, best_at = now, i - width + 1
        found = part[best_at:best_at + segment]
        chosen.append((best, found))
        for i in range(len(found) - piece + 1):
            count[found[i:i + piece]] = 0
    # The end of the dictionary is the cheapest to refer to, so the best segments go last.
    return b"".join(s for _, s in sorted(chosen))[-32768:]


def deflate(raw, zdict=None):
    c = zlib.compressobj(9, zlib.DEFLATED, -15, 9, zdict=zdict) if zdict else zlib.compressobj(9, zlib.DEFLATED, -15, 9)
    return c.compress(raw) + c.flush()


def build(source, date, out, limit_mb=None):
    words, links = group(source)
    explain_synonyms(words)
    scores = {k: score(v) for k, v in words.items()}
    # Ties are broken without favouring any part of the alphabet.
    ranked = sorted(words, key=lambda k: (-round(scores[k], 6), hashlib.md5(k.encode()).digest()))
    raw = {k: pack(words[k]) for k in ranked}
    zdict = preset_dictionary(random.Random(1).sample([raw[k] for k in ranked[:300000]], min(20000, len(ranked))))
    data, size = {}, 0
    for k in sorted(ranked, key=lambda k: -worth(words[k], scores[k])):
        data[k] = deflate(raw[k], zdict)
        # Measured: words, forms, sounds and page overhead take about 100 bytes per headword.
        size += len(data[k]) + 3 * len(k.encode()) + 72
        if limit_mb and size > limit_mb * 1e6:
            break
    kept = [k for k in ranked if k in data]
    print(f"{len(kept)} of {len(words)} headwords kept")
    forms, weak = resolve(links, {k: words[k] for k in kept}, scores)

    ids = {k: i for i, k in enumerate(kept, 1)}
    word = {k: words[k][0][1]["word"] for k in kept}
    terms = [(k, 3 if k in weak else 0, ids[k], None) for k in kept]
    for k, targets in forms.items():
        for target in sorted(targets, key=ids.get)[:3]:
            kind, show = targets[target]
            terms.append((k, kind, ids[target], show if show and show != word[target] else None))
    known = {k for k, *_ in terms}
    for k, _, i, show in list(terms):  # "deja vu" finds "déjà vu".
        plain = fold(k)
        if plain not in known:
            known.add(plain)
            terms.append((plain, 2, i, show))

    lines = [plain_letters(k) for k in kept] + [f"{plain_letters(k)}\t{i}" for k, kind, i, show in terms if kind == 1]
    chunks = ["\n".join(lines[i:i + 20000]) + "\n" for i in range(0, len(lines), 20000)]
    quiz = set()
    for k in kept:
        by_pos = {}
        for d, f in words[k]:
            by_pos.setdefault(d["p"], (d, f))
        quiz |= {(pos, ids[k]) for pos, (d, f) in by_pos.items() if fits_quiz(d, f, ids[k])}

    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    tmp = out + ".tmp"
    if os.path.exists(tmp):
        os.remove(tmp)
    db = sqlite3.connect(tmp)
    db.execute("PRAGMA page_size=4096")
    db.executescript("""
        CREATE TABLE entry(id INTEGER PRIMARY KEY, word TEXT NOT NULL, data BLOB NOT NULL);
        CREATE TABLE term(key TEXT, kind INTEGER, id INTEGER, word TEXT, PRIMARY KEY(key, kind, id)) WITHOUT ROWID;
        CREATE TABLE sound(code TEXT, id INTEGER, PRIMARY KEY(code, id)) WITHOUT ROWID;
        CREATE TABLE spelling(id INTEGER PRIMARY KEY, data BLOB NOT NULL);
        CREATE TABLE quiz(pos TEXT, id INTEGER, PRIMARY KEY(pos, id)) WITHOUT ROWID;
        CREATE TABLE meta(name TEXT PRIMARY KEY, value) WITHOUT ROWID;
    """)
    tables = {
        "entry": [(ids[k], word[k], data[k]) for k in kept],
        "term": sorted(set(terms), key=lambda t: t[:3]),
        "sound": sorted({(code, ids[k]) for k in kept if (code := sound(k))}),
        "spelling": [(i, deflate(c.encode())) for i, c in enumerate(chunks)],
        "quiz": sorted(quiz),
        "meta": [("dump_date", date), ("entries", sum(len(words[k]) for k in kept)), ("sound_rules", json.dumps(SOUND_RULES)), ("zdict", zdict)],
    }
    digest = hashlib.sha256()
    for name, rows in tables.items():
        if rows:
            db.executemany(f"INSERT INTO {name} VALUES({','.join('?' * len(rows[0]))})", rows)
        digest.update(repr((name, rows)).encode())
    db.execute(f"PRAGMA user_version={int.from_bytes(digest.digest()[:4]) >> 1}")
    db.commit()
    db.execute("VACUUM")
    print({n: len(rows) for n, rows in tables.items()})
    try:
        print({n: f"{b / 1e6:.1f} MB" for n, b in db.execute("SELECT name, sum(pgsize) FROM dbstat GROUP BY name")})
    except sqlite3.OperationalError:
        pass  # This Python has no dbstat.
    db.close()
    os.replace(tmp, out)
    print(f"{os.path.getsize(out) / 1e6:.2f} MB, Wiktionary dump of {date} -> {out}")


def read_all(path):
    with gzip.open(path, "rt", encoding="utf-8") as f:
        yield from map(json.loads, f)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    mode = p.add_mutually_exclusive_group(required=True)
    mode.add_argument("--words", help="text file, one word per line")
    mode.add_argument("--full", action="store_true")
    p.add_argument("--work", help="folder for the trimmed download (with --full)")
    p.add_argument("--max-mb", type=float, default=90, help="size limit of the full dictionary; the least useful words are left out")
    p.add_argument("--out", required=True)
    a = p.parse_args()
    if a.full:
        if not a.work:
            p.error("--full needs --work")
        rows = read_all(fetch_all(a.work))
        build(rows, next(rows)["dump_date"], a.out, a.max_mb)
    else:
        with open(a.words, encoding="utf-8") as f:
            wanted = list(dict.fromkeys(w.strip() for w in f if w.strip()))
        with ThreadPoolExecutor(4) as pool:
            build([e for es in pool.map(fetch_word, wanted) for e in es], dump_date(), a.out)
