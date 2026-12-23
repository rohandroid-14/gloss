# Gloss

A personal vocabulary app for Android. Gloss holds only the words you came across while reading or watching, with a note about where you met them.

A *gloss* is a short note in a book's margin that explains a difficult word.

<p>
  <img src="docs/screenshots/library.png" width="240" alt="Library">
  <img src="docs/screenshots/search.png" width="240" alt="Adding a word">
  <img src="docs/screenshots/card.png" width="240" alt="Word card">
</p>

## Status

Early preview. You can type a word, look it up offline, save it with a source and a note, and read its card. The dictionary is a 30-word sample.

Still to come: the full offline dictionary, voice input, flashcards, quiz, tracker, word of the day widget, and backup.

Gloss has no accounts, no ads and no AI features. Your words stay on your phone.

## Build

You need Android Studio with Android SDK 37. Gloss runs on Android 12 and later.

```
./gradlew assembleDebug                  # build
./gradlew installDebug                   # install on a phone connected by USB
./gradlew testDebugUnitTest lintDebug    # checks on the PC
./gradlew connectedDebugAndroidTest      # tests on a device or emulator (clears the debug app's words)
```

Release builds are signed only when `~/.gloss-signing/keystore.properties` exists. It holds `storeFile`, `storePassword` and `keyAlias`.

## Dictionary

The repository contains a small sample, `app/dictionary/sample/dictionary.db`, so that a fresh clone builds and its tests pass. The full dictionary (about 88 MB, 358,000 headwords) is too large for GitHub. To build the app with it, create it once:

```
python tools/build_dictionary.py --full --work <temporary folder> --out app/dictionary/full/dictionary.db
```

This downloads about 530 MB. Git ignores the result, and Gradle uses it whenever it is there. `python -m unittest discover tools` tests the script.

Definitions come from [Wiktionary](https://en.wiktionary.org), extracted by [kaikki.org](https://kaikki.org), and are available under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Gloss shortens entries and leaves some out.

## Fonts

Libre Caslon Display and Figtree, under the SIL Open Font License. See [licenses](licenses).
