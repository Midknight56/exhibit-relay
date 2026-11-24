import XCTest

@MainActor
final class RegisterWalkTests: XCTestCase {
  func testWalkFromCaptureThroughHistory() {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-seed"]
    app.launch()

    tap("workspace.add_cards", in: app)
    tap("capture.type", in: app)
    let text = app.textViews["capture.card_text"]
    XCTAssertTrue(text.waitForExistence(timeout: 5))
    text.tap()
    text.typeText("2026.14.3\nBlue bowl")
    shot("S04 Card capture")
    tap("capture.save", in: app)

    tap("up.feature_f2_fields", in: app)
    XCTAssertTrue(app.staticTexts["card_review.proposal"].waitForExistence(timeout: 5))
    shot("S05 Card review")
    tap("card_review.approve_card", in: app)

    XCTAssertTrue(app.staticTexts["object.title"].waitForExistence(timeout: 5))
    shot("S06 Object record")
    tap("object.view_source", in: app)
    XCTAssertTrue(app.staticTexts["source.title"].waitForExistence(timeout: 5))
    shot("S07 Source view")
    tap("register.close", in: app)

    for (control, title, name) in [
      ("workspace.duplicates_to_check", "duplicates.title", "S08 Duplicates"),
      ("locations.title", "locations.title", "S09 Locations"),
      ("workspace.unknowns", "unknowns.title", "S10 Unknowns"),
    ] {
      tap(control, in: app)
      XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 5))
      shot(name)
      tap("register.close", in: app)
    }

    tap("register.title", in: app)
    XCTAssertTrue(app.staticTexts["register.title"].waitForExistence(timeout: 5))
    shot("S11 Register")
    tap("import.title", in: app)
    XCTAssertTrue(app.staticTexts["import.title"].waitForExistence(timeout: 5))
    shot("S12 Import")
    tap("register.back", in: app)
    tap("history.title", in: app)
    XCTAssertTrue(app.staticTexts["history.title"].waitForExistence(timeout: 5))
    shot("S13 History")
  }

  private func tap(_ id: String, in app: XCUIApplication) {
    let button = app.buttons[id]
    XCTAssertTrue(button.waitForExistence(timeout: 5), id)
    for _ in 0..<8 where !button.isHittable { app.swipeUp() }
    button.tap()
  }

  private func shot(_ name: String) {
    let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
    shot.name = name
    shot.lifetime = .keepAlways
    add(shot)
  }
}
