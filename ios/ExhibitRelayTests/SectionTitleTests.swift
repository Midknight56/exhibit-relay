import Testing
@testable import ExhibitRelay

/// The board sets section labels in bold sentence case ("Card picture", "Card text", "Filter"), not in small capitals.
@MainActor
struct SectionTitleTests {
  @Test func aSectionLabelIsNotSetInCapitals() {
    #expect(!SectionTitle.look.uppercased)
  }

  @Test func aSectionLabelIsBold() {
    #expect(SectionTitle.look.bold)
  }
}
