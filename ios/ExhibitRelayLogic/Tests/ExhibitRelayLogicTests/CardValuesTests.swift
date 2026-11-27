import ExhibitRelayLogic
import Testing

@Test func checksCardValueCases() throws {
  let logic = try Fixtures.domain()
  let cases = try #require(try Fixtures.fixture("logic/card_value_cases").array)
  for row in cases {
    let field: CardField = try row.field("proposed").decode(CardField.self)
    let expected = try row.field("expected").decode(CardField.self)
    #expect(logic.checkField(try row.string("transcript"), field: field) == expected)
  }
}

@Test func usesAccessionPrefixBeforeDate() throws {
  let field = CardField(value: "2026-04-03", quote: "No. 2026.4.3")
  #expect(try Fixtures.domain().checkField("Intake No. 2026.4.3", field: field) == field)
}

@Test func canApproveCardFieldsReadAcrossWhitespaceOrFromDottedDates() throws {
  let logic = try Fixtures.domain()
  let description = CardField(value: "handle cracked", quote: "handle\t cracked")
  #expect(logic.checkField("Note: handle\n\tcracked", field: description) == description)

  let receipt = CardField(value: "2024-12-07", quote: "2024.12.07")
  #expect(logic.checkField("Receipt 2024.12.07", field: receipt) == receipt)
}
