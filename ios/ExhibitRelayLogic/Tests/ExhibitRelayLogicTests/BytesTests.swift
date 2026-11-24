import ExhibitRelayLogic
import Foundation
import Testing

@Test func formatsByteCounts() throws {
  let cases = try Fixtures.cases("logic/bytes_text")
  let words: [String: String] = try Fixtures.load("tables/strings.en.json")
  let byteFormat = try #require(words["common.bytes"])
  for row in cases {
    let count = try #require(row["input"]?.integer)
    let formatted = bytesText(count, bytes: { byteFormat.replacingOccurrences(of: "{n}", with: String($0)) },
                              units: { "\($0) \($1)" })
    #expect(formatted == row["expect"]?.text)
  }
}
