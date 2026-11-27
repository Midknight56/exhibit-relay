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

@Test func keepsDescriptionAcrossWhitespaceRuns() throws {
  let ai = try Fixtures.ai()
  let description = cardField("handle  cracked", quote: "handle\t cracked")
  let answer = LogicJSON.object(["description": description])
  let checked = ai.checkDeviceF2(answer, transcript: "Note: handle\n\tcracked")
  #expect(checked["description"] == cardField("handle cracked", quote: "handle\t cracked"))

  let exact = cardField("handle\n\tcracked")
  let exactAnswer = LogicJSON.object(["description": exact])
  #expect(ai.checkDeviceF2(exactAnswer, transcript: "Note: handle\n\tcracked")["description"] == exact)
}

@Test(arguments: ["2024.12.07", "2024-12-07"])
func keepsYearFirstDottedReceiptDates(value: String) throws {
  let ai = try Fixtures.ai()
  let date = cardField(value, quote: "2024.12.07")
  let answer = LogicJSON.object(["date_received": date])
  #expect(ai.checkDeviceF2(answer, transcript: "Receipt 2024.12.07")["date_received"] == date)

  let contextual = LogicJSON.object(["date_received": cardField(value, quote: "Received 2024.12.07")])
  #expect(ai.checkF2(contextual, transcript: "Received 2024.12.07")["date_received"] == date)
}

@Test(arguments: ["2023.02.29", "07.12.2024", "07/12/2024"])
func blanksInvalidDottedAndAmbiguousSlashReceiptDates(value: String) throws {
  let ai = try Fixtures.ai()
  let answer = LogicJSON.object(["date_received": cardField(value)])
  #expect(ai.checkDeviceF2(answer, transcript: "Receipt \(value)")["date_received"] == blank)
}

@Test func keepsDottedAccessionAlongsideLabelledDottedReceipt() throws {
  let ai = try Fixtures.ai()
  let checked = ai.checkDeviceF2(.object([:]), transcript: "Accession: 2024.12.07\nReceived: 2024.02.29")
  #expect(checked["number"] == cardField("2024.12.07"))
  #expect(checked["date_received"] == cardField("2024.02.29"))
}

private func cardField(_ value: String, quote: String? = nil) -> LogicJSON {
  .object(["value": .string(value), "quote": .string(quote ?? value)])
}

@Test func refusesPackingSlipAndNonAccessionNumbers() throws {
  let ai = try Fixtures.ai()
  // new-fields-04
  let answer = try LogicJSON(json: #"{"number":{"value":"88/4","quote":"88/4"},"object_name":{"value":"pommel","quote":"pommel"},"condition":{"value":"three pits, not a split","quote":"three pits, not a split"},"donor_present":false}"#)
  let transcript = "Not accessioned; packing slip 88/4\nWhat: pommel\nCondition = three pits, not a split"
  let checked = ai.checkF2(answer, transcript: transcript)
  #expect(checked["number"] == blank)
  #expect(checked["object_name"] == answer["object_name"])
  #expect(ai.checkF2(answer, transcript: "Not accessioned 88/4")["number"] == blank)
  #expect(ai.checkF2(answer, transcript: "Accession: 88/4 / crossed out")["number"] == blank)
}

@Test func refusesEmptyDraftSourcesAndFieldNames() throws {
  let ai = try Fixtures.ai()
  // new-draft-10, with the JSON fence removed.
  let answer = try LogicJSON(json: #"{"draft":"object_name description"}"#)
  let empty = ApprovedFields(number: "", objectName: "", dateReceived: "", description: "", locationNote: "")
  let refused: LogicJSON = .object(["reason": .string("invalid_answer")])
  #expect(ai.checkF4(answer, fields: empty) == refused)
  #expect(ai.checkF4(answer, fields: draftFields) == refused)
  let labels = try LogicJSON(json: #"{"draft":"Number. object_name. Date received? description! Location note."}"#)
  #expect(ai.checkF4(labels, fields: draftFields) == refused)
  #expect(ai.checkF4(.object(["draft": .string("Glazed rim.")]), fields: empty) == refused)
}

@Test func dropsFieldNameSentencesBeforeBetweenAndAfterApprovedFacts() throws {
  let ai = try Fixtures.ai()
  let draft = "Number. Rim dish. object_name. Date received? Glazed rim. description! Location note."
  let expected: LogicJSON = .object(["draft": .string("Rim dish. Glazed rim."), "state": .string("draft")])
  #expect(ai.checkF4(.object(["draft": .string(draft)]), fields: draftFields) == expected)
}

@Test func refusesCutCodesAndReceiptDateFragments() throws {
  let ai = try Fixtures.ai()
  // new-fields-10
  let answer = try LogicJSON(json: #"{"number":{"value":"12 .. ?","quote":"12 .. ?"},"object_name":{"value":"","quote":"\"\""},"date_received":{"value":"","quote":"\"\""},"description":{"value":"","quote":"\"\""},"location_note":{"value":"","quote":"\"\""},"donor_present":false}"#)
  let transcript = "Acc.: B? / crossed out\nReceived: 12 .. ?\n??? ///"
  #expect(ai.checkF2(answer, transcript: transcript)["number"] == blank)

  // The accession recorded in new-fields-06, with each side cut in turn.
  let codeSource = "Accession: Rn/1|I\nName: [smudged]\nArrivd: 31-03-2024"
  for code in ["Rn/1", "I"] {
    let cut: LogicJSON = .object(["value": .string(code), "quote": .string(code)])
    #expect(ai.checkF2(.object(["number": cut]), transcript: codeSource)["number"] == blank)
  }
  let full: LogicJSON = .object(["value": .string("Rn/1|I"), "quote": .string("Rn/1|I")])
  #expect(ai.checkF2(.object(["number": full]), transcript: "Packing slip 88/4; \(codeSource)")["number"] == full)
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

@Test func refusesAnUnsupportedNameAtTheStartOfASentence() throws {
  let ai = try Fixtures.ai()
  let fields = ApprovedFields(number: "2026.14.3", objectName: "Brass ship compass",
                              dateReceived: "", description: "", locationNote: "")
  for draft in ["Ada owned the compass.", "The record describes a compass. Ada owned it."] {
    #expect(ai.checkF4(.object(["draft": .string(draft)]), fields: fields)["reason"] == .string("new_name"))
  }
  let draft: LogicJSON = .object(["draft": .string("The object is a brass ship compass.")])
  #expect(ai.checkF4(draft, fields: fields)["state"] == .string("draft"))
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
