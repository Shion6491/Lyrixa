# Changelog

## 2.0.13
- Show lyrics that have no timing instead of "Instrumental"
- Better matching by song length, release tags and Japanese titles
- Network problems are no longer saved as "no lyrics"
- Fix lyrics sync jumping back and another app stealing the lyrics
- Android Auto follows app switches
- No-lyrics screens show only "Instrumental"

## 2.0.12
- Show "Instrumental" when no lyrics are found

## 2.0.11
- AMLL TTML DB provider: community syllable syncs scored by title/artist/album (Spicy Lyrics style)

## 2.0.10
- Revert custom Genius API token setting; bundled token restored

## 2.0.9
- Settings: use your own Genius API token (blank = bundled token)

## 2.0.8
- No full-screen notification when direct lock screen launch works; fallback times out in 1s

## 2.0.7
- Fix lock screen lyrics turning the display back on after pressing power (battery drain)

## 2.0.6
- Restore bundled Genius token so Genius works in release builds again

## 2.0.5
- Remove hardcoded Genius token (local.properties / CI secret only; Genius off when unset)
- CI workflow (tests + debug build), Dependabot, release SHA-256 checksum
- AGENTS.md/CONTRIBUTING/README: Lyrixa build, platform, permissions and privacy docs
- User-visible Rush names replaced (project, desktop app, notification listener)
- Restore on JVM/Apple reports unsupported instead of crashing
- Issue templates point to Lyrixa; test packages unified; Genius live test skips without token

## 2.0.4
- Upcoming lyric lines are readable again (dimming was applied twice); gentler distance blur

## 2.0.3
- Full-width parentheses in artist names for Canvas lookup
- Syllable fast path runs before any animation state; drop unused width/scale
- One shared HttpClient for all providers and update checks
- TTML splitting keeps chorus lines and skips synthesized timings
- Canvas negative caching (no repeated lookups for songs without Canvas)
- Update check parses JSON with status check instead of regex
- Lock screen insets and plain-lyrics fallback; silent full-screen channel
- Notification permission asked once; vignette fully off in clear mode
- Duplicate shared-transition key removed; lyric heights reset per song
- LRC parser handles multiple timestamps per line

## 2.0.2
- Fix lock-screen receiver registration flags (Android 14+) and onCreate order
- Fix Canvas video not rendering after switching songs; pause decoder in background
- Fix crash opening songs without artwork
- Fix already-sung line dimming; guard syllable gradient against zero width
- Update installer: no Activity leak, verify download success, stricter URL check
- Canvas URL host validation via proper URL parsing; retry only transiently failed variants

## 2.0.1
- Remove the experimental artwork-expand transition (back to the vertical slide)
- Lock screen: no notification banner over the lyrics; service notification is minimal and hidden on the lock screen
- Lock screen with lyrics toggled off shows the Canvas/artwork completely clear, no blur or scrim

## 2.0.0
- Experimental artwork-expand transition: the lyrics screen grows out of the artwork/mini-player area (scale + fade anchored at the bottom, with shared artwork/title bounds), like Spotify now playing
- Restore transition glow/blur layers and full-screen shared bounds (design over raw transition speed)

## 1.3.4
- Restore the Canvas background blur (removed in 1.3.3 for performance; the look is worth it)

## 1.3.3
- Performance: single-layer album-art background, no full-screen Canvas blur, no full-screen shared-element transition, cheaper distant-line blur

## 1.3.2
- Performance: non-current syllable lines render as plain text instead of three layered gradient texts per character; cheaper line/background blur; customisation preview no longer starts a second Canvas video player

## 1.3.1
- Fix crash when starting an in-app update download (DownloadManager cannot write to internal cache; use external files dir and never crash on installer errors)

## 1.3.0
- Split long merged Japanese syllable lines into separate sentences so the not-yet-sung half is no longer highlighted together with the current half
- Already-sung syllable lines dim back, and unsung words in the current line are fainter

