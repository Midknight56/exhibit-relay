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

  func testTheDonorLineShowsOnTheCard() {
    let app = launch()
    let card = app.descendants(matching: .any)["card_review.index_card"]
    XCTAssertTrue(card.exists)
    // The card reads as one block of words, with the donor line among them.
    XCTAssertTrue(card.label.contains("Ada Moreau"), "no donor line in the card text: \(card.label)")
  }
}
