import ExhibitRelayLogic
import Foundation
import HybridKit
import Testing
@testable import ExhibitRelay

@MainActor
struct RestoreTests {
  private var goldenURL: URL { AppInfo.sharedURL.appending(path: "fixtures/copy/golden_copy.json") }

  @Test func opensTheGoldenCopyWithDraftsAndPictures() throws {
    let target = WorkspaceFixture()
    defer { target.cleanUp() }
    let app = target.makeApp()
    guard case let .ready(key, date, name, _) = app.restore(from: goldenURL) else {
      Issue.record("The golden copy could not be read")
      return
    }
    #expect(date == "2026-11-22")
    #expect(name == "Harbour museum")
    try #require(app.openOlderWorkspace(key))
    #expect(app.workspace?.name == name)
    let records = app.registerRecords
    #expect(records.cards.map(\.state) == [.approved, .new])
    #expect(records.cards.last?.donorText == "Given by Sample Person")
    #expect(records.settings.map(\.pattern) == ["year.lot.item"])
    #expect(records.objects.count == 1)
    #expect(records.places.count == 1)
    #expect(records.history.count == 2)
    let golden = try LogicJSON(json: String(contentsOf: goldenURL, encoding: .utf8))
    let pictures = try #require(golden["register"]?["pictures"]?.array)
    #expect(pictures.count == 2)
    for (card, row) in zip(records.cards, pictures) {
      let id = try #require(card.photoLocalId)
      #expect(row["key"]?.text == "picture:\(id)")
      let base64 = try #require(row["value"]?["base64"]?.text)
      #expect(app.cardPhoto(card) == Data(base64Encoded: base64))
    }
  }

  @Test func savesTheGoldenCopyByteForByte() throws {
    let target = WorkspaceFixture()
    defer { target.cleanUp() }
    let app = target.makeApp()
    guard case let .ready(key, _, _, _) = app.restore(from: goldenURL) else {
      Issue.record("The golden copy could not be read")
      return
    }
    try #require(app.openOlderWorkspace(key))
    app.store.load()
    app.reload()
    let now = try Date.ISO8601FormatStyle(includingFractionalSeconds: true).parse("2026-11-22T10:15:00.000Z")
    let url = try #require(app.makeArchive(at: now))
    #expect(try Data(contentsOf: url) == Data(contentsOf: goldenURL))
  }

  @Test func refusesAChangedByteOrWrongHash() throws {
    let r = Rig()
    defer { r.fixture.cleanUp() }
    let saved = try #require(r.app.makeArchive())
    let text = try String(contentsOf: saved, encoding: .utf8)
    let url = r.app.folder.appending(path: "changed.json")
    try Data(text.replacingOccurrences(of: "Studio", with: "Studix").utf8).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    var copy = try #require(try LogicJSON(json: text).object)
    copy["sha256"] = .string(String(repeating: "0", count: 64))
    try Data(LogicJSON.object(copy).canonicalJSON().utf8).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    #expect(r.app.olderWorkspaces().isEmpty)
  }

  @Test func refusesExtraOrMissingTopLevelMembers() throws {
    let r = Rig()
    defer { r.fixture.cleanUp() }
    let saved = try #require(r.app.makeArchive())
    let original = try #require(try LogicJSON(json: String(contentsOf: saved, encoding: .utf8)).object)
    let url = r.app.folder.appending(path: "members.json")
    var extra = original
    extra["extra"] = .null
    try signed(extra).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    var missing = original
    missing["made_on"] = nil
    try signed(missing).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    missing = original
    missing["sha256"] = nil
    try Data(LogicJSON.object(missing).canonicalJSON().utf8).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    let text = try String(contentsOf: saved, encoding: .utf8)
    try Data(("{\"app\":\"\(try #require(original["app"]?.text))\"," + text.dropFirst()).utf8).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    #expect(r.app.olderWorkspaces().isEmpty)
  }

