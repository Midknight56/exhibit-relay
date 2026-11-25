# Guided device reads in Exhibit Relay

## Calls before and after

| Call | Before | After |
| --- | --- | --- |
| `f1_card_text` | The device returned plain text that went straight to `LogicJSON` and `checkF1`. | The device fills `CardTextAnswer` with `text`. Its generated JSON still goes through `checkF1`. |
| `f2_fields` | Device and approved cloud calls both returned plain text. The proposal checked the schema and verified the field evidence. | The device fills `CardFieldsAnswer` with the five `value` and `quote` pairs and `donor_present`. The approved cloud call still returns text and uses the tolerant parser. Both use the same proposal checks, retry rule and handling of refused values. |
| `f4_description` | Device and approved cloud calls both returned plain text that went straight to `LogicJSON` and `checkF4`. | The device fills `DescriptionAnswer` with `draft`. The approved cloud call still returns text and uses the tolerant parser. Both use `checkF4`, including when an unavailable cloud route falls back to a guided device draft. |
| `f5_pairs` | Cloud answers went straight to `LogicJSON` before the candidate checks. | Cloud answers use the tolerant parser before the same candidate checks. The parser puts a bare array under `pairs`. |

The parser trims surrounding whitespace and removes a complete Markdown code fence. It unwraps an array containing one answer object for F1, F2 and F4. Arrays of strings become lines in F1 or space separated text in F4. F2 still requires the full object with its named fields. The app targets iOS 26.0, which supports guided generation. The parser covers every route that receives plain model output.

## Files changed

| File | Change |
| --- | --- |
| `ios/ExhibitRelay/Data/GuidedAnswers.swift` | Defines the guided answer types and shares answer validation between the guided and plain router calls. |
| `ios/ExhibitRelay/Data/RegisterAnswerJSON.swift` | Holds the feature identifiers and normalizes model output before validation. |
| `ios/ExhibitRelay/Data/RegisterAI.swift` | Routes the register reads and applies the same rules to their answers. |
| `ios/ExhibitRelayTests/DeviceAnswerShapeTests.swift` | Covers fenced and bare array replies against the shared rules. |
| `ios/ExhibitRelayTests/GuidedAnswerTests.swift` | Exercises the guided router and fake backend, which decodes the fixture using `GeneratedContent(json:)`. Includes a retry after the draft introduces a new date. |
| `ios/ExhibitRelayTests/RegisterAITests.swift` | Keeps the field retry fixture decodable as a guided value and exercises the tolerant parser in the approved cloud field and candidate flows. |

## Verification

I ran the answer shape tests before changing the parser. The test entry point delegated directly to the original `try? LogicJSON(json: text)`. All ten fixture cases failed. Fenced replies failed to decode and arrays failed the object checks. The macOS Swift Testing harness used the repository tests, logic and kit sources, with a resource path pointing at the worktree's `shared` directory.

With the fix, all ten fixture cases and the guided test passed in the macOS harness. The logs are `red-native.log` and `green-native.log` in the requested build directory.

I generated the Xcode project and invoked `xcodebuild test` and `xcodebuild build-for-testing` with `/Users/adrian/projects/build-er-guided` as Derived Data. Xcode could not connect to CoreSimulator or apply its nested package manifest sandbox. Using the iOS simulator SDK and cached dependency modules, I compiled the app's Swift module and type checked the three changed test suites. The simulator lane still needs to build the full app and run the iOS suites.

Git could write commit objects using a temporary index. The worktree index and HEAD lock failed with `Operation not permitted`, so the commit object was created with the current branch tip as its parent and the branch pointer stayed at that tip.
