import CoreText
import Foundation
import Testing
import UIKit
@testable import ExhibitRelay

/// The redesign's faces are bundled and each weight resolves to its own face: Newsreader for names and titles, Public
/// Sans for words and controls, Courier Prime for numbers and card text. Public Sans and Newsreader are variable
/// files whose named weights are separate faces.
@MainActor
struct FontTests {
  init() { T.registerFonts() }

  static let faces = [
    "PublicSansRoman-Regular", "PublicSansRoman-Medium", "PublicSansRoman-SemiBold", "PublicSansRoman-Bold",
    "Newsreader16pt-Regular", "NewsreaderRoman-Medium", "NewsreaderRoman-SemiBold",
    "CourierPrime-Regular", "CourierPrime-Bold",
  ]

  @Test func everyFaceTheScreensUseIsBundled() {
    for name in Self.faces {
      #expect(UIFont(name: name, size: 17)?.fontName == name, "\(name) is not available")
    }
  }

  @Test func theWeightsOfPublicSansAreDifferentFaces() throws {
    func width(_ name: String) throws -> CGFloat {
      let font = try #require(UIFont(name: name, size: 17), "\(name) is not available")
      return ("Approve the field" as NSString).size(withAttributes: [.font: font]).width
    }
    #expect(try width("PublicSansRoman-Bold") > width("PublicSansRoman-Regular"))
  }

  @Test func theThemeNamesTheBundledFaces() {
    #expect(T.words == "Public Sans")
    #expect(T.serif == "Newsreader")
    #expect(T.type == "Courier Prime")
  }
}
