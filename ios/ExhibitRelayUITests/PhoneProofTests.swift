import UIKit
import XCTest

/// On-device model proof for a connected iPhone or iPad.
@MainActor
final class PhoneProofTests: XCTestCase {
  private func shot(_ app: XCUIApplication, _ name: String) throws {
    let screenshot = XCUIScreen.main.screenshot()
    let image = try XCTUnwrap(screenshot.image.cgImage, "Could not read the screen screenshot")
    let scale = UIScreen.main.scale
    let frame = app.windows.firstMatch.frame
    let screen = CGRect(x: 0, y: 0, width: image.width, height: image.height)
    let crop = frame.applying(CGAffineTransform(scaleX: scale, y: scale)).integral.intersection(screen)

    let attachment: XCTAttachment
    if crop == screen {
      attachment = XCTAttachment(screenshot: screenshot)
    } else {
      let window = try XCTUnwrap(image.cropping(to: crop), "Could not crop the screenshot to the app window")
      attachment = XCTAttachment(image: UIImage(cgImage: window))
    }
    attachment.name = name
    attachment.lifetime = .keepAlways
    add(attachment)
  }

  private func useFakeModel() throws -> Bool {
    // Set TEST_RUNNER_PHONE_FAKE=1 on xcodebuild to pass PHONE_FAKE to the test runner.
    let useFakeModel = ProcessInfo.processInfo.environment["PHONE_FAKE"] == "1"
    #if targetEnvironment(simulator)
    try XCTSkipUnless(useFakeModel, "The real on-device model requires a physical device")
    #endif
    return useFakeModel
  }

  private func chip(_ app: XCUIApplication) -> XCUIElement {
    app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'On this device'")).firstMatch
  }

  private func type(_ app: XCUIApplication, _ id: String, _ text: String) {
    let f = app.textFields[id].exists ? app.textFields[id] : app.textViews[id]
    XCTAssertTrue(f.waitForExistence(timeout: 20), "no field \(id): \(app.staticTexts.allElementsBoundByIndex.prefix(10).map(\.label))")
    f.tap()
    f.typeText(text)
  }

  private func tap(_ app: XCUIApplication, _ id: String) {
    let b = app.buttons[id]
    XCTAssertTrue(b.waitForExistence(timeout: 20), "no button \(id): \(app.staticTexts.allElementsBoundByIndex.prefix(10).map(\.label))")
    b.tap()
  }

  func testOneAnswerOnThisPhone() throws {
    let useFakeModel = try useFakeModel()
    continueAfterFailure = false
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-offline", "-seed", "-screen", "S04"]
    if useFakeModel { app.launchArguments.append("-fakeModel") }
    app.launch()
    if app.buttons["Skip"].waitForExistence(timeout: 4) { app.buttons["Skip"].tap() }
    tap(app, "capture.type")
    type(app, "capture.card_text", "Harbour at Dusk. Oil on canvas, 1962. 60 x 90 cm. Lent by the Morrow family.")
    tap(app, "capture.save")
    tap(app, "up.feature_f2_fields")
    let ok = chip(app).waitForExistence(timeout: 120)
    try shot(app, "P01-answer")
    XCTAssertTrue(ok, "no On this device chip: \(app.staticTexts.allElementsBoundByIndex.prefix(14).map(\.label))")
  }

  func testTryItOnThisPhone() throws {
    let useFakeModel = try useFakeModel()
    continueAfterFailure = false
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-offline", "-seed", "-screen", "S20"]
    if useFakeModel { app.launchArguments.append("-fakeModel") }
    app.launch()
    if app.buttons["Skip"].waitForExistence(timeout: 4) { app.buttons["Skip"].tap() }
    tap(app, "gate.try")
    let ok = chip(app).waitForExistence(timeout: 120)
    try shot(app, "P02-try-it")
    XCTAssertTrue(ok, "no On this device chip: \(app.staticTexts.allElementsBoundByIndex.prefix(14).map(\.label))")
  }
}
