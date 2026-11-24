import ExhibitRelayLogic
import Foundation
import HybridKit
import HybridKitTesting
import Testing
@testable import ExhibitRelay

@MainActor
struct RegisterAITests {
  private static let f2 = #"{"number":{"value":"2026.14.3","quote":"2026.14.3"},"object_name":{"value":"Blue bowl","quote":"Blue bowl"},"date_received":{"value":"","quote":""},"description":{"value":"","quote":""},"location_note":{"value":"","quote":""},"donor_present":false}"#

  private func allowCloud(_ app: AppModel) {
    app.remoteFresh = true
    app.answerEligibility(adult: true, country: app.cloudCountries.first)
    app.setCloudHelp(true)
  }

  @Test func pictureRejectsEmptyOnceAndNeverReachesCloud() async throws {
    let rig = Rig(steps: [.answer(#"{"text":""}"#, source: .onDevice),
                           .answer(#"{"text":"Blue bowl"}"#, source: .onDevice), .fail(.deviceMissing)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    allowCloud(app)
    let fake = try #require(app.ai.backend as? FakeBackend)
    let picture = "Blue bowl"
    #expect(await app.readCardPicture(picture) == "Blue bowl")
    #expect(await app.readCardPicture(picture) == nil)
    #expect(fake.requests.count == 3)
    #expect(fake.requests.allSatisfy { $0.route.startsOnDevice })
  }

  @Test func fieldsRetryBadAnswerAndBlankAValueOutsideTheCard() async throws {
    let badValue = Self.f2.replacingOccurrences(of: #""value":"Blue bowl""#, with: #""value":"Silver bowl""#)
    let rig = Rig(steps: [.answer("{}", source: .onDevice), .answer(Self.f2, source: .onDevice),
                           .answer(badValue, source: .onDevice), .answer(badValue, source: .onDevice)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    allowCloud(app)
    let id = try #require(app.captureCard("2026.14.3\nBlue bowl"))
    let good = await app.proposeCardFields(id)
    #expect(good?.fields.objectName.value == "Blue bowl")
    let partial = await app.proposeCardFields(id)
    #expect(partial?.fields.objectName.value == "")
    #expect(partial?.refused.contains(.objectName) == true)
    let fake = try #require(app.ai.backend as? FakeBackend)
    #expect(fake.requests.count == 4)
    #expect(fake.requests.allSatisfy { $0.route.startsOnDevice })
  }

  @Test func fieldCloudFallbackUsesOnlyTheLoggedCleanText() async throws {
    let rig = Rig(steps: [.fail(.deviceMissing), .answer(Self.f2, source: .inCloud)])
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    allowCloud(app)
    let id = try #require(app.captureCard("2026.14.3\nBlue bowl\nGift from Robin Doe"))
    #expect(app.markDonorLine("Gift from Robin Doe", on: id))
    #expect(await app.proposeCardFields(id) == nil)
    let send = try #require(app.fieldSend(id))
    #expect(!send.text.contains("Robin"))
    #expect(await app.proposeCardFields(id, approved: send) == nil)
    #expect(app.recordSend(send))
    #expect(await app.proposeCardFields(id, approved: send)?.fields.objectName.value == "Blue bowl")
    let fake = try #require(app.ai.backend as? FakeBackend)
    #expect(fake.requests.count == 2)
    #expect(fake.requests.allSatisfy { !$0.prompt.contains("Robin") })
  }

  @Test func descriptionRetriesAndStaysDraftUntilApproval() async throws {
    let rig = Rig(steps: [.answer(#"{"draft":"Blue bowl made in 1901."}"#, source: .onDevice),
                           .answer(#"{"draft":"Blue bowl."}"#, source: .onDevice)], online: false)
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    let id = try #require(app.addObject(number: "2026.14.3", name: "Blue bowl"))
    #expect(app.approveObject(id))
    #expect(await app.draftDescription(id))
    #expect(app.object(id)?.description == "Blue bowl.")
    #expect(app.object(id)?.descriptionState == .draft)
    #expect(app.approveObject(id))
    #expect(app.object(id)?.descriptionState == .approved)
    let fake = try #require(app.ai.backend as? FakeBackend)
    #expect(fake.requests.count == 2)
  }

  @Test func batchWaitsOfflineThenRetriesAndKeepsCandidatesOnly() async throws {
    let rig = Rig(online: false)
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    allowCloud(app)
    let first = try #require(app.addObject(number: "1", name: "Blue bowl"))
    let second = try #require(app.addObject(number: "2", name: "Blue bowl"))
    #expect(app.approveObject(first))
    #expect(app.approveObject(second))
    let send = try #require(app.batchSend())
    let fake = try #require(app.ai.backend as? FakeBackend)
    fake.push(.answer("{}", source: .inCloud),
              .answer("""
              {"pairs":[{"a":"\(first)","b":"\(second)","quote_a":"Blue bowl","quote_b":"Blue bowl","why":"Same words"}]}
              """, source: .inCloud))
    #expect(app.recordSend(send))
    #expect(await app.enqueueBatch(approved: send))
    await app.runQueue()
    #expect(await app.jobStore.all().first?.status == .waiting)
    #expect(fake.requests.isEmpty)
    app.setOnline(true)
    await app.runQueue()
    #expect(fake.requests.count == 2)
    #expect(fake.requests.allSatisfy { !$0.route.startsOnDevice })
    #expect(app.batchCandidates.count == 1)
    #expect(app.registerRecords.objects.count == 2)
    #expect(app.numberGroups.isEmpty)
  }

  @Test func approvedBatchWithoutLoggedSendNeverRuns() async throws {
    let rig = Rig()
    defer { rig.fixture.cleanUp() }
    let app = rig.app
    allowCloud(app)
    let first = try #require(app.addObject(number: "1", name: "Blue bowl"))
    let second = try #require(app.addObject(number: "2", name: "Blue bowl"))
    #expect(app.approveObject(first))
    #expect(app.approveObject(second))
    let send = try #require(app.batchSend())
    #expect(!(await app.enqueueBatch(approved: send)))
    try await app.enqueue(kind: "f5_pairs", feature: send.feature, payload: send.text)
    await app.runQueue()
    let fake = try #require(app.ai.backend as? FakeBackend)
    #expect(fake.requests.isEmpty)
  }
}
