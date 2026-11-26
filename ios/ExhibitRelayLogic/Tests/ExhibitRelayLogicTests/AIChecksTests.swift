import ExhibitRelayLogic
import Testing

private let blank: LogicJSON = .object(["value": .string(""), "quote": .string("")])
private let emptyFields: LogicJSON = .object([
  "number": blank, "object_name": blank, "date_received": blank, "description": blank,
  "location_note": blank, "donor_present": .bool(false),
])
private let draftFields = ApprovedFields(
  number: "1987.4.8", objectName: "Rim dish", dateReceived: "4 June 1987",
  description: "Glazed rim with 2 chips", locationNote: "Shelf 6"
)
private let records = [
  BatchRecord(id: "dish-a", number: "1987.4.8", name: "Rim dish", description: "Glazed rim with 2 chips"),
  BatchRecord(id: "dish-b", number: "1987.4.9", name: "Clay dish", description: "Glazed rim with a notch"),
]

@Test func checksTwelveCardTextAnswers() throws {
  let ai = try Fixtures.ai()
  let cases = try Fixtures.cases("ai/f1_texts")
  #expect(cases.count == 12)
  for row in cases {
    let matches = try ai.checkF1(row.field("answer")) == row.field("expected")
    let name = try row.string("name")
    #expect(matches, Comment(rawValue: name))
  }
}

@Test func checksThirtyCardFieldAnswers() throws {
  let ai = try Fixtures.ai()
  let cases = try Fixtures.cases("ai/f2_cards")
  #expect(cases.count == 30)
  for row in cases {
    let matches = try ai.checkF2(row.field("answer"), transcript: row.string("transcript")) == row.field("expected")
    let name = try row.string("name")
    #expect(matches, Comment(rawValue: name))
  }
}

@Test func blanksMissingQuotesAndChangedValues() throws {
  let ai = try Fixtures.ai()
  let transcript = "No. 1987.4.8\nRim dish\n4 June 1987"
  let number: LogicJSON = .object(["value": .string("1987.4.8"), "quote": .string("No. 1987.4.8")])
  let name: LogicJSON = .object(["value": .string("Clay dish"), "quote": .string("Clay dish")])
  let input = try emptyFields.changed(["number": number, "object_name": name])
  #expect(try ai.checkF2(input, transcript: transcript) == emptyFields.changed(["number": number]))
  let wrongNumber = try number.changed(["value": .string("1987.4.9")])
  #expect(try ai.checkF2(emptyFields.changed(["number": wrongNumber]), transcript: transcript) == emptyFields)
}

@Test func checksTwelveAcceptedAndTwelveRefusedDrafts() throws {
  let ai = try Fixtures.ai()
  let cases = try Fixtures.cases("ai/f4_drafts")
  #expect(cases.count(where: { $0["expected"]?["state"] != nil }) == 12)
  #expect(cases.count(where: { $0["expected"]?["reason"] != nil }) == 12)
  for row in cases {
    let matches = try ai.checkF4(row.field("answer"), fields: row.field("fields").decode(ApprovedFields.self)) == row.field("expected")
    let name = try row.string("name")
    #expect(matches, Comment(rawValue: name))
  }
}

@Test func refusesNewDraftFacts() throws {
  let ai = try Fixtures.ai()
  for (draft, reason) in [
    ("The glazed rim has 9 chips.", "new_number"),
    ("The dish came from Lumevel.", "new_name"),
    ("The dish was received on 6 June 1987.", "new_date"),
  ] {
    #expect(ai.checkF4(.object(["draft": .string(draft)]), fields: draftFields) == .object(["reason": .string(reason)]))
  }
}

@Test func checksSixCandidateBatches() throws {
  let ai = try Fixtures.ai()
  let cases = try Fixtures.cases("ai/f5_batches")
  #expect(cases.count == 6)
  for row in cases {
    let matches = try ai.checkF5(row.field("answer"), batch: row.field("records").decode([BatchRecord].self)) == row.field("expected")
    let name = try row.string("name")
    #expect(matches, Comment(rawValue: name))
  }
}

@Test func dropsPairsWithUnknownIdsOrForeignQuotes() throws {
  let ai = try Fixtures.ai()
  let pair: LogicJSON = .object([
    "a": .string("dish-a"), "b": .string("dish-b"), "quote_a": .string("Rim dish"),
    "quote_b": .string("Clay dish"), "why": .string("Both are dishes."),
  ])
  for change: [String: LogicJSON] in [["b": .string("outside")], ["quote_b": .string("Rim dish")]] {
    let answer = LogicJSON.object(["pairs": .array([try pair.changed(change)])])
    #expect(ai.checkF5(answer, batch: records) == .object(["pairs": .array([])]))
  }
}

/// The same cases as the web and Android: a date whose quote keeps the words around it (shared/fixtures/logic/f2_date_cases.json).
@Test func checksEightDateQuotes() throws {
  let ai = try Fixtures.ai()
  let cases = try Fixtures.cases("logic/f2_date_cases")
  #expect(cases.count == 8)
  for row in cases {
    let checked = try ai.checkF2(row.field("answer"), transcript: row.string("transcript"))["date_received"]
    let name = try row.string("name")
    #expect(try checked == row.field("expected"), Comment(rawValue: name))
  }
}
