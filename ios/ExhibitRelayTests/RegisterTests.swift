import ExhibitRelayLogic
import Foundation
import HybridKit
import Testing
@testable import ExhibitRelay

@MainActor
struct RegisterTests {
  @Test func captureReviewAndSourceKeepTheCardWords() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let id = try #require(app.captureCard("2026.14.3\nBlue bowl\nGift from Robin Doe"))
    #expect(app.card(id)?.state == .read)
    #expect(app.markDonorLine("Gift from Robin Doe", on: id))
    #expect(app.reviewField(.number, value: "2026.14.3", quote: "2026.14.3", on: id))
    #expect(app.reviewField(.objectName, value: "Blue bowl", quote: "Blue bowl", on: id))
    #expect(!app.reviewField(.dateReceived, value: "2025", quote: "Blue bowl", on: id))
    let objectId = try #require(app.approveCard(id))
    let object = try #require(app.object(objectId))
    #expect(object.cardIds == [id])
    #expect(app.card(id)?.fields.objectName.quote == "Blue bowl")
    #expect(app.card(id)?.donorPresent == true)
    let raw = try #require(app.store.records["cards/\(id)"])
    let cloud = app.cloudShape(kind: "cards", raw)
    #expect(cloud["donor_text"] == nil)
    #expect(cloud["transcript"]?.stringValue == "2026.14.3\nBlue bowl")
  }

  @Test func objectApprovalAndMovesAppendHistoryAndKeepNullUnknowns() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let id = try #require(app.addObject(number: "2026.14.3", name: "Blue bowl"))
    #expect(app.approveObject(id))
    let storePlace = try #require(app.addPlace(label: "Store"))
    let shelf = try #require(app.addPlace(label: "Shelf", parent: storePlace))
    #expect(app.moveObject(id, to: storePlace) == nil)
    let before = app.registerRecords.history
    #expect(app.moveObject(id, to: shelf) == nil)

    let object = try #require(app.object(id))
    #expect(object.placeId == shelf)
    #expect(object.status == .approved)
    #expect(app.registerRecords.history.count == before.count + 1)
    #expect(before.allSatisfy(app.registerRecords.history.contains))
    #expect(app.unknowns(for: object).contains(.noCard))
    let raw = try #require(app.store.records["objects/\(id)"])
    #expect(raw["unknowns"] == .null)
    #expect(app.cloudShape(kind: "objects", raw)["unknowns"] == .null)
  }

  @Test func renumberAndMergeResolveNumberGroups() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let first = try #require(app.addObject(number: "2026.14.3", name: "Blue bowl"))
    let second = try #require(app.addObject(number: "2026.014.03", name: "Small bowl"))
    #expect(app.numberGroups.count == 1)
    #expect(!app.approveObject(first))
    #expect(app.renumberObject(second, number: "2026.14.4"))
    #expect(app.numberGroups.isEmpty)
    #expect(app.mergeObjects(keeping: first, removing: second))
    #expect(app.object(second) == nil)
    #expect(app.object(first)?.number == "2026.14.3")
  }

  @Test func importKeepsBadRowsAndRegisterRoundTrips() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let preview = app.previewRegister("number,name\n1,Pot\n,Plate\n2,\n1,Cup", columns: CsvColumns(number: 0, name: 1))
    #expect(preview.good.count == 1)
    #expect(preview.bad.map(\.line) == [3, 4, 5])
    #expect(app.importRegister(preview))
    #expect(preview.bad.count == 3)
    #expect(app.registerRecords.objects.map(\.name) == ["Pot"])
    let json = try #require(app.registerJSON())
    let logic = try DomainLogic(shared: app.shared)
    #expect(try logic.exportJson(logic.importJson(json)) == json)
    #expect(app.registerCSV().contains("Pot"))
    #expect(app.registerCSVHeader("\"Item, Number\",Title,\"Object \"\"Description\"\"\"\r\n1,Pot,").count == 3)
    let restored = Rig()
    defer { restored.fixture.cleanUp() }
    #expect(restored.app.importRegisterJSON(json))
    #expect(restored.app.registerJSON() == json)
  }

  @Test func workspaceCopyKeepsCardPictureDonorAndRegisterLinks() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let picture = Data([1, 2, 3])
    let card = try #require(app.captureCard("1\nBlue bowl\nGift from Robin Doe", photo: picture))
    #expect(app.markDonorLine("Gift from Robin Doe", on: card))
    #expect(app.reviewField(.number, value: "1", quote: "1", on: card))
    #expect(app.reviewField(.objectName, value: "Blue bowl", quote: "Blue bowl", on: card))
    let object = try #require(app.approveCard(card))
    let url = try #require(app.makeArchive())
    let restored = Rig(workspace: false)
    defer { restored.fixture.cleanUp() }
    guard case let .ready(key, _, _, _) = restored.app.restore(from: url) else {
      Issue.record("The register copy could not be read")
      return
    }
    try #require(restored.app.openOlderWorkspace(key))
    let saved = try #require(restored.app.card(card))
    #expect(saved.donorText == "Gift from Robin Doe")
    #expect(restored.app.cardPhoto(saved) == picture)
    #expect(restored.app.object(object)?.cardIds == [card])
    #expect(restored.app.registerRecords.history == app.registerRecords.history)
  }
}
