# Exhibit Relay

Exhibit Relay is a starting point for apps that work on the web and on phones.
Each app starts with a workspace.

## Judging criteria at a glance

Exhibit Relay is a hybrid AI app for the volunteer who keeps a small museum's records, built with Firebase AI Logic.
Gemini Nano reads intake cards on this device in Chrome and Android, Apple's on device model reads typed cards on
iPhone, and Gemini models in the cloud draft descriptions and compare a batch of approved records after you say yes.

**Technological Implementation:** "How well is the project built, and how effectively does it use Firebase AI Logic hybrid inference as part of the solution?"
Every model call goes through Firebase AI Logic, and each of the 4 features has its own inference mode. A card picture
is read ONLY_ON_DEVICE, because cards hold donor names. Card text to fields runs PREFER_ON_DEVICE. The first cloud card
read runs right after you press **Send**. Before any cloud fallback, plain code removes the donor lines the person
marked. The description draft runs PREFER_IN_CLOUD with an on
device version. The compare of a batch of records runs ONLY_IN_CLOUD from a queue that waits for signal. Plain code
owns everything that counts: every field keeps the exact card words it came from, a value that is not on the card is
refused, near same numbers such as 2026.14.3 and 2026-014-03 are grouped until you give one a new number or keep both,
and a draft that adds a number or date that is not in the record is rejected. Before a send, the app also holds any text that holds a donor line saved on this
device. App Check guards every call to the cloud model, and only a signed in user (a guest counts) can reach it: a call
with no token got HTTP 401, a call with a token got HTTP 200. Proof: 29 of 29 Firestore rules tests pass, and 21 of 29
fail against a rules file that allows everything; web unit 368, shared logic 152, Android app 418 and kit 324, and
browser tests 316 pass. The 15 gates pass, with 0 failures.

**Design:** "Does the project deliver a complete, coherent product experience, not just a technical proof of concept?"
It is a whole app on web, Android and iPhone: a first run tour, workspace setup with a numbering pattern, a home with
four counts, card capture by picture or by typing, a review desk with the card on one side and its fields on the
other, a source view for every field, duplicates with Keep both, Merge and Give new number, rooms and shelves,
unknowns, a register you can filter and export as CSV, JSON or PDF, import of an old list with every bad row listed,
an append only history, the on device model status, a preview of exactly what will leave the device, and a ledger
of which side answered. The look is an accession ledger: every record wears a string tag with its number. 22 screen
views at 6 sizes, 132 in all, pass an automatic layout check, 44 pass an accessibility check with 0 faults, and 23
screens still fit at 320 px with text at 200%.

