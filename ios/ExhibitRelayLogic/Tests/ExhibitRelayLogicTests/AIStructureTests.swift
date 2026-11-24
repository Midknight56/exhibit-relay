import ExhibitRelayLogic
import Testing

@Test func matchesAnswerLimitsToTheirCitations() throws {
  let input = try Fixtures.json("rules/ai_rules.json")
  let rules = try RuleTable(input)
  for row in try #require(input.object).values {
    let source = try row.string("source")
    guard source.hasPrefix("shared/schemas/") else { continue }
    let parts = source.dropFirst("shared/".count).split(separator: "#", maxSplits: 1)
    #expect(parts.count == 2)
    let schema = try Fixtures.json(String(parts[0]))
    let node = parts[1].split(separator: "/").reduce(Optional(schema)) { $0?[String($1)] }
    #expect(node == row["value"])
  }
  let config = try Fixtures.remoteConfig().field("parameters").field("batch_max").field("defaultValue").string("value")
  #expect(rules["batch_max"] == Int(config))
}
