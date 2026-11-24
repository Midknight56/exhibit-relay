import ExhibitRelayLogic
import Testing

@Test func normalisesAccessionNumbers() throws {
  let cases = try Fixtures.fixture("logic/numbers_cases")
  for row in try cases.list("normalised") {
    #expect(normalise(try row.string("input")) == row["expected"]?.text)
  }
}

@Test func comparesAccessionNumbers() throws {
  let cases = try Fixtures.fixture("logic/numbers_cases")
  for row in try cases.list("pairs") {
    let matches = try normalise(row.string("left")) == normalise(row.string("right"))
    #expect(.bool(matches) == row["match"])
  }
}
