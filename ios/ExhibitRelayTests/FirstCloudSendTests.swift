import HybridKitTesting
import Testing
@testable import ExhibitRelay

@MainActor
struct FirstCloudSendTests {
  private static let transcript = "2026.14.3\nBlue bowl"

  @Test func firstSendRunsThePendingReadOnce() async throws {
    let rig = Rig(steps: [.fail(.deviceMissing), .answer(DeviceAnswerShapeTests.fields, source: .inCloud)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    let fake = try #require(app.ai.backend as? FakeBackend)
    let id = try #require(app.captureCard(Self.transcript))
    #expect(await app.proposeCardFields(id) == nil)
    var pending = app.fieldSend(id)
    let request = try #require(pending, "Find fields opens What goes up while Cloud help is off")
    #expect(request.text == Self.transcript)
    #expect(app.sendSheetStep(request) == .cloudHelpOff("Cloud help is off. Turn it on to send this."))
    #expect(fake.requests.filter { !$0.route.startsOnDevice }.isEmpty)

    app.setCloudHelp(true)
    #expect(app.sendSheetStep(request) == .eligibility)
    #expect(fake.requests.filter { !$0.route.startsOnDevice }.isEmpty)
    app.answerEligibility(adult: true, country: "CA")
    #expect(await app.adoptOwner("first-sign-in"))
    #expect(app.sendSheetStep(request) == .preview)
    #expect(app.payloads.isEmpty)

    let result = await send(request, pending: &pending, card: id, app: app)
    #expect(result?.fields.objectName.value == "Blue bowl")
    #expect(await send(request, pending: &pending, card: id, app: app) == nil)
    #expect(pending == nil)
    #expect(app.payloads.count == 1)
    #expect(fake.requests.filter { !$0.route.startsOnDevice }.map(\.prompt) == [request.text])
  }

  @Test func notNowDropsThePendingRead() async throws {
    let rig = Rig(steps: [.fail(.deviceMissing)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    let fake = try #require(app.ai.backend as? FakeBackend)
    let id = try #require(app.captureCard(Self.transcript))
    #expect(await app.proposeCardFields(id) == nil)
    var pending = app.fieldSend(id)
    let request = try #require(pending, "Not now is available while the sheet offers Cloud help")

    #expect(app.resolveSend(.notNow, request: request, pending: &pending) == .dismissed)
    #expect(pending == nil)
    app.setCloudHelp(true)
    app.answerEligibility(adult: true, country: "CA")
    #expect(await send(request, pending: &pending, card: id, app: app) == nil)
    #expect(app.payloads.isEmpty)
    #expect(fake.requests.filter { !$0.route.startsOnDevice }.isEmpty)
  }

  @Test func closeDropsThePendingRead() async throws {
    let rig = Rig(steps: [.fail(.deviceMissing)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    let fake = try #require(app.ai.backend as? FakeBackend)
    let id = try #require(app.captureCard(Self.transcript))
    #expect(await app.proposeCardFields(id) == nil)
    var pending = app.fieldSend(id)
    let request = try #require(pending, "Close is available while the sheet offers Cloud help")

    app.setCloudHelp(true)
    #expect(app.sendSheetStep(request) == .eligibility)
    #expect(app.resolveSend(.close, request: request, pending: &pending) == .dismissed)
    #expect(pending == nil)
    app.answerEligibility(adult: true, country: "CA")
    #expect(await send(request, pending: &pending, card: id, app: app) == nil)
    #expect(app.payloads.isEmpty)
    #expect(fake.requests.filter { !$0.route.startsOnDevice }.isEmpty)
  }

  @Test func changedCardTextCannotBeSentOrLogged() async throws {
    let rig = Rig(steps: [.fail(.deviceMissing), .answer(DeviceAnswerShapeTests.fields, source: .inCloud)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    app.setCloudHelp(true)
    app.answerEligibility(adult: true, country: "CA")
    let fake = try #require(app.ai.backend as? FakeBackend)
    let id = try #require(app.captureCard(Self.transcript))
    #expect(await app.proposeCardFields(id) == nil)
    var pending = app.fieldSend(id)
    let request = try #require(pending)
    var card = try #require(app.card(id))
    card.transcript += "\nShelf B2"
    #expect(app.commit([("cards", id, card)]))

    #expect(await send(request, pending: &pending, card: id, app: app) == nil)
    #expect(pending == nil)
    #expect(app.payloads.isEmpty)
    #expect(fake.requests.filter { !$0.route.startsOnDevice }.isEmpty)
  }

  @Test(arguments: [false, true])
  func sendRechecksConsentAndPrivacy(privateText: Bool) async throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    app.setCloudHelp(true)
    app.answerEligibility(adult: true, country: "CA")
    let fake = try #require(app.ai.backend as? FakeBackend)
    let id = try #require(app.captureCard(Self.transcript))
    var pending = app.fieldSend(id)
    let request = try #require(pending)
    if privateText { app.personalValues = { ["Blue bowl"] } } else { app.setCloudHelp(false) }

    #expect(await send(request, pending: &pending, card: id, app: app) == nil)
    #expect(app.payloads.isEmpty)
    #expect(fake.requests.isEmpty)
  }

  @Test func blockedCloudUsesSharedSentences() {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    #expect(app.cloudBlock(text: "") == "Cloud help is off. Turn it on to send this.")
    app.setCloudHelp(true)
    app.answerEligibility(adult: true, country: "ZZ")
    #expect(app.cloudBlock(text: "") == "Not offered in your country.")
  }

  private func send(_ request: AppModel.SendRequest, pending: inout AppModel.SendRequest?,
                    card: String, app: AppModel) async -> FieldProposal? {
    guard app.resolveSend(.send, request: request, pending: &pending) == .approved else { return nil }
    return await app.proposeCardFields(card, approved: request)
  }
}
