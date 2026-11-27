import ExhibitRelayLogic
import Foundation
import HybridKit
import Testing
@testable import ExhibitRelay

@MainActor
struct JudgePathTests {
  @Test func exportUsesTheShelfLabelInThePlaceColumn() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let shelf = try #require(app.addPlace(label: "Shelf B2, east"))
    for (number, name) in [("2026.14.3", "Brass ship compass"), ("2026.14.4", "Compass in a wooden box")] {
      let id = try #require(app.addObject(number: number, name: name))
      try #require(app.moveObject(id, to: shelf) == nil)
    }
    _ = try #require(app.addObject(number: "2026.14.5", name: "Tin lantern"))
    let csv = app.registerCSV()
    #expect(csv == "number,name,description,place\r\n2026.14.3,Brass ship compass,,\"Shelf B2, east\"\r\n2026.14.4,Compass in a wooden box,,\"Shelf B2, east\"\r\n2026.14.5,Tin lantern,,\r\n")
    let preview = app.previewRegister(csv, columns: CsvColumns(number: 0, name: 1, description: 2, place: 3))
    #expect(preview.good.map(\.placeId) == [shelf, shelf, nil])
  }

  @Test func tourExplainsThatPrivacyDependsOnMarkingTheDonorLine() {
    #expect(Tour.title(2) == "Mark the donor line")
    #expect(Tour.line(2, model: true) == "Mark a donor line to keep it on this device.")
    #expect(Tour.line(2, model: false) == Tour.line(2, model: true))
  }

  @Test func sourcesDoesNotCallMissingValuesOrUnquotedDescriptionsTypedByHand() throws {
    let screen = try screenCode("S07Source.swift")
    #expect(!screen.contains("source.typed_by_hand"))
    #expect(SourceScreen.note(hasValue: false, hasQuote: false, modelDraft: false) == "No value recorded.")
    #expect(SourceScreen.note(hasValue: true, hasQuote: false, modelDraft: false) == "Source not reported")
    #expect(SourceScreen.note(hasValue: true, hasQuote: true, modelDraft: false) == nil)
    #expect(SourceScreen.note(hasValue: true, hasQuote: false, modelDraft: true) == "Drafted by the model")
  }

  @Test func ledgerDoesNotRenderRawFailureKinds() throws {
    let screen = try screenCode("S22Ledger.swift")
    #expect(!screen.contains("e.rawValue"))
    #expect(LedgerScreen.lastErrorText(.rateLimited) == "Last error: The cloud has reached its request limit. Try again later.")
    #expect(LedgerScreen.lastErrorText(.serverBusy) == "Last error: The cloud is busy. Try again later.")
    for kind in FailureKind.allCases {
      let text = LedgerScreen.lastErrorText(kind)
      #expect(text.hasPrefix("Last error: "))
      #expect(!text.contains(kind.rawValue))
      #expect(!text.contains("ledger."))
    }
  }

  @Test func approvingAModelDraftRetainsItsSourceAndEditingItClearsTheSource() async throws {
    let rig = Rig(steps: [.answer(#"{"draft":"Brass ship compass."}"#, source: .onDevice)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let number = "2026.14.3"
    let name = "Brass ship compass"
    let id = try #require(app.addObject(number: number, name: name))
    try #require(app.approveObject(id))
    try #require(await app.draftDescription(id))
    #expect(app.descriptionWasDrafted(try #require(app.object(id))))
    try #require(app.approveObject(id))
    #expect(app.descriptionWasDrafted(try #require(app.savedObject(id))))
    let edit = ApprovedFields(number: number, objectName: name, dateReceived: "",
                              description: "Compass with a brass case.", locationNote: "")
    try #require(app.approveObject(id, fields: edit))
    #expect(!app.descriptionWasDrafted(try #require(app.savedObject(id))))
  }

  @Test func incompleteCardWaitsAndMatchingNumbersNeedRenumbering() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let incomplete = try #require(app.captureCard("Brass ship compass"))
    try #require(app.reviewField(.objectName, value: "Brass ship compass", quote: "Brass ship compass", on: incomplete))
    #expect(app.approveCard(incomplete) == nil)
    #expect(app.card(incomplete)?.state == .read)
    #expect(!app.registerRecords.history.contains { $0.target == incomplete && $0.action == "approve_card" })
    let first = try #require(app.addObject(number: "2026.14.3", name: "Brass ship compass"))
    let second = try #require(app.addObject(number: "2026-014-03", name: "Compass in a wooden box"))
    #expect(!app.keepBoth(first, second))
    #expect(!app.approveObject(first))
    #expect(!app.approveObject(second))
    try #require(app.renumberObject(second, number: "2026.14.4", keeping: first))
    #expect(app.numberGroups.isEmpty)
    #expect(app.registerSnapshot.tiles.duplicatesToCheck == 0)
  }

  @Test func manualDateClearsTheFirstCompassesMissingProof() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let shelf = try #require(app.addPlace(label: "Shelf B2"))
    let date = "20 November 2026"
    let donor = "Given by Ada Moreau"
    for withDate in [false, true] {
      let number = withDate ? "2026.14.4" : "2026.14.3"
      let name = "Brass ship compass"
      let card = try #require(app.captureCard("\(number)\n\(name)\nReceived \(date)\n\(donor)"))
      try #require(app.markDonorLine(donor, on: card))
      try #require(app.reviewField(.number, value: number, quote: number, on: card))
      try #require(app.reviewField(.objectName, value: name, quote: name, on: card))
      if withDate { try #require(app.reviewField(.dateReceived, value: date, quote: date, on: card)) }
      let id = try #require(app.approveCard(card))
      try #require(app.moveObject(id, to: shelf) == nil)
      let object = try #require(app.object(id))
      #expect(app.unknowns(for: object) == (withDate ? [] : [.noDate]))
    }
  }

  @Test func aJudgeOutsideCloudRegionsCanSaveADescriptionByHand() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let id = try #require(app.addObject(number: "2026.14.3", name: "Brass ship compass"))
    app.setCloudHelp(true)
    app.answerEligibility(adult: true, country: "GB")
    #expect(app.cloudBlock(text: "") == "Not offered in your country.")
    let fields = ApprovedFields(number: "2026.14.3", objectName: "Brass ship compass",
                                dateReceived: "", description: "Brass ship compass.", locationNote: "")
    #expect(app.approveObject(id, fields: fields))
    #expect(app.object(id)?.description == fields.description)
  }

  private func screenCode(_ name: String) throws -> String {
    try String(contentsOf: StringsOnlyTests.sourceRoot.appending(path: "Screens/\(name)"), encoding: .utf8)
  }
}
