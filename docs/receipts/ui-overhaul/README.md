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
