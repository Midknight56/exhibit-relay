import ExhibitRelayLogic
import Foundation
import HybridKit

nonisolated enum RegisterField: String, CaseIterable, Sendable {
  case number, objectName = "object_name", dateReceived = "date_received", description, locationNote = "location_note"

  var path: WritableKeyPath<CardFields, CardField> {
    switch self {
    case .number: \.number
    case .objectName: \.objectName
    case .dateReceived: \.dateReceived
    case .description: \.description
    case .locationNote: \.locationNote
    }
  }

  static var blank: CardField { CardField(value: "", quote: "") }
  static var empty: CardFields {
    CardFields(number: blank, objectName: blank, dateReceived: blank, description: blank, locationNote: blank)
  }
}

/// The active workspace and its register, published together after the local save or load.
struct RegisterSnapshot: Equatable {
  var workspace: Workspace?
  var records = WorkspaceRecords(settings: [], cards: [], objects: [], places: [], history: [])
  // Keep the saved descriptions for cloud batches when an object also has a local description draft.
  var savedObjects: [ObjectRecord] = []

  var tiles: WorkspaceTiles { workspaceTiles(cards: records.cards, objects: records.objects, places: records.places) }
  var numberGroups: [DuplicateGroup] { duplicateGroups(records.objects.map(\.numbered)) }
}

extension AppModel {
  func readRegisterSnapshot() -> RegisterSnapshot {
    let savedObjects = store.all("objects", as: ObjectRecord.self).sorted { ($0.number, $0.id) < ($1.number, $1.id) }
    let records = WorkspaceRecords(
      settings: store.all("settings", as: SettingsRecord.self),
      cards: store.all("cards", as: CardRecord.self).sorted { ($0.createdAt, $0.id) < ($1.createdAt, $1.id) },
      objects: savedObjects.map(withDescriptionDraft),
      places: store.all("places", as: PlaceRecord.self).sorted { ($0.label, $0.id) < ($1.label, $1.id) },
      history: store.all("history", as: HistoryRecord.self).sorted { ($0.at, $0.id) > ($1.at, $1.id) }
    )
    return RegisterSnapshot(workspace: store.get("workspace", Self.workspaceId, as: Workspace.self),
                            records: records, savedObjects: savedObjects)
  }

  var registerRecords: WorkspaceRecords { registerSnapshot.records }
  var numberGroups: [DuplicateGroup] { registerSnapshot.numberGroups }

  func card(_ id: String) -> CardRecord? { store.get("cards", id, as: CardRecord.self) }
  func savedObject(_ id: String) -> ObjectRecord? { store.get("objects", id, as: ObjectRecord.self) }
  func object(_ id: String) -> ObjectRecord? { savedObject(id).map(withDescriptionDraft) }

  private func withDescriptionDraft(_ saved: ObjectRecord) -> ObjectRecord {
    guard let draft = store.get("description_draft", saved.id, as: String.self) else { return saved }
    var object = saved
    object.description = draft
    object.descriptionState = .draft
    return object
  }

  var canEditRegister: Bool { workspace != nil && !storeUnreadable && !accountSwitching && !deletingData }

  func unknowns(for object: ObjectRecord) -> [UnknownKind] {
    objectUnknowns(object.proofLinks, cards: registerRecords.cards, places: registerRecords.places)
  }

  func captureCard(_ transcript: String, photo: Data? = nil, side: Side = .typed) -> String? {
    let transcript = transcript.trimmingCharacters(in: .whitespacesAndNewlines)
    guard canEditRegister, !transcript.isEmpty else { return nil }
    let id = Dates.newId()
    let at = Dates.stamp()
    if let photo {
      do { try saveCardPhoto(photo, id: id) } catch { return nil }
    }
    let card = CardRecord(id: id, transcript: transcript, fields: RegisterField.empty, donorPresent: false,
                          state: .read, side: side, model: nil, at: at, createdAt: at, updatedAt: at, revision: 1,
                          photoLocalId: photo == nil ? nil : id)
    let history = historyRow(target: id, action: "card_add", at: at)
    guard appendRegisterHistory(history, with: [("cards", id, card)]) else {
      if photo != nil { try? FileManager.default.removeItem(at: cardPhotoFolder.appending(path: id)) }
      return nil
    }
    log("card_add", ["source": .word(photo == nil ? "typed" : "picture"), "count_bucket": .word("single")])
    return id
  }

  var cardPhotoFolder: URL { folder.appending(path: "card-pictures") }

  func saveCardPhoto(_ data: Data, id: String) throws {
    try FileManager.default.createDirectory(at: cardPhotoFolder, withIntermediateDirectories: true)
    try data.write(to: cardPhotoFolder.appending(path: id), options: [.atomic, .completeFileProtection])
  }

  func cardPhoto(_ card: CardRecord) -> Data? {
    guard let id = card.photoLocalId, isRecordId(id) else { return nil }
    return try? Data(contentsOf: cardPhotoFolder.appending(path: id))
  }

