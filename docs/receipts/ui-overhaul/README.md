# UI overhaul receipts: Exhibit Relay

Branch ui-overhaul, 24 Nov 2026. Pictures from the real app, light and dark.

## The number tag (his point: the number ran left into the ring and dot)

| Picture | What |
| --- | --- |
| tag-web-phone-light-S6.png, tag-web-phone-dark-S6.png | Object record, phone 393 px |
| tag-web-phone-light-S8.png, tag-web-phone-dark-S8.png | Duplicates, two tags with the oxblood ring |
| tag-web-phone-light-S11.png, tag-web-phone-dark-S11.png | Register |
| tag-android-light.png, tag-android-dark.png | Android record card, plain and duplicate |

The board's spacing (ring with margin-right -10px, name at a fixed 22 pt) put each name 13 px (web) and 13 dp (Android)
left of its number: web/tests/e2e/er-tag-align.spec.ts and android ErLookTest failed on it. Now the ring sits at the
content edge, the paper starts 4 under the ring, and the name starts where the number starts (35 in).

The headers, chips, tab bar and buttons in these pictures are still the old shell. They change when the kit's shared
parts land.

## Exhibit Relay parts (branch ui-er-parts)

| Picture | What |
| --- | --- |
| parts-web-phone-light-S5-indexcard.png, parts-web-phone-dark-S5-indexcard.png | Review card: the card text as a ruled index card, the donor line tinted with a lock |
| parts-web-phone-light-S11-ledger.png, parts-web-phone-dark-S11-ledger.png | Register: one ruled card, tag and status on one line |
| parts-web-phone-light-S8-string.png, parts-web-phone-dark-S8-string.png | Duplicates: the tags on one string through their rings |

Full page pictures: the fixed tab bar shows once, at the first screen height. Check: web/tests/e2e/er-ledger.spec.ts
(red on main 018a9f5: 8 of 8 failed; green after).

## The kit frame (branch kit-frame)

| Picture | What |
| --- | --- |
| frame-web-phone-{light,dark}-{S3-home,S11-register,S6-object,S19-more,S22-ledger}.png | Web: the two-row header (Back or the app name, with the two chips and their icons), the large title, the tab bar with icons |
| walk-android-light/step-1.png to step-14.png, walk-android-dark/step-1.png to step-14.png | Android: the whole judge walk, light and dark |

Still to come on Android: the index card, the ruled Register list and the Duplicates string (web has them), and the More
rows as list rows.

## Android parts (branch android-parts)

| Picture | What |
| --- | --- |
| walk-android-{light,dark}/step-3.png | Review: the card text as a ruled index card |
| walk-android-{light,dark}/step-8.png | Duplicates: the two tags on one string through their rings; the Record picker as one field |
| walk-android-{light,dark}/step-10.png | Locations: both pickers are one field with one border and a down arrow |
| walk-android-{light,dark}/step-12.png | Register: the ruled list, the tag and its status on one line |
| walk-android-{light,dark}/step-14.png | More: the rows are list rows with a chevron |

## The full set (branch kit-2aebcdb)

Every screen, light and dark, at a normal phone width and at 320 wide with text at 200%.

| Folder | What |
| --- | --- |
| final/web/390/{light,dark}/ | 22 web screens at 390 x 844 |
| final/web/320-text200/{light,dark}/ | the same at 320 x 568, every text size doubled |
| final/android/393/{light,dark}/ | 18 Android screens at 393 dp |
| final/android/320-text200/{light,dark}/ | the same at 320 dp with font scale 2 |

Checked in these pictures: the header with Back and the status chips, serif titles, the Register file actions as rows
in one card with a dashed edge when off, the Register status dropping whole under the tag on a narrow phone with large
text (it was squeezed to "Sta tus" before the fix), and the Review title without a focus box.

## Chip check and tour (branch chip-check)

final/android/{393,320-text200}/{light,dark}/01-tour.png and 17-what-goes-up.png were retaken: the chosen chip
shows a check icon (it was the letter v), and the tour's first page has no small app mark above its title, as on web.

## Kit d5b6f30 carried (branch kit-d5b6f30)

The full set in final/ was retaken: chips that wrap under the app name start at the content edge, every select draws
the kit's down arrow (11 selects on web), the chosen chip shows a check icon, the app mark is a tile, icons are 11 + 11
x the text size. The Android pictures use touch mode, no press ripple and no keyboard focus, so a tab shows no grey
patch left by the test runner's last press.

## Kit ea5b6cc carried (branch title-fit)

The kit's title fit (a title shrinks until its longest word fits) replaces the ER-only rules: no title breaks inside a
word at 320 wide with text at 200%. The tab padding comes from the kit too. The full set in final/ was retaken.
Checked by walking every screen: web `web/tests/e2e/er-title-words.spec.ts` (Range of each title word, one line) and
Android `TitleWordsTest` (no line of a large text ends inside a word, 18 screens at font scale 2.0). The web test failed
first with "workspace", "Duplicates" and "Unknowns" before the fit.

## iPhone (branch ios2-er-ui)

