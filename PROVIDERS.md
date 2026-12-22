# Lyrics providers (fork expansion)

Fallback order in `RushRepository.fetchSong`: LRCLIB first; if it has no synced
lyrics, then lrc.red → BiniLyrics → BetterLyrics → BetterLyrics Portato →
LyricsPlus → Unison → YouTube captions → NetEase → PetitLyrics.
`searchCorrections` appends one result per provider after LRCLIB results.
Kugou (line sync) and QQ Music clients are included; Portato is QQ timings via BetterLyrics.

| Provider | Endpoint | Format stored | Notes |
|---|---|---|---|
| lrc.red | `GET lrc.red/search.json?q=`, `GET lrc.red/s/{isrc}.ttml` | TTML | Identifying User-Agent required; credit lrc.red (attribution carried in code, not yet shown in UI) |
| BiniLyrics | `GET lyrics-api.binimum.org/?track=&artist=&album=` → `lyricsUrl` | TTML | Metadata checked to reject wrong-song matches |
| BetterLyrics | `GET api.betterlyrics.org/getLyrics?s=&a=&al=` | TTML | Cached songs only without API key; uncached queries currently require a key that is not being issued |
| BetterLyrics Portato | `GET api.betterlyrics.org/qq/getLyrics?s=&a=` | QRC → LRC | Same API-key caveat |
| LyricsPlus | `GET {mirror}/v1/ttml/get?title=&artist=` (5 mirrors) | TTML | `selectedSongMetadata` checked against request |
| Unison | `GET unison.betterlyrics.org/lyrics?song=&artist=` | TTML/LRC/plain | Attribution to Unison + submitter required (carried in code, not yet shown in UI); 600 req/min/IP |
| YouTube captions | `youtube.com/results` search + `youtube.com/api/timedtext?fmt=json3` | LRC | No API key; fragile (consent/bot checks, auto-captions, wrong video) |
| NetEase | `music.163.com/api/search/pc`, `/api/song/lyric` | LRC | Search may demand phone verification depending on IP/region |
| PetitLyrics | `POST p0.petitlyrics.com/api/GetLyrics` | WSY → LRC | **Disabled** until `PetitLyricsApi.CLIENT_APP_ID` is set to an ID registered for this fork; parser implemented + tested |

Musixmatch is intentionally skipped: the no-key desktop token flow
(`apic-desktop.musixmatch.com`) is unofficial, rate-limited, and token issuance
is unreliable without an account.

All endpoints are unofficial/community APIs: expect breakage, rate limits, and
occasional wrong matches. Title/artist matching is enforced where the API
returns metadata (lrc.red, BiniLyrics, LyricsPlus, NetEase).

## Preferred provider, timing offset, Spotify Canvas

The lyrics customisation page has a preferred-provider selector: the chosen
provider is tried before LRCLIB in `fetchSong` and listed first in
`searchCorrections`; if it has no synced lyrics, the default chain still runs.
The same page has a lyrics timing offset (-2000..+2000 ms, 50 ms steps);
positive values show synced lyrics earlier.

The "Spotify Canvas" background resolves the song's Canvas video through the
public AuraMusic canvas service (`GET canvas.auramusic.site/api/canvas?song=&artist=&album=`),
sending only title/artist/album, and plays it muted and blurred behind the
lyrics with blurred album art as fallback. Only HTTPS MP4 URLs on
`*.scdn.co` are accepted.

Song search queries Genius, LRCLIB, lrc.red and NetEase in parallel and merges
the results (deduplicated by title/artist, Genius first for artwork;
missing artwork is filled from the iTunes Search API). Provider-only songs
get negative synthetic ids so they never collide with Genius ids.

Syllable sync is preferred by default: `fetchSong` always queries the
TTML-capable providers (lrc.red, BiniLyrics, BetterLyrics, LyricsPlus,
Unison) in parallel, even when LRCLIB already has line-synced lyrics, and
saved songs without TTML get a background lookup when opened.
