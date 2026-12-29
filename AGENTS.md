# Lyrixa — agent / contributor guide

Lyrixa is a fork of [Rush](https://github.com/shub39/Rush) by Shubham Gorai
(GPL-3.0; keep copyright headers and credits). Android is the production
target; Desktop is experimental; iOS is not currently built (see README).

## Modules
- `:androidApp` — Android app entry point, lock-screen service, Android Auto
- `:desktopApp` — Desktop (experimental)
- `:shared:core` — models, parsers (TTML/LRC), enums, interfaces
- `:shared:logic` — providers, database, repository, datastore
- `:shared:ui` — Compose screens, components, ViewModels
- `:androidLibs:romanization`, `:androidLibs:visualizer-helper`

Internal packages remain `com.shub39.rush.*` for compatibility; do not rename
them casually. User-visible naming is Lyrixa.

## Build & test
- JDK 21. `./gradlew :androidApp:assembleFossDebug`
- Unit tests: `./gradlew :shared:core:jvmTest :shared:logic:jvmTest :shared:ui:testAndroidHostTest`
- Format: `./gradlew spotlessApply` (check: `spotlessCheck`)
- Genius is optional: set `GENIUS_API_PRIVATE` in `local.properties` (or env)
  to enable it. Never commit API tokens.

## Release
1. Bump `appVersionName`/`appVersionCode` in `androidApp/build.gradle.kts`
   (keep them in sync) and add a matching `## x.y.z` heading to CHANGELOG.md.
2. Commit to `master` with a message starting `[release]`; GitHub Actions
   builds the signed FOSS APK and publishes a GitHub Release.

## Conventions
- Lyrics text is always white; design/readability wins over raw transition
  speed (do not remove blur/glow layers for performance without asking).
- Providers: see PROVIDERS.md before adding/removing one.
