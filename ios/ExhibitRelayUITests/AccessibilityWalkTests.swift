import XCTest

/// Every tab at the largest accessibility text size in dark mode (run on the iPhone SE size simulator): no text cut off
/// or over other text, no button under 44 points, no control without a name, and no button below the screen that a
/// swipe cannot bring up.
@MainActor
final class AccessibilityWalkTests: XCTestCase {
  let app = XCUIApplication()
  /// No signal (`-offline` below), so a run of many launches makes no new account.
  /// The `boardData` scenario: a workspace with a card (its donor line marked), an approved record, a near duplicate and a
  /// third record, so the new Review, Duplicates, Object and Register screens have what they show on the board.
  static let launch = ["-fresh", "-fakeModel", "-uiTest", "boardData"]

  func testEveryTabAtTheLargestTextInDarkMode() throws {
    XCUIDevice.shared.appearance = .dark
    defer { XCUIDevice.shared.appearance = .light }
    app.launchArguments = Self.launch + ["-offline", "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"]
    app.launch()
    let tabs = tabNames()
    XCTAssertGreaterThan(tabs.count, 1, app.debugDescription)
    var faults: [String] = []
    for tab in tabs {
      let button = tabButton(tab)
      XCTAssertTrue(button.waitForExistence(timeout: 8), tab)
      button.tap()
      sleep(1)
      faults += check(tab)
    }
    XCTAssertEqual(faults, [])
  }

  /// Screens one tap under a tab, each opened straight from its `-screen` launch flag (debug builds read it).
  static let screens: [String] = ["S03", "S04", "S05", "S06", "S07", "S08", "S09", "S10", "S11", "S12", "S13", "S19", "S20", "S21", "S22", "S23", "status", "account", "restore", "older", "privacy"]

  func testScreensUnderTheTabsAtTheLargestTextInDarkMode() throws {
    XCUIDevice.shared.appearance = .dark
    defer { XCUIDevice.shared.appearance = .light }
    var faults: [String] = []
    for screen in Self.screens {
      app.launchArguments = Self.launch + ["-offline", "-screen", screen,
                                           "-UIPreferredContentSizeCategoryName", "UICTContentSizeCategoryAccessibilityXXXL"]
      app.launch()
      sleep(3)
      faults += check(screen)
      app.terminate()
    }
    XCTAssertEqual(faults, [])
  }

