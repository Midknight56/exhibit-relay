# Job ER-AI-2: Exhibit Relay AI answer schemas, prompts, plain code checks and cloud bodies

Worktree: `C:\Users\adria\projects\exhibit-relay-ai` (branch `er-ai`). Write only the files named below.
Another job (ER-LOGIC-1) writes the register logic in another worktree at the same time, so never create or edit
its files (`shared/logic/records.ts`, `numbers.ts`, `duplicates.ts`, `unknowns.ts`, `cardValues.ts`, `places.ts`,
`history.ts`, `csv.ts`, `roundTrip.ts`, `tiles.ts`, `shared/rules/register_rules.json`, `shared/fixtures/intake/`).

## Read first (read only; never edit these)

- The spec: `C:\Users\adria\projects\shipatonv2-fb-lead\docs\contest-plans-2026-11-16\firebase-buildhybridai-2026\SPEC-EXHIBIT-RELAY.md`
  (sections 4, 5, 6 "Values from the card", and 9 items 3 and 4 are this job). Every product decision is there.
  Do not invent behaviour.
- The record schemas in this worktree (do NOT edit them): `shared/schemas/*.schema.json`, `domain_enums.json`,
  `shared/tables/device_only.json`.
- Style models from a finished app (read only): `C:\Users\adria\projects\return-witness\shared\schemas\ai\`,
  `...\shared\prompts\`, `...\shared\logic\aiChecks.ts`, `...\shared\logic\cloudBody.ts`,
  `...\shared\ai_structure.test.ts`, `...\shared\fixtures\ai\`.

## Files you write (only these)

| What | Path |
| --- | --- |
| AI answer schemas, one per feature of SPEC section 5 (F3 is not used) | `shared/schemas/ai/f1_card_text.schema.json`, `f2_fields.schema.json`, `f4_description.schema.json`, `f5_pairs.schema.json` |
| Prompts | `shared/prompts/f1_card_text.txt`, `f2_fields.txt`, `f4_description.txt`, `f5_pairs.txt` |
| AI rules table (limits, each with its source) | `shared/rules/ai_rules.json` |
| Plain code checks of each answer | `shared/logic/aiChecks.ts` |
| Donor line removal (the lines the person marked) | `shared/logic/donorLines.ts` |
| Cloud bodies (what goes up for F2 fallback, F4, F5) | `shared/logic/cloudBody.ts` |
| Fixtures | `shared/fixtures/ai/f1_texts.json` (12 invented answers, good and bad), `f2_cards.json` (30 invented card transcripts with model answers and the expected checked fields), `f4_drafts.json` (12 good and 12 bad drafts with their input fields), `f5_batches.json` (6 batches with model answers, good and bad pairs) |
| Tests | `shared/logic/aiChecks.test.ts`, `donorLines.test.ts`, `cloudBody.test.ts`, `shared/ai_structure.test.ts` |

## Rules that bind

- Prompts: `f2_fields.txt`, `f4_description.txt` and `f5_pairs.txt` hold the SPEC section 5 prompts WORD FOR WORD
  (placeholders `{transcript}` and `{fields}` kept; F5 gets a `{records}` placeholder at the end). `f1_card_text.txt`
  follows the same plain style: copy every written word on the card exactly, in reading order, add nothing.
- NO NUMBER HARD CODED in logic: the batch size (60, also the Remote Config key `batch_max`), text lengths and field
  lengths all come from `shared/rules/ai_rules.json`, each row with `value` and a word for word `source` (SPEC
  section, or schema file and field). `ai_structure.test.ts` fails on a row with no source and on a bare number
  literal other than 0 and 1 in `aiChecks.ts`, `donorLines.ts` or `cloudBody.ts` (comments may hold numbers).
- F1: schema; text not empty after trim; the result is only a proposal the person confirms (return `{proposal}`;
  nothing is saved here).
- F2: for each of the 5 fields, the quote must be a word for word part of the transcript and the value must equal
  the quote after number and date normalising (a date such as `4 June 1987` equals `1987-06-04`; a number equals its
  quote with a leading `No.` or `#` removed); else that field is left blank (`{value: '', quote: ''}`). A value with
  an empty quote is blanked. `donor_present` true is kept only if the transcript holds at least one line, else
  false. Declare the small normaliser you need in your own file (do not import ER-LOGIC-1's files).
- F4: every number and every date in the draft must appear in the input fields; any capitalised word that is not the
  first word of a sentence and is not in the input fields refuses the draft; a draft that passes is returned with
  state `draft` only (a person approves later). A refused draft returns a reason code, not words.
- F5: both ids of each pair must be in the batch; `quote_a` and `quote_b` must be word for word parts of record a and
  record b (number, name or description); a pair where a is the same id as b is dropped; pairs are candidates only
  (return them with kind `candidate`, never merge anything).
- Donor lines (SPEC sections 4 and 5, test 4): `removeDonorLines(transcript, donorText)` removes every line the
  person marked, matching lines with case, spaces and punctuation ignored; it returns the cleaned text. A test proves
  a marked line with small spacing or case changes is still removed.
- Cloud bodies: `cloudBody()` per cloud feature builds exactly what is sent. F2 fallback holds only the cleaned
  transcript and throws without `consent: true`. F4 holds only the approved fields (number, object name, date
  received, description, location note), never `donor_text`, `donor_present` or any picture field. F5 holds at most
  the batch size of records with only id, number, name and description. Tests prove `donor_text`, every donor line
  text, `photo_local_id`, `image` and `picture` never appear in any body (search the JSON string), and that F1 has no
  cloud body at all (F1 is ONLY_ON_DEVICE: calling it throws).
- Invented data only: no real museum, donor, maker, brand or person names (donor lines use clearly made up names
  such as "Given by A. Sample").
- Allowed imports: node built ins, `ajv`, `ajv-formats`, `vitest`, and files inside `shared/` that you write or that
  already exist.

## Red test first

Write the tests first (an F2 quote not in the transcript blanked, an F2 value that differs from its quote blanked, an
F4 draft with a new number refused, an F4 draft with a new name refused, an F4 draft with a new date refused, an F5
pair with an unknown id dropped, an F5 quote not in its record dropped, a marked donor line kept out of the F2 body,
F2 body without consent throwing, F1 cloud body throwing, a rules row with no source). Run `npx vitest run shared`
and save the failing summary line to `docs/jobs/ER-AI-2.red.txt`. Then write the code until they pass.

## Done check (from the worktree root)

```bash
npm run test:shared
npm run typecheck
```

Both pass. `git grep -n -I -E "[a-z] - [a-z]|—" -- shared/prompts shared/fixtures/ai` prints nothing.

## Must not

- Write outside the files named above (and `docs/jobs/ER-AI-2.red.txt`).
- Start any helper, sub agent or thread (no spawn_agent). Do all the work yourself.
- Commit. Leave the changes in the worktree; the lane reviews and commits.