Each picture has four parts, left to right: the board at 390 pt in light, the simulator in light, the board in dark, the
simulator in dark. The simulator is an iPhone 17 size device on iOS 26, launched with `-fresh -fakeModel -offline
-uiTest boardData -screen <name>` (a workspace with one card, an approved record, a near duplicate and a third record).
Offline is why the chip says "Offline" where the board says "Online".

| Screen | Picture | 320 pt, text near 200% (light) |
| --- | --- | --- |
| 01 Review card | ios-review.png | ios-320-review.png |
| 02 Duplicates | ios-dup.png | ios-320-dup.png |
| 03 Object record | ios-object.png | ios-320-object.png |
| 04 Register | ios-register.png | ios-320-register.png |

What the pictures show: the kit shell parts carried (header with Back and the two chips, icon font, tab bar); Newsreader
for titles and names, Public Sans for words and controls, Courier Prime for numbers and card text (bundled from the
Android files, with their licences); the brass dark palette; the accession tag; the card text as a ruled index card with
the donor line tinted and locked; two tags on one string; the Register as one ruled list with the status as a chip, and
its file actions as rows.

Checks: `FontTests` (red first: 13 issues), `TagAlignmentTests` (red first: 4 of 4 failed), `SectionTitleTests`,
`TagRingTests` (the ring on its backing, 3 to 1, light and dark), `ReviewScreenTests` and `RegisterLayoutTests` in the
iPhone targets. All were red before the fix.
The tag rules are the web and Android ones: the ring at the content edge, the paper 4 in, the number on the ring's centre
line, the name 35 in and within 2 pt of the number.

What differs from the board, on purpose:

- The donor line shows at the end of the card text, with its tint and lock. Marking a donor line takes it out of the
  card text and keeps it on the phone, so its place in the card is not kept.
- The hint "Tab moves to the next control. Enter approves the field in focus." is not on the iPhone: it has no keyboard
  focus ring to explain.
- On a proposed field, Approve saves the field as proposed, which is what Edit then Approve does with the words
  unchanged (the same `reviewField` call). The seed for these pictures runs Find fields (`-findFields`).
- The header's lead is Back everywhere. On the register's first screen it closes the register; on deeper screens Close is
  kept beside Back (the register walk taps it).
- The Object record keeps its editable Number, Object name and Description fields under the tag, and shows Move beside
  View sources (the board shows History there; History is a Register button).
- Tapping a tab on the Register or the Object record leaves the register for that tab.

### App icon and the header mark (branch ios2-er-icon)

| Picture | What |
| --- | --- |
| ios-home.png | The board's icon (left), then Home in light and dark: the header mark is the app's icon as a tile |

The home screen icon is the board's icon (`exhibit-relay-icon.svg`), no longer the shared four squares. `ios/tools/app_mark.py`
keeps the vector in the `AppMark` image set and drops the metadata block. Launch the debug app once with
`-renderIcon <path>/icon-1024.png` to draw the 1024 picture, opaque, from it. `AppIconTests` (red first: no image set)
and the kit's `AppTileTests` check the set, the 1024 size without alpha, and that no credential words are left in the
files. The board has no tab screen header, so the tile is the only place the mark shows in the app.

Two small points from the board, made on this branch: "Fields" is the serif heading, and the Register puts Import,
Locations and History above Filter (`RegisterLayoutTests`, red first).

### Large text walk (branch ios2-er-walk)

`AccessibilityWalkTests` walks every tab and 21 screens at the largest accessibility text size in dark mode, on the iPhone
SE size simulator and on the iPhone 17 size one. It checks cut text, texts over each other, a word broken across lines,
anything running off the side of the screen, buttons under 44 points, controls with no name, and buttons that no swipe
reaches. It opens the `boardData` scenario so the new Review, Duplicates, Object and Register screens have their data.

| Picture (before left, after right) | What the walk found |
| --- | --- |
| ios-walk-S06.png | Object record: the header rows touched and overlapped. The header now keeps its whole height |
| ios-walk-S22.png | Ledger: the count labels broke inside words ("devi ce"). At the largest text the counts sit in a column |
| ios-walk-status.png | Status sheet: the chips and words ran off both sides of the screen, and `wifi.slash` (an Apple symbol the icon font does not have) stopped the debug app. It uses the kit's signal chip and the chips stack |
| ios-walk-S21.png | What goes up: the Model and Sync switch had no name |
| ios-walk-S05.png | Review: the dashed picture box wraps its words whole |

Also fixed: a tag read as a bare number (it reads "Number, 2025.3.1"), a History row read as a bare number (the name and
its value read together), and the Review card's text, which is read as one block. `IconNamesTests` (red first) checks
every icon name in the code against the icon font and that no screen asks for an Apple symbol.

Test blind spots fixed: the buttons under a full screen cover (Home's) were counted as unreachable; the walk now looks at
the sheet alone (`sheet.host`). Nothing running off the side of the screen is a new check. A combined element and its own
child text are not judged as overlapping (1.5 points of slack).

One named skip: two texts both inside the Review card (`card_review.index_card`). Selectable text keeps UIKit's insets in its
accessibility frame, so two lines overlap by 15 points there, while on screen the lines are apart and every letter is
whole (ios-walk-S05.png).

