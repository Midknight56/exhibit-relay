public struct ProofLinks: Codable, Equatable, Sendable {
  public var cardIds: [String]
  public var placeId: String?

  public init(cardIds: [String], placeId: String? = nil) {
    self.cardIds = cardIds
    self.placeId = placeId
  }

  enum CodingKeys: String, CodingKey {
    case cardIds = "card_ids"
    case placeId = "place_id"
  }
}

public func checkObjectProof(cards: [CardRecord], places: [PlaceRecord]) -> @Sendable (ProofLinks) -> [UnknownKind] {
  let cardsById = Dictionary(cards.map { ($0.id, $0) }, uniquingKeysWith: { _, last in last })
  let placeIds = Set(places.map(\.id))

  return { links in
    let linked = links.cardIds.compactMap { cardsById[$0] }
    var missing: [UnknownKind] = []
    if linked.isEmpty { missing.append(.noCard) }
    if !linked.contains(where: { !$0.fields.dateReceived.value.isEmpty }) { missing.append(.noDate) }
    if links.placeId.map(placeIds.contains) != true { missing.append(.noPlace) }
    if !linked.contains(where: \.donorPresent) { missing.append(.noDonorLine) }
    return missing
  }
}

public func objectUnknowns(_ object: ProofLinks, cards: [CardRecord], places: [PlaceRecord]) -> [UnknownKind] {
  checkObjectProof(cards: cards, places: places)(object)
}
