# Exhibit Relay web: always ask, reasons under off buttons, text shown whole

| Found | Fix |
| --- | --- |
| What goes up offered "Do not ask again" for the description draft and the batch compare. They must ask every time, as on Android. A saved yes from that box let a queued compare job send by itself. | One rule (`web/src/ai/asks.ts`) for the sheet and the queue: field finding, the draft and the compare never offer it, and an old saved yes does not count for them. |
| Main buttons were off with no word why. | The app's own words show under Start on setup and Save on the workspace name ("Enter a workspace name.") and under Approve card on Review ("Add a number.", then "Add a name."). Save card on Capture stays as it was: the app has no words for it and the empty box sits right above it. |
| On the draft sheet, 284 px of the text to be sent sat to the side, behind a scroll (320 px wide). | The text wraps. |
| Word breaks and a cut model name at 320 px with text at 200%. | None found on web, on any screen of the layout list or What goes up. `er-large-text.spec.ts` now guards it, with a planted fault that it must find. |

Pictures, before above after (draft sheet, setup, review, workspace name):
`390-light-before-after.png`, `390-dark-before-after.png`, `320-text200-before-after.png`.

Tests added: `er-asks.spec.ts` (six cases, each failed first), `er-large-text.spec.ts`, a queue case in
`personal-send.test.ts` (failed first: the job ran once on the saved yes). Changed: `er-f2-sheet.test.ts` expected the
box for the description draft; it now expects it only for the model check.