## 1.2.9
- Fix update notifications being swallowed by the 6-hour check throttle; the app now checks on every launch and notifies once per version
- In-app update: tapping the notification or the About update entry downloads the APK and opens the system installer
- Fix the song title overflowing the header row instead of scrolling within it

## 1.2.8
- Artwork search no longer falls back to the first iTunes result (which was often a karaoke version for Japanese songs); karaoke/instrumental/tribute results are rejected and matches are scored
- Japanese title/artist matching folds katakana to hiragana and full-width to half-width, and tries parenthetical artist aliases

## 1.2.7
- Romanization languages are now selectable in customisation (Japanese, Korean, Chinese, Hindi, Punjabi, Russian, Ukrainian, Serbian, Bulgarian, Belarusian, Kyrgyz, Macedonian)
- The app now checks for updates on launch (at most every 6 hours) and posts a notification when a new version is available

## 1.2.6
- Add VocaDB as a lyrics provider (plain lyrics, original Japanese preferred) and as an artwork fallback via PV thumbnails
- Includes the 1.2.5 font ghost, artwork and Canvas fetch fixes (that build failed on a regex escape)

## 1.2.5
- Fix selected font showing as a misaligned ghost behind the default font in syllable lyrics: all layers now use the selected font, expressive mode varies weight only
- Fix missing artwork never being fetched for songs that already have syllable lyrics; artwork search now tries metadata variants
- Canvas lookup now tries the latin name in parentheses (e.g. "前島麻由 (Mayu Maeshima)") and retries once after transient failures

## 1.2.4
- Fix Japanese (CJK) syllable lyrics wrapping early and overlapping: no per-syllable padding for CJK, spacing between wrapped rows, gentler line scaling

## 1.2.3
- Compact Liquid Glass playback card on the lock screen
- Lock screen lyrics now launch automatically when the screen turns on (display-over-other-apps permission), no notification tap needed

## 1.2.2
- Lock screen lyrics now use the same full-screen synced view as the app, including syllable sync

## 1.2.1
- Lock screen lyrics are now automatic: enable "Lock screen lyrics (auto)" in customisation and Canvas + lyrics appear over the lock screen while music plays (full-screen notification permission required). The manual menu entry is removed

## 1.2.0
- PiP only from the lyrics screen while music is playing (not from home, not when paused)
- PiP toggle also in the lyrics screen menu
- Lock screen lyrics: Canvas + synced lyrics with a quote-button toggle and playback controls, opened from the lyrics screen menu

## 1.1.1
- Apple-like Inter as the default font, including syllable lyrics

## 1.1.0
- Android Auto: current lyric line as title (largest text), next line as subtitle

## 1.0.9
- Android Auto subtitle shows current and next lyric lines

## 1.0.8
- PiP is landscape 16:9 with gradient background and smooth line slide

## 1.0.7
- PiP shows lyrics only (previous/current/next line), with on/off toggle in customisation
- Interlude dots bounce; small cover art beside the title

## 1.0.6
- New applicationId app.lyrixa (fresh install; back up your library first)

## 1.0.5
- Picture-in-picture: leaving the app keeps lyrics in a floating window

## 1.0.4
- Fix Kugou cleartext HTTP, HttpClient leak in artwork search, preferred provider being overridden by LRCLIB, Android Auto DB row overwrite, Canvas Surface leak, YouTube URL encoding
- LyricsPlus mirrors return on first success; update check timeout and URL validation; misc robustness fixes

## 1.0.3
- In-app update check in About (GitHub Releases)
- Lyrics text is always white
- Three-dot menu on the lyrics page with Customize and Open on YouTube

## 1.0.2
- Correct Lyrics is now a provider list: each source shows SYNC badge, found/not-found status and active state; tap a found source to view and apply its candidates

## 1.0.1
- Remove the Lyrixa Pro item from Settings
- Fix the Genius lyrics tab failing on every song in FOSS builds: it now falls back to the plain lyrics from the other providers

