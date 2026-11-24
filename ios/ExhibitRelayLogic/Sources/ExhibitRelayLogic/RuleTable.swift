import Foundation

public enum LogicError: Error, Equatable {
  case invalidRuleTable, invalidModelTable, invalidCloudBody
  case invalidCollectionsTable, invalidCollection, invalidCollectionParent, privateDerivedField
  case invalidHistory(String), invalidWorkspace, missingCollection(String), invalidRecord(String), duplicateRecord(String)
  case consentRequired, onlyOnDevice
  case duplicateTableEntry(kind: String, key: String)
}

public struct RuleTable: Sendable {
  private let values: [String: Int]

  public init(_ json: LogicJSON) throws {
    guard let rows = json.object, !rows.isEmpty else { throw LogicError.invalidRuleTable }
    values = try rows.mapValues { row in
      guard let value = row["value"]?.integer, value >= 0,
            let source = row["source"]?.text, !LogicText.isBlank(source) else {
        throw LogicError.invalidRuleTable
      }
      return value
    }
  }

  public subscript(_ key: String) -> Int? { values[key] }

  static func load<Limit: CaseIterable & RawRepresentable>(
    _ type: Limit.Type, shared: URL, file: String
  ) throws -> [Limit: Int] where Limit.RawValue == String {
    let table = try RuleTable(LogicJSON(contentsOf: shared.appending(path: "rules/\(file).json")))
    return try Dictionary(uniqueKeysWithValues: Limit.allCases.map { limit in
      guard let value = table[limit.rawValue] else { throw LogicError.invalidRuleTable }
      return (limit, value)
    })
  }
}

enum RegisterLimit: String, CaseIterable, Sendable {
  case objectNumberMin = "object_number_min"
  case objectNumberMax = "object_number_max"
  case objectNameMin = "object_name_min"
  case objectNameMax = "object_name_max"
  case objectDescriptionMin = "object_description_min"
  case objectDescriptionMax = "object_description_max"
  case objectCardIdsMax = "object_card_ids_max"
  case placeLabelMin = "place_label_min"
  case placeLabelMax = "place_label_max"
  case objectRevisionMin = "object_revision_min"
  case objectRevisionMax = "object_revision_max"
  case placeRevisionMin = "place_revision_min"
  case placeRevisionMax = "place_revision_max"
  case historyTargetMin = "history_target_min"
  case historyTargetMax = "history_target_max"
  case historyActionMin = "history_action_min"
  case historyActionMax = "history_action_max"
  case historyOldMin = "history_old_min"
  case historyOldMax = "history_old_max"
  case historyNewMin = "history_new_min"
  case historyNewMax = "history_new_max"
  case cardFieldValueMax = "card_field_value_max"
  case cardFieldQuoteMax = "card_field_quote_max"
  case csvRowsMax = "csv_rows_max"
}
