import Foundation

public struct CsvColumns: Codable, Equatable, Sendable {
  public var number: Int
  public var name: Int
  public var description: Int?
  public var place: Int?

  public init(number: Int, name: Int, description: Int? = nil, place: Int? = nil) {
    self.number = number
    self.name = name
    self.description = description
    self.place = place
  }
}

public struct RegisterRow: Codable, Equatable, Sendable {
  public var number: String
  public var name: String
  public var description: String
  public var placeId: String?

  public init(number: String, name: String, description: String, placeId: String?) {
    self.number = number
    self.name = name
    self.description = description
    self.placeId = placeId
  }

  enum CodingKeys: String, CodingKey {
    case number, name, description
    case placeId = "place_id"
  }

  public init(from decoder: Decoder) throws {
    let fields = try decoder.container(keyedBy: CodingKeys.self)
    number = try fields.decode(String.self, forKey: .number)
    name = try fields.decode(String.self, forKey: .name)
    description = try fields.decode(String.self, forKey: .description)
    placeId = try fields.decode(String?.self, forKey: .placeId)
  }

  public func encode(to encoder: Encoder) throws {
    var fields = encoder.container(keyedBy: CodingKeys.self)
    try fields.encode(number, forKey: .number)
    try fields.encode(name, forKey: .name)
    try fields.encode(description, forKey: .description)
    try fields.encode(placeId, forKey: .placeId)
  }
}

public struct CsvIssue: Codable, Equatable, Sendable {
  public var line: Int
  public var reason: CsvReason

  public init(line: Int, reason: CsvReason) {
    self.line = line
    self.reason = reason
  }
}

public struct CsvResult: Codable, Equatable, Sendable {
  public var good: [RegisterRow]
  public var bad: [CsvIssue]

  public init(good: [RegisterRow], bad: [CsvIssue]) {
    self.good = good
    self.bad = bad
  }
}

public enum CsvReason: String, Codable, Sendable {
  case missingNumber = "missing_number"
  case numberTooLong = "number_too_long"
  case nameMissing = "name_missing"
  case nameTooLong = "name_too_long"
  case descriptionTooLong = "description_too_long"
  case unknownPlace = "unknown_place"
  case duplicateInFile = "duplicate_in_file"
  case malformedCsv = "malformed_csv"
  case rowLimit = "row_limit"
}

public func exportCsv(_ rows: [RegisterRow], placeLabel: (String) -> String? = { $0 }) -> String {
  let header = "number,name,description,place\r\n"
  func escape(_ cell: String) -> String {
    guard cell.utf8.contains(where: { [UInt8(ascii: "\""), UInt8(ascii: ","), 13, 10].contains($0) }) else {
      return cell
    }
    return "\"" + cell.replacingOccurrences(of: "\"", with: "\"\"", options: .literal) + "\""
  }
  return rows.reduce(into: header) { output, row in
    let place = row.placeId.flatMap(placeLabel) ?? ""
    output += [row.number, row.name, row.description, place].map(escape).joined(separator: ",") + "\r\n"
  }
}

private struct CsvRow {
  let line: Int
  let cells: [String]
  let malformed: Bool
}

private struct CsvReader: IteratorProtocol {
  private enum State { case plain, quoted, closed }
  private var input: String.UTF8View
  private var index: String.UTF8View.Index
  private var line = 1

  init(_ text: String) {
    input = text.utf8
    index = input.starts(with: [0xEF, 0xBB, 0xBF]) ? input.index(input.startIndex, offsetBy: 3) : input.startIndex
  }

  mutating func next() -> CsvRow? {
    guard index < input.endIndex else { return nil }
    let start = line
    var cells: [String] = []
    var cell: [UInt8] = []
    var state = State.plain
    var malformed = false
    let quote = UInt8(ascii: "\"")
    let comma = UInt8(ascii: ",")
    let cr = UInt8(ascii: "\r")
    let lf = UInt8(ascii: "\n")
    while index < input.endIndex {
      let byte = input[index]
      input.formIndex(after: &index)
      let next = index < input.endIndex ? input[index] : nil
      if byte == cr || byte == lf {
        let crlf = byte == cr && next == lf
        if crlf { input.formIndex(after: &index) }
        line += 1
        if state != .quoted { break }
        cell.append(byte)
        if crlf { cell.append(lf) }
      } else if state == .quoted {
        if byte == quote && next == quote {
          cell.append(quote)
          input.formIndex(after: &index)
        } else if byte == quote {
          state = .closed
        } else {
          cell.append(byte)
        }
      } else if byte == comma {
        cells.append(String(decoding: cell, as: UTF8.self))
        cell.removeAll(keepingCapacity: true)
        state = .plain
      } else if byte == quote && state == .plain && cell.isEmpty {
        state = .quoted
      } else {
        if state == .closed || byte == quote { malformed = true }
        cell.append(byte)
      }
    }
    cells.append(String(decoding: cell, as: UTF8.self))
    return CsvRow(line: start, cells: cells, malformed: malformed || state == .quoted)
  }
}

extension DomainLogic {
  public func importCsv(_ csv: String, columns: CsvColumns, places: [PlaceRecord]) -> CsvResult {
    var result = CsvResult(good: [], bad: [])
    let ids = Set(places.map { Array($0.id.utf8) })
    let labels = Dictionary(grouping: places, by: { Array($0.label.utf8) })
    var seen: Set<[UInt8]> = []
    var reader = CsvReader(csv)
    if let header = reader.next(), header.malformed {
      result.bad.append(CsvIssue(line: header.line, reason: .malformedCsv))
    }

    var count = 0
    while let row = reader.next() {
      count += 1
      if count > limit(.csvRowsMax) {
        result.bad.append(CsvIssue(line: row.line, reason: .rowLimit))
        continue
      }
      if row.malformed {
        result.bad.append(CsvIssue(line: row.line, reason: .malformedCsv))
        continue
      }
      func cell(_ index: Int?) -> String {
        guard let index, row.cells.indices.contains(index) else { return "" }
        return row.cells[index]
      }

      let place = LogicText.trim(cell(columns.place))
      let placeKey = Array(place.utf8)
      let matchingLabels = labels[placeKey] ?? []
      let placeId = ids.contains(placeKey) ? place : (matchingLabels.count == 1 ? matchingLabels.first?.id : nil)
      let record = RegisterRow(
        number: cell(columns.number), name: cell(columns.name), description: cell(columns.description), placeId: placeId
      )
      let number = Array(normalise(record.number).utf8)
      if let reason = csvReason(record, place: place, duplicate: seen.contains(number)) {
        result.bad.append(CsvIssue(line: row.line, reason: reason))
      } else {
        result.good.append(record)
        seen.insert(number)
      }
    }
    return result
  }

  private func csvReason(_ row: RegisterRow, place: String, duplicate: Bool) -> CsvReason? {
    if LogicText.trim(row.number).unicodeScalars.count < limit(.objectNumberMin) { return .missingNumber }
    if row.number.unicodeScalars.count > limit(.objectNumberMax) { return .numberTooLong }
    if LogicText.trim(row.name).unicodeScalars.count < limit(.objectNameMin) { return .nameMissing }
    if row.name.unicodeScalars.count > limit(.objectNameMax) { return .nameTooLong }
    if row.description.unicodeScalars.count > limit(.objectDescriptionMax) { return .descriptionTooLong }
    if !place.isEmpty && row.placeId == nil { return .unknownPlace }
    return duplicate ? .duplicateInFile : nil
  }
}
