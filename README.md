# PO Editor

A small Android app for editing gettext `.po` translation files.

## Features

- Colour-coded list of translated, fuzzy and untranslated entries
- Highlighting for tags, attributes, `$variables` and quoted strings
- Find, and jump to the next or previous untranslated or fuzzy entry
- Undo and redo for the current entry
- Hide the entry list for more editing space
- Keeps unsaved work and position when you switch apps
- Saving rewrites only the entries you changed and keeps line endings

## Usage

1. Tap **Open .po…** and pick a file.
2. Select an entry and type the translation. Editing a fuzzy entry clears its fuzzy flag.
3. Choose **⋮ → Save** to write your changes to the file.

### Keyboard shortcuts

| Keys | Action |
|---|---|
| Ctrl+S | Save |
| Ctrl+F | Find |
| Ctrl+U | Toggle fuzzy |
| Alt+Down / Alt+Up | Next / previous untranslated |
| Alt+F / Alt+Shift+F | Next / previous fuzzy |

## Limitations

- Plural entries are read-only.
- The header and obsolete (`#~`) entries are not shown.
- Files are read and written as UTF-8.

## Building

You need JDK 17 and the Android SDK.

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the same APK on pushes and pull requests. Download it from the run's **Artifacts** section.

## License

Licensed under the GNU General Public License, version 2. See [LICENSE](LICENSE).
