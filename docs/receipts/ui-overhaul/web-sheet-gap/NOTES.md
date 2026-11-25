# Exhibit Relay web: room above a sheet's title

A sheet's title sat 2 px under the header row (6 px at 320 px with text at 200%, right under "Saved here"). It now keeps
the standard 12 px gap. `er-sheet-gap.spec.ts` measures it on four sheets at both sizes, and failed first.

Pictures, before beside after (Workspace details, Older workspaces): `320-text200-before-after.png`,
`390-light-before-after.png`, `390-dark-before-after.png`.
