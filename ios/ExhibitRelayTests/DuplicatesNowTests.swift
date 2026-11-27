import HybridKit
import Observation
import Testing
@testable import ExhibitRelay

@MainActor
struct DuplicatesNowTests {
  @Test func bothApprovalsShowThePairOnTheFirstReadDuringSyncPull() async throws {
    let (reads, reading) = AsyncStream<Void>.makeStream()
    let (hold, release) = AsyncStream<Void>.makeStream()
    let account = RecordingAccount { collection in
      guard collection.hasSuffix("/objects") else { return }
      reading.yield(())
      for await _ in hold {}
    }
    let fixture = WorkspaceFixture()
    defer { fixture.cleanUp() }
    let app = fixture.makeApp(account: account)
    try #require(app.startTestWorkspace(name: "Studio"))
    app.setSync(true)
    await app.syncAccount()
    let sync = try #require(app.accountSync)
    let collections = app.syncCollections
    let pull = Task {
      defer { reading.finish() }
      return try await sync.pull(collections)
    }
    defer { release.finish() }
    var started = reads.makeAsyncIterator()
    try #require(await started.next() != nil)

    let ids = try approvePair(in: app)
    try expectPair(in: app, ids: ids)

    release.finish()
    _ = try await pull.value
    await app.syncAccount()
    try expectPair(in: app, ids: ids)
  }

  @Test func aWorkspaceMovePublishesTheWorkspaceAndItsDuplicatesTogether() async throws {
    let fixture = WorkspaceFixture()
    defer { fixture.cleanUp() }
    let account = RecordingAccount()
    let app = fixture.makeApp(account: account)
    try #require(app.startTestWorkspace(name: "Compass studio"))
    let ids = try approvePair(in: app)
    app.setSync(true)
    await app.syncAccount()

    let (reads, read) = AsyncStream<(String?, Int, Int)>.makeStream()
    // Observe the owner move after the register file loads and before the async job load.
    withObservationTracking {
      _ = app.privateStore.records
    } onChange: {
      MainActor.assumeIsolated {
        _ = read.yield((app.workspace?.name, homeCount(in: app), app.numberGroups.count))
      }
    }
    account.inner.set(signIn: .signedIn(uid: "uid-other"))
    await app.syncAccount()
    read.finish()
    var duringMove = reads.makeAsyncIterator()
    let firstRead = try #require(await duringMove.next())
    #expect(firstRead.0 == "Compass studio")
    #expect(firstRead.1 == 1)
    #expect(firstRead.2 == 1)
    #expect(app.workspace == nil)
    #expect(homeCount(in: app) == 0)
    #expect(app.numberGroups.isEmpty)

    account.inner.set(signIn: .signedIn(uid: "uid-test"))
    await app.syncAccount()
    #expect(app.workspace?.name == "Compass studio")
    try expectPair(in: app, ids: ids)
  }

  @Test func findPossibleMatchesProvidesTheSendSheetRequest() throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    app.remoteFresh = true
    app.answerEligibility(adult: true, country: app.cloudCountries.first)
    app.setCloudHelp(true)
    for (number, name) in [("1", "Blue bowl"), ("2", "Small bowl")] {
      let id = try #require(app.addObject(number: number, name: name))
      try #require(app.approveObject(id))
    }
    let request = try #require(app.batchSend())
    #expect(request.title == S.t("up.feature_f5_pairs"))
    #expect(app.sendSheetStep(request) == .preview)
  }

  private func approvePair(in app: AppModel) throws -> Set<String> {
    var ids: Set<String> = []
    for (number, name) in [("2026.14.3", "Brass ship compass"), ("2026-014-03", "Compass in a wooden box")] {
      let card = try #require(app.captureCard("\(number)\n\(name)"))
      try #require(app.reviewField(.number, value: number, quote: number, on: card))
      try #require(app.reviewField(.objectName, value: name, quote: name, on: card))
      ids.insert(try #require(app.approveCard(card)))
    }
    return ids
  }

  private func expectPair(in app: AppModel, ids: Set<String>) throws {
    #expect(homeCount(in: app) == 1)
    let groups = app.numberGroups
    try #require(groups.count == 1)
    let group = groups[0]
    #expect(group.kind == .near)
    #expect(Set(group.objectIds) == ids)
    let objects = app.registerSnapshot.records.objects.filter { ids.contains($0.id) }
    #expect(Set(objects.map(\.number)) == ["2026.14.3", "2026-014-03"])
  }

  private func homeCount(in app: AppModel) -> Int {
    app.registerSnapshot.tiles.duplicatesToCheck
  }
}
