import XCTest

/// The Review card in the board's order: the card picture as a box with its icon, the card text, the donor line, then
/// the Fields heading with Find fields under it. Labels are bold sentence case. A proposed field has Edit and Approve
/// side by side.
@MainActor
final class ReviewScreenTests: XCTestCase {
  override func setUp() { continueAfterFailure = false }

  private func launch(_ extra: [String] = []) -> XCUIApplication {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-uiTest", "boardData", "-screen", "S05"] + extra
    app.launch()
    XCTAssertTrue(app.staticTexts["card_review.title"].waitForExistence(timeout: 15), "the review did not open")
    return app
  }

  func testSectionLabelsAreSentenceCase() {
    let app = launch()
    for label in ["Card picture", "Card text", "Fields"] {
      XCTAssertTrue(app.staticTexts[label].exists, "no \(label) in sentence case")
    }
  }

  func testTheCardPictureIsABoxWithItsIcon() {
    let app = launch()
    XCTAssertTrue(app.descendants(matching: .any)["card_review.picture_box"].exists, "no picture box")
  }

  func testFindFieldsSitsUnderTheFieldsHeading() {
    let app = launch()
    let heading = app.staticTexts["Fields"]
    let find = app.buttons["up.feature_f2_fields"]
    XCTAssertTrue(heading.exists && find.exists)
    XCTAssertLessThanOrEqual(heading.frame.maxY, find.frame.minY + 1, "Find fields is above the Fields heading")
    XCTAssertLessThanOrEqual(app.staticTexts["Card text"].frame.maxY, heading.frame.minY, "Fields is above the card text")
  }

  func testAProposedFieldHasEditAndApproveSideBySide() {
    let app = launch(["-findFields"])
    XCTAssertTrue(app.staticTexts["Proposed"].waitForExistence(timeout: 15), "no proposed field")
    let edit = app.buttons["card_review.edit.number"], approve = app.buttons["card_review.approve.number"]
    XCTAssertTrue(edit.exists, "no Edit")
    XCTAssertTrue(approve.exists, "no Approve on the proposed field")
    XCTAssertEqual(approve.frame.midY, edit.frame.midY, accuracy: 4, "Approve is not beside Edit")
    XCTAssertGreaterThan(approve.frame.minX, edit.frame.maxX - 1)
    approve.tap()
    XCTAssertTrue(app.staticTexts["Edited"].waitForExistence(timeout: 5), "Approve did not save the field")
  }

  func testEmptyFieldsShowHintsAndAnInvalidEditShowsTheWarning() {
    let app = launch(["-missingFields"])
    let noDate = app.staticTexts["No date on the card."]
    let noValue = app.staticTexts.matching(NSPredicate(format: "label == %@", "Not on the card."))
    let warning = app.staticTexts["That value does not match the words on the card."]
    XCTAssertFalse(noDate.exists)
    XCTAssertEqual(noValue.count, 0)

    app.buttons["up.feature_f2_fields"].tap()
    XCTAssertTrue(app.staticTexts["card_review.proposal"].waitForExistence(timeout: 15))
    XCTAssertTrue(noDate.exists, "a refused date should show the missing date hint")
    XCTAssertEqual(noValue.count, 2, "blank description and place should both show a hint")
    XCTAssertFalse(warning.exists)

    let edit = app.buttons["card_review.edit.date_received"]
    for _ in 0..<4 where !edit.isHittable { app.swipeUp() }
    edit.tap()
    let input = app.descendants(matching: .any)["field.date_received"]
    input.tap()
    input.typeText("1 January 1900")
    let approve = app.buttons["card_review.approve"]
    for _ in 0..<4 where !approve.isHittable { app.swipeUp() }
    approve.tap()
    XCTAssertTrue(warning.exists, "a typed value missing from the card should still show the warning")
    XCTAssertFalse(noDate.exists)
  }

  func testTheDonorLineShowsOnTheCard() {
    let app = launch()
    let card = app.descendants(matching: .any)["card_review.index_card"]
    XCTAssertTrue(card.exists)
    // The card reads as one block of words, with the donor line among them.
    XCTAssertTrue(card.label.contains("Ada Moreau"), "no donor line in the card text: \(card.label)")
  }
}

/// A date whose quote keeps the word before it ("Received 20 November 2026", the real answer of 25 Nov) is proposed with
/// only the date as its words, and the card can be approved with it.
@MainActor
final class DateQuoteReviewTests: XCTestCase {
  override func setUp() { continueAfterFailure = false }

  func testADateQuotedWithTheWordBeforeItIsProposedAndApproved() {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-uiTest", "boardData", "-dateQuote", "-findFields",
                           "-screen", "S05"]
    app.launch()
    let approveDate = app.buttons["card_review.approve.date_received"]
    XCTAssertTrue(approveDate.waitForExistence(timeout: 15), "the date was not proposed")
    // The date's value and its card words are both the date alone (the card text above still holds the whole line).
    let dateTexts = app.staticTexts.matching(NSPredicate(format: "label == %@", "20 November 2026"))
    XCTAssertEqual(dateTexts.count, 2, "the date's value and words are not both 20 November 2026")
    approveDate.tap()
    for name in ["number", "object_name"] {
      let approve = app.buttons["card_review.approve.\(name)"]
      if approve.exists { approve.tap() }
    }
    let approveCard = app.buttons["card_review.approve_card"]
    while !approveCard.isHittable { app.swipeUp() }
    approveCard.tap()
    // Approving the card opens the record; Back returns to the card's review, now Approved with the date.
    let back = app.buttons["Back"]
    XCTAssertTrue(back.waitForExistence(timeout: 10), "the record did not open")
    back.tap()
    XCTAssertTrue(app.staticTexts["Approved"].waitForExistence(timeout: 15), "the card is not Approved")
    XCTAssertTrue(app.staticTexts["20 November 2026"].exists, "the approved card has no date")
    XCTAssertFalse(app.staticTexts["Some fields could not be filled. Type what the card says."].exists, "a refusal shows")
    snap("Review card, Approved", app)
    let dateLabel = app.staticTexts["Date received"]
    for _ in 0..<4 where !(dateLabel.isHittable && app.staticTexts["20 November 2026"].isHittable) { app.swipeUp() }
    XCTAssertTrue(dateLabel.isHittable, "no Date received field")
    snap("Review card, Date received", app)
  }

  private func snap(_ name: String, _ app: XCUIApplication) {
    let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
    shot.name = name
    shot.lifetime = .keepAlways
    add(shot)
  }
}