**Potential Impact:** "Does the project make a credible, specific case for solving a real problem for a real audience, and does the solution address it based on what's demonstrated?"
It is for the volunteer registrar of a small museum. Objects arrive in boxes with paper intake cards, and the cards
hold donor names. A number written twice, a card with no object, or an object with no date turns into a record
nobody can trust. The app reads each card, links the card, its object and its shelf, and says plainly what is wrong:
"Similar numbers", "No date", "No donor line". An old spreadsheet comes in with each bad row listed and its reason,
never dropped. The need is wide and the hands are few. In the national Heritage Health Information survey, "The top
need, cited by 67% of institutions, was for finding aids/catalogues (which includes inventorying and/or cataloguing of
collections)" ([IMLS, Protecting America's Collections](https://imls.gov/sites/default/files/publications/documents/imls-hhis-report.pdf), February 2019). The U.S. Government Accountability Office
estimates that 25 percent of museums have no paid staff working full time ([U.S. GAO report](https://files.gao.gov/reports/GAO-26-108485/index.html), 10 March 2026).
We ran it on a real public record: The Metropolitan Museum of Art's object 62.18.1, "Watch stand", credit line
"Rogers Fund, 1962" ([the Met record](https://www.metmuseum.org/art/collection/search/9748)). Typed as a card, its number, name and description were found on this
device, each shown with the card words it came from. **Date received** stayed empty, with the plain note "No date on the card."

**Quality of the Idea:** "Is this a creative, non-obvious use of Firebase AI Logic, and does the team show genuine understanding of the problem space?"
Unknown stays unknown. The model never fills a field with words that are not on the card, and the app never invents
where an object came from. The donor's name is the most private line on the card, so the picture is read only on this
device and the donor line never syncs: the synced card says only that a donor line exists. Text goes to a cloud
model only with the marked donor lines taken out, and only after you see the exact words and say yes.

## Build it

Clone the app repository and open a terminal in the clone. The web and Android kit source is already included.

```sh
git clone <app-repository-url> exhibit-relay
cd exhibit-relay
npm ci
npm --prefix web ci
```

For the web build, copy `.env.example` to `.env.local` in the app root and fill in your Firebase project and App Check settings.

```sh
npm --prefix web run build
```

For Android, install JDK 17 and the Android SDK for API 37. Set `ANDROID_HOME` to the SDK location or set `sdk.dir` in `android/local.properties`.
Put your Firebase Android settings file at `configs/exhibit-relay/google-services.json` in the app checkout (copy `google-services.example.json` from that folder and fill it from your Firebase project). Without it, an Android build stops with one line naming that folder.
To use a different directory, pass `-Pexhibitrelay.configs=<absolute-directory>` to Gradle.
Keep these local settings files out of Git.

Build the debug app from the `android` folder.

```sh
cd android
./gradlew :app:assembleDebug
```

In PowerShell:

```powershell
Set-Location android
.\gradlew.bat :app:assembleDebug
```

Run `npm run test:shared`, `npm run typecheck`, and `npm run test:rules` from the app root to check the shared code and access rules.
The access tests use the Firestore emulator and need Java 21 or newer.

### iPhone

You need a Mac with Xcode (built and tested with Xcode 27.2) and XcodeGen (`brew install xcodegen`). The Xcode
project is not in the repo. XcodeGen makes it from `ios/project.yml`. The app needs iOS 26.0 or newer.

Firebase config: the real `GoogleService-Info.plist` is never in the repo. Copy the example, then fill it from your
own Firebase project (Project settings, Your apps, an iOS app with the bundle id `com.midknightltd.exhibitrelay`):

```sh
cp ios/Config/GoogleService-Info.example.plist ios/Config/GoogleService-Info.plist
```

A build step copies that file into the built app. Without it the app still builds and opens, but Firebase does not
start, so no model answers and the app shows that no model is ready.

Make the project, then run the tests on a simulator:

```sh
cd ios
xcodegen
xcodebuild test -project ExhibitRelay.xcodeproj -scheme ExhibitRelay -destination 'platform=iOS Simulator,name=iPhone 17'
```

To run it, open `ios/ExhibitRelay.xcodeproj` in Xcode, pick the `ExhibitRelay` scheme and an iPhone simulator, and press Run. The
on device model is Apple Foundation Models, so on device answers need a device with Apple Intelligence turned on.

## An app's own shared files

Put app text in `shared/tables/strings.domain.en.json`, app events in
`shared/tables/events.domain.json`, and app workspace fields in
`shared/schemas/workspace_fields.schema.json`.
The shell reads these files along with its own. A text key, event name, or
workspace field name can appear only once across the shell and app files.

## Personal scan

An app can scan text on the device before sending it to a model or syncing it.
The web scan checks app values, then app code rules. The Android shell also
checks its email and phone rules before the app code rules.

Add rules to the app's `shared/tables/personal_codes.json`. The shell ships an empty list.
This example finds a code of 5 to 8 characters with two leading letters and a digit
in the third position. It skips flight numbers with the form `AC123`.

```json
[
  {
    "name": "booking",
    "pattern": "\\b[A-Z]{2}[0-9][A-Z0-9]{2,5}\\b",
    "allow": ["AC[0-9]{3}"]
  }
]
```

Patterns ignore letter case. They support printable ASCII literals, character classes
and ranges such as `[A-Z0-9]` or `[^0-9]`, ASCII word boundaries (`\b`), groups
(`(...)` and `(?:...)`), alternatives (`|`), and repeats (`{m}`, `{m,n}`, `+`, `*`, and `?`).
Escape pattern punctuation to match it literally, and double each backslash in JSON.
Flags, lookarounds, named groups, backreferences, wildcards, anchors, class intersections,
and repeat modifiers are outside the subset. Every pattern must consume at least one character.
The optional `allow` list skips a candidate only when a rule matches the entire candidate.
The scan continues looking for other candidates. Code findings appear in table order.

The web shell imports the table in `web/src/ai/hybrid.ts`. Pass `personalValues`
to `createHybrid` in `web/src/app/core.ts`. It is a function that returns the
current values, such as names entered during this session. The preview and
cloud call read it when they check the text. For a custom send path, pass the
text, current values and imported table to `assertNoPersonal(text, values, codes)`.

The Android shell reads the table from the app's shared assets in `Core.kt`.
Call `core.whatGoesUp.deny.setValues(values)` when the app's personal values
change. Pass the full current list, or an empty list to clear it. Android
checks these values before the send preview and when recording a queued send.
For a custom send path, call `core.whatGoesUp.deny.assertClean(payload)` before
sending. When adding a rule in Kotlin, pass its exceptions as `DenyRule.allow`.

Both platforms ignore case, spaces and punctuation when checking values.
Values under five letters or digits match as whole words. A value with four
or more digits can also match a whole digit run. A value with seven or more
digits can match inside a longer run. A space, dot, hyphen or slash can join
two digits in a run.

Maintainer note, a judge can skip this: `npm run gates` runs this check with the other release checks.

### Chart colours

In `shared/tables/theme.json`, add `series` next to the colour roles for a palette under `palettes`.

```json
"series": {
  "light": ["#006152", "#8B3472"]
}
```

Each list has 2 to 8 distinct `#RRGGBB` colours in chart order. Each colour must
have at least 3:1 contrast against the palette's `surface` in the mode where it
is used. Draw the chart on that surface. The tool checks every palette.

Add a `series.dark` list to set dark mode chart colours. When it is absent, dark
mode uses `series.light`, which must then pass on both surfaces. When the
palette has only light roles, both modes use the light surface.

When `series` is absent, each mode takes `accent`, `main`, `text`, and
`second_text` in that order. This starts with the palette's brand colours and
adds its strong foreground colours. `error` is left out, because a slice is not
an error. The shell skips repeats and colours below 3:1. If only one remains, it
adds a second shade: `text` mixed 40% towards `surface` (less if 40% falls under
3:1), so the two slices can be told apart.

- Web charts use `var(--series-1)` through `var(--series-N)`. Read
  `themeValue('--series-count')` for the active list length.
- Android charts call `AppTheme.seriesColors()` inside a composable to get the
  active list in chart order.
