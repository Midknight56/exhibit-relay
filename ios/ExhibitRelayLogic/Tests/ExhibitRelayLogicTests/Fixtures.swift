import Foundation
import ExhibitRelayLogic
import Testing

enum Fixtures {
  static let shared: URL = {
    var folder = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
    while folder.path != "/" {
      let shared = folder.appending(path: "shared", directoryHint: .isDirectory)
      if FileManager.default.fileExists(atPath: shared.appending(path: "logic").path) {
        return shared
      }
      folder.deleteLastPathComponent()
    }
    preconditionFailure("Could not locate the shared folder")
  }()

  static func load<T: Decodable>(_ path: String, as type: T.Type = T.self) throws -> T {
    try JSONDecoder().decode(type, from: Data(contentsOf: shared.appending(path: path)))
  }

  static func json(_ path: String) throws -> LogicJSON { try load(path) }

  static func fixture(_ path: String) throws -> LogicJSON { try json("fixtures/\(path).json") }

  static func cases(_ path: String) throws -> [LogicJSON] {
    let cases = try #require(try fixture(path)["cases"]?.array)
    try #require(!cases.isEmpty)
    return cases
  }

  static func record<T: Decodable>(_ name: String, as type: T.Type = T.self) throws -> T {
    try #require(try fixture("logic/domain_records")[name]).decode(type)
  }

  static func equal<T: Encodable>(_ actual: T, _ expected: LogicJSON?) throws {
    #expect(try LogicJSON(encoding: actual) == expected)
  }

  static func words() throws -> [String: String] { try load("tables/strings.domain.en.json") }
}

extension LogicJSON {
  func changed(_ fields: [String: LogicJSON]) throws -> LogicJSON {
    .object(try #require(object).merging(fields) { _, new in new })
  }

  func field(_ key: String) throws -> LogicJSON { try #require(self[key]) }
  func string(_ key: String) throws -> String { try #require(self[key]?.text) }
  func list(_ key: String) throws -> [LogicJSON] { try #require(self[key]?.array) }
}

extension Fixtures {
  static func domain() throws -> DomainLogic { try DomainLogic(shared: shared) }
  static func ai() throws -> AIChecks { try AIChecks(shared: shared) }
  static func remoteConfig() throws -> LogicJSON {
    let path = shared.deletingLastPathComponent().appending(path: "firebase/remoteconfig.template.json")
    return try JSONDecoder().decode(LogicJSON.self, from: Data(contentsOf: path))
  }

  static func sample(_ name: String) throws -> LogicJSON { try fixture("logic/domain_records").field(name) }
}
