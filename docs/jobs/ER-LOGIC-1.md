# Job ER-LOGIC-1: Exhibit Relay code only rules, the 60 intake records, CSV import and the round trip

Worktree: `C:\Users\adria\projects\exhibit-relay-logic` (branch `er-logic`). Write only the files named below.
Another job (ER-AI-2) writes the AI files in another worktree at the same time, so never create or edit its files
(`shared/schemas/ai/`, `shared/prompts/`, `shared/rules/ai_rules.json`, `shared/logic/aiChecks.ts`,
`shared/logic/cloudBody.ts`, `shared/logic/donorLines.ts`, `shared/fixtures/ai/`).

## Read first (read only; never edit these)

- The spec: `C:\Users\adria\projects\shipatonv2-fb-lead\docs\contest-plans-2026-11-16\firebase-buildhybridai-2026\SPEC-EXHIBIT-RELAY.md`
  (sections 3, 4, 6 and 9 items 1, 2, 5 and 6 are this job). Every product decision is there. Do not invent
  product behaviour.
- The Firebase plan: `C:\Users\adria\projects\shipatonv2-fb-lead\docs\contest-plans-2026-11-16\firebase-buildhybridai-2026\build\lanes\EXHIBIT-RELAY-FIREBASE-PLAN.md`
  sections 1 to 4 (the numbering pattern lives in a `settings` record with id `numbering`; `unknowns` is derived on
  the device and never synced; unique numbers are plain code, not a rules check).
- The record schemas in this worktree (do NOT edit them): `shared/schemas/settings.schema.json`,
  `card.schema.json`, `object.schema.json`, `place.schema.json`, `history.schema.json`, `domain_enums.json`, and
  the sample records `shared/fixtures/logic/domain_records.json`. Your types and fixtures must match these schemas
  field for field.
- Style model from a finished app (read only): `C:\Users\adria\projects\return-witness\shared\logic\` (for example
  `counts.ts`, `revisions.ts`, `rules_sourced.test.ts`, `returns.test.ts`) and
  `C:\Users\adria\projects\return-witness\shared\rules\return_rules.json` (every value carries its source).

## Files you write (only these)

| What | Path |
| --- | --- |
| Types for the records, from the schemas | `shared/logic/records.ts` |
| Number normalising and near same numbers | `shared/logic/numbers.ts` |
| Duplicate groups (same or near same number) | `shared/logic/duplicates.ts` |
| Unknowns: the missing proof list per object | `shared/logic/unknowns.ts` |
| Values from the card: a value must come from its quote | `shared/logic/cardValues.ts` |
| Places: one current place, a move writes history, no loops | `shared/logic/places.ts` |
| History: append only rows | `shared/logic/history.ts` |
| CSV export and import with the bad row list | `shared/logic/csv.ts` |
| Canonical JSON export and import (round trip) | `shared/logic/roundTrip.ts` |
| Workspace counts for the 4 tiles of S03 | `shared/logic/tiles.ts` |
| Rules table: every limit the logic uses, each with its source | `shared/rules/register_rules.json` |
| The 60 invented intake records (SPEC section 6, "Acceptance set") | `shared/fixtures/intake/box.json` (cards, objects, places) and `shared/fixtures/intake/expected.json` (every seeded duplicate group and every unknown) |
| Goldens for the other rules | `shared/fixtures/logic/numbers_cases.json`, `card_value_cases.json`, `place_cases.json`, `csv_cases.json`, `round_trip_cases.json` (new file names only; never edit `domain_records.json`) |
| Tests | `shared/logic/numbers.test.ts`, `duplicates.test.ts`, `unknowns.test.ts`, `cardValues.test.ts`, `places.test.ts`, `history.test.ts`, `csv.test.ts`, `roundTrip.test.ts`, `tiles.test.ts`, `intake.test.ts`, `rules_sourced.test.ts` |

## Rules that bind

- NO NUMBER HARD CODED in logic. Every limit (number length 1 to 40, name 1 to 120, description up to 2,000,
  card_ids up to 20, place label 1 to 80, history old and new up to 2,000, the import row cap) is read from
  `shared/rules/register_rules.json`. Each row has `value` and `source`: the SPEC file name and section, or the
  schema file and field, quoted word for word. `rules_sourced.test.ts` fails on a row with no source, and fails if
  any logic file (not tests) holds a bare number literal other than 0 and 1 (scan the text; comments may hold
  numbers).
- Numbers (SPEC section 6 "Near same number"): `normalise(n)` trims, ignores case and spaces, treats `.`, `-` and
  `/` as one separator, drops leading zeros in each part, reads letter O as digit 0 and letter I or l as 1.
  `2026.14.3` and `2026-014-03` are the same; `2026.14.3` and `2026.14.30` are NOT. Exact same raw number and
  same normalised number are both reported, with a kind `exact` or `near`.
- Duplicates: groups of 2 or more objects in one workspace whose numbers match after normalising. Every object is
  in at most one group. Deterministic order (by normalised number, then id).
- Unknowns (SPEC section 6 "Required proof"): computed per object, never stored: `no_card` (no linked card id that
  exists), `no_date` (no linked card has a non empty `date_received` value), `no_place` (`place_id` null or not an
  existing place), `no_donor_line` (no linked card has `donor_present` true). The order is that enum order.
- Values from the card (SPEC section 6 "Values from the card"): `checkField(transcript, {value, quote})` returns
  the field when the quote is a word for word part of the transcript and the value equals the quote after number
  and date normalising (a date such as `4 June 1987` equals `1987-06-04`; month names in English only; a number
  equals its quote with a leading `No.` or `#` removed); else it returns `{value: '', quote: ''}`. An empty value
  with an empty quote is allowed. A value with an empty quote is never allowed.