  private func check(_ screen: String) -> [String] {
    var faults: [String] = []
    let window = app.windows.firstMatch.frame
    let tabs = tabNames()
    let barTop = tabs.map { tabButton($0).frame.minY }.min() ?? window.maxY
    // Under a full screen cover (the sheets and the register) lie the tab screens' own buttons; they are not on the screen.
    let cover = app.otherElements["sheet.host"]
    let covered = cover.exists
    let buttons = (covered ? cover.buttons : app.buttons).allElementsBoundByIndex.filter(\.exists)
    // A bar pinned over the bottom of a list (the app names it `pinned-bar`) hides what scrolls under it, as the tab
    // bar does: text under it is not over the bar's words, and the audit does not judge it.
    let pins = app.descendants(matching: .any).matching(identifier: "pinned-bar").allElementsBoundByIndex.filter(\.exists).map(\.frame)
    let underPin = { (f: CGRect) in pins.contains { $0.intersects(f) && !$0.contains(f) } }
    // A top bar button keeps the system's size; Apple's hit region audit below checks it can be tapped.
    let bar = app.navigationBars.firstMatch.exists ? app.navigationBars.firstMatch.frame : .null
    // A segment of a system picker keeps the system's height; the hit region audit checks it too.
    let segments = app.segmentedControls.allElementsBoundByIndex.filter(\.exists).map(\.frame)
    // The keys of the system keyboard are Apple's, not the app's: everything from the keyboard's top down.
    let keyboard = app.keyboards.firstMatch.exists ? app.keyboards.firstMatch.frame : .null
    let onKeyboard = { (f: CGRect) in !keyboard.isNull && f.midY >= keyboard.minY }
    for b in buttons where hit(b) {
      let f = b.frame
      let middle = CGPoint(x: f.midX, y: f.midY)
      let inBar = bar.contains(middle)
      let inPicker = segments.contains { $0.contains(middle) }
      if b.label.isEmpty { faults.append("\(screen): button \(b.identifier) has no name") }
      if !inBar, !inPicker, !onKeyboard(f), f.width < 43.5 || f.height < 43.5 {
        faults.append("\(screen): '\(b.label.isEmpty ? b.identifier : b.label)' is \(Int(f.width)) by \(Int(f.height)) points")
      }
    }
    for kind in [app.textFields, app.switches, app.sliders, app.steppers, app.segmentedControls] {
      for c in kind.allElementsBoundByIndex where c.exists && hit(c) && c.label.isEmpty && (c.placeholderValue ?? "").isEmpty {
        faults.append("\(screen): \(c.elementType) \(c.identifier) has no name")
      }
    }
    // Words a person can see, above the tab bar: text that scrolls under the bar is not over it.
    let texts = (covered ? cover.staticTexts : app.staticTexts).allElementsBoundByIndex.filter { $0.exists && !$0.label.isEmpty && hit($0) }
      .map { ($0.label, $0.frame) }.filter { $0.1.maxY <= barTop + 1 && !underPin($0.1) }
    // SKIP, named: the lines of the Review card's text (`card_review.index_card`) are selectable text. UIKit gives selectable
    // text its own insets, so the frames of two lines reach 15 points into each other while the lines on screen are apart
    // and every letter is whole (docs/receipts/ui-overhaul/ios-walk-S05.png). Two texts both inside that card are not judged.
    let indexCard = app.descendants(matching: .any)["card_review.index_card"]
    let inCard = { (f: CGRect) in indexCard.exists && indexCard.frame.insetBy(dx: -4, dy: -4).contains(f) }
    for i in texts.indices {
      for j in texts.indices where j > i {
        let (a, fa) = texts[i], (b, fb) = texts[j]
        let cross = fa.intersection(fb)
        // A combined element and its own child text are the same words: a point of slack for rounding.
        let slack = { (f: CGRect) in f.insetBy(dx: -1.5, dy: -1.5) }
        guard !cross.isNull, cross.width > 2, cross.height > 2, !slack(fa).contains(fb), !slack(fb).contains(fa) else { continue }
        if inCard(fa), inCard(fb) { continue }
        faults.append("\(screen): '\(a.prefix(30))' is over '\(b.prefix(30))' \(fa.integral) \(fb.integral)")
      }
    }
    // Nothing runs off the side of the screen: a word cut at the edge ("tatus") is not clipped by the audit either.
    let sides = window.insetBy(dx: -1, dy: 0)
    for e in (covered ? cover.staticTexts : app.staticTexts).allElementsBoundByIndex + buttons where e.exists && hit(e) && !onKeyboard(e.frame) {
      if e.frame.minX < sides.minX || e.frame.maxX > sides.maxX {
        faults.append("\(screen): '\(e.label.prefix(30))' runs off the side of the screen")
      }
    }
    // A word broken across lines ("Poli" over "cy") is not clipped, so the audit misses it. Its box gives it away: one
    // word is wider than it is tall on one line, and a few words in a box twice as tall as wide break inside words.
    for e in (covered ? cover.staticTexts : app.staticTexts).allElementsBoundByIndex + buttons where e.exists && hit(e) && !onKeyboard(e.frame) {
      let words = e.label.split(separator: " ")
      guard let longest = words.map(\.count).max(), longest >= 4, words.count <= 3 else { continue }
      if e.frame.height > e.frame.width * (words.count == 1 ? 1 : 2) {
        faults.append("\(screen): '\(e.label.prefix(30))' breaks a word across lines")
      }
    }
    do {
      try app.performAccessibilityAudit(for: [.dynamicType, .textClipped, .sufficientElementDescription, .hitRegion]) { issue in
        // An issue with no element, or on one under a sheet or the tab bar, is the system's view of scrolled text.
        guard let element = issue.element, element.exists, self.hit(element), element.frame.maxY <= barTop + 1,
              !underPin(element.frame) else { return true }
        // The top bar caps how far its words grow; a press and hold on a bar button shows them large.
        if issue.auditType == .dynamicType, bar.contains(CGPoint(x: element.frame.midX, y: element.frame.midY)) { return true }
        // The system cuts a long top bar title to fit; the screen shows the same words in full under it.
        if issue.auditType == .textClipped, element.elementType == .staticText, bar.contains(element.frame),
           element.label == self.app.navigationBars.firstMatch.identifier { return true }
        faults.append("\(screen): \(issue.compactDescription) on '\(element.label.prefix(40))'")
        return true
      }
    } catch {
      faults.append("\(screen): the audit did not run: \(error)")
    }
    // When a button below the screen does not move on a swipe, it can never be reached.
    let below = buttons.filter { !hit($0) && $0.frame.minY >= window.maxY - 1 && !tabs.contains($0.label) }
    if let probe = below.first {
      let name = below.prefix(4).map { $0.identifier.isEmpty ? $0.label : $0.identifier }.filter { !$0.isEmpty }
      let before = probe.frame.minY
      // A finger drags the part that scrolls, above a pinned bar, the tab bar and the keyboard. A quick swipe that
      // starts on a button in a list does not scroll it in a test, though a finger does.
      let floor = ([barTop] + pins.map(\.minY) + (keyboard.isNull ? [] : [keyboard.minY])).min() ?? window.maxY
      let origin = app.coordinate(withNormalizedOffset: .zero)
      // The drag runs down the left margin, where no field, menu or button takes the press.
      let low = origin.withOffset(CGVector(dx: window.minX + 8, dy: max(floor - 30, window.minY + 120)))
      let high = origin.withOffset(CGVector(dx: window.minX + 8, dy: window.minY + 80))
      low.press(forDuration: 0.1, thenDragTo: high)
      sleep(1)
      // A list lets go of a row it scrolled far enough, so a row that is gone moved too.
      if probe.exists, probe.frame.minY == before { faults.append("\(screen): no swipe reaches \(name.joined(separator: "; "))") }
      high.press(forDuration: 0.1, thenDragTo: low)
    }
    return faults
  }