## 1.0.0
- Lyrixa: first release of the Rush fork
- Lyrics from many providers with automatic fallback and preferred-provider setting
- Syllable-synced lyrics preferred automatically
- Spotify Canvas blurred background, with cover art on mobile data (toggleable)
- Lyrics timing offset and correction search across providers
- New Lyrixa interface: deep navy, silver, cyan and violet

## 7.5.5
- Added toggle for Progressive blur on Look And Feel. Disabled by default on A16 and below

## 7.5.4
- Fixed Misc UI issues

## 7.5.3
- Fixed crashes on exporting lyrics

## 7.5.2
- Improved Non-Lyrics UIs with Progressive Blur App Bars (Android 13+)

## 7.5.1
- Updated Translations
- Miscellaneous UI fixes
- Fixed Desktop Builds by @Irgendeinwer
- Improved search sheet UX by @a-mandala

## 7.5.0
- Fixed mismatches between landscape and portrait versions of screens
- Fixed Share Cards appearing minimized
- Improved animations and navigation
- Improved landscape experience
- Updated Translations

## 7.4.0
- Updated Compose Material3 APIs and dependencies
- Replaced alpha animation with AnimatedVisibility for lyrics controls
- Fixed SettingsSlider state sync with external value changes
- Extended fade modifiers and UI refinements

## 7.3.0
- Added Fit to Screen mode for Plain Lyrics @a-mandala
- Improved Hypnotic Lyrics Background with more animated colors
- Updated Translations

## 7.2.1
- Rush Mode now starts automatically on app launch and remembers its last state
- Improved song detection and lyric matching
- Fixed a false "search again" prompt after a successful search
- Fixed the copy error button copying a placeholder instead of the actual error
- Miscellaneous Updates and Fixes

## 7.1.3
- Removed share card limit 
- Miscellaneous Updates and Fixes
- Updated App Icon

## 7.1.0
- Removed unnecessary calls to Genius API
- Removed dead APIs
- Miscellaneous Updates and Fixes
- Updated Translations

## 7.0.7
- Fixed crashes in lower android versions
- Removed Onboarding and Changelog Sheets
- Miscellaneous Updates and Fixes

## 7.0.5
- Updated Translations
- Miscellaneous Updates and Fixes

## 7.0.3
- Fixed Audio dependent Lyrics Backgrounds not applying

## 7.0.2
- Revamped Navigation, Animations Several UI components
- Added better support for expanded screens
- Fixed inconsistent share cards based on device
- Updated Lyrics customization defaults
- Updated Share card customization defaults

## 6.7.1
- Revamped save page toolbar

## 6.6.1
- Updated Translations

## 6.6.0
- Updated Translations
- Improved song detection and fetching
- Miscellaneous UI improvements

## 6.5.3
- Updated Translations
- Fixed lyrics not loading #296
- Fixed crashes on Lyrics correct dialog
- Fixed duplicate results in Lyrics correct dialog

## 6.5.2
- Updated Translations
- Improved Lyrics correct dialog.

## 6.5.1
- Fixed lyrics search issues
- Miscellaneous UI fixes

## 6.5.0
- Updated Translations
- Added new Card Style - Brat
- Improved existing card styles
- Removed underused customization options
- Miscellaneous UI fixes

## 6.4.2
- Updated Translations
- Performance improvements
- Fixed UI hiding issues in Lyrics Page

## 6.4.1
- Updated Translations
- Fixed slow lyrics search faster

## 6.4.0
- Added option to hide controls in Lyrics page after 5 seconds
- Enable it from Lyrics Customizations
- Miscellaneous UI Fixes

## 6.3.3
- Improved usability in Landscape and Desktop screen sizes
- Miscellaneous UI Fixes

## 6.3.2
- Updated Translations
- Fixed crashes while remaking Messy Card

## 6.3.1
- Fixed crashes in Synced Lyrics page

## 6.3.0
- Updated Translations

## 6.2.10
- Improved Romanization accuracy. Thanks to @rbelem
- Updated Translations
- Fixed Search Sheet UI overlapping
- Added angles and more variations to messy card. 
- Added Refresh button to regenerate Messy Card
- Miscellaneous UI fixes

