import ExhibitRelayLogic
import Foundation
import HybridKit

struct RegisterCopy {
  var rows: [String: JSONValue] = [:]
  var pictures: [String: String] = [:]
  var descriptionDrafts: [String: JSONValue] = [:]
}

extension AppModel {
  static let registerKinds = ["settings", "cards", "objects", "places", "history"]
  private static let copyPictureMax = 4 * 1024 * 1024

  private var registerCopyRows: [String: JSONValue] {
    store.records.filter { key, _ in Self.registerKinds.contains { key.hasPrefix($0 + "/") } }
  }

  var descriptionDraftsForArchive: [String: JSONValue] {
    let prefix = "description_draft/"
    return Dictionary(uniqueKeysWithValues: store.records.compactMap { key, value in
      guard key.hasPrefix(prefix) else { return nil }
      return (String(key.dropFirst(prefix.count)), value)
    })
  }

  private func registerCopyJSON(_ rows: [String: JSONValue], workspaceId: String, pictures: [String: JSONValue]) -> JSONValue {
    let root = "workspaces/\(workspaceId)/"
    var records: [JSONValue] = []
    var drafts: [JSONValue] = []
    for key in rows.keys.sorted() {
      let row = rows[key]!
      if key.hasPrefix("cards/"), row["state"]?.stringValue != "approved" {
        drafts.append(copyRow("draft:\(root)\(key)", row))
      } else {
        records.append(copyRow(root + key, row))
      }
    }
    return .object(["records": .array(records), "drafts": .array(drafts),
                    "pictures": .array(pictures.keys.sorted().map { copyRow("picture:\($0)", pictures[$0]!) })])
  }

  func registerCopyJSON(workspaceId: String) throws -> JSONValue? {
    let rows = registerCopyRows
    guard !rows.isEmpty else { return nil }
    var pictures: [String: JSONValue] = [:]
    var encodedBytes = 0
    for card in store.all("cards", as: CardRecord.self) {
      guard let id = card.photoLocalId, pictures[id] == nil, let data = cardPhoto(card), !data.isEmpty else { continue }
      encodedBytes += (data.count + 2) / 3 * 4
      guard data.count <= Self.copyPictureMax, encodedBytes <= Exporter.maxBytes else { throw RestoreFailure.tooBig }
      pictures[id] = .object(["base64": .string(data.base64EncodedString()), "type": .string(CopyFile.pictureType(data))])
    }
    return registerCopyJSON(rows, workspaceId: workspaceId, pictures: pictures)
  }

  private func copyRow(_ key: String, _ value: JSONValue) -> JSONValue {
    .object(["key": .string(key), "value": value])
  }

  func checkedRegisterCopy(_ copy: JSONValue, workspaceId: String) throws -> RegisterCopy {
    try checkedRegisterCopy(copy["register"], workspaceId: workspaceId, pictureMax: Self.copyPictureMax)
  }

  private func checkedRegisterCopy(_ raw: JSONValue?, workspaceId: String, pictureMax: Int) throws -> RegisterCopy {
    var register = RegisterCopy()
    guard let raw else { return register }
    guard raw.objectValue?.count == 3, let records = raw["records"]?.arrayValue,
          let drafts = raw["drafts"]?.arrayValue, let pictures = raw["pictures"]?.arrayValue else { throw RestoreFailure.bad }
    let root = "workspaces/\(workspaceId)/"
    var photoIds: Set<String> = []
    for (entries, draft) in [(records, false), (drafts, true)] {
      let prefix = draft ? "draft:" + root : root
      for entry in entries {
        guard entry.objectValue?.count == 2, let path = entry["key"]?.stringValue, path.hasPrefix(prefix),
              let row = entry["value"] else { throw RestoreFailure.bad }
        let key = String(path.dropFirst(prefix.count))
        guard let (kind, id) = registerCopyKey(key), isRecordId(id), register.rows[key] == nil,
              row["id"]?.stringValue == id, guards[Self.schemaOf(syncTable)(kind)]?.isValid(row) == true,
              draft == (kind == "cards" && row["state"]?.stringValue != "approved") else { throw RestoreFailure.bad }
        register.rows[key] = row
        if kind == "cards", let photoId = row["photo_local_id"]?.stringValue {
          guard isRecordId(photoId) else { throw RestoreFailure.bad }
          photoIds.insert(photoId)
        }
      }
    }
    let prefix = "picture:"
    for entry in pictures {
      guard entry.objectValue?.count == 2, let key = entry["key"]?.stringValue, key.hasPrefix(prefix),
            let value = entry["value"], value.objectValue?.count == 2,
            let type = value["type"]?.stringValue, type == "image/png" || type == "image/jpeg",
            let text = value["base64"]?.stringValue, text.utf8.count <= (pictureMax + 2) / 3 * 4,
            let data = Data(base64Encoded: text), (1...pictureMax).contains(data.count) else { throw RestoreFailure.bad }
      let id = String(key.dropFirst(prefix.count))
      guard photoIds.contains(id), register.pictures[id] == nil else { throw RestoreFailure.bad }
      register.pictures[id] = text
    }
    return register
  }