  @Test func aCopySavedByTheAppOpensWithTheSameRecordsAndPictures() throws {
    let source = Rig()
    let target = Rig(workspace: false)
    defer { source.fixture.cleanUp(); target.fixture.cleanUp() }
    let pictures = [Data([0x89, 0x50, 0x4e, 0x47]), Data([0xff, 0xd8, 0xff])]
    let first = try #require(source.app.captureCard("1\nBlue bowl", photo: pictures[0]))
    try #require(source.app.reviewField(.number, value: "1", quote: "1", on: first))
    try #require(source.app.reviewField(.objectName, value: "Blue bowl", quote: "Blue bowl", on: first))
    try #require(source.app.approveCard(first) != nil)
    let second = try #require(source.app.captureCard("2\nPaper fan", photo: pictures[1]))
    let url = try #require(source.app.makeArchive())
    guard case let .ready(key, _, _, _) = target.app.restore(from: url) else {
      Issue.record("The saved copy could not be read")
      return
    }
    try #require(target.app.openOlderWorkspace(key))
    #expect(target.app.registerRecords == source.app.registerRecords)
    let cards = try [first, second].map { try #require(target.app.card($0)) }
    #expect(cards.compactMap(target.app.cardPhoto) == pictures)
    let copy = try LogicJSON(json: String(contentsOf: url, encoding: .utf8))
    #expect(copy["register"]?["records"]?.array?.contains { $0["value"]?["id"] == .string(first) } == true)
    #expect(copy["register"]?["drafts"]?.array?.map { $0["value"]?["id"] } == [.string(second)])
    #expect(copy["register"]?["pictures"]?.array?.compactMap { $0["value"]?["type"]?.text }.sorted() == ["image/jpeg", "image/png"])
  }

  @Test func aLargeCopySavesAndOpensWithItsPictures() throws {
    let source = Rig()
    let target = Rig(workspace: false)
    defer { source.fixture.cleanUp(); target.fixture.cleanUp() }
    var picture = Data([0x89, 0x50, 0x4e, 0x47])
    picture.append(Data(repeating: 0x52, count: 4 * 1024 * 1024 - 1028))
    for index in 0..<22 {
      try #require(source.app.captureCard("Item \(index)", photo: picture) != nil)
    }
    let url = try #require(source.app.makeArchive())
    #expect(try url.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0 > 100 * 1024 * 1024)
    guard case let .ready(key, _, _, _) = target.app.restore(from: url) else {
      Issue.record("The large copy could not be read")
      return
    }
    try #require(target.app.openOlderWorkspace(key))
    let cards = target.app.registerRecords.cards
    #expect(cards.count == 22)
    let first = try #require(cards.first)
    #expect(target.app.cardPhoto(first) == picture)
  }

  private func signed(_ members: [String: LogicJSON]) throws -> Data {
    var copy = members
    copy["sha256"] = nil
    copy["sha256"] = .string(try AppModel.sha(LogicJSON.object(copy).canonicalJSON()))
    return try Data(LogicJSON.object(copy).canonicalJSON().utf8)
  }

  @Test func roundTripSaveClearOpenRestoresTheWorkspace() async throws {
    let source = WorkspaceFixture()
    let target = WorkspaceFixture()
    defer { source.cleanUp(); target.cleanUp() }
    let app = source.makeApp()
    let restored = target.makeApp()
    try #require(app.startTestWorkspace(name: "Studio"))
    let original = try #require(app.workspace)
    let now = try Date.ISO8601FormatStyle(includingFractionalSeconds: true).parse("2026-11-22T10:15:00.000Z")
    let url = try #require(app.makeArchive(at: now))
    guard case let .ready(key, date, name, count) = restored.restore(from: url) else {
      Issue.record("The copy could not be read")
      return
    }
    #expect(name == original.name && date == app.today() && count == 1)
    #expect(restored.workspace == nil)
    try #require(restored.openOlderWorkspace(key))
    #expect(restored.workspace?.name == original.name)
    #expect(restored.workspace?.id == original.id)
    #expect(restored.workspace?.createdAt == original.createdAt)
    #expect(restored.olderWorkspaces().isEmpty)
  }

  @Test func openingAnOlderWorkspaceKeepsTheWorkspaceInUse() throws {
    let wire = SyncWire(syncOn: false)
    defer { wire.fixture.cleanUp() }
    let url = try #require(wire.app.makeArchive())
    wire.rename("New studio")
    guard case let .ready(key, _, _, _) = wire.app.restore(from: url) else {
      Issue.record("The copy could not be read")
      return
    }
    try #require(wire.app.openOlderWorkspace(key))
    #expect(wire.app.workspace?.name == "Studio")
    #expect(wire.app.workspace?.revision == 3)
    #expect(wire.app.olderWorkspaces().map(\.name) == ["New studio"])
    #expect(wire.app.prefs.tourDone == false)
  }

  @Test func anInvalidRecordAPathTrickAForeignFileAndATooBigFileChangeNothing() throws {
    let r = Rig()
    defer { r.fixture.cleanUp() }
    let initial = r.app.store.records
    let original = try #require(r.app.copyJSON()?.copyValue.object)
    var copy = original
    let invalid = r.app.folder.appending(path: "invalid.json")
    copy["workspace"] = .object(["name": .string("Invalid")])
    try signed(copy).write(to: invalid)
    #expect(r.app.restore(from: invalid) == .failed(.bad))
    #expect(!r.app.openOlderWorkspace("../invalid.json"))

    copy = original
    copy["app"] = .string("another app")
    try signed(copy).write(to: invalid)
    #expect(r.app.restore(from: invalid) == .failed(.bad))

    let file = try FileHandle(forWritingTo: invalid)
    try file.truncate(atOffset: UInt64(Exporter.maxBytes + 1))
    try file.close()
    #expect(r.app.restore(from: invalid) == .failed(.tooBig))
    #expect(r.app.store.records == initial)
    #expect(r.app.olderWorkspaces().isEmpty)
  }

  @Test func anUnknownSizeCopyIsCappedWhileReading() throws {
    let pipe = Pipe()
    defer { try? pipe.fileHandleForReading.close() }
    try pipe.fileHandleForWriting.write(contentsOf: Data(repeating: 0x20, count: 65))
    try pipe.fileHandleForWriting.close()
    #expect(throws: AppModel.RestoreFailure.tooBig) {
      try Exporter.read(pipe.fileHandleForReading, limit: 64)
    }
  }

