import ExhibitRelayLogic
import Testing

@Test func mapsCsvColumnsAndReportsPhysicalLines() throws {
  let row = try Fixtures.fixture("logic/csv_cases").field("mapped")
  let place: PlaceRecord = try Fixtures.record("places")
  let result = try Fixtures.domain().importCsv(row.string("csv"), columns: row.field("columns").decode(CsvColumns.self), places: [place])
  try Fixtures.equal(result.good, row["good"])
  try Fixtures.equal(result.bad, row["bad"])
}

@Test func roundTripsCsvEscapes() throws {
  let row = try Fixtures.fixture("logic/csv_cases").field("escaped")
  let rows = try row.list("good").map { try $0.decode(RegisterRow.self) }
  let csv = try row.string("csv")
  let place: PlaceRecord = try Fixtures.record("places")
  let columns = try row.field("columns").decode(CsvColumns.self)
  #expect(exportCsv(rows) == csv)
  #expect(try Fixtures.domain().importCsv(csv, columns: columns, places: [place]) == CsvResult(good: rows, bad: []))
}

@Test func reportsMalformedMissingAndOverlongCsvFields() throws {
  let row = try Fixtures.fixture("logic/csv_cases").field("invalid")
  let result = try Fixtures.domain().importCsv(row.string("csv"), columns: row.field("columns").decode(CsvColumns.self), places: [])
  #expect(result.good.isEmpty)
  try Fixtures.equal(result.bad, row["bad"])
}

@Test func reportsEveryCsvRowBeyondLimit() throws {
  let row = try Fixtures.fixture("logic/csv_cases").field("escaped")
  let rules = try Fixtures.json("rules/register_rules.json")
  let limit = try #require(rules["csv_rows_max"]?["value"]?.integer)
  let rows = (0..<(limit + 2)).map { "2026.7.\($0),Object,," }
  let csv = (["number,name,description,place"] + rows).joined(separator: "\n")
  let result = try Fixtures.domain().importCsv(csv, columns: row.field("columns").decode(CsvColumns.self), places: [])
  #expect(result.good.count == limit)
  #expect(result.bad == [.init(line: limit + 2, reason: .rowLimit), .init(line: limit + 3, reason: .rowLimit)])
}
