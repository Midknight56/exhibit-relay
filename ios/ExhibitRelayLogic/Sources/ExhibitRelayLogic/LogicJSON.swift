import Foundation

public enum LogicJSON: Codable, Equatable, Sendable {
  case null
  case bool(Bool)
  case number(Double)
  case string(String)
  case array([LogicJSON])
  case object([String: LogicJSON])

  public var text: String? { if case let .string(value) = self { value } else { nil } }
  public var number: Double? { if case let .number(value) = self { value } else { nil } }
  public var integer: Int? { number.flatMap(Int.init(exactly:)) }
  public var array: [LogicJSON]? { if case let .array(value) = self { value } else { nil } }
  public var object: [String: LogicJSON]? { if case let .object(value) = self { value } else { nil } }
  public subscript(_ key: String) -> LogicJSON? { object?[key] }

  public init(json: String) throws { self = try JSONDecoder().decode(Self.self, from: Data(json.utf8)) }
  public init<T: Encodable>(encoding value: T) throws {
    self = try JSONDecoder().decode(Self.self, from: JSONEncoder().encode(value))
  }
  public func decode<T: Decodable>(_ type: T.Type) throws -> T {
    try JSONDecoder().decode(type, from: JSONEncoder().encode(self))
  }

  public init(from decoder: Decoder) throws {
    let c = try decoder.singleValueContainer()
    if c.decodeNil() { self = .null }
    else if let value = try? c.decode(Bool.self) { self = .bool(value) }
    else if let value = try? c.decode(Double.self) { self = .number(value) }
    else if let value = try? c.decode(String.self) { self = .string(value) }
    else if let value = try? c.decode([LogicJSON].self) { self = .array(value) }
    else { self = .object(try c.decode([String: LogicJSON].self)) }
  }

  public func encode(to encoder: Encoder) throws {
    var c = encoder.singleValueContainer()
    switch self {
    case .null: try c.encodeNil()
    case let .bool(value): try c.encode(value)
    case let .number(value): try c.encode(value)
    case let .string(value): try c.encode(value)
    case let .array(value): try c.encode(value)
    case let .object(value): try c.encode(value)
    }
  }
}

extension LogicJSON {
  public func canonicalJSON() throws -> String {
    switch self {
    case let .string(text):
      var quoted = "\""
      for scalar in text.unicodeScalars {
        switch scalar {
        case "\"": quoted += #"\""#
        case "\\": quoted += #"\\"#
        case "\n": quoted += #"\n"#
        case "\r": quoted += #"\r"#
        case "\t": quoted += #"\t"#
        case "\u{8}": quoted += #"\b"#
        case "\u{C}": quoted += #"\f"#
        case "\u{0}"..."\u{1F}": quoted += String(format: #"\u%04x"#, scalar.value)
        default: quoted.unicodeScalars.append(scalar)
        }
      }
      return quoted + "\""
    case let .array(items):
      return try "[" + items.map { try $0.canonicalJSON() }.joined(separator: ",") + "]"
    case let .object(fields):
      let pairs = try fields.sorted { compareText($0.key, $1.key) }.map { key, value in
        try LogicJSON.string(key).canonicalJSON() + ":" + value.canonicalJSON()
      }
      return "{" + pairs.joined(separator: ",") + "}"
    default:
      return String(decoding: try JSONEncoder().encode(self), as: UTF8.self)
    }
  }
}

extension LogicJSON {
  init(contentsOf url: URL) throws {
    self = try JSONDecoder().decode(Self.self, from: Data(contentsOf: url))
  }
}
