import ExhibitRelayLogic
import Testing

@Test func ordersMissingProofAndIgnoresDanglingLinks() throws {
  let card: CardRecord = try Fixtures.record("cards")
  let place: PlaceRecord = try Fixtures.record("places")
  let expected: [UnknownKind] = [.noCard, .noDate, .noPlace, .noDonorLine]
  #expect(objectUnknowns(ProofLinks(cardIds: ["missing-card"], placeId: "missing-place"), cards: [card], places: [place]) == expected)
  #expect(objectUnknowns(ProofLinks(cardIds: ["missing-card"], placeId: nil), cards: [], places: []) == expected)
}

@Test func acceptsDateAndDonorProofOnDifferentLinkedCards() throws {
  let card: CardRecord = try Fixtures.record("cards")
  let place: PlaceRecord = try Fixtures.record("places")
  var undated = card
  undated.id = "undated"
  undated.fields.dateReceived = CardField(value: "", quote: "")
  var dated = card
  dated.id = "dated"
  dated.donorPresent = false
  var links = ProofLinks(cardIds: ["undated", "dated", "missing-card"], placeId: place.id)
  #expect(objectUnknowns(links, cards: [undated, dated], places: [place]).isEmpty)
  #expect(objectUnknowns(links, cards: [undated], places: [place]) == [.noDate])
  #expect(objectUnknowns(links, cards: [dated], places: [place]) == [.noDonorLine])
  links.placeId = nil
  #expect(objectUnknowns(links, cards: [undated, dated], places: [place]) == [.noPlace])
}
