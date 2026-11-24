import ExhibitRelayLogic
import Foundation
import HybridKit

enum Exporter {
  static let maxBytes = CopyFile.maxBytes

  static func read(_ url: URL, limit: Int = maxBytes) throws -> JSONValue {
    let file = try FileHandle(forReadingFrom: url)
    defer { try? file.close() }
    if let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize, size > limit {
      throw AppModel.RestoreFailure.tooBig
    }
    return try read(file, limit: limit)
  }

  static func read(_ file: FileHandle, limit: Int = maxBytes) throws -> JSONValue {
    let data = try file.read(upToCount: limit + 1) ?? Data()
    guard data.count <= limit else { throw AppModel.RestoreFailure.tooBig }
    return JSONValue(copy: try CopyFile.read(data))
  }

  static func write(_ copy: JSONValue, to url: URL) throws {
    let files = FileManager.default
    let folder = url.deletingLastPathComponent()
    try files.createDirectory(at: folder, withIntermediateDirectories: true)
    let pending = folder.appending(path: Dates.newId())
    defer { try? files.removeItem(at: pending) }
    try Data().write(to: pending, options: [.completeFileProtection])
    let file = try FileHandle(forWritingTo: pending)
    defer { try? file.close() }
    try CopyFile.write(copy.copyValue, to: file.write(contentsOf:))
    try file.close()
    if files.fileExists(atPath: url.path) {
      _ = try files.replaceItemAt(url, withItemAt: pending)
    } else {
      try files.moveItem(at: pending, to: url)
    }
  }
}

extension JSONValue {
  var copyValue: LogicJSON {
    switch self {
    case .null: .null
    case let .bool(value): .bool(value)
    case let .number(value): .number(value)
    case let .string(value): .string(value)
    case let .array(values): .array(values.map(\.copyValue))
    case let .object(values): .object(values.mapValues(\.copyValue))
    }
  }

  init(copy: LogicJSON) {
    switch copy {
    case .null: self = .null
    case let .bool(value): self = .bool(value)
    case let .number(value): self = .number(value)
    case let .string(value): self = .string(value)
    case let .array(values): self = .array(values.map(JSONValue.init(copy:)))
    case let .object(values): self = .object(values.mapValues(JSONValue.init(copy:)))
    }
  }
}

extension AppModel {
  func copyJSON(at now: Date = .now) -> JSONValue? {
    guard let saved = store.records["workspace/\(Self.workspaceId)"], validWorkspace(saved),
          var record = saved.objectValue, let app = AppInfo.read(shared: shared).appId else { return nil }
    let id = copyWorkspaceId
    record["id"] = .string(id)
    guard guards[Schemas.copyWorkspace]?.isValid(.object(record)) == true else { return nil }
    var copy: [String: JSONValue] = [
      "format": .string(CopyFile.format), "app": .string(app), "made_on": .string(Dates.stamp(now)),
      "workspace": .object(record),
    ]
    do {
      copy["register"] = try registerCopyJSON(workspaceId: id)
      return JSONValue(copy: try CopyFile.signed(copy.mapValues(\.copyValue)))
    } catch {
      return nil
    }
  }

  func makeArchive(at now: Date = .now) -> URL? {
    act("archive", ["action": "save"], {
      guard let copy = copyJSON(at: now) else { return nil }
      let url = exportFolder.appending(path: "exhibit-relay-\(today()).json")
      do {
        try Exporter.write(copy, to: url)
        log("copy_save")
        return url
      } catch { return nil }
    }) { $0 == nil ? "failed" : "success" }
  }
}
