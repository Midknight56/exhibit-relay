import Foundation

public struct TourCopy: Codable, Equatable, Sendable {
  public var title: String
  public var line: String

  public init(title: String, line: String) {
    self.title = title
    self.line = line
  }
}

public enum TourCard: Int, Sendable { case first = 1, second, third }

public func joinTables<T>(_ shell: [String: T], _ app: [String: T], kind: String) throws -> [String: T] {
  var joined = shell
  for (key, value) in app {
    if shell.index(forKey: key) != nil { throw LogicError.duplicateTableEntry(kind: kind, key: key) }
    joined[key] = value
  }
  return joined
}

public func pickTourCopy(
  shell: [String: String], app: [String: String], card: TourCard, hasModel: Bool = false
) -> TourCopy {
  let key = "tour.\(card.rawValue)"
  let title = app["app.\(key).title"] ?? shell["\(key).title"] ?? "\(key).title"
  let lineKey = "\(key).line"
  if card == .second {
    let specific = hasModel ? "tour.2.line_model" : "tour.2.line_none"
    return TourCopy(
      title: title, line: app["app.\(specific)"] ?? app["app.\(lineKey)"] ?? shell[specific] ?? specific
    )
  }
  return TourCopy(title: title, line: app["app.\(lineKey)"] ?? shell[lineKey] ?? lineKey)
}

public func joinWorkspaceSchemas(_ shell: LogicJSON, _ app: LogicJSON) throws -> LogicJSON {
  // Keep app properties in their original file so their relative references still resolve.
  var joined = shell.object ?? [:]
  let properties: [String: LogicJSON] = Dictionary(uniqueKeysWithValues: (app["properties"]?.object ?? [:]).keys.map { key in
    let pointer = key.replacingOccurrences(of: "~", with: "~0").replacingOccurrences(of: "/", with: "~1")
    return (key, .object(["$ref": .string("workspace_fields.schema.json#/properties/\(pointer)")]))
  })
  joined["properties"] = .object(try joinTables(shell["properties"]?.object ?? [:], properties, kind: "workspace field"))
  joined["required"] = .array((shell["required"]?.array ?? []) + (app["required"]?.array ?? []))
  joined["additionalProperties"] = .bool(false)
  return .object(joined)
}
