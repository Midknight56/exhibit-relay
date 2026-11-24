import ExhibitRelayLogic
import Foundation
import HybridKit

struct RegisterCopy {
  var rows: [String: JSONValue]
  var pictures: [String: Data]
}

extension AppModel {
  static let registerKinds = ["settings", "cards", "objects", "places", "history", "description_draft"]

  private var registerCopyRows: [String: JSONValue] {
    store.records.filter { key, _ in Self.registerKinds.contains { key.hasPrefix($0 + "/") } }
  }

  func registerCopyJSON() -> JSONValue? {
    let rows = registerCopyRows
    guard !rows.isEmpty else { return nil }
    var pictures: [String: JSONValue] = [:]
    for card in store.all("cards", as: CardRecord.self) {
      if let id = card.photoLocalId, let data = cardPhoto(card) { pictures[id] = .string(data.base64EncodedString()) }
    }
    return .object(["rows": .object(rows), "pictures": .object(pictures)])
  }

  func checkedRegisterCopy(_ copy: JSONValue) throws -> RegisterCopy? {
    guard let raw = copy["register"] else {
      if copy["register_sha256"] != nil { throw RestoreFailure.bad }
      return nil
    }
    guard copy["register_sha256"]?.stringValue == Self.sha(raw.serialized()),
          let rows = raw["rows"]?.objectValue, let pictures = raw["pictures"]?.objectValue else { throw RestoreFailure.bad }
    var photoIds: Set<String> = []
    for (key, row) in rows {
      guard let (kind, id) = registerCopyKey(key), isRecordId(id) else { throw RestoreFailure.bad }
      if kind == "description_draft" {
        guard let text = row.stringValue, !text.isEmpty,
              var object = rows["objects/\(id)"]?.objectValue else { throw RestoreFailure.bad }
        object["description"] = .string(text)
        guard store.passes("object.schema.json", .object(object)) else { throw RestoreFailure.bad }
      } else {
        guard row["id"]?.stringValue == id, store.passes(Self.schemaOf(syncTable)(kind), row) else { throw RestoreFailure.bad }
        if kind == "cards", let pic = row["photo_local_id"]?.stringValue {
          guard isRecordId(pic) else { throw RestoreFailure.bad }
          photoIds.insert(pic)
        }
      }
    }
    var decoded: [String: Data] = [:]
    for (id, value) in pictures {
      guard photoIds.contains(id), let text = value.stringValue,
            let data = Data(base64Encoded: text), !data.isEmpty else { throw RestoreFailure.bad }
      decoded[id] = data
    }
    return RegisterCopy(rows: rows, pictures: decoded)
  }

  private func registerCopyKey(_ key: String) -> (String, String)? {
    let parts = key.split(separator: "/", omittingEmptySubsequences: false)
    guard parts.count == 2, Self.registerKinds.contains(String(parts[0])) else { return nil }
    return (String(parts[0]), String(parts[1]))
  }

  /// Install the restored workspace and its rows in one store write. New pictures are staged first.
  func installRegisterCopy(_ copy: RegisterCopy, workspace: JSONValue) throws -> (put: [(String, String)], remove: [(String, String)]) {
    let before = registerCopyRows
    var restored = copy.rows
    var written: [URL] = []
    var kept = false
    defer {
      if !kept { for url in written { try? FileManager.default.removeItem(at: url) } }
    }
    for (id, data) in copy.pictures {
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
    for (key, row) in before where key.hasPrefix("history/") {
      if let other = restored[key], row != other { throw RestoreFailure.bad }
      restored[key] = row
    }

    let stamp = workspace["updated_at"]?.stringValue ?? Dates.stamp()
    let changes = restored.filter { before[$0.key] != $0.value }
    for (key, value) in changes where value["revision"] != nil {
      if let previous = before[key] {
        restored[key] = SyncRecord.stepped(value, previous: previous, at: stamp)
      }
    }
    let rows = restored.compactMap { key, value -> (String, String, JSONValue)? in
      guard let (kind, id) = registerCopyKey(key) else { return nil }
      return (kind, id, value)
    }
    try store.replace(kinds: ["workspace"] + Self.registerKinds,
                      with: [("workspace", Self.workspaceId, workspace)] + rows)
    kept = true
    let remove = before.keys.filter { key in
      if restored[key] == nil { return true }
      return key.hasPrefix("cards/") && before[key]?["state"]?.stringValue == "approved" &&
        restored[key]?["state"]?.stringValue != "approved"
    }
    return (changes.keys.compactMap(registerCopyKey), remove.compactMap(registerCopyKey))
  }
}
