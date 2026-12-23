"""python -m unittest discover tools"""
import contextlib
import io
import json
import os
import sqlite3
import tempfile
import unittest
import zlib

import build_dictionary as b


def entry(word, pos="noun", gloss="A thing.", **more):
    sense = {"glosses": [gloss], **more.pop("sense", {})}
    return b.trim({"word": word, "pos": pos, "senses": [sense], **more})


def look_up(db, key):
    preset = db.execute("SELECT value FROM meta WHERE name='zdict'").fetchone()[0]
    row = db.execute("SELECT coalesce(t.word, e.word), e.data FROM term t JOIN entry e ON e.id=t.id WHERE key=? ORDER BY kind, t.id", (key,)).fetchone()
    return row and (row[0], json.loads(zlib.decompressobj(-15, zdict=preset).decompress(row[1])))


class CleaningTest(unittest.TestCase):
    def test_etymology_without_tree_and_cognates(self):
        text = "Etymology tree\nLatin x\nMiddle English fre\nEnglish free\nFrom Middle English fre. Cognate with German frei. Related to friend.\ncognates, etc\nMore."
        self.assertEqual(b.etymology(text, "free", 400), "From Middle English fre. Related to friend.")
        self.assertEqual(b.etymology("Etymology tree\nLatin x\nEnglish free", "free", 400), "")
        self.assertEqual(b.etymology("PIE word\n *x\nEtymology tree\nLatin x\nEnglish free\nFrom fre.", "free", 400), "From fre.")

    def test_shortens_at_a_sentence(self):
        self.assertEqual(b.shorten("One two three. Four five six.", 20), "One two three.")
        self.assertEqual(b.shorten("One two three four", 12), "One two\u2026")

    def test_cross_references_are_not_examples(self):
        for text in ("Near-synonyms: breaker", "Synonym: x", "For quotations using this term, see Citations:x.", "https://x.org", "1999, A. Writer, A Book, page 3"):
            self.assertIsNone(b.example(text, 0), text)
        self.assertEqual(b.example("1895, F. F. Montr\u00e9sor, Hedges, p. 235,\nOther people may ride atilt.", 0), "Other people may ride atilt.")
        self.assertEqual(b.example("The term: a history.", 0), "The term: a history.")

    def test_pronunciations_are_whole_and_one_per_accent(self):
        sounds = [["/a", []], ["/b/", ["UK"]], ["/c/", ["UK"]], ["[d]", ["US"]], ["/e/", ["US"]]]
        self.assertEqual(b.pick_ipa(sounds), ["/b/", "/e/"])

    def test_sound_codes(self):
        for one, other in (("lakonic", "laconic"), ("petricore", "petrichor"), ("sussurus", "susurrus"), ("new monia", "pneumonia"), ("sikofant", "sycophant")):
            self.assertEqual(b.sound(one), b.sound(other))
        self.assertNotEqual(b.sound("laconic"), b.sound("iconic"))


class BuildTest(unittest.TestCase):
    def build(self, *entries):
        with tempfile.TemporaryDirectory() as folder, contextlib.redirect_stdout(io.StringIO()):
            path = os.path.join(folder, "d.db")
            b.build(entries, "2026-01-01", path)
            with open(path, "rb") as f:
                content = f.read()
        db = sqlite3.connect(":memory:")
        db.deserialize(content)
        self.addCleanup(db.close)
        return db

    def test_forms_and_spellings(self):
        db = self.build(
            entry("color", forms=[{"form": "colors", "tags": ["plural"]}], translations=[{"lang_code": str(i)} for i in range(50)]),
            entry("colour", gloss="Commonwealth standard spelling of color."),
            entry("colours", gloss="plural of colour", sense={"form_of": [{"word": "colour"}]}),
            entry("culler", gloss="Obsolete spelling of color.", sense={"alt_of": [{"word": "color"}], "tags": ["alt-of", "obsolete"]}),
            entry("d\u00e9j\u00e0 vu"),
            entry("snowflake", forms=[{"form": "snow-flake", "tags": ["alternative"]}, {"form": "snawflake", "tags": ["alternative"]}]),
        )
        found = {k: (look_up(db, k) or [None])[0] for k in ("color", "colors", "colour", "colours", "culler", "deja vu", "snow-flake", "snawflake", "x")}
        self.assertEqual(found, {"color": "color", "colors": "color", "colour": "colour", "colours": "colour", "culler": "color",
                                 "deja vu": "d\u00e9j\u00e0 vu", "snow-flake": "snowflake", "snawflake": "snawflake", "x": None})

    def test_weak_entry_gives_way_to_its_headword(self):
        db = self.build(
            entry("obfuscate", "verb", translations=[{"lang_code": str(i)} for i in range(50)]),
            entry("obfuscated", "verb", "past of obfuscate", sense={"form_of": [{"word": "obfuscate"}]}),
            entry("obfuscated", "adj", "Having undergone obfuscation."),
        )
        self.assertEqual(look_up(db, "obfuscated")[0], "obfuscate")
        self.assertEqual(db.execute("SELECT count(*) FROM term WHERE key='obfuscated'").fetchone()[0], 2)

    def test_old_and_offensive_meanings_come_last_with_their_labels(self):
        word = b.trim({"word": "w", "pos": "noun", "senses": [
            {"glosses": ["An old meaning."], "tags": ["obsolete", "countable"]}, {"glosses": []}, {"glosses": ["A usual meaning."]}]})
        senses = look_up(self.build(word), "w")[1][0]["s"]
        self.assertEqual(senses, [{"g": "A usual meaning."}, {"g": "An old meaning.", "t": ["obsolete"]}])

    def test_synonyms_stay_with_their_meaning(self):
        word = b.trim({"word": "sanction", "pos": "noun", "synonyms": [{"word": "consent"}, {"word": "ratification"}], "senses": [
            {"glosses": ["Approval."], "synonyms": [{"word": "consent"}, {"word": "sanction"}, {"word": "Thesaurus:approval"}]},
            {"glosses": ["A penalty."]}]})
        entry = look_up(self.build(word), "sanction")[1][0]
        self.assertEqual(entry["s"], [{"g": "Approval.", "y": ["consent"]}, {"g": "A penalty."}])
        self.assertEqual(entry["y"], ["ratification"])

    def test_fingerprint_follows_the_content(self):
        prints = [self.build(entry("w", gloss=g)).execute("PRAGMA user_version").fetchone()[0] for g in ("One.", "One.", "Two.")]
        self.assertEqual(prints[0], prints[1])
        self.assertNotEqual(prints[0], prints[2])


if __name__ == "__main__":
    unittest.main()
