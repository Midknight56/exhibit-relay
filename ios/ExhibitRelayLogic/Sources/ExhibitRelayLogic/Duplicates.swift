public struct NumberedObject: Codable, Equatable, Sendable {
  public var id: String
  public var number: String

  public init(id: String, number: String) {
    self.id = id
    self.number = number
  }
}

public struct DuplicateGroup: Codable, Equatable, Sendable {
  public var number: String
  public var kind: DuplicateKind
  public var objectIds: [String]

  public init(number: String, kind: DuplicateKind, objectIds: [String]) {
    self.number = number
    self.kind = kind
    self.objectIds = objectIds
  }

  enum CodingKeys: String, CodingKey {
    case number, kind
    case objectIds = "object_ids"
  }
}

public enum DuplicateKind: String, Codable, Sendable { case exact, near }

public func duplicateGroups(_ objects: [NumberedObject]) -> [DuplicateGroup] {
  var byNumber: [[UInt16]: [String: String]] = [:]
  for object in objects {
    let key = Array(normalise(object.number).utf16)
    byNumber[key, default: [:]][object.id] = object.number
  }

  return byNumber.compactMap { key, group in
    guard group.count > 1 else { return nil }
    let kind: DuplicateKind = Set(group.values.map { Array($0.utf16) }).count == 1 ? .exact : .near
    return DuplicateGroup(
      number: String(decoding: key, as: UTF16.self), kind: kind,
      objectIds: group.keys.sorted(by: compareText)
    )
  }.sorted { compareText($0.number, $1.number) }
}
