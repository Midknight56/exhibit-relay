# Exhibit Relay: kit carry, board icon, sentence case labels

What this branch does:

- Takes the shared kit at baec04b for web and Android. The kit's title fit step, its web fit measure and its look options come with it. Exhibit Relay sets none of the new options, so no screen moves.
- Makes the app icon from the board icon with the kit's icon tool. Android gets the adaptive icon, web gets the favicon, the install pictures and a manifest. The old hand drawn Android vector is gone.
- Android section labels were small capitals (FIELDS, LINKED CARDS, OBJECT RECORDS). They are now bold sentence case, as on the iPhone and the board. Web already matched.

Pictures:

| What | File |
| --- | --- |
| Android screens before and after, 393 light | `android-before-after-393-light.png` |
| Android screens before and after, 393 dark | `android-before-after-393-dark.png` |
| Android screens before and after, 320 wide with text at 200%, light | `android-before-after-320-text200-light.png` |
| The board icon beside the web icon, the maskable web icon and the Android icon under a round mask | `icons-android-web-vs-board.png` |

Web screens do not change in this branch, so there are no new web pictures.

Test added: `LabelCaseTest` (Android). It failed on the old capitals and passes now.
