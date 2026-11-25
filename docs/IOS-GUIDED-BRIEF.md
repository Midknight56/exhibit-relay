# ER iPhone guided device reads: brief (25 Nov 2026)

Work only in this worktree (`/Users/adrian/projects/er-guided`, branch `ios-er-guided`). Commit locally. Do not push.
Name no AI tool in commits. No attribution lines. No dashes in user facing text.

## The fault

On a real iPhone the device model (Apple FoundationModels) answers plain text questions with a bare JSON array or a
```json code fence, not the object the app asks for. ER parses with `LogicJSON(json: text)` and fails:
- f1_card_text: `ios/ExhibitRelay/Data/RegisterAI.swift` near line 151
- f2_fields: near line 201
- f4_description: near line 269

## The fix (same as Return Witness, branch ios-rw-guided commit 705d803 in /Users/adrian/projects/rw-guided)

Read these first and copy the pattern:
- `/Users/adrian/projects/rw-guided/ios/ReturnWitness/Data/GuidedAnswers.swift` (@Generable answer types)
- `/Users/adrian/projects/rw-guided/ios/ReturnWitness/Data/RentalAI.swift` (`answerJSON` tolerant parse, `readOnDevice<T: Generable>`)
- `/Users/adrian/projects/rw-guided/ios/ReturnWitnessTests/DeviceAnswerShapeTests.swift` and `GuidedAnswerTests.swift`
- The kit router: `router.run(spec, prompt:, generating: T.self) { check }` (HW, Chalk and CMH use it).

1. Add @Generable answer types for f1, f2, f4 whose JSON matches what the existing rule checks
   (`rules.checks.checkF1`, the f2 check, `checkF4`) accept. Read `shared/rules` schemas for the exact keys.
2. Device reads ask with `generating:`; the same checks then run on the value's JSON.
3. Safety net for every plain parse (cloud, older OS): trim, take off a code fence, put a bare array under its list key.
4. RED FIRST: write unit tests with fenced and bare array answers in the shapes above. Show they fail on the old parse
   (keep a note of how you checked), then pass. Add a guided test with the fake backend (`GeneratedContent(json:)`).
5. Build with xcodebuild into `/Users/adrian/projects/build-er-guided` (derivedDataPath). The lane runs the simulator tests.
6. Write `docs/IOS-GUIDED-REPORT.md`: files changed, each call before and after, how red was shown.
