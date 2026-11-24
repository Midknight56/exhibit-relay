import ExhibitRelayLogic
import Testing

private func setupPlaces() throws -> (LogicJSON, [PlaceRecord], ObjectRecord) {
  let cases = try Fixtures.fixture("logic/place_cases")
  let sample = try Fixtures.sample("places")
  let places = try cases.list("places").map { row in
    try sample.changed(#require(row.object)).decode(PlaceRecord.self)
  }
  var object: ObjectRecord = try Fixtures.record("objects")
  object.placeId = nil
  return (cases, places, object)
}

@Test func movesObjectTwiceAndKeepsHistory() throws {
  let logic = try Fixtures.domain()
  let (cases, places, original) = try setupPlaces()
  let moves = try cases.list("moves")
  let history: [HistoryRecord] = []
  var current = original
  var appended = history
  for row in moves {
    let destination = try row.string("place_id")
    let change = try row.field("change").decode(HistoryChange.self)
    let outcome = try logic.moveObject(current, places: places, placeId: destination, change: change).get()
    #expect(outcome.object.placeId == destination)
    #expect(outcome.object.updatedAt == change.at)
    try Fixtures.equal(outcome.history, row["history"])
    appended = try logic.appendHistory(appended, row: outcome.history)
    current = outcome.object
  }
  var expected = original
  expected.placeId = try moves.last?.string("place_id")
  expected.updatedAt = try #require(moves.last).field("change").string("at")
  expected.revision += 2
  #expect(current == expected)
  let expectedHistory = try moves.map { try $0.field("history").decode(HistoryRecord.self) }
  #expect(appended == expectedHistory)
  #expect(original.placeId == nil)
  #expect(history.isEmpty)
}

@Test func refusesPlaceLoopsAndMissingPlaces() throws {
  let logic = try Fixtures.domain()
  let (cases, places, _) = try setupPlaces()
  let at = try #require(try cases.list("moves").first).field("change").string("at")
  for row in try cases.list("refusals") {
    let reason = try #require(try PlaceRefusal(rawValue: row.string("reason")))
    let result = try logic.movePlace(places, id: row.string("id"), parentId: row["parent_id"]?.text, at: at)
    #expect(result == .failure(reason))
  }
}

@Test func movesBranchToTopAndRefusesUnknownDestination() throws {
  let logic = try Fixtures.domain()
  let (cases, places, object) = try setupPlaces()
  let change = try #require(try cases.list("moves").first).field("change").decode(HistoryChange.self)
  let moved = try logic.movePlace(places, id: "box", parentId: nil, at: change.at).get()
  #expect(moved.id == "box")
  #expect(moved.parentId == nil)
  #expect(moved.revision == 2)
  #expect(throws: PlaceRefusal.unknownPlace) {
    try logic.moveObject(object, places: places, placeId: "missing", change: change).get()
  }
}