## 6.2.01
- Fixed UI bug in share cards

## 6.2.0
- Fixed Expressive Syllables causing crashes
- Fixed UI inconsistencies

## 6.1.15
- (Android 12+) Fixed Material Theme not respecting System Colors
- Updated Translations
- Fixed Hebrew Translations not applying
- Miscellaneous UI improvements

## 6.1.14
- Updated Translations
- (Android 13+) Added Language Picker in Settings

## 6.1.13
- Fixed local search results not loading Lyrics

## 6.1.11
- Added Fullscreen mode for share cards. Thanks to @BobbyEsp (#242)
- Added ability to scroll while viewing Synced Lyrics. Auto-Scroll will resume in 3 seconds
- Optimised App size
- Fixed miscellaneous UI issues
- Updated Translations

## 6.0.0
- Added lyrics romanizations. Thanks to @rbelem.
- Supported languages: Japanese, Korean, Chinese, Hindi, Punjabi and other Cyrillic Languages
- Enable Romanization from Lyrics Customizations
- Updated Translations

## 5.9.1
- Improved Expressive Syllables, Enable it from Lyrics Customizations 
- Translation Updates
- Redesigned Messy Share Card with Flex Fonts
- Added Animated Previews for Synced Lyrics
- Fixed SearchSheet UX issues with keyboard

## 5.9.0
- [Experimental] Added Expressive Syllable highlighting, Enable it from Lyrics Customizations 
- Translation Updates
- Misc UI Improvements in bottom sheets

## 5.8.2
- Fixed misleading Syllable Synced Lyrics for some tracks
- Removed word by word highlight from line synced lyrics
- Updated Translations

## 5.8.1
- Miscellaneous updates and fixes

## 5.8.0
- Added Expressive motion scheme to animations
- Updated Translations

## 5.7.3
- Improved App Navigation Experience

## 5.7.2
- Fixed Material Theme not Working #230

## 5.7.1
- Fixed auto lyrics fetching issues
- Fixed miscellaneous song sync bugs
- Updated Lyrics Customisation UI
- Updated Share Cards UI

## 5.7.0
- Added support for TTML (Syllable Synced) Lyrics
- Improved Synced Lyrics Animation
- Added in app Changelogs

## 5.6.0
- Fixed LRCLIB api not responding sometimes (hopefully)
- Misc updates and fixes
- Added flex fonts for headlines, displays and sharecards

## 5.5.2
- Fixed synced lyrics not loading
- Moved to jdk 21 (fdroid builds)

## 5.5.1
- Fixed text wrap on larger DPI (#220)
- Added default font option (#212)

## 5.5.0
- Translation updates
- Redid all icons. [reason](https://x.com/riggaroo/status/1971485475866341530)
- Fixed Synced lyrics anchoring to the bottom (#199)
- Added Scale to the current synced lyric
- Added google sans font (#206)
- Added Controls for media (#204)
- Added Action bar in landscape mode (#210)
- All screens are now usable in landscape mode and larger devices.

## 5.4.2
- Trimmed unneeded network calls

## 5.4.0
- Fixed local search results not appearing #201
- Prefill title and artist in correct dialog #198
- Prettified settings and saved page ui 
- fixed misc bugs
- removed about libraries

## 5.3.0
- **Improved autosearch**, a button will be displayed when exact match is not found 
- Added Rush Logo to cards and a toggle for that
- misc bug fixes, updated deps, metadata and fixed deprecations

## 5.2.0
- Optimised share cards
- Optimised Backup ui and fix crashes
- made padding between lines scale with lineheight
- polished onboarding
- Added new Lyrics background - curves
- Made errors copyable

## 5.1.1
- Fixed saved page lagging for huge lists
- Fixed inconsistent ui in onboarding

## 5.1.0
- Added new Audio sensitive lyrics backgrounds Gradient and Wave (#182)
- Added pulsating buttons on audio sensitive backgrounds
- Misc Background Improvements