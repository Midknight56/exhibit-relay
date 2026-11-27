import Foundation
import HybridKit

extension AppModel {
  var cloudCountries: [String] {
    let url = shared.appending(path: "rules/cloud-regions.json")
    struct Regions: Decodable { let codes: [String] }
    let data = try? Data(contentsOf: url)
    return data.flatMap { try? JSONDecoder().decode(Regions.self, from: $0) }?.codes ?? []
  }

  var cloudHelpPassesGlobal: Bool { cloudBlock(text: "") == nil }

  func cloudBlock(text: String, personalFields: [String] = []) -> String? {
    if !consent.cloudHelpOn { return S.t("up.blocked.off") }
    if consent.adult != "yes" { return blockedCloudReason(S.t("more.cloud_reason_age")) }
    guard let country = consent.currentCountry else { return blockedCloudReason(S.t("up.pick_country")) }
    if !cloudCountries.contains(country) { return blockedCloudReason(S.t("more.cloud_reason_country")) }
    if !remoteFresh { return blockedCloudReason(S.t("more.cloud_reason_fetch")) }
    if !remoteCloudEnabled { return blockedCloudReason(S.t("more.cloud_reason_off")) }
    if hasPersonalCloudText(text, personalFields: personalFields) { return S.t("up.personal") }
    return nil
  }

  private func blockedCloudReason(_ reason: String) -> String {
    S.t("up.blocked.reason", ["why": reason])
  }

  func hasPersonalCloudText(_ text: String, personalFields: [String]) -> Bool {
    personalScan.hit(text, values: personalFields + personalValues() + storedPersonalValues())
  }

  /// The saved values the send check holds, read again at every check: device only fields at any depth in the app
  /// rows, and typed text in the private rows whatever the field name (PrivateValues), as web and Android.
  func storedPersonalValues() -> [String] {
    Array(Set(syncTable.storedPersonalValues(appRows().values) + PrivateValues.values(privateStore.records, enumWords: enumWords)))
  }

  var cloudReason: String? {
    consent.cloudHelpOn ? cloudBlock(text: "") : nil
  }

  static func countryName(_ code: String) -> String {
    S.table.table["country.\(code)"] ?? Locale(identifier: "en_US").localizedString(forRegionCode: code) ?? code
  }

  func setCloudHelp(_ on: Bool) {
    consent.cloudHelpOn = on
    if !on {
      consent.fileGrants = []
      consent.textFeatures = []
    }
    guard saveConsent() else { return }
    log("cloud_switch", ["on": .word(on ? "1" : "0")])
    if !on {
      Task {
        for job in await jobStore.all() where job.isLive { await cancelJob(job.id) }
      }
    }
  }

  func setSync(_ on: Bool) {
    let saved = act("sync_change", ["on": on ? "1" : "0"]) {
      consent.syncOn = on
      return saveConsent()
    }
    guard saved else { return }
    log("sync_switch", ["on": .word(on ? "1" : "0")])
    if on { Task { await syncAccount() } }
  }

  func answerEligibility(adult: Bool, country: String?) {
    consent.adult = adult ? "yes" : "no"
    consent.currentCountry = country
    saveConsent()
  }

  static let payloadLimit = 50

  struct SendRequest: Identifiable {
    let id = UUID()
    let feature: String
    let title: String
    let modelName: String
    let text: String
    /// Pictures that go up with the text. The send sheet shows each one, and Send waits for the image tick.
    var files: [FilePart] = []
    var allowOffline = false
    var fieldRead: FieldReadSource?
  }

  struct FieldReadSource {
    let cardId: String
    let transcriptHash: String
    let donorHash: String?
    let workspaceCreatedAt: String
    let owner: String?
  }

  enum SendResolution: Equatable {
    case ignored, dismissed, stale, saveFailed, approved
  }

  func sendSheetStep(_ request: SendRequest) -> WhatGoesUp.SheetStep {
    guard request.fieldRead != nil else { return .preview }
    if !consent.cloudHelpOn { return .cloudHelpOff(S.t("up.blocked.off")) }
    if consent.adult == "unknown" || (consent.adult == "yes" && consent.currentCountry == nil) { return .eligibility }
    if let reason = sendBlock(request) { return .blocked(reason) }
    return .preview
  }

  func sendBlock(_ request: SendRequest) -> String? {
    guard online || request.allowOffline else { return S.t("chip.offline") }
    return registerSendBlock(request.feature, text: request.text)
  }

  func resolveSend(_ action: WhatGoesUp.SheetAction, request: SendRequest, pending: inout SendRequest?) -> SendResolution {
    guard pending?.id == request.id else { return .ignored }
    switch action {
    case .notNow, .close:
      pending = nil
      return .dismissed
    case .send:
      if request.fieldRead != nil, !isCurrentFieldSend(request) {
        pending = nil
        return .stale
      }
      guard sendBlock(request) == nil else { return .ignored }
      guard recordSend(request) else { return .saveFailed }
      pending = nil
      return .approved
    }
  }

  func recordSend(_ request: SendRequest) -> Bool {
    let record = PayloadLogRec(attemptId: Dates.newId(), feature: request.feature, at: Dates.stamp(),
                               payloadSha256: Self.sha(request.text),
                               contentBytes: request.text.utf8.count + request.files.reduce(0) { $0 + $1.data.count },
                               displayText: request.text)
    guard commitPrivate([("payload_log", record.attemptId, record)]) else { return false }
    try? privateStore.remove(payloads.dropFirst(Self.payloadLimit).map { ("payload_log", $0.attemptId) })
    reload()
    return true
  }
}