  /// The kit tab bar's `tab.` buttons, the system tab bar's, or a row of buttons at the bottom with one selected.
  private func tabNames() -> [String] {
    // A screen over the tabs (the register) draws the same tab bar, so the same ids show twice: list each once.
    var seen = Set<String>()
    let kit = app.buttons.matching(NSPredicate(format: "identifier BEGINSWITH 'tab.'")).allElementsBoundByIndex.map(\.identifier)
      .filter { seen.insert($0).inserted }
    if !kit.isEmpty { return kit }
    let system = app.tabBars.buttons.allElementsBoundByIndex.map(\.label)
    if !system.isEmpty { return system }
    let row = bottomRow()
    return row.contains(where: \.isSelected) ? row.map(\.label) : []
  }

  private func bottomRow() -> [XCUIElement] {
    let window = app.windows.firstMatch.frame
    let low = app.buttons.allElementsBoundByIndex
      .filter { $0.exists && !$0.label.isEmpty && $0.frame.minY > window.maxY - 260 && $0.frame.maxY <= window.maxY + 1
        && $0.frame.width < window.width / 2 }
    // The tab row is the lowest line of buttons; rows of a list that end near the bottom sit above it. At the largest
    // text size on a tall phone the tab buttons grow to about 140 points, so the row starts well above the last 140
    // points of the screen. A tab is never half the screen wide, so a list row scrolled under the bar is left out.
    guard let line = low.map(\.frame.midY).max() else { return [] }
    return low.filter { abs($0.frame.midY - line) < 15 }
  }

  /// A person can tap it: on screen and not under something. An element half off the screen has no point to tap.
  private func hit(_ e: XCUIElement) -> Bool {
    guard e.exists else { return false }
    let f = e.frame
    return !f.isEmpty && app.windows.firstMatch.frame.contains(CGPoint(x: f.midX, y: f.midY)) && e.isHittable
  }

  private func tabButton(_ name: String) -> XCUIElement {
    // With a sheet over the tabs there are two buttons with the id: the one a person can tap is the one on top.
    if name.hasPrefix("tab.") {
      let all = app.buttons.matching(identifier: name).allElementsBoundByIndex
      return all.first { $0.isHittable } ?? all.last ?? app.buttons[name]
    }
    if app.tabBars.firstMatch.exists { return app.tabBars.buttons[name] }
    return bottomRow().first { $0.label == name } ?? app.buttons[name].firstMatch
  }
}
