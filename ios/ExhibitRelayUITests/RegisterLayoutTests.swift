import XCTest

/// The Register as the board draws it: Back in the header, the tab bar under it, Locations among the buttons, and each
/// row's status on the tag's line (it drops under the tag only at the largest text).
@MainActor
final class RegisterLayoutTests: XCTestCase {
  override func setUp() { continueAfterFailure = false }

  private func launch(_ scenario: String, _ extra: [String] = []) -> XCUIApplication {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-uiTest", scenario] + extra
    app.launch()
    return app
  }

  /// Home also has these buttons, under the sheet; the Register needs one a person can tap.
  private func tappable(_ app: XCUIApplication, _ id: String) -> Bool {
    app.buttons.matching(identifier: id).allElementsBoundByIndex.contains { $0.isHittable }
  }

  private func register() -> XCUIApplication {
    let app = launch("boardData", ["-screen", "S11"])
    XCTAssertTrue(app.staticTexts["register.title"].waitForExistence(timeout: 15), "the register did not open")
    return app
  }

  func testTheHeaderSaysBack() {
    let app = register()
    XCTAssertEqual(app.buttons["register.close"].label, "Back")
  }

  func testTheTabBarShowsOnTheRegister() {
    let app = register()
    // The tabs under the sheet exist but cannot be tapped; on the Register itself they can.
    XCTAssertTrue(tappable(app, "tab.home"), "no Home tab on the Register")
    XCTAssertTrue(tappable(app, "tab.more"), "no More tab on the Register")
  }

  func testLocationsIsAmongTheRegisterButtons() {
    let app = register()
    // Home has a Locations button under the sheet; the Register needs its own that can be tapped.
    XCTAssertTrue(tappable(app, "locations.title"), "no Locations button on the Register")
  }

  func testImportLocationsAndHistoryAreAboveFilter() {
    let app = register()
    let filter = app.descendants(matching: .any)["register.filter"]
    let import_ = app.buttons.matching(identifier: "import.title").allElementsBoundByIndex.first { $0.isHittable }
    XCTAssertTrue(filter.exists, "no Filter field")
    XCTAssertNotNil(import_, "no Import button on the Register")
    XCTAssertLessThan(import_?.frame.maxY ?? .infinity, filter.frame.minY, "the buttons are not above Filter")
  }

  func testTheStatusSitsOnTheTagsLine() {
    let app = launch("rowRows")
    let ring = app.descendants(matching: .any).matching(identifier: "tag.ring").element(boundBy: 0)
    let status = app.descendants(matching: .any).matching(identifier: "row.status").element(boundBy: 0)
    XCTAssertTrue(ring.waitForExistence(timeout: 15) && status.exists, "no row on the screen")
    XCTAssertEqual(status.frame.midY, ring.frame.midY, accuracy: 14, "the status is not on the tag's line")
    XCTAssertGreaterThan(status.frame.minX, ring.frame.maxX)
  }
}
