import Foundation
import HybridKit
import Testing
@testable import ExhibitRelay

/// The string ring is seen whole, in light and in dark, over whatever is behind its stroke (3 to 1, as every line).
/// In dark the brass line on the cream paper was half hidden where the ring overlaps the paper.
@MainActor
struct TagRingTests {
  @Test func theRingIsSeenOverItsBacking() throws {
    let file = try Theme.file(shared: Rig.sharedURL)
    let sets = try #require(file.palettes[file.name])
    var faults: [String] = []
    for (mode, set) in [("light", sets.light), ("dark", sets.dark ?? sets.light)] {
      let back = try #require(set[TagMetrics.ringBackingRole], "no \(TagMetrics.ringBackingRole) in \(mode)")
      faults += Contrast.faults([.init("ring line on \(TagMetrics.ringBackingRole) (\(mode))", text: set["line"]!, background: back, large: true)])
    }
    #expect(faults == [], "\(faults)")
  }
}
