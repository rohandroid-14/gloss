# Gloss

A personal vocabulary app for Android. Gloss holds only the words you came across while reading or watching, with a note about where you met them.

A *gloss* is a short note in a book's margin that explains a difficult word.

<p>
  <img src="docs/screenshots/library.png" width="240" alt="Library">
  <img src="docs/screenshots/add.png" width="240" alt="Choosing the meaning of a new word">
  <img src="docs/screenshots/card.png" width="240" alt="Word card">
  <img src="docs/screenshots/flashcard.png" width="240" alt="Flashcard">
  <img src="docs/screenshots/quiz.png" width="240" alt="Quiz">
  <img src="docs/screenshots/tracker.png" width="240" alt="Tracker">
</p>

## What it does

- **Add a word** by saying, spelling or typing it. Gloss finds the meaning in its offline dictionary of about 367,000 words, with online fallback to Wiktionary and English Wikipedia for obscure terms.
- **Keep the context:** the meaning you met, the book or article, a note, and your own sentences.
- **Remember it** with flashcards and quizzes that bring words back just before you forget them.
- **See how much you read** in the tracker, which counts the words you add.
- **Word of the day** from your own library, on your home screen.
- **Back up** everything to a file and bring it back on another phone.

Gloss has no accounts, no ads and no AI features. Your words stay on your phone. If you use Android's own backup, it keeps a copy in your Google account.

## Install

Gloss needs Android 12 or later and about 200 MB of free space, because it unpacks the dictionary the first time you open it.

**On the phone:** open the [latest release](https://github.com/rohandroid-14/gloss/releases/latest) in the phone's browser and download the `.apk` file. It is a single self-contained file that already includes the full offline dictionary (unpacked privately inside the app, never exposed in the UI). Open it, and allow your browser to install apps when Android asks.

**From a computer:** turn on *Developer options* and *USB debugging* on the phone, connect it by USB, download the `.apk` file, and run:

```
adb install -r gloss-1.1.0.apk
```

`adb` comes with Android Studio, in `Android/Sdk/platform-tools`.

**Updates** install over the old version and keep your words. Save a backup now and then all the same: *Settings → Export*. Uninstalling Gloss deletes your words.

To put the word of the day on your home screen, use *Settings → Add the widget*, or long-press the home screen and choose *Widgets*.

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

The repository contains a small sample, `app/dictionary/sample/dictionary.db`, so that a fresh clone builds and its tests pass. The full dictionary (about 90 MB, 367,000 headwords) is too large for GitHub. To build the app with it, create it once:

```
python tools/build_dictionary.py --full --work <temporary folder> --out app/dictionary/full/dictionary.db
```

Or download `dictionary.db` from the [latest release](https://github.com/rohandroid-14/gloss/releases/latest) and put it in `app/dictionary/full/`. The script downloads about 530 MB. Git ignores the result, and Gradle uses it whenever it is there. `python -m unittest discover tools` tests the script.

Definitions come from [Wiktionary](https://en.wiktionary.org), extracted by [kaikki.org](https://kaikki.org), and are available under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Gloss shortens entries and leaves some out. If a word is not in the offline dictionary, Gloss checks freedictionaryapi.com and, if still not found, [English Wikipedia](https://en.wikipedia.org) for obscure entries.

## Fonts

Libre Caslon Display and Figtree, under the SIL Open Font License. See [licenses](licenses).
