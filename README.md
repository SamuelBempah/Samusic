# Samusic

A beautiful, fast YouTube Music client for Android — made with love by **Samuel Bempah**.

- Editorial design: warm ink and paper, an ember accent (pick Ember, Mint, Rose or Ocean in Settings), DM Sans and Fraunces type.
- Animated cover art, word-synced lyrics, gapless playback with crossfade, Automix, offline downloads, Hi-Res output.
- In-app updates straight from this repository: a polished update card downloads, verifies and installs new builds.

## Updates

`tools/publish_update.sh <version> [notes-file] [remote]` publishes the signed release APKs and a `latest.json`
manifest to the `updates` branch. Installed apps check it on launch. A GitHub Release with `Samusic-*.apk`
assets works too — whichever is newer wins.

## Building

```bash
./gradlew :app:assembleProdRelease
```

Signing is read from `keystore.properties` (see `keystore.properties.example`; never commit it).

## Credits & licence

Samusic is a derivative work, released under the **GNU GPL v3** (see `LICENSE`). It builds on the open-source
BitChord project by Kushagra Singh, whose copyright notices are kept in the source files. Samusic is not
affiliated with YouTube or Google.
