import XCTest

@MainActor
final class RegisterWalkTests: XCTestCase {
  func testWalkFromCaptureThroughHistory() {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-seed"]
    app.launch()
    walk(app)
  }

  /// TAB-320: the same walk at the largest text on a 320 point screen. Every word and button on each screen
  /// stays inside the 320 points, so nothing is cut at the side.
  /// After the tour, setup opens with its name field and a Start that waits for a name.
  func testSetupOpensAfterTheTour() {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline"]
    app.launch()
    let skip = app.buttons["Skip"]
    if skip.waitForExistence(timeout: 5) { skip.tap() }
    XCTAssertTrue(app.textFields["setup.name"].waitForExistence(timeout: 5))
    XCTAssertFalse(app.buttons["setup.start"].isEnabled)
    shot("S02 Setup")
  }

  func testWalkFitsAt320PointsWithTheLargestText() {
    continueAfterFailure = false
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-seed", "-width", "320",
                           "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"]
    app.launch()
    let window = app.windows.firstMatch
    XCTAssertTrue(window.waitForExistence(timeout: 5))
    let left = window.frame.midX - 160
    fits = { name in
      // Only the app's window: the keyboard is the phone's, in a window of its own.
      for element in window.staticTexts.allElementsBoundByIndex + window.buttons.allElementsBoundByIndex {
        let frame = element.frame
        guard element.exists, !frame.isEmpty, frame.intersects(window.frame) else { continue }
        XCTAssertGreaterThanOrEqual(frame.minX, left - 1, "\(name): \(element.identifier) \(element.label)")
        XCTAssertLessThanOrEqual(frame.maxX, left + 321, "\(name): \(element.identifier) \(element.label)")
      }
    }
    suffixName = " 320 XXXL"
    walk(app)
  }

  /// A card typed by hand, with no model: the person types each value and the card words follow it, so the card
  /// can be approved (web S05Review and Android ScreensReview do the same).
  func testAHandTypedCardCanBeApproved() {
    let app = launchSeeded()
    typedCard("2026.15.1", "Green jug", in: app)
    shot("S06 Object from a typed card")
  }

  /// Two records share a number. Give new number changes the record picked under Record, and the other keeps its own
  /// number (web S08Duplicates and Android; before, iPhone always changed the second).
  func testGiveNewNumberChangesThePickedRecord() {
    let app = launchSeeded()
    typedCard("2026.15.1", "Green jug", in: app)
    tap("register.close", in: app)
    typedCard("2026.15.1", "Blue jug", in: app)
    tap("register.close", in: app)

    tap("workspace.duplicates_to_check", in: app)
    tap("duplicates.renumber", in: app)
    let picker = app.buttons["duplicates.record"]
    XCTAssertTrue(picker.waitForExistence(timeout: 5))
    picker.tap()
    // The tag above the picker also names Green jug; the open menu is on top, so its item is the last match.
    let pick = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Green jug")).allElementsBoundByIndex.last ?? picker
    XCTAssertTrue(pick.waitForExistence(timeout: 5))
    pick.tap()
    let number = app.textFields["duplicates.new_number"].exists ? app.textFields["duplicates.new_number"] : app.textViews["duplicates.new_number"]
    XCTAssertTrue(number.waitForExistence(timeout: 5))
    number.tap()
    number.typeText("2026.15.9")
    tap("common.save", in: app)
    XCTAssertTrue(number.waitForNonExistence(timeout: 5))
    tap("register.close", in: app)

    tap("register.title", in: app)
    let row = { (number: String, name: String) in
      app.buttons.matching(NSPredicate(format: "label CONTAINS %@ AND label CONTAINS %@", number, name)).firstMatch
    }
    XCTAssertTrue(row("2026.15.9", "Green jug").waitForExistence(timeout: 5))
    XCTAssertTrue(row("2026.15.1", "Blue jug").exists)
    shot("S11 Register after Give new number")
  }

  private func launchSeeded() -> XCUIApplication {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-seed"]
    app.launch()
    return app
  }

  /// A card typed by hand, with no model: the person types each value and the card words follow it, so the card
  /// can be approved (web S05Review and Android ScreensReview do the same).
  private func typedCard(_ cardNumber: String, _ name: String, in app: XCUIApplication) {
    tap("workspace.add_cards", in: app)
    tap("capture.type", in: app)
    let text = app.textViews["capture.card_text"]
    XCTAssertTrue(text.waitForExistence(timeout: 5))
    text.tap()
    text.typeText("\(cardNumber)\n\(name)")
    tap("capture.save", in: app)

    for (field, typed) in [("number", cardNumber), ("object_name", name)] {
      tap("card_review.edit.\(field)", in: app)
      let box = app.textFields["field.\(field)"].exists ? app.textFields["field.\(field)"] : app.textViews["field.\(field)"]
      XCTAssertTrue(box.waitForExistence(timeout: 5), field)
      box.tap()
      box.typeText(typed)
      tap("card_review.approve", in: app)
      // An approved value closes its editor; a refused one stays open with the refusal.
      XCTAssertTrue(box.waitForNonExistence(timeout: 3), "\(field) was refused")
    }
    tap("card_review.approve_card", in: app)
    XCTAssertTrue(app.staticTexts["object.title"].waitForExistence(timeout: 5))
  }

  private var fits: (String) -> Void = { _ in }
  private var suffixName = ""

  private func walk(_ app: XCUIApplication) {
    XCTAssertTrue(app.buttons["workspace.add_cards"].waitForExistence(timeout: 5))
    shot("S03 Home")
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
    fits(name)
    let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
    shot.name = name + suffixName
    shot.lifetime = .keepAlways
    add(shot)
  }
}
