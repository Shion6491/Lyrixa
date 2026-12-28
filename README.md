# Lyrixa

**Lyrixa** is a lyrics app for people who listen closely.

It follows the song playing on your device, finds line-synced and syllable-synced
lyrics from many providers, and presents them in an immersive, Apple Music-inspired
view with blurred cover art or Spotify Canvas behind the words.

<p align="center">
  <img src="docs/screenshots/lyrics.png" width="260" alt="Syllable-synced lyrics over blurred cover art" />
  <img src="docs/screenshots/library.png" width="260" alt="Lyrixa library with saved songs" />
  <img src="docs/screenshots/correct-lyrics.png" width="260" alt="Correct Lyrics provider picker" />
</p>

<p align="center"><i>Word-by-word lyrics that feel like the song &middot; your library, offline &middot; fix wrong lyrics from any provider</i></p>

> Lyrixa is a fork of [Rush](https://github.com/shub39/Rush) by Shubham Gorai.
> It keeps Rush's foundation and GPL-3.0 license, and adds its own provider chain,
> Canvas background, sync controls, and interface design on top.

**Keywords:** synced lyrics, syllable sync, TTML, LRCLIB, Spotify Canvas,
Android Auto lyrics, Apple Music-style lyrics, karaoke, romanization

## Highlights

- **Many lyrics providers** — LRCLIB, lrc.red, BiniLyrics, BetterLyrics,
  BetterLyrics Portato, LyricsPlus, Unison, YouTube captions, NetEase, and
  PetitLyrics, with automatic fallback and a preferred-provider setting.
- **Syllable sync first** — when word-by-word TTML lyrics exist, Lyrixa finds and
  uses them automatically, even for songs already in your library.
- **Spotify Canvas background** — the looping Canvas video, blurred behind the
  lyrics. On mobile data it can switch to cover art automatically to save data;
  this can be turned off in settings.
- **Timing offset** — shift synced lyrics by −2000 ms to +2000 ms in 50 ms steps.
- **Correction search** — when lyrics are wrong or missing, pick a better result
  from any provider and apply it immediately.
- **Now-playing sync** — detects the song playing on your device and switches
  lyrics automatically.
- **Android Auto lyrics** — Lyrixa mirrors the playing session as a media app
  and puts the current synced lyric line on the car's Now Playing screen,
  with transport controls forwarded to the source player. Line-level only
  (the car UI is host-rendered), and sideloaded builds need Android Auto's
  developer setting for unknown sources enabled.
- **Library and share cards** — save lyrics offline, back up your library, and
  share lyric cards in several styles.
- **Romanization** for Japanese, Korean, Chinese, Hindi, Punjabi, and other
  scripts.

## About this fork

Lyrixa started as a personal fork of Rush focused on getting the *right* lyrics
more often: more providers, syllable-level timing, and a background that feels
like the music. The lyrics rendering itself stays close to the refined
Apple Music-style presentation developed in this fork, while the surrounding
interface is redesigned under the Lyrixa name.

Provider details and limitations are documented in [PROVIDERS.md](PROVIDERS.md).

## Download

Grab the latest APK from
[GitHub Releases](https://github.com/Shion6491/Lyrixa/releases/latest)
(signed FOSS build, with a SHA-256 checksum file). In-app update checks use
the same releases.

## Platforms

| Platform | Status |
| --- | --- |
| Android | Production (the release APK) |
| Desktop | Experimental |
| iOS | Not currently built / WIP |

## Build

Requires JDK 21 and the Android SDK.

```sh
./gradlew :androidApp:assembleFossDebug
./gradlew :shared:core:test :shared:logic:test :shared:ui:test
./gradlew spotlessApply
```

Genius lyrics are optional: put `GENIUS_API_PRIVATE=<your token>` in
`local.properties` to enable them in your build. Without it, Genius is
disabled and the other providers are used.

## Permissions & privacy

- **Notification access** — to see what is playing and follow the song.
- **Record audio** — only for the waveform visualizer; audio is not recorded
  or uploaded.
- **Display over other apps / full-screen intent** — the optional lock-screen
  lyrics view.
- **Install packages** — in-app updates from GitHub Releases.

To find lyrics and Canvas, Lyrixa sends the track title, artist and album to
the providers listed in [PROVIDERS.md](PROVIDERS.md) (and the Canvas
resolver). No account is required and your library stays on device.

## Troubleshooting

- **Android Auto does not show Lyrixa** — enable Android Auto's developer
  setting for unknown sources, then reconnect.
- **Lyrics do not follow playback** — grant notification access in system
  settings; some players do not expose a media session.

## Credits

- Original app: [Rush](https://github.com/shub39/Rush) by
  [Shubham Gorai](https://github.com/shub39)
- Lyrics data: LRCLIB, Genius, lrc.red, BiniLyrics, BetterLyrics, LyricsPlus,
  Unison, YouTube captions, NetEase, PetitLyrics, and their communities
- Built with Kotlin and Jetpack Compose

## License

Lyrixa is free and open source software under the
[GNU General Public License v3.0](LICENSE), the same license as Rush.
Copyright notices from the original project are preserved in the source files.
