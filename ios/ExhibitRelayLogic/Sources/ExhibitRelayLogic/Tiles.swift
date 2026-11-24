public struct WorkspaceTiles: Codable, Equatable, Sendable {
  public var cardsWaiting: Int
  public var recordsInReview: Int
  public var duplicatesToCheck: Int
  public var unknowns: Int

  public init(cardsWaiting: Int, recordsInReview: Int, duplicatesToCheck: Int, unknowns: Int) {
    self.cardsWaiting = cardsWaiting
    self.recordsInReview = recordsInReview
    self.duplicatesToCheck = duplicatesToCheck
    self.unknowns = unknowns
  }

  enum CodingKeys: String, CodingKey {
    case unknowns
    case cardsWaiting = "cards_waiting"
    case recordsInReview = "records_in_review"
    case duplicatesToCheck = "duplicates_to_check"
  }
}

public func workspaceTiles(cards: [CardRecord], objects: [ObjectRecord], places: [PlaceRecord]) -> WorkspaceTiles {
  let missingProof = checkObjectProof(cards: cards, places: places)
  return WorkspaceTiles(
    cardsWaiting: cards.count { $0.state == .new || $0.state == .read },
    recordsInReview: objects.count { $0.status == .draft || $0.status == .reviewed },
    duplicatesToCheck: duplicateGroups(objects.map(\.numbered)).count,
    unknowns: objects.count { !missingProof($0.proofLinks).isEmpty }
  )
}
