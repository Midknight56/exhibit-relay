extension DomainLogic {
  public func appendHistory(_ history: [HistoryRecord], row: HistoryRecord) throws -> [HistoryRecord] {
    guard historyIdPattern.hasMatch(in: row.id), !history.contains(where: { $0.id == row.id }) else {
      throw LogicError.invalidHistory("id")
    }
    guard historyStampPattern.hasMatch(in: row.at) else { throw LogicError.invalidHistory("at") }
    let checks: [(String, String, RegisterLimit, RegisterLimit)] = [
      ("target", row.target, .historyTargetMin, .historyTargetMax),
      ("action", row.action, .historyActionMin, .historyActionMax),
      ("old", row.old, .historyOldMin, .historyOldMax),
      ("new", row.new, .historyNewMin, .historyNewMax),
    ]
    for (key, text, min, max) in checks {
      let length = text.unicodeScalars.count
      guard length >= limit(min), length <= limit(max) else { throw LogicError.invalidHistory(key) }
    }
    return history + [row]
  }
}
