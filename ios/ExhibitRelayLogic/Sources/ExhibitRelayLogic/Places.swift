public struct HistoryChange: Codable, Equatable, Sendable {
  public var id: String
  public var at: String

  public init(id: String, at: String) {
    self.id = id
    self.at = at
  }
}

public enum PlaceRefusal: String, Error, Sendable {
  case unknownPlace = "unknown_place"
  case placeLoop = "place_loop"
  case revisionLimit = "revision_limit"
  case invalidLabel = "invalid_label"
}

extension DomainLogic {
  public func moveObject(_ object: ObjectRecord, places: [PlaceRecord], placeId: String?, change: HistoryChange)
    -> Result<(object: ObjectRecord, history: HistoryRecord), PlaceRefusal> {
    if let placeId, !places.contains(where: { $0.id == placeId }) { return .failure(.unknownPlace) }
    guard object.revision < limit(.objectRevisionMax) else { return .failure(.revisionLimit) }

    var moved = object
    moved.placeId = placeId
    moved.updatedAt = change.at
    moved.revision += 1
    let history = HistoryRecord(
      id: change.id, target: object.id, action: "move", old: object.placeId ?? "", new: placeId ?? "", at: change.at
    )
    return .success((moved, history))
  }

  public func movePlace(_ places: [PlaceRecord], id: String, parentId: String?, at: String)
    -> Result<PlaceRecord, PlaceRefusal> {
    let byId = Dictionary(places.map { ($0.id, $0) }, uniquingKeysWith: { _, last in last })
    guard var moved = byId[id] else { return .failure(.unknownPlace) }
    var visited: Set<String> = [id]
    var ancestor = parentId
    while let id = ancestor {
      guard visited.insert(id).inserted else { return .failure(.placeLoop) }
      guard let parent = byId[id] else { return .failure(.unknownPlace) }
      ancestor = parent.parentId
    }

    let length = moved.label.unicodeScalars.count
    guard length >= limit(.placeLabelMin), length <= limit(.placeLabelMax) else { return .failure(.invalidLabel) }
    guard moved.revision < limit(.placeRevisionMax) else { return .failure(.revisionLimit) }
    moved.parentId = parentId
    moved.updatedAt = at
    moved.revision += 1
    return .success(moved)
  }
}