- Places (SPEC "One place"): an object has at most one current place; `moveObject` returns the new object plus one
  history row with old and new place ids; a place whose parent is itself, or a move that would make a loop at any
  depth, is refused with a reason code.
- History: rows {id, target, action, old, new, at}; functions return a new list with one row appended; the old list
  is never changed (test with a frozen array).
- CSV (SPEC S11 and S12): export the register as CSV with a fixed header; import maps columns by a column map the
  person chose; every bad row comes back in a `bad` list with its line number and a reason code (missing number,
  number too long, name missing, unknown place, duplicate in file); nothing is dropped without a reason. A CSV with
  3 bad rows is a golden case. Quotes, commas and new lines inside cells survive.
- Round trip (SPEC "Round trip"): `exportJson(workspace)` writes canonical JSON (sorted keys, records sorted by id,
  no device only fields: `photo_local_id`, `image`, `picture`, `donor_text`, and no `unknowns`); `importJson` reads
  it back; export, import, export again gives byte equal text, with the same records, links and history.
- Tiles (S03): cards waiting (state `new` or `read`), records in review (status `draft` or `reviewed`), duplicates
  to check (number of groups), unknowns (objects with at least one unknown).
- The 60 records: invented objects, numbers, places and card words only: no real museum, donor, maker, brand or
  person names (donor lines use invented names that are clearly made up, for example "Given by A. Sample").
  Seed at least 6 duplicate groups (exact and near, including `2026.14.3` with `2026-014-03` and an O for 0 case),
  and every unknown kind at least 4 times, plus records with all proof. Include the happy journey of SPEC section 9
  item 7: a box of 6 cards, 2 with the same number, 1 with no date. `expected.json` lists the exact groups and
  unknowns; `intake.test.ts` proves every one is surfaced and nothing extra.
- Allowed imports: node built ins, `ajv`, `ajv-formats`, `vitest`, and files inside `shared/`. Nothing from the
  shell screens, the kit or the web.
- Times are ISO strings like the schemas (`2026-11-20T15:00:00.000Z`); compare them as strings of that one form.
- Fixtures validate against the schemas (a test runs ajv on every record in `box.json`).

## Red test first

Write the tests first: the 60 record set, number pairs that match and must not match, a model value not in the card
left blank, unknowns of each kind, a move twice with history, a place loop refused, a CSV with 3 bad rows, the round
trip byte compare, a rules row with no source. Run `npx vitest run shared/logic` and save the failing summary line
to `docs/jobs/ER-LOGIC-1.red.txt` (the files do not exist yet). Then write the logic until they pass.

## Done check (from the worktree root)

```bash
npm run test:shared
npm run typecheck
```

Both pass. `git grep -n -I -E "[a-z] - [a-z]|—" -- shared/rules shared/fixtures/intake` prints nothing.

## Must not

- Write outside the files named above (and `docs/jobs/ER-LOGIC-1.red.txt`).
- Start any helper, sub agent or thread (no spawn_agent). Do all the work yourself.
- Commit. Leave the changes in the worktree; the lane reviews and commits.
