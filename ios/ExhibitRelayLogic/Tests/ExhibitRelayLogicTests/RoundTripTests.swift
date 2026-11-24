import ExhibitRelayLogic
import Testing

@Test func preservesCanonicalBytesLinksAndHistory() throws {
  let logic = try Fixtures.domain()
  let cases = try Fixtures.fixture("logic/round_trip_cases")
  let card: CardRecord = try Fixtures.record("cards")
  let localCard = try Fixtures.sample("cards").changed(#require(cases["device_only"]?.object)).decode(CardRecord.self)
  let object: ObjectRecord = try Fixtures.record("objects")
  var otherObject = object
  otherObject.id = "obj-z"
  otherObject.unknowns = try cases.field("unknowns").decode([UnknownKind].self)
  let place: PlaceRecord = try Fixtures.record("places")
  let setting: SettingsRecord = try Fixtures.record("settings")
  let entry: HistoryRecord = try Fixtures.record("history")
  var otherEntry = entry
  otherEntry.id = "hist-z"
  otherEntry.new = "approved"
  otherEntry.at = "2026-11-20T15:01:00.000Z"
  let workspace = WorkspaceRecords(settings: [setting], cards: [localCard], objects: [otherObject, object],
                                   places: [place], history: [otherEntry, entry])
  let exported = try logic.exportJson(workspace)
  #expect(exported == cases["canonical"]?.text)
  let imported = try logic.importJson(exported)
  #expect(try logic.exportJson(imported) == exported)
  #expect(workspace.cards[0].photoLocalId == cases["device_only"]?["photo_local_id"]?.text)
  try Fixtures.equal(workspace.objects[0].unknowns, cases["unknowns"])

  otherObject.unknowns = nil
  #expect(imported == WorkspaceRecords(settings: [setting], cards: [card], objects: [object, otherObject],
                                       places: [place], history: [entry, otherEntry]))
}

@Test func refusesMalformedWorkspaceAndInvalidRecords() throws {
  let logic = try Fixtures.domain()
  let cases = try Fixtures.fixture("logic/round_trip_cases")
  let canonical = try LogicJSON(json: cases.string("canonical"))
  var objects = try canonical.list("objects")
  objects[0] = try objects[0].changed(["name": .string("")])
  let damaged = try canonical.changed(["objects": .array(objects)]).canonicalJSON()
  #expect(throws: LogicError.invalidRecord("objects")) { try logic.importJson(damaged) }
  #expect(throws: (any Error).self) { try logic.importJson("{") }
  #expect(throws: (any Error).self) { try logic.importJson("{}") }
}
