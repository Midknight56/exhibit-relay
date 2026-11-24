import Foundation
import Testing
@testable import ExhibitRelayLogic

struct CopyFileTests {
  private func text(_ json: LogicJSON) throws -> String {
    var out = Data()
    try CopyFile.write(json) { out.append($0) }
    return String(decoding: out, as: UTF8.self)
  }

  /// The same text JSON.stringify gives on web, so a copy saved on any phone hashes the same.
  @Test func numbersAreWrittenAsWebWritesThem() throws {
    let numbers: [(Double, String)] = [(0, "0"), (3, "3"), (-2, "-2"), (0.1, "0.1"), (1.5, "1.5"), (1e-7, "1e-7"), (2.5e-12, "2.5e-12"), (1e21, "1e+21")]
    for (number, expected) in numbers { #expect(try text(.number(number)) == expected) }
  }

  @Test func keysSortByUtf16AsWebSortsThem() throws {
    #expect(try text(.object(["b": .null, "a": .null, "é": .null, "😀": .null, "\u{FF5E}": .null])) == #"{"a":null,"b":null,"é":null,"😀":null,"～":null}"#)
  }
}
