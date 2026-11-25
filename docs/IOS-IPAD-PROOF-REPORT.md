# Exhibit Relay iOS and iPad proof report

`PhoneProofTests` captures the main screen and crops the attachment to the first app window. It converts the window frame from points to pixels using the screen scale. This captures the centered phone-sized window on iPad and uses the original screen capture when the window fills the display on iPhone. The proof attachment names and retention are preserved.

The two model proof tests skip before launch on simulators by default. Run the proof suite on a simulator with `TEST_RUNNER_PHONE_FAKE=1` in the `xcodebuild` environment to set `PHONE_FAKE=1` in the test runner and exercise the scripted answers. Run the proof suite on a connected device with the flag unset to use Apple’s on-device model.

## Verification

- XcodeGen generated `ios/ExhibitRelay.xcodeproj`. The proof source passed Swift 6 type checking against the iOS device and simulator SDKs in Xcode 27.2. The compiler emits a deprecation warning for `UIScreen.main`, which provides the screen scale to the UI test runner.
- The `build-for-testing` attempt used `/Users/adrian/projects/build-ip-exhibit-relay` for DerivedData. Xcode could not write SwiftPM manifest diagnostics to the shared user cache, so compilation stopped during package resolution. See `build.log` in that directory.
- CoreSimulator was unavailable in this session. The simulator paths and on-device crop still need runtime verification.
