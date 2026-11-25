# Exhibit Relay: three board points on web and Android

The iPhone already draws these. Web and Android now match the board.

| Point | Web | Android |
| --- | --- | --- |
| The Fields heading on the Review card is the serif title face at 20 (Newsreader). The picture and card text headings are labels. | Done. The two label headings are bold sans, Fields is serif 20. | Done for Fields (serif 20). Android already drew the other two as labels. |
| A proposed field shows Edit and Approve side by side. Approve is the filled button. Approve does what the app already did. | Done: Edit and Approve were already in one row. Approve is now filled and both carry their icon. The same `confirm` runs. | Not applicable. Android has no per field Edit or Approve. Its fields are always editable, with one Approve card at the bottom. Nothing changed. |
| The Register opens with Import, Locations and History as buttons in one row above Filter. | Done. The three list rows are now three icon buttons. They stack full width at large text, as the board does. | Done. The Import row left the list. Locations and History stay on Home too. A small compact button (tight padding, small icon) keeps the three in one row at 393 dp. |

Pictures, each with the board on the left, web in the middle and Android on the right:

| What | File |
| --- | --- |
| Review, 390 light and dark, 320 at 200% light and dark | `review-390-light.png`, `review-390-dark.png`, `review-320-text200-light.png`, `review-320-text200-dark.png` |
| Register, the same four | `register-390-light.png`, `register-390-dark.png`, `register-320-text200-light.png`, `register-320-text200-dark.png` |

The Android pictures come from the judge walk, which scrolls the screen. The Review picture shows the Fields heading and the proposed words. Android has no proposed field cards to show.

Tests, each red before the fix:

- Web `er-board-3.spec.ts`: Fields is Newsreader at 20 and the other headings are not; Edit and Approve share a row with Approve filled; the three Register buttons share a row, carry their icons and sit above Filter.
- Android `BoardPointsTest`: the Fields heading is the serif face at 20; Import, Locations and History are buttons in one row above Filter.
- Changed: web `er-ledger.spec.ts` expected Import, Locations and History as list rows. It now expects three buttons (at least 44 px tall) and keeps the file actions as rows.
