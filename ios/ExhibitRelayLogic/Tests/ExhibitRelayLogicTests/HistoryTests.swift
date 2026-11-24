import ExhibitRelayLogic
import Testing

@Test func appendsHistoryWithoutChangingPreviousRows() throws {
  let logic = try Fixtures.domain()
  let first: HistoryRecord = try Fixtures.record("history")
  var approval = first
  approval.id = "hist-2"
  approval.old = "reviewed"
  approval.new = "approved"
  let previous = [first]
  #expect(try logic.appendHistory(previous, row: approval) == [first, approval])
  #expect(previous == [first])
}

@Test func refusesDuplicateHistoryIdAndOverlongText() throws {
  let logic = try Fixtures.domain()
  let row: HistoryRecord = try Fixtures.record("history")
  #expect(throws: LogicError.invalidHistory("id")) { try logic.appendHistory([row], row: row) }
  for keyPath in [\HistoryRecord.old, \HistoryRecord.new] {
    var long = row
    long[keyPath: keyPath] = String(repeating: "x", count: 2001)
    let field = keyPath == \HistoryRecord.old ? "old" : "new"
    #expect(throws: LogicError.invalidHistory(field)) { try logic.appendHistory([], row: long) }
  }
}