  func markDonorLine(_ line: String, on id: String) -> Bool {
    guard canEditRegister, var card = card(id), card.state != .approved,
          !line.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty,
          card.transcript.split(whereSeparator: \.isNewline).contains(Substring(line)) else { return false }
    card.donorText = [card.donorText, line].compactMap { $0 }.joined(separator: "\n")
    card.donorPresent = true
    card.transcript = removeDonorLines(card.transcript, donorText: card.donorText)
    for key in RegisterField.allCases {
      let value = card.fields[keyPath: key.path]
      if registerLogic.checkField(card.transcript, field: value).value.isEmpty {
        card.fields[keyPath: key.path] = RegisterField.blank
      }
    }
    card.updatedAt = Dates.stamp()
    let history = historyRow(target: id, action: "donor_line_mark")
    guard appendRegisterHistory(history, with: [("cards", id, card)]) else { return false }
    log("donor_line_mark")
    return true
  }

  var markedDonorLines: [String] {
    store.all("cards", as: CardRecord.self).flatMap { ($0.donorText ?? "").split(whereSeparator: \.isNewline).map(String.init) }
  }

  func reviewField(_ key: RegisterField, value: String, quote: String, on id: String) -> Bool {
    guard canEditRegister, var card = card(id), card.state != .approved else { return false }
    let proposed = CardField(value: value, quote: quote)
    let checked = registerLogic.checkField(card.transcript, field: proposed)
    guard value.isEmpty || !checked.value.isEmpty else { return false }
    card.fields[keyPath: key.path] = checked
    card.updatedAt = Dates.stamp()
    let history = historyRow(target: id, action: "field_approve")
    guard appendRegisterHistory(history, with: [("cards", id, card)]) else { return false }
    log("field_approve")
    return true
  }

  func approveCard(_ id: String) -> String? {
    guard canEditRegister, var card = card(id), card.state != .approved else { return nil }
    let number = card.fields.number.value
    let name = card.fields.objectName.value
    guard !number.isEmpty, !name.isEmpty else { return nil }

    let at = Dates.stamp()
    let objectId = Dates.newId()
    card.state = .approved
    card.updatedAt = at
    let description = card.fields.description.value
    let object = ObjectRecord(id: objectId, number: number, name: name, description: description,
                              descriptionState: description.isEmpty ? .none : .approved, status: .reviewed,
                              cardIds: [id], placeId: nil, unknowns: nil, createdAt: at, updatedAt: at, revision: 1)
    let history = historyRow(target: id, action: "approve_card", new: number, at: at)
    guard appendRegisterHistory(history, with: [("cards", id, card), ("objects", objectId, object)]) else { return nil }
    return objectId
  }

  func addObject(number: String, name: String) -> String? {
    guard canEditRegister else { return nil }
    let number = number.trimmingCharacters(in: .whitespacesAndNewlines)
    let name = name.trimmingCharacters(in: .whitespacesAndNewlines)
    guard !number.isEmpty, !name.isEmpty else { return nil }
    let id = Dates.newId()
    let at = Dates.stamp()
    let object = ObjectRecord(id: id, number: number, name: name, description: "", descriptionState: .none,
                              status: .draft, cardIds: [], placeId: nil, unknowns: nil,
                              createdAt: at, updatedAt: at, revision: 1)
    return commit([("objects", id, object)]) ? id : nil
  }

  func approveObject(_ id: String, fields: ApprovedFields? = nil) -> Bool {
    guard canEditRegister, let previous = savedObject(id), var object = object(id) else { return false }
    let draft = object.descriptionState == .draft ? object.description : nil
    if let fields {
      object.number = fields.number.trimmingCharacters(in: .whitespacesAndNewlines)
      object.name = fields.objectName.trimmingCharacters(in: .whitespacesAndNewlines)
      object.description = fields.description.trimmingCharacters(in: .whitespacesAndNewlines)
    }
    guard !object.number.isEmpty, !object.name.isEmpty, numberAvailable(object.number, for: id) else { return false }
    object.status = .approved
    object.descriptionState = object.description.isEmpty ? .none : .approved
    let modelDescription = object.description == draft ||
      (object.description == previous.description && descriptionWasDrafted(previous))
    let source = (kind: "description_model_source", id: id)
    let rows: [(String, String, any Encodable)] = modelDescription ? [(source.kind, source.id, object.description)] : []
    let remove = [("description_draft", id)] + (modelDescription ? [] : [source])
    let history = historyRow(target: id, action: "object_approve", old: previous.description, new: object.description)
    guard saveObject(object, history: history, with: rows, remove: remove) else { return false }
    log("object_approve")
    return true
  }

  func descriptionWasDrafted(_ object: ObjectRecord) -> Bool {
    if object.descriptionState == .draft { return true }
    return store.get("description_model_source", object.id, as: String.self) == object.description
  }

