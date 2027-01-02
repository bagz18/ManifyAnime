---
name: manify-android
description: Develop the Kotlin Compose app Manify Anime - bento interface, Media3 player, account sync, watch party, tests on GitHub Actions, and signing releases on the owner's phone.
---
# Manify Anime

The git checkout is `~/ManifyAnime/public-export`. Preserve the package `com.zax.manifyanime`, the key in `~/ManifyAnime/signing`, saved episodes, history and older builds in `~/ManifyAnime/versions`. Never put signing material in the repository, an archive or a GitHub secret. Raise `versionCode` for every update. Publish only when asked.

## Architecture

- `data/Models.kt` parses server responses. Server times are UTC. Flags may arrive as true, 1 or "1", so read them with `flag()`.
- `data/Store.kt` keeps the library in preferences. Its names and formats are shared with 0.2.0; changing them loses people's data. `StoreTest` guards this.
- `data/Net.kt` holds the Keystore-sealed session, the HTTP client and the encrypted stream exchange. Guests spend a key per new episode: never bypass or hide that.
- `data/Live.kt` holds the WebSocket of one room while its page is open. `Room.typed()` tells the others that someone is writing; the page polls only while the line is down.
- `data/Core.kt` lives as long as the process: shared responses, history merge, and the queue that resends progress.
- `ui/Bento.kt` lays out compartments. Every arrangement belongs in `Trays`, where a test proves it has no hole or overlap.
- `ui/Theme.kt` holds the palette sampled from the logo and the ribbon motif, which is reserved for the app's own tiles. Anime tiles take their colours from the poster through `Swatch`, always with enough contrast for white text.
- `play/Playback.kt` is one viewing session; `play/PlayerScreen.kt` draws it.

## Working on it

Write the interface in Indonesian, in short plain sentences. Text must survive a 360dp screen and 1.3x type. Avoid template looks: no gradient scrims over posters, no pill rows where words will do.

Push to `bento` and let the Android workflow build. It runs the JVM tests, lint, and emulators with a fake server, and uploads screenshots. `scripts/play.sh` plays three real episodes from the real server in the release build; each emulator spends one guest key. Look at the screenshots before calling a screen done. `scripts/release.sh` then signs the build on the phone and checks the certificate and version code against the last release.

Video hosts sit behind Cloudflare, which compares the user agent with the connection. The browser user agent the server suggests gets 403 from a phone, so `Playback.load` sends the phone's own name first. Judge hosts with Android's own network code: curl and Node get different answers.

The running video belongs to `Theater` (`play/Window.kt`), not to the player page, so it survives navigation. Anything drawn in its own window, such as a dialog or sheet, must check `LocalAlone` and wrap its content in `Fitted`. Requests that fill a screen run in `core.scope`, never in the composition.

Conversations go through `Lines` (`ui/Lines.kt`): a line sent from here shows at once under a negative id and keeps its place when the server's copy arrives, by answer or by socket. Only lines that came in while the page was open make an entrance.

People open as a card through `LocalCards`, from any picture drawn with `Face`. Affinity is worked out on the server (`src/services/affinity.ts`), so the app only shows it.

The floating window is entered by Android itself from version 12 on, by `onUserLeaveHint` before that. Report the picture's true frame, never the page's, or Android covers the window with a blank card. Nothing but the picture may be drawn while `LocalAlone` is true.

Emulator checks do not cover real accounts or two people in one room. Say so when reporting.

News of new episodes comes from `NewsJob`, which asks `GET /manify/news` every four hours through Android's own job scheduler. There is no push service. `arrivals()` in `data/News.kt` decides what is news: an anime seen for the first time only sets its mark.

A new version is offered once `scripts/rilis-manify.js` has been run on the server. Never use the server's `/app/version`: it belongs to the older KeiPlay app, which has another package name.