  @Test func aHistoryConflictLeavesTheRegisterAndStagedPictureAlone() throws {
    let r = Rig()
    defer { r.fixture.cleanUp() }
    let picture = Data([0xff, 0xd8, 0xff])
    let card = try #require(r.app.captureCard("1\nBlue bowl", photo: picture))
    let before = r.app.store.records
    var copy = try #require(r.app.copyJSON()?.copyValue.object)
    var register = try #require(copy["register"]?.object)
    let history = try #require(register["records"]?.array?.first)
    let row = try changing(#require(history["value"]), "new", to: .string("Changed"))
    register["records"] = .array([try changing(history, "value", to: row)])
    let id = Dates.newId()
    let draft = try #require(register["drafts"]?.array?.first)
    let value = try changing(#require(draft["value"]), "photo_local_id", to: .string(id))
    register["drafts"] = .array([try changing(draft, "value", to: value)])
    let image = try #require(register["pictures"]?.array?.first)
    register["pictures"] = .array([try changing(image, "key", to: .string("picture:\(id)"))])
    copy["register"] = .object(register)
    let url = r.app.folder.appending(path: "conflict.json")
    try signed(copy).write(to: url)
    guard case let .ready(key, _, _, _) = r.app.restore(from: url) else {
      Issue.record("The copy could not be read")
      return
    }
    #expect(!r.app.openOlderWorkspace(key))
    #expect(r.app.store.records == before)
    #expect(r.app.olderWorkspaces().map(\.key) == [key])
    #expect(!FileManager.default.fileExists(atPath: r.app.cardPhotoFolder.appending(path: id).path))
    #expect(r.app.card(card).flatMap(r.app.cardPhoto) == picture)
  }

  private func changing(_ value: LogicJSON, _ key: String, to updated: LogicJSON) throws -> LogicJSON {
    var object = try #require(value.object)
    object[key] = updated
    return .object(object)
  }

  @Test func anOlderCopyAlreadyOnThePhoneKeepsItsDescriptionDraft() throws {
    let r = Rig()
    defer { r.fixture.cleanUp() }
    let id = try #require(r.app.addObject(number: "1", name: "Blue bowl"))
    let object = try #require(r.app.store.records["objects/\(id)"])
    let draft = "Blue glaze on the rim"
    let register: JSONValue = .object(["rows": .object(["objects/\(id)": object, "description_draft/\(id)": .string(draft)]),
                                       "pictures": .object([:])])
    let workspace = try #require(r.app.store.records["workspace/\(AppModel.workspaceId)"])
    let old: JSONValue = .object([
      "app_version": .string("0.1"), "format": .string("exhibit-relay-copy"), "version": .number(1),
      "kept_on": .string("2026-11-22T10:15:00.000Z"), "made_on": .string("2026-11-22"), "workspace": workspace,
      "register": register, "register_sha256": .string(AppModel.sha(register.serialized())),
    ])
    let key = "\(Dates.newId()).json"
    let url = r.app.archiveFolder.appending(path: key)
    try FileManager.default.createDirectory(at: r.app.archiveFolder, withIntermediateDirectories: true)
    try Data(old.serialized().utf8).write(to: url)
    #expect(r.app.restore(from: url) == .failed(.bad))
    #expect(r.app.olderWorkspaces().map(\.key) == [key])
    try #require(r.app.openOlderWorkspace(key))
    #expect(r.app.object(id)?.description == draft)
    #expect(r.app.object(id)?.descriptionState == .draft)
    let first = try #require(r.app.olderWorkspaces().first)
    try #require(r.app.openOlderWorkspace(first.key))
    let second = try #require(r.app.olderWorkspaces().first)
    try #require(r.app.openOlderWorkspace(second.key))
    #expect(r.app.object(id)?.description == draft)
  }
}
