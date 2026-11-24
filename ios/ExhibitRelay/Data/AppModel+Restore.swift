import ExhibitRelayLogic
import Foundation
import HybridKit

extension AppModel {
  private static let legacyArchiveMax = 200 * 1024 * 1024

  enum RestoreFailure: Error, Equatable { case bad, tooBig }

  enum RestoreResult: Equatable {
    case ready(key: String, madeOn: String, name: String, count: Int)
    case failed(RestoreFailure)
  }

  struct OlderWorkspace: Identifiable, Equatable {
    let key: String
    let date: String
    let name: String
    /// The workspace and its register rows.
    let count: Int
    var id: String { key }
  }

  func validWorkspace(_ record: JSONValue) -> Bool {
    record["id"]?.stringValue == Self.workspaceId && store.passes("workspace.schema.json", record)
  }

  var copyWorkspaceId: String {
    store.records["copy_workspace/id"]?.stringValue ?? Self.workspaceId
  }

  func restore(from url: URL) -> RestoreResult {
    log("restore_start")
    var ok = false
    defer { log("restore_end", ["ok": .word(ok ? "1" : "0")]) }
    do {
      let copy = try Exporter.read(url)
      let (record, register) = try checkedCopy(copy)
      let key = try writeOlder(copy)
      ok = true
      return .ready(key: key, madeOn: String((copy["made_on"]?.stringValue ?? "").prefix(10)), name: record["name"]?.stringValue ?? "",
                    count: 1 + register.rows.count)
    } catch CopyFile.Failure.tooBig {
      return .failed(.tooBig)
    } catch let error as RestoreFailure {
      return .failed(error)
    } catch {
      return .failed(.bad)
    }
  }

  private func checkedCopy(_ copy: JSONValue) throws -> ([String: JSONValue], RegisterCopy) {
    guard let app = AppInfo.read(shared: shared).appId else { throw RestoreFailure.bad }
    try CopyFile.check(copy.copyValue, app: app)
    guard let record = copy["workspace"], let fields = record.objectValue, let id = fields["id"]?.stringValue,
          guards[Schemas.copyWorkspace]?.isValid(record) == true,
          store.passes("workspace.schema.json", record) else { throw RestoreFailure.bad }
    return (fields, try checkedRegisterCopy(copy, workspaceId: id))
  }

  func keepOlder(_ copy: JSONValue) -> String? {
    do {
      let (_, register) = try checkedCopy(copy)
      let drafts = try checkedDescriptionDrafts(.object(descriptionDraftsForArchive), rows: register.rows)
      return try writeOlder(copy, drafts: drafts)
    } catch {
      return nil
    }
  }

  private func writeOlder(_ copy: JSONValue, drafts: [String: JSONValue] = [:]) throws -> String {
    let key = "\(Dates.newId()).json"
    let url = archiveFolder.appending(path: key)
    let draftsURL = url.appendingPathExtension("drafts")
    if !drafts.isEmpty { try Exporter.write(.object(drafts), to: draftsURL) }
    do {
      try Exporter.write(copy, to: url)
    } catch {
      try? FileManager.default.removeItem(at: draftsURL)
      throw error
    }
    return key
  }

  func discardOlder(_ key: String) {
    guard let url = olderURL(key) else { return }
    try? FileManager.default.removeItem(at: url)
    if !FileManager.default.fileExists(atPath: url.path) {
      try? FileManager.default.removeItem(at: url.appendingPathExtension("drafts"))
    }
  }

  private func olderURL(_ key: String) -> URL? {
    guard key.hasSuffix(".json"), UUID(uuidString: String(key.dropLast(5))) != nil else { return nil }
    return archiveFolder.appending(path: key)
  }

  private func readOlder(_ url: URL) throws -> (record: [String: JSONValue], register: RegisterCopy, date: String) {
    let copy = try Exporter.read(url, limit: Self.legacyArchiveMax)
    if copy["format"] == .string("exhibit-relay-copy"), copy["version"] == .number(1) {
      guard let value = copy["workspace"], let record = value.objectValue, validWorkspace(value) else { throw RestoreFailure.bad }
      let register = try checkedLegacyRegister(copy, limit: Self.legacyArchiveMax)
      return (record, register, copy["kept_on"]?.stringValue ?? copy["made_on"]?.stringValue ?? "")
    }
    var (record, register) = try checkedCopy(copy)
    let draftsURL = url.appendingPathExtension("drafts")
    if FileManager.default.fileExists(atPath: draftsURL.path) {
      register.descriptionDrafts = try checkedDescriptionDrafts(Exporter.read(draftsURL), rows: register.rows)
    }
    let kept = try? url.resourceValues(forKeys: [.contentModificationDateKey]).contentModificationDate
    return (record, register, kept.map { Dates.stamp($0) } ?? copy["made_on"]?.stringValue ?? "")
  }

  func olderWorkspaces() -> [OlderWorkspace] {
    let keys = (try? FileManager.default.contentsOfDirectory(atPath: archiveFolder.path)) ?? []
    return keys.compactMap { key -> OlderWorkspace? in
      guard let url = olderURL(key), let (record, register, date) = try? readOlder(url),
            let name = record["name"]?.stringValue else { return nil }
      return OlderWorkspace(key: key, date: date, name: name, count: 1 + register.rows.count)
    }
    .sorted { ($0.date, $0.key) > ($1.date, $1.key) }
  }

  func openOlderWorkspace(_ key: String) -> Bool {
    guard !accountSwitching, !deletingData, let url = olderURL(key),
          let (incoming, register, _) = try? readOlder(url) else { return false }

    var record = incoming
    let sameWorkspace = workspace != nil && incoming["id"]?.stringValue == copyWorkspaceId
    var saved: String?
    if let workspace {
      guard let current = copyJSON(), let kept = keepOlder(current) else { return false }
      saved = kept
      if sameWorkspace {
        record["created_at"] = .string(workspace.createdAt)
        record["updated_at"] = .string(Dates.stamp())
        record["revision"] = .number(Double(workspace.revision + 1))
      }
    }

    var changed = [("workspace", Self.workspaceId)]
    var removed: [(String, String)] = []
    do {
      let rows = try installRegisterCopy(register, workspace: record, sameWorkspace: sameWorkspace)
      changed += rows.put
      removed += rows.remove
    } catch {
      if let saved { discardOlder(saved) }
      lastError = String(describing: error)
      return false
    }
    discardOlder(key)
    reload()
    journalSync(put: changed, remove: removed)
    log("copy_open")
    return true
  }
}
