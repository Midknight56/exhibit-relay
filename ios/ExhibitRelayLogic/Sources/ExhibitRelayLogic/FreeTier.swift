import Foundation

/// The reference limits recorded in shared logic on 17 November 2026.
public struct FreeTier: Sendable {
  public let dailyRequests: [String: Int]
  public let heavyList: [String]
  public let lightList: [String]

  public var heavyDailyRequests: Int {
    heavyList.reduce(0) { $0 + dailyRequests[$1, default: 0] }
  }

  public var heavyOnlyDailyRequests: Int {
    heavyList.filter { !lightList.contains($0) }.reduce(0) { $0 + dailyRequests[$1, default: 0] }
  }

  public init(shared: URL) throws {
    // The table orders the light entry, the other shared entry, then the heavy only entry.
    let models = try LogicJSON(contentsOf: shared.appending(path: "tables/model-allowlist.json")).decode([String].self)
    guard models.count == 3, Set(models).count == models.count else { throw LogicError.invalidModelTable }
    let lite = models[0]
    let flash = models[1]
    let heavy = models[2]
    dailyRequests = [lite: 500, flash: 20, heavy: 20]
    heavyList = [lite, heavy, flash]
    lightList = [lite, flash]
  }
}
