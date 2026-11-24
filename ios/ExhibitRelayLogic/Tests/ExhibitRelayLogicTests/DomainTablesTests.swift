import ExhibitRelayLogic
import Foundation
import Testing

@Test func joinsAppTablesAndRejectsCollisions() throws {
  for table in ["strings", "events"] {
    let suffix = table == "strings" ? ".en.json" : ".json"
    let shell = try #require(try Fixtures.json("tables/" + table + suffix).object)
    let app = try #require(try Fixtures.json("tables/" + table + ".domain" + suffix).object)
    let joined = try joinTables(shell, app, kind: table)
    #expect(joined.count == shell.count + app.count)
    let key = try #require(shell.keys.sorted().first)
    #expect(throws: LogicError.duplicateTableEntry(kind: table, key: key)) {
      try joinTables(shell, [key: .null], kind: table)
    }
  }
}

@Test func joinsWorkspaceSchemaUsingAppReferences() throws {
  let shell = try Fixtures.json("schemas/workspace.schema.json")
  let app = try Fixtures.json("schemas/workspace_fields.schema.json")
  let joined = try joinWorkspaceSchemas(shell, app)
  for key in try #require(app["properties"]?.object).keys {
    #expect(joined["properties"]?[key]?["$ref"]?.text == "workspace_fields.schema.json#/properties/\(key)")
  }
  #expect(joined["additionalProperties"] == .bool(false))
  let required = (shell["required"]?.array ?? []) + (app["required"]?.array ?? [])
  #expect(joined["required"]?.array == required)
}

@Test func picksAppTourCopyAndShellFallback() throws {
  let shell: [String: String] = try Fixtures.load("tables/strings.en.json")
  let app = try Fixtures.words()
  let title = try #require(app["app.tour.2.title"] ?? shell["tour.2.title"])
  let line = try #require(app["app.tour.2.line_model"] ?? app["app.tour.2.line"] ?? shell["tour.2.line_model"])
  #expect(pickTourCopy(shell: shell, app: app, card: .second, hasModel: true) == TourCopy(title: title, line: line))
  let fallback = try #require(shell["tour.2.line_none"])
  #expect(pickTourCopy(shell: shell, app: [:], card: .second).line == fallback)
}

@Test func refusesInvalidCollectionParentsAndPrivateDerivedFields() throws {
  let privateFields = try Fixtures.json("tables/device_only.json")
  let root: LogicJSON = .object(["schema": .string("card.schema.json")])
  let nested = try root.changed(["parent": .array([.string("cards")])])
  let third = try root.changed(["parent": .array([.string("notes")])])
  let hidden = try root.changed(["derived": .array([.string("image")])])
  #expect(try checkCollectionsTable(.object(["cards": root, "notes": nested]), privateFields: privateFields).count == 2)
  for table in [
    ["jobs": root], ["workspace": root], ["notes": nested],
    ["cards": root, "notes": nested, "lines": third], ["cards": hidden],
  ] {
    #expect(throws: (any Error).self) { try checkCollectionsTable(.object(table), privateFields: privateFields) }
  }
  #expect(isRecordId(String(repeating: "Aa", count: 32)))
  #expect(!isRecordId(String(repeating: "A", count: 65)))
  #expect(!isRecordId("Card\n"))
}
