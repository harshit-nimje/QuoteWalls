# QuoteWalls

**Quotes as posters, not feeds.** An Android wallpaper app that renders a line of type onto a
soft field of light, then puts it on your home and lock screen — on your rhythm, or on a tap.

No account, no network, no analytics. Everything is drawn on the device with `Canvas`.

[![Build & Release](https://github.com/harshit-nimje/QuoteWalls/actions/workflows/apk.yml/badge.svg)](https://github.com/harshit-nimje/QuoteWalls/actions/workflows/apk.yml)
[![Latest release](https://img.shields.io/github/v/release/harshit-nimje/QuoteWalls?label=download&sort=semver)](https://github.com/harshit-nimje/QuoteWalls/releases/latest)
[![minSdk](https://img.shields.io/badge/minSdk-26-3b6e5a)](app/build.gradle.kts)
[![Kotlin](https://img.shields.io/badge/kotlin-2.0-7f52ff)](app/build.gradle.kts)
[![Compose](https://img.shields.io/badge/jetpack%20compose-BOM%202024.12-4285f4)](app/build.gradle.kts)

---

<div align="center">

| Discover | Create | Style |
|:--:|:--:|:--:|
| <img src="docs/screens/discover.png" width="200" alt="The wheel: a poster at the centre, the neighbours rolled back"> | <img src="docs/screens/create.png" width="200" alt="Typing a line: the poster redraws as you type"> | <img src="docs/screens/style.png" width="200" alt="Style: scene, mood, hour, depth, texture, words"> |

| Auto change | A wall, full screen |
|:--:|:--:|
| <img src="docs/screens/auto.png" width="200" alt="Auto change: off, 6h, 12h, 24h, and the account below"> | <img src="docs/screens/wall.png" width="200" alt="The woods are lovely, dark and deep — Frost, full screen"> |

<sub>Every poster in these screenshots was drawn by `Art.kt` on the device. No bitmaps ship with the app.</sub>

</div>

---

## Install

Grab the APK from the [latest release](https://github.com/harshit-nimje/QuoteWalls/releases/latest), then:

```bash
adb install -r QuoteWalls-<version>.apk
```

Or copy it to the phone and open it (allow "install unknown apps" for your file manager).
Builds are signed with one permanent release key, so a new APK installs over the old one and keeps your
data. If you are coming from an older debug-signed build, uninstall once.

## What it does

| | |
|---|---|
| **Discover** | A shelf of quotes, tiered: category arcs, stacked vertically, each a wheel of posters. Today's quote opens first. |
| **Create** | Your walls, newest first, with **Create one** underneath. Type a line (plus an optional byline); mood, scene and hour are inferred, then editable in **Style** with live thumbnails, *Surprise me* and a mini preview. Style also works on any Discover wall ("make it yours"); the heart keeps it to your walls. |
| **Saved** | Tap the heart beside the name to keep a poster. Saved walls get their own pager. |
| **Set** | Home, lock, or both, from the dock. Confirms in place. |
| **Export** | Writes a full-resolution PNG to `Pictures/QuoteWalls`. |
| **Auto change** | Off / 6h / 12h / 24h via `WorkManager`. Optionally rotate saved quotes only, and optionally *vary the look* each time. |
| **Welcome** | A three-step intro that asks for a name (and an optional email) — stored on the device. |
| **Account** | Optional. Google or email sign-in syncs saved and created walls across devices. Everything works signed out. See [docs/accounts.md](docs/accounts.md). |

### Gestures

- **Swipe** the wheel to turn it; a hard flick spins through up to three posters, with a detent tick per page.
- **Tap a poster** to open it full screen. The card's own rectangle grows to the screen, then the art drifts slowly.
- **Swipe down** (or tap, or Back) to hand it back to the wheel. **Tap a side poster** to roll it to centre.
- **Swipe up / down** on the wheel to move to the next / previous shelf. The old arc closes up and leaves, the new one fans in from below. The category row works too.
- **Set wallpaper** is a dock: tap it and a panel rises out of the button (Home / Lock / Both on a fluid pill, plus Auto change). The button becomes *Apply*.
- **Swipe** through the welcome flow instead of tapping Continue.

## Design language

- **Black and paper, nothing between.** `#000000` ground, `#F8F4EE` ink. Colour comes only from the
  wallpaper's own mood, which bleeds into the ambient light behind the poster and cross-fades over
  1.8s when the quote changes.
- **Editorial furniture.** A running head (QUOTEWALLS · date) over a hairline, a superscript tally on
  *Saved*, and a 60sp serif folio that rolls like an odometer as the wheel turns.
- **Two voices, no third.** Manrope at 700/800 for everything you operate — tabs at 25sp, the
  author at 32sp, sheet options at 44sp. Cormorant serif for everything that is *said*: prompts,
  empty states, captions. Real variable-font weights, set through `FontVariation`.
- **The poster is a card on a wheel.** 72% of the width, 28dp radius, a 1dp paper hairline at 8%.
  Neighbours roll 9° per page, sag along a parabola, shrink to .85 and fade to 28%. On launch the deck
  starts stacked and fans out to its seats. The art inside drifts 12dp behind the card (parallax) so the frame reads as a window.
- **Motion is slow and singular.** A 1.4s intro lift, a 900ms hero fade per tab, a 7s breathing
  ambient light, 700ms caption slides. Nothing bounces twice; nothing loops in your face.
- **Adaptive.** Landscape phones, tablets and unfolded foldables get two panes (controls left, wheel right); sheets cap at 560dp.
- **Every control is at least 48dp tall**, including the tab row, the category shelf
  thumbnails and the sheet options.

## The art engine

Every wallpaper is generated by `Art.kt` — no bitmaps shipped, no network. A render is:

```
ground gradient → soft light field (blurred layer) → focus spark
→ split tone → vignette → top scrim → grain → type block
```

A wall is a **place**, an **hour** and a few **words**, built far to near: sky, distant forms, air, near
forms, then lens and film on top. Each wall also carries a one-line *memory* ("Rain on the glass — dusk"),
shown under the name and on the poster.

1. **Scene** (16): water, ripples, city lights, horizon, aurora, far hills, eclipse, silk, bloom, ash,
   rain on glass, a window's light, stars, dunes, embers, an old light-struck photograph.
2. **Hour**: dawn, overcast, golden hour, dusk, night. Tints the palette and moves the light.
   *Auto* picks one that suits the scene (and changes on Remix).
3. **Depth**: *flat*, *layered* (ranges fall back into fog and mist) or *deep* (light shafts, lens flare,
   a huge out-of-focus foreground).
4. **Mood** (6): calm, hope, courage, reflect, longing, wonder, each with a second accent colour.
5. **Words**: layout (auto / lower / center / rail) and face (serif / sans / small caps).
6. Texture, grain, rule length and seeded jitter, so two of one mood are never twins.

Type is set to the largest size that fits its box, with a hairline rule above it, the author in
tracked caps, an optional category kicker, and a `QUOTEWALLS` mark at the foot. In `LOWER` the top
third is left empty because that is where the clock lives.

Renders are deterministic — `Random(text.hashCode() * 31 + seed)` — so the same quote and seed
always produce the same wall. Remix bumps the seed.

## Architecture

```
app/src/main/java/com/mood/wall/
├── MainActivity.kt   screens: welcome flow, home (discover / create / saved), sheets, gestures
├── Design.kt         ink palette, mood accents, serif + caps type scale, theme
├── Art.kt            the renderer: render(spec, w, h) → Bitmap, plus the render cache
├── Quotes.kt         Spec/Mood/Pattern/Texture/Category, the quote library, analyze()
├── Store.kt          the local library: creations, saved, and the merges sync uses
├── Cloud.kt          Firebase auth (Google + email) and Firestore sync — optional, never required
└── Account.kt        the sign-in sheet

app/src/test/java/com/mood/wall/QuotesTest.kt   keyword classifier smoke test
scripts/changelog.py                            git log → release notes + CHANGELOG.md
.github/workflows/apk.yml                       test → build → changelog → release
```

`Spec` is the unit of everything: text, author, mood, pattern, texture, seed. It encodes to a
`|`-separated string for `SharedPreferences`, which is why saved walls survive restarts without a
database.

State lives in `SharedPreferences("mood")`: `favs` (encoded specs), `created` (your own walls, newest
first), `h` (auto-change hours), `target` (home/lock/both), `onlyFavs`, `last` (last rotation slot),
`name`, `email`, `onboarded`.

## Build

Requires JDK 17 and an Android SDK with platform 35.

```bash
git clone https://github.com/harshit-nimje/QuoteWalls.git
cd QuoteWalls
echo "sdk.dir=$ANDROID_HOME" > local.properties   # or open in Android Studio
gradle testDebugUnitTest assembleDebug            # wrapper jar is not committed
# app/build/outputs/apk/debug/app-debug.apk
```

`gradle wrapper` once if you want `./gradlew`.

## Releases are automatic

Every push to `main` runs `.github/workflows/apk.yml`, which:

1. reads `versionName` / `versionCode` from `app/build.gradle.kts`;
2. runs the unit tests and builds the debug APK;
3. uploads it as a workflow artifact (90 days);
4. generates release notes from commits since the last tag, grouped by
   `feat` / `fix` / `perf` / `refactor` / `docs` / `ci` … (`scripts/changelog.py`);
5. publishes a GitHub release tagged `v<version>-b<run>` with the APK attached;
6. prepends the same entry to `CHANGELOG.md` and commits it back with `[skip ci]`.

No manual tagging, no release notes to write. Write commit subjects in the conventional style
(`feat: …`, `fix: …`) and the changelog writes itself. Full history: [CHANGELOG.md](CHANGELOG.md).

## Publishing

The build is publish-ready as it stands: signed release APK, an account flow that can be created,
reset and deleted in the app, a privacy policy at [docs/privacy.md](docs/privacy.md), and no
permission it does not need (`SET_WALLPAPER`, plus `INTERNET`/`ACCESS_NETWORK_STATE` for optional
sync only).

**Secrets.** Every push to `main` builds a signed release. Set these in *Settings → Secrets and
variables → Actions*; the workflow passes each to Gradle, and a missing one leaves that feature off
rather than breaking the build:

| Secret | What it is |
|---|---|
| `KEYSTORE_BASE64` | the release keystore, `base64 -w0 release.jks` |
| `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` | that keystore's three values |
| `FB_API_KEY`, `FB_APP_ID`, `FB_PROJECT_ID` | the Firebase Android app's config |
| `FB_BUCKET` | optional, only if the project has a storage bucket |
| `GOOGLE_WEB_CLIENT_ID` | the **Web** OAuth client id, not the Android one — Credential Manager needs it |

Locally, the same values go in `local.properties` as `firebase.apiKey`, `firebase.appId`,
`firebase.projectId`, `firebase.storageBucket`, `google.webClientId`, plus `KEYSTORE_PATH` in the
environment for a signed release.

**Firebase console, once:**

1. Authentication → Sign-in method: enable **Email/Password** and **Google**.
2. Project settings → Your apps → the Android app: add the SHA-1 of the release keystore
   (`keytool -list -v -keystore release.jks`). Google Sign-In fails without it, silently.
3. Firestore → Rules: a signed-in user may read and write only their own document.

```
match /users/{uid}/{doc=**} {
  allow read, write: if request.auth != null && request.auth.uid == uid;
}
```

4. Firestore → create the database in production mode; the app needs no indexes.

**Before a store listing:** bump `versionCode`/`versionName` in `app/build.gradle.kts` (the workflow
tags `v<version>-b<run>`), and link the privacy policy from the listing.

## Privacy

The app asks for no account and works fully offline. Nothing leaves the device unless you sign in:
then your saved and created walls — as specs, not images — are stored under `users/{uid}` in your own
Firebase project, readable by nobody else. No telemetry, no analytics, no ads. Signing out stops the
sync; the local library stays on the phone. Network permission exists only for that sync.

## Fonts

- **Cormorant** — SIL Open Font License 1.1 (`assets/OFL-cormorant.txt`)
- **Manrope** — SIL Open Font License 1.1 (`assets/OFL-manrope.txt`)

Both are bundled as variable fonts and are set by weight axis at render time.

## Roadmap

All five are in as of 1.15.0. What each one turned out to be:

- [x] **Cloud sync of saved walls** — this was already wired when the box was written: `Cloud.kt` pushes and
  pulls through Firestore under `users/{uid}`, `syncNow()` merges both ways on sign-in, and the account sheet
  says when the build has no credentials. The box was stale, not the feature.
- [x] **Light mode: paper ground, ink type** — one switch in Account. The whole app is built from `Ink` (the
  ground) and `Paper` (what is written on it), so the theme is those two inverted, plus the three surfaces that
  used to be hardcoded dark. The status and navigation bars follow it.
- [x] **Widget: today's wall** — a 2×3 poster on the home screen, one render a day seeded by the day, drawn by
  the same `render()` through `goAsync()` so the update never blocks the broadcast. Tap it to open the app.
- [x] **Share sheet for a rendered poster** — *Share* in the full-screen view writes the poster into
  `Pictures/QuoteWalls` and hands MediaStore's own `content://` URI to the chooser: no file provider, no
  permission, no second copy.
- [x] **Signed release builds** — also already wired: the workflow decodes `KEYSTORE_BASE64`, passes
  `KEYSTORE_PATH` and the three passwords to `assembleRelease`, and `build.gradle.kts` falls back to debug
  signing on a fresh clone.

## License

No license file yet — treat the code as all rights reserved until one is added.
The bundled fonts keep their own OFL terms.

The app's privacy policy is [docs/privacy.md](docs/privacy.md): what stays on the phone, what a
signed-in account stores, and how to delete it.