  func linkCard(_ cardId: String, to objectId: String) -> Bool {
    guard canEditRegister, card(cardId)?.state == .approved, var object = savedObject(objectId),
          !object.cardIds.contains(cardId) else { return false }
    object.cardIds.append(cardId)
    return saveObject(object, history: historyRow(target: objectId, action: "link_card", new: cardId))
  }

  func renumberObject(_ id: String, number: String, keeping pairedId: String? = nil) -> Bool {
    let number = number.trimmingCharacters(in: .whitespacesAndNewlines)
    guard canEditRegister, var object = savedObject(id), !number.isEmpty, numberAvailable(number, for: id) else { return false }
    let history = historyRow(target: id, action: "renumber", old: object.number, new: number)
    object.number = number
    guard saveObject(object, history: history) else { return false }
    log("duplicate_action", ["action": .word("renumber")])
    if let pairedId { _ = keepBoth(pairedId, id) }
    return true
  }

  func keepBoth(_ first: String, _ second: String) -> Bool {
    guard canEditRegister, first != second, let a = object(first), let b = object(second),
          normalise(a.number) != normalise(b.number) else { return false }
    let row = historyRow(target: first, action: "keep", old: a.number, new: second)
    guard appendRegisterHistory(row) else { return false }
    log("duplicate_action", ["action": .word("keep")])
    return true
  }

  func mergeObjects(keeping first: String, removing second: String) -> Bool {
    guard canEditRegister, first != second, var keep = savedObject(first), let other = savedObject(second),
          keep.placeId == nil || other.placeId == nil || keep.placeId == other.placeId else { return false }
    keep.cardIds += other.cardIds.filter { !keep.cardIds.contains($0) }
    if keep.status == .draft, other.status != .draft { keep.status = .reviewed }
    if keep.placeId == nil { keep.placeId = other.placeId }
    var rows: [(String, String, any Encodable)] = []
    if keep.description.isEmpty {
      keep.description = other.description
      keep.descriptionState = other.descriptionState
      if descriptionWasDrafted(other) { rows.append(("description_model_source", first, other.description)) }
    }
    let row = historyRow(target: first, action: "merge", old: other.number, new: keep.number)
    let remove = [("objects", second), ("description_draft", second), ("description_model_source", second)]
    guard saveObject(keep, history: row, with: rows, remove: remove) else { return false }
    log("duplicate_action", ["action": .word("merge")])
    return true
  }

  private func numberAvailable(_ number: String, for id: String) -> Bool {
    let key = normalise(number)
    return !key.isEmpty && !store.all("objects", as: ObjectRecord.self).contains { $0.id != id && normalise($0.number) == key }
  }

  private func saveObject(_ value: ObjectRecord, history: HistoryRecord, with rows: [(String, String, any Encodable)] = [],
                          remove: [(String, String)] = []) -> Bool {
    var object = value
    object.revision += 1
    object.updatedAt = history.at
    object.unknowns = nil
    return appendRegisterHistory(history, with: rows + [("objects", object.id, object)], remove: remove)
  }

  func addPlace(label: String, parent: String? = nil) -> String? {
    let label = label.trimmingCharacters(in: .whitespacesAndNewlines)
    guard canEditRegister, !label.isEmpty, parent == nil || registerRecords.places.contains(where: { $0.id == parent })
    else { return nil }
    let id = Dates.newId()
    let at = Dates.stamp()
    let place = PlaceRecord(id: id, label: label, parentId: parent, createdAt: at, updatedAt: at, revision: 1)
    guard appendRegisterHistory(historyRow(target: id, action: "place_add", new: label, at: at),
                                with: [("places", id, place)]) else { return nil }
    log("place_add")
    return id
  }

  func moveObject(_ id: String, to place: String?) -> String? {
    guard canEditRegister, var object = savedObject(id) else { return "err.save" }
    guard object.placeId != place else { return nil }
    object.unknowns = nil
    switch registerLogic.moveObject(object, places: registerRecords.places, placeId: place,
                                    change: HistoryChange(id: Dates.newId(), at: Dates.stamp())) {
    case let .success(result):
      guard appendRegisterHistory(result.history, with: [("objects", id, result.object)]) else { return "err.save" }
      log("move")
      return nil
    case let .failure(refusal):
      return "reason.\(refusal.rawValue)"
    }
  }

  func historyRow(target: String, action: String, old: String = "", new: String = "", at: String = Dates.stamp()) -> HistoryRecord {
    HistoryRecord(id: Dates.newId(), target: target, action: action, old: old, new: new, at: at)
  }

  func appendRegisterHistory(_ row: HistoryRecord, with rows: [(String, String, any Encodable)] = [],
                             remove: [(String, String)] = []) -> Bool {
    let saved = store.all("history", as: HistoryRecord.self)
    guard (try? registerLogic.appendHistory(saved, row: row)) != nil else { return false }
    return commit(rows + [("history", row.id, row)], remove: remove)
  }
}
