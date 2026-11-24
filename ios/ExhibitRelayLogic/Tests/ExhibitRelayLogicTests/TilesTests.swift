import ExhibitRelayLogic
import Testing

@Test func countsWaitingCardsReviewRecordsDuplicatesAndUnknowns() throws {
  let card: CardRecord = try Fixtures.record("cards")
  let object: ObjectRecord = try Fixtures.record("objects")
  let place: PlaceRecord = try Fixtures.record("places")
  var new = card
  new.id = "new"
  new.state = .new
  var read = card
  read.id = "read"
  read.state = .read
  var a = object
  a.id = "a"
  a.status = .draft
  a.cardIds = []
  var b = object
  b.id = "b"
  b.status = .reviewed
  b.placeId = nil
  var c = object
  c.id = "c"
  c.status = .approved
  #expect(workspaceTiles(cards: [card, new, read], objects: [a, b, c], places: [place]) ==
    WorkspaceTiles(cardsWaiting: 2, recordsInReview: 2, duplicatesToCheck: 1, unknowns: 2))
  #expect(workspaceTiles(cards: [], objects: [], places: []) ==
    WorkspaceTiles(cardsWaiting: 0, recordsInReview: 0, duplicatesToCheck: 0, unknowns: 0))
}
