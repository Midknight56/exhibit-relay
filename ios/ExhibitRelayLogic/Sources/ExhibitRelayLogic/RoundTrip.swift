extension DomainLogic {
  static func applyLimits(_ rules: [RegisterLimit: Int], to schemas: inout DomainSchemas) throws {
    let limits: [(String, String, String, RegisterLimit)] = [
      ("object", "number", "minLength", .objectNumberMin),
      ("object", "number", "maxLength", .objectNumberMax),
      ("object", "name", "minLength", .objectNameMin),
      ("object", "name", "maxLength", .objectNameMax),
      ("object", "description", "minLength", .objectDescriptionMin),
      ("object", "description", "maxLength", .objectDescriptionMax),
      ("object", "card_ids", "maxItems", .objectCardIdsMax),
      ("object", "revision", "minimum", .objectRevisionMin),
      ("object", "revision", "maximum", .objectRevisionMax),
      ("place", "label", "minLength", .placeLabelMin),
      ("place", "label", "maxLength", .placeLabelMax),
      ("place", "revision", "minimum", .placeRevisionMin),
      ("place", "revision", "maximum", .placeRevisionMax),
      ("history", "target", "minLength", .historyTargetMin),
      ("history", "target", "maxLength", .historyTargetMax),
      ("history", "action", "minLength", .historyActionMin),
      ("history", "action", "maxLength", .historyActionMax),
      ("history", "old", "minLength", .historyOldMin),
      ("history", "old", "maxLength", .historyOldMax),
      ("history", "new", "minLength", .historyNewMin),
      ("history", "new", "maxLength", .historyNewMax),
    ]
    for (schema, property, constraint, rule) in limits {
      try schemas.replaceLimit(rules[rule]!, file: "\(schema).schema.json", path: ["properties", property, constraint])
    }
  }

  public func exportJson(_ workspace: WorkspaceRecords) throws -> String {
    let ordered = WorkspaceRecords(
      settings: workspace.settings.sorted { compareText($0.id, $1.id) },
      cards: workspace.cards.sorted { compareText($0.id, $1.id) },
      objects: workspace.objects.sorted { compareText($0.id, $1.id) },
      places: workspace.places.sorted { compareText($0.id, $1.id) },
      history: workspace.history.sorted { compareText($0.id, $1.id) }
    )
    let omitted = deviceOnly.union(["unknowns"])
    return try LogicJSON(encoding: ordered).omitting(omitted).canonicalJSON()
  }

  public func importJson(_ json: String) throws -> WorkspaceRecords {
    let workspace = try LogicJSON(json: json)
    guard workspace.object != nil else { throw LogicError.invalidWorkspace }
    return try WorkspaceRecords(
      settings: readRecords(workspace, collection: "settings", schema: "settings.schema.json"),
      cards: readRecords(workspace, collection: "cards", schema: "card.schema.json"),
      objects: readRecords(workspace, collection: "objects", schema: "object.schema.json"),
      places: readRecords(workspace, collection: "places", schema: "place.schema.json"),
      history: readRecords(workspace, collection: "history", schema: "history.schema.json")
    )
  }

  private func readRecords<Record: Decodable>(_ workspace: LogicJSON, collection: String, schema: String) throws -> [Record] {
    guard let rows = workspace[collection]?.array else { throw LogicError.missingCollection(collection) }
    let omitted = deviceOnly.union(["unknowns"])
    var seen: Set<String> = []
    return try rows.map { row in
      guard var fields = row.object else { throw LogicError.invalidRecord(collection) }
      fields = fields.filter { !omitted.contains($0.key) }
      if collection == "objects" { fields["unknowns"] = .null }
      let record = LogicJSON.object(fields)
      guard schemas.isValid(record, schema: schema), let id = record["id"]?.text else {
        throw LogicError.invalidRecord(collection)
      }
      guard seen.insert(id).inserted else { throw LogicError.duplicateRecord(collection) }
      return try record.decode(Record.self)
    }
  }
}

private extension LogicJSON {
  func omitting(_ keys: Set<String>) -> Self {
    switch self {
    case let .array(items): return .array(items.map { $0.omitting(keys) })
    case let .object(fields): return .object(fields.filter { !keys.contains($0.key) }.mapValues { $0.omitting(keys) })
    default: return self
    }
  }
}
