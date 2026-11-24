import ExhibitRelayLogic
import Testing

private struct Box: Decodable {
  let cards: [CardRecord]
  let objects: [ObjectRecord]
  let places: [PlaceRecord]
}

@Test func validatesSixtyIntakeObjectsAndAllCardProof() throws {
  let logic = try Fixtures.domain()
  let box = try Fixtures.fixture("intake/box")
  #expect(try box.list("objects").count == 60)
  for (key, schema) in [("cards", "card"), ("objects", "object"), ("places", "place")] {
    let rows = try box.list(key)
    #expect(try Set(rows.map { try $0.string("id") }).count == rows.count)
    for row in rows {
      #expect(logic.schemas.isValid(row, schema: "\(schema).schema.json"))
    }
  }
  for card in try box.decode(Box.self).cards {
    for field in card.fields.all {
      #expect(logic.checkField(card.transcript, field: field) == field)
    }
  }
}

@Test func findsSeededDuplicateGroupsAndUnknowns() throws {
  let box: Box = try Fixtures.load("fixtures/intake/box.json")
  let expected = try Fixtures.fixture("intake/expected")
  let groups = duplicateGroups(box.objects.map(\.numbered))
  try Fixtures.equal(groups, expected["duplicates"])
  #expect(groups.count >= 6)
  #expect(groups.contains { $0.kind == .exact })
  #expect(groups.contains { $0.kind == .near })
  #expect(groups.contains { $0.number == "2026.14.3" })
  struct Missing: Encodable { let id: String; let missing: [UnknownKind] }
  let unknowns = box.objects.map { object in
    Missing(id: object.id, missing: objectUnknowns(object.proofLinks, cards: box.cards, places: box.places))
  }
  try Fixtures.equal(unknowns.filter { !$0.missing.isEmpty }, expected["unknowns"])
  for kind in UnknownKind.allCases {
    #expect(unknowns.flatMap(\.missing).count(where: { $0 == kind }) >= 4)
  }
  #expect(unknowns.contains { $0.missing.isEmpty })
}

@Test func reviewsSixIntakeCardsAndRoundTripsFullBox() throws {
  let logic = try Fixtures.domain()
  let box: Box = try Fixtures.load("fixtures/intake/box.json")
  let journey = try Fixtures.fixture("intake/expected").field("journey")
  let cardIds = try journey.field("card_ids").decode([String].self)
  let objectIds = try journey.field("object_ids").decode([String].self)
  let duplicateIds = try journey.field("duplicate_ids").decode([String].self)
  let undatedIds = try journey.field("undated_ids").decode([String].self)
  let cards = box.cards.filter { cardIds.contains($0.id) }
  let objects = box.objects.filter { objectIds.contains($0.id) }
  #expect(cards.count == 6)
  #expect(objects.count == 6)
  #expect(cards.count(where: { $0.fields.dateReceived.value.isEmpty }) == 1)
  let groups = duplicateGroups(objects.map(\.numbered))
  #expect(groups.count == 1)
  #expect(groups.first?.kind == .exact)
  #expect(groups.first?.objectIds == duplicateIds)
  #expect(objects.filter { objectUnknowns($0.proofLinks, cards: cards, places: box.places).contains(.noDate) }.map(\.id) == undatedIds)
  let fixedNumber = try journey.string("fixed_number")
  let reviewed = objects.map { object in
    var object = object
    if object.id == duplicateIds[1] { object.number = fixedNumber }
    object.status = .approved
    return object
  }
  #expect(duplicateGroups(reviewed.map(\.numbered)).isEmpty)
  let changes = Dictionary(uniqueKeysWithValues: reviewed.map { ($0.id, $0) })
  let workspace = try WorkspaceRecords(
    settings: [Fixtures.record("settings")], cards: box.cards,
    objects: box.objects.map { changes[$0.id] ?? $0 }, places: box.places, history: [Fixtures.record("history")]
  )
  let exported = try logic.exportJson(workspace)
  let imported = try logic.importJson(exported)
  #expect(imported.objects.count == 60)
  #expect(imported.objects.filter { changes[$0.id] != nil } == reviewed)
  #expect(try logic.exportJson(imported) == exported)
}
