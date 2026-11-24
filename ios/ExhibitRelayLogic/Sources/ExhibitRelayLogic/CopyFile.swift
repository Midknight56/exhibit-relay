import CryptoKit
import Foundation

public enum CopyFile {
  public static let format = "exhibit-relay-copy/1"
  public static let maxBytes = 128 * 1024 * 1024

  public enum Failure: Error { case bad, tooBig }

  public static func read(_ data: Data) throws -> LogicJSON {
    let copy = try JSONDecoder().decode(LogicJSON.self, from: data)
    guard memberCount(copy) == memberCount(data) else { throw Failure.bad }
    return copy
  }

  private static func memberCount(_ json: LogicJSON) -> Int {
    switch json {
    case let .object(fields): fields.values.reduce(fields.count) { $0 + memberCount($1) }
    case let .array(items): items.reduce(0) { $0 + memberCount($1) }
    default: 0
    }
  }

  /// The decoder folds duplicate names into one. Count the colons outside strings in the original JSON.
  private static func memberCount(_ data: Data) -> Int {
    data.withUnsafeBytes { bytes in
      guard let start = bytes.baseAddress else { return 0 }
      var index = 0
      var count = 0
      while index < bytes.count {
        if bytes[index] == 0x22 {
          index += 1
          while let quote = memchr(start.advanced(by: index), 0x22, bytes.count - index) {
            let end = start.distance(to: quote)
            var slash = end
            while slash > index && bytes[slash - 1] == 0x5c { slash -= 1 }
            index = end + 1
            if (end - slash).isMultiple(of: 2) { break }
          }
        } else if bytes[index] == 0x3a {
          count += 1
          index += 1
        } else {
          index += 1
        }
      }
      return count
    }
  }

  public static func signed(_ members: [String: LogicJSON]) throws -> LogicJSON {
    var copy = members
    copy["sha256"] = .string(try digest(members))
    return .object(copy)
  }

  public static func check(_ copy: LogicJSON, app: String) throws {
    guard var members = copy.object,
          let sha = members.removeValue(forKey: "sha256")?.text,
          Set(members.keys) == Set(["app", "format", "made_on", "workspace"] + (members["register"] == nil ? [] : ["register"])),
          members["format"]?.text == format, members["app"]?.text == app,
          let madeOn = members["made_on"]?.text,
          (try? Date.ISO8601FormatStyle(includingFractionalSeconds: madeOn.contains(".")).parse(madeOn)) != nil,
          try digest(members) == sha else { throw Failure.bad }
  }

  private static func digest(_ members: [String: LogicJSON]) throws -> String {
    var hash = SHA256()
    // The bytes for the hash member itself also count against the file limit.
    try write(.object(members), limit: maxBytes - 76) { hash.update(data: $0) }
    return hash.finalize().map { String(format: "%02x", $0) }.joined()
  }

  /// Emit canonical JSON without building a second copy of the full picture payload in memory.
  public static func write(_ copy: LogicJSON, limit: Int = maxBytes, to sink: (Data) throws -> Void) throws {
    var count = 0
    let encoder = JSONEncoder()
    encoder.outputFormatting = .withoutEscapingSlashes
    func emit(_ data: Data) throws {
      count += data.count
      guard count <= limit else { throw Failure.tooBig }
      try sink(data)
    }
    func text(_ value: String) throws { try emit(Data(value.utf8)) }
    func value(_ json: LogicJSON) throws {
      switch json {
      case let .object(fields):
        try text("{")
        for (index, key) in fields.keys.sorted(by: compareText).enumerated() {
          if index > 0 { try text(",") }
          try emit(encoder.encode(key))
          try text(":")
          try value(fields[key]!)
        }
        try text("}")
      case let .array(items):
        try text("[")
        for (index, item) in items.enumerated() {
          if index > 0 { try text(",") }
          try value(item)
        }
        try text("]")
      case let .number(number) where number == 0:
        try text("0")
      case .number:
        // Web writes 1e-7 where the encoder writes 1e-07.
        let written = String(decoding: try encoder.encode(json), as: UTF8.self)
        try text(written.replacingOccurrences(of: #"e([+-])0+(?=\d)"#, with: "e$1", options: .regularExpression))
      default:
        try emit(encoder.encode(json))
      }
    }
    try value(copy)
  }

  public static func pictureType(_ bytes: Data) -> String {
    bytes.starts(with: [0x89, 0x50, 0x4e, 0x47]) ? "image/png" : "image/jpeg"
  }
}
