# Exhibit Relay web: sheet titles keep whole words

At 320 px with text at 200% two sheet titles split a word: "Workspac / e details" and "workspac / es" (Older
workspaces). A sheet's title now uses the same rule as a screen's title: its size steps down until the longest word
fits.

The earlier walk reported no split word. That was wrong: it opened the screens of the layout list only, not the sheets.
It now opens every sheet it can reach (workspace, account, delete, copy, restore, older workspaces, sync, model help,
What goes up) and checks every heading, at any word length. It failed first on the two titles.

The reason under Save on the Workspace sheet was cut only by the picture's bottom edge: the sheet scrolls, and the
walk now checks that the line can be scrolled fully into view.

Pictures, before beside after (title; reason scrolled into view; older workspaces): `320-text200-before-after.png`,
`390-light-before-after.png`, `390-dark-before-after.png`.