  func checkedDescriptionDrafts(_ value: JSONValue, rows: [String: JSONValue]) throws -> [String: JSONValue] {
    guard let drafts = value.objectValue else { throw RestoreFailure.bad }
    for (id, draft) in drafts {
      guard isRecordId(id), let text = draft.stringValue, !text.isEmpty,
            var object = rows["objects/\(id)"]?.objectValue else { throw RestoreFailure.bad }
      object["description"] = draft
      guard store.passes("object.schema.json", .object(object)) else { throw RestoreFailure.bad }
    }
    return drafts
  }

  /// Copies already in Older workspaces may still have the phone's previous register layout.
  func checkedLegacyRegister(_ copy: JSONValue, limit: Int) throws -> RegisterCopy {
    guard let raw = copy["register"] else {
      guard copy["register_sha256"] == nil else { throw RestoreFailure.bad }
      return RegisterCopy()
    }
    guard copy["register_sha256"]?.stringValue == Self.sha(raw.serialized()), var rows = raw["rows"]?.objectValue,
          let oldPictures = raw["pictures"]?.objectValue else { throw RestoreFailure.bad }
    let prefix = "description_draft/"
    let drafts = Dictionary(uniqueKeysWithValues: rows.keys.filter { $0.hasPrefix(prefix) }.map { key in
      (String(key.dropFirst(prefix.count)), rows.removeValue(forKey: key)!)
    })
    let pictures = try oldPictures.mapValues { value -> JSONValue in
      guard let text = value.stringValue, let data = Data(base64Encoded: text) else { throw RestoreFailure.bad }
      return .object(["base64": value, "type": .string(CopyFile.pictureType(data))])
    }
    let rawCopy = registerCopyJSON(rows, workspaceId: Self.workspaceId, pictures: pictures)
    var register = try checkedRegisterCopy(rawCopy, workspaceId: Self.workspaceId, pictureMax: limit)
    register.descriptionDrafts = try checkedDescriptionDrafts(.object(drafts), rows: register.rows)
    return register
  }

  private func registerCopyKey(_ key: String) -> (String, String)? {
    let parts = key.split(separator: "/", omittingEmptySubsequences: false)
    guard parts.count == 2, Self.registerKinds.contains(String(parts[0])) else { return nil }
    return (String(parts[0]), String(parts[1]))
  }

  /// Install the restored workspace and its rows in one store write. New pictures are staged first.
  func installRegisterCopy(_ copy: RegisterCopy, workspace: [String: JSONValue], sameWorkspace: Bool) throws -> (put: [(String, String)], remove: [(String, String)]) {
    guard let workspaceId = workspace["id"]?.stringValue else { throw RestoreFailure.bad }
    let before = registerCopyRows
    var restored = copy.rows
    var written: [URL] = []
    var kept = false
    defer {
      if !kept { for url in written { try? FileManager.default.removeItem(at: url) } }
    }
    for (id, text) in copy.pictures {
      guard let data = Data(base64Encoded: text) else { throw RestoreFailure.bad }
      let url = cardPhotoFolder.appending(path: id)
      let hadFile = FileManager.default.fileExists(atPath: url.path)
      if hadFile, (try? Data(contentsOf: url)) == data { continue }
      let destination = hadFile ? Dates.newId() : id
      try saveCardPhoto(data, id: destination)
      written.append(cardPhotoFolder.appending(path: destination))
      if destination != id {
        for (key, value) in copy.rows where key.hasPrefix("cards/") && value["photo_local_id"]?.stringValue == id {
          guard var fields = value.objectValue else { continue }
          fields["photo_local_id"] = .string(destination)
          restored[key] = .object(fields)
        }
      }
    }
    // History already written in this workspace remains immutable when a copy is opened.
    for (key, row) in before where sameWorkspace && key.hasPrefix("history/") {
      if let other = restored[key], row != other { throw RestoreFailure.bad }
      restored[key] = row
    }

    let stamp = workspace["updated_at"]?.stringValue ?? Dates.stamp()
    let changes = restored.filter { !sameWorkspace || before[$0.key] != $0.value }
    for (key, value) in changes where sameWorkspace && value["revision"] != nil {
      if let previous = before[key] {
        restored[key] = SyncRecord.stepped(value, previous: previous, at: stamp)
      }
    }
    var rows = restored.compactMap { key, value -> (String, String, JSONValue)? in
      guard let (kind, id) = registerCopyKey(key) else { return nil }
      return (kind, id, value)
    }
    var local = workspace
    local["id"] = .string(Self.workspaceId)
    rows.append(("workspace", Self.workspaceId, .object(local)))
    if workspaceId != Self.workspaceId { rows.append(("copy_workspace", "id", .string(workspaceId))) }
    rows += copy.descriptionDrafts.map { ("description_draft", $0.key, $0.value) }
    let localKinds = ["workspace", "copy_workspace", "description_draft", "description_model_source"]
    try store.replace(kinds: localKinds + Self.registerKinds, with: rows)
    kept = true
    let remove = before.keys.filter { key in
      if restored[key] == nil { return true }
      return key.hasPrefix("cards/") && before[key]?["state"]?.stringValue == "approved" &&
        restored[key]?["state"]?.stringValue != "approved"
    }
    return (changes.keys.compactMap(registerCopyKey), remove.compactMap(registerCopyKey))
  }
}
