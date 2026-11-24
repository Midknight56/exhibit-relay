import ExhibitRelayLogic
import Testing

private let domainFiles = [
  "settings": "settings", "cards": "card", "objects": "object", "places": "place", "history": "history",
]

@Test func validatesCollectionDefinitionsAndCloudRecords() throws {
  let table = try Fixtures.json("tables/collections.domain.json")
  let deviceOnly = try Fixtures.json("tables/device_only.json")
  let collections = try checkCollectionsTable(table, privateFields: deviceOnly)
  #expect(Set(collections.keys) == Set(domainFiles.keys))
  #expect(collections["objects"]?.derived == ["unknowns"])
  let logic = try Fixtures.domain()
  let rows = try Fixtures.fixture("logic/domain_records")
  let properties = try Fixtures.json("schemas/card.schema.json").field("properties")
  for (key, file) in domainFiles {
    let row = try rows.field(key)
    #expect(logic.schemas.isValid(row, schema: "\(file).schema.json"))
    for field in try deviceOnly.decode([String].self) {
      #expect(properties[field] != nil)
      #expect(row[field] == nil)
    }
  }
}

@Test func refusesInvalidProofLinksAndStatus() throws {
  let schemas = try Fixtures.domain().schemas
  let card = try Fixtures.sample("cards")
  let fields = try card.field("fields").changed(["number": .object(["value": .string("1987.12.3"), "quote": .string("")])])
  #expect(try !schemas.isValid(card.changed(["fields": fields]), schema: "card.schema.json"))
  let object = try Fixtures.sample("objects")
  let ids: [LogicJSON] = (0..<21).map { .string("card-\($0)") }
  #expect(try !schemas.isValid(object.changed(["card_ids": .array(ids)]), schema: "object.schema.json"))
  #expect(try !schemas.isValid(object.changed(["status": .string("lost")]), schema: "object.schema.json"))
}
