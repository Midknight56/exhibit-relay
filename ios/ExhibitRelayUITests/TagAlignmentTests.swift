import XCTest

/// The accession tag, as the board draws it: the string ring sits at the content edge, the manila paper starts 4 points
/// in (it runs 10 under the ring), the number sits on the ring's centre line, and the object name starts where the
/// number does (35 points in).
@MainActor
final class TagAlignmentTests: XCTestCase {
  override func setUp() { continueAfterFailure = false }

  private func parts() -> (edge: CGFloat, ring: CGRect, paper: CGRect, number: CGRect, name: CGRect) {
    let app = XCUIApplication()
    app.launchArguments = ["-fresh", "-fakeModel", "-offline", "-uiTest", "tagRows"]
    app.launch()
    let edge = app.descendants(matching: .any)["tag.edge"]
    XCTAssertTrue(edge.waitForExistence(timeout: 15), "the tag screen did not open")
    func first(_ id: String) -> CGRect {
      let e = app.descendants(matching: .any).matching(identifier: id).element(boundBy: 0)
      XCTAssertTrue(e.waitForExistence(timeout: 5), "no \(id)")
      return e.frame
    }
    return (edge.frame.minX, first("tag.ring"), first("tag.paper"), first("tag.number"), first("tag.name"))
  }

  func testTheRingSitsAtTheContentEdge() {
    let p = parts()
    XCTAssertEqual(p.ring.minX, p.edge, accuracy: 1)
  }

  func testThePaperStartsFourPointsInsideTheRing() {
    let p = parts()
    XCTAssertEqual(p.paper.minX, p.ring.minX + 4, accuracy: 1)
  }

  func testTheNumberSitsOnTheRingsCentreLine() {
    let p = parts()
    XCTAssertEqual(p.number.midY, p.ring.midY, accuracy: 2)
  }

  func testTheNameStartsWhereTheNumberDoes() {
    let p = parts()
    XCTAssertEqual(p.name.minX, p.ring.minX + 35, accuracy: 1.5, "the name is not 35 points in")
    XCTAssertEqual(p.name.minX, p.number.minX, accuracy: 2, "the name and the number start in different places")
  }
}
