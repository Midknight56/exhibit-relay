# Keyboard open on tab screens, Android (25 Nov 2026)

320 x 568 dp, text at 200%, 24 dp status bar, 48 dp navigation bar, keyboard 260 dp from the bottom, model download bar.
Drawn on the PC with a stand in keyboard, not on a real phone. Test: `KeyboardTabsTest`.

| Screen | Page over the keyboard | Field |
| --- | --- | --- |
| Register, Register records in review, Places (add a place), History, Workspace name, Delete with a typed word | 181 dp (a quarter of the screen is 142) | whole above the keyboard |

No change to the app: the two tabs sit on one row and leave room. Control: with a 100 dp block added under the tabs, all
6 fail (81 dp).
