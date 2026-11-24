import Foundation
import ExhibitRelayLogic
import Testing

@Test func matchesOrderedModelSettingsAndAllowlist() throws {
  let tier = try FreeTier(shared: Fixtures.shared)
  let allowlist: [String] = try Fixtures.load("tables/model-allowlist.json")
  let params = try Fixtures.remoteConfig().field("parameters")
  func models(_ name: String) throws -> [String] {
    try params.field(name).field("defaultValue").string("value").components(separatedBy: ",")
  }
  let matchesHeavy = try tier.heavyList.elementsEqual(models("cloud_models_heavy"))
  #expect(matchesHeavy)
  let matchesLight = try tier.lightList.elementsEqual(models("cloud_models_light"))
  #expect(matchesLight)
  #expect(Set(tier.dailyRequests.keys).count == Set(allowlist).count)
  #expect(Set(tier.dailyRequests.keys).isSuperset(of: allowlist))
}

@Test func countsSharedModelsOnce() throws {
  let tier = try FreeTier(shared: Fixtures.shared)
  #expect(tier.heavyDailyRequests == 540)
  #expect(tier.heavyOnlyDailyRequests == 20)
}
