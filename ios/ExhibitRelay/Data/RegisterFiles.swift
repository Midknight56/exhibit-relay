import ExhibitRelayLogic
import Foundation
import HybridKit

extension AppModel {
  func previewRegister(_ text: String, columns: CsvColumns) -> CsvResult {
    registerLogic.importCsv(text, columns: columns, places: registerRecords.places)
  }

  func importRegister(_ preview: CsvResult) -> Bool {
    guard canEditRegister, !preview.good.isEmpty else { return false }
    let at = Dates.stamp()
    var history = registerRecords.history
    var rows: [(String, String, any Encodable)] = []
    let places = Set(registerRecords.places.map(\.id))
    for row in preview.good {
      guard row.placeId.map(places.contains) ?? true else { return false }
      let id = Dates.newId()
      let object = ObjectRecord(id: id, number: row.number, name: row.name, description: row.description,
                                descriptionState: row.description.isEmpty ? .none : .approved, status: .reviewed,
                                cardIds: [], placeId: row.placeId, unknowns: nil, createdAt: at, updatedAt: at, revision: 1)
      let change = historyRow(target: id, action: "csv_import", new: row.number, at: at)
      guard let appended = try? registerLogic.appendHistory(history, row: change) else { return false }
      history = appended
      rows += [("objects", id, object), ("history", change.id, change)]
    }
    guard commit(rows) else { return false }
    log("csv_import", ["rows_bucket": .word(Self.rowBucket(preview.good.count)),
                       "bad_rows_bucket": .word(Self.rowBucket(preview.bad.count))])
    return true
  }

  private static func rowBucket(_ count: Int) -> String {
    switch count {
    case 0: "none"
    case 1: "single"
    case 2...6: "few"
    default: "many"
    }
  }

  func registerCSV() -> String {
    let records = registerRecords
    let places = Dictionary(records.places.map { ($0.id, $0.label) }, uniquingKeysWith: { first, _ in first })
    return exportCsv(records.objects.map {
      RegisterRow(number: $0.number, name: $0.name, description: $0.description, placeId: $0.placeId)
    }, placeLabel: { places[$0] })
  }

  func registerJSON() -> String? {
    var records = registerRecords
    records.cards = records.cards.map { card in
      var clean = card
      clean.transcript = removeDonorLines(card.transcript, donorText: card.donorText)
      return clean
    }
    return try? registerLogic.exportJson(records)
  }

  func writeRegisterExport(_ data: Data, format: String) -> URL? {
    let url = exportFolder.appending(path: "\(Dates.newId()).\(format)")
    do {
      try FileManager.default.createDirectory(at: exportFolder, withIntermediateDirectories: true)
      try data.write(to: url, options: [.atomic, .completeFileProtection])
      log("export", ["format": .word(format)])
      return url
    } catch {
      return nil
    }
  }
}

extension AppModel {
  /// Only the heading is read here for the column picker. The logic package parses and validates the full CSV.
  func registerCSVHeader(_ text: String) -> [String] {
    let text = text.hasPrefix("\u{FEFF}") ? String(text.dropFirst()) : text
    let field = try! NSRegularExpression(pattern: #"\G(?: "((?:[^"]|"")*)" | ([^",\r\n]*) )(,|\r\n|\r|\n|\z)"#,
                                         options: .allowCommentsAndWhitespace)
    let source = text as NSString
    var columns: [String] = []
    var offset = 0
    while let match = field.firstMatch(in: text, options: .anchored, range: NSRange(location: offset, length: source.length - offset)) {
      let quoted = match.range(at: 1)
      let value = quoted.location == NSNotFound
        ? source.substring(with: match.range(at: 2))
        : source.substring(with: quoted).replacingOccurrences(of: "\"\"", with: "\"")
      columns.append(value)
      if source.substring(with: match.range(at: 3)) != "," { return columns }
      offset = NSMaxRange(match.range)
    }
    return []
  }

  func canImportRegisterJSON(_ text: String) -> Bool { (try? registerLogic.importJson(text)) != nil }

  func importRegisterJSON(_ text: String) -> Bool {
    guard canEditRegister, let records = try? registerLogic.importJson(text) else { return false }
    var rows: [(String, String, any Encodable)] = []
    func add<Value: Codable & Equatable>(_ incoming: [Value], kind: String, id: KeyPath<Value, String>) -> Bool {
      for value in incoming {
        let key = value[keyPath: id]
        if let existing = store.get(kind, key, as: Value.self) {
          guard value == existing else { return false }
        } else {
          rows.append((kind, key, value))
        }
      }
      return true
    }
    guard add(records.settings, kind: "settings", id: \.id),
          add(records.cards, kind: "cards", id: \.id),
          add(records.objects, kind: "objects", id: \.id),
          add(records.places, kind: "places", id: \.id),
          add(records.history, kind: "history", id: \.id) else { return false }
    return commit(rows)
  }
}
