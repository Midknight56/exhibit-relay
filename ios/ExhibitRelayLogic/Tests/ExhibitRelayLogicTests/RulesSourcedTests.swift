import ExhibitRelayLogic
import Foundation
import Testing

@Test func rejectsRulesWithMissingSources() throws {
  let input = try Fixtures.json("rules/register_rules.json")
  let rows = try #require(input.object)
  let rules = try RuleTable(input)
  #expect(!rows.isEmpty)
  #expect((rules["csv_rows_max"] ?? 0) > 0)
  #expect(throws: LogicError.invalidRuleTable) {
    try RuleTable(.object(["cap": .object(["value": .number(3)])]))
  }
  #expect(throws: LogicError.invalidRuleTable) {
    try RuleTable(.object(["cap": .object(["value": .number(3), "source": .string(" ")])]))
  }
}

@Test func matchesRegisterLimitsToTheirCitations() throws {
  let rules = try #require(try Fixtures.json("rules/register_rules.json").object)
  let regex = try NSRegularExpression(pattern: #"^(\S+\.json) (\S+): "([^"]+)": (\d+)$"#)
  for (key, row) in rules {
    let source = try row.string("source")
    let value = try #require(row["value"]?.integer)
    if key == "csv_rows_max" {
      #expect(source.contains("Product spec section 3 (S12)"))
      #expect(source.contains("How the CSV import (S12) writes \(value) rows"))
      continue
    }
    let text = source as NSString
    let match = try #require(regex.firstMatch(in: source, range: NSRange(location: 0, length: text.length)))
    let schema = try Fixtures.json("schemas/" + text.substring(with: match.range(at: 1)))
    let parts = text.substring(with: match.range(at: 2)).split(separator: ".")
    let node = parts.reduce(Optional(schema)) { $0?[String($1)] }
    #expect(node?[text.substring(with: match.range(at: 3))]?.integer == value)
    #expect(Int(text.substring(with: match.range(at: 4))) == value)
  }
}
