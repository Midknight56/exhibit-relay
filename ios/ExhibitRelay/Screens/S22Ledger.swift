import HybridKit
import SwiftUI

/// S22 Ledger: prove the hybrid split with counts. One row for each feature, then the jobs.
struct LedgerScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  @Environment(\.dynamicTypeSize) private var textSize

  var body: some View {
    ScreenFrame(title: S.t("ledger.title"), close: { nav.close() }, closeLabel: S.t("common.back")) {
      ForEach(Set(app.ledgerCounts.keys).union([AIService.probe]).sorted(), id: \.self) { id in
        let name = id == AIService.probe ? S.t("ledger.probe") : featureName(id)
        let c = app.ledgerCounts[id] ?? LedgerCounts()
        CardBox {
          VStack(alignment: .leading, spacing: T.space.snug) {
            Text(name).font(T.bodyBold).foregroundStyle(T.p.text)
            // Four counts side by side; at the largest text one under another, so no label breaks inside a word.
            let rows = textSize.isAccessibilitySize
            let layout = rows ? AnyLayout(VStackLayout(alignment: .leading, spacing: T.space.snug))
                              : AnyLayout(HStackLayout(alignment: .top, spacing: T.space.tight))
            layout {
              cell(c.device, S.t("ledger.device"), row: rows)
              cell(c.cloud, S.t("ledger.cloud"), row: rows)
              cell(c.waiting, S.t("ledger.waiting"), row: rows)
              cell(c.rejected, S.t("ledger.rejected"), row: rows)
            }
          }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(S.t("ledger.row_label", ["name": name, "device": c.device, "cloud": c.cloud, "waiting": c.waiting, "rejected": c.rejected]))
      }
      Text(S.t("ledger.unreported")).font(T.small).foregroundStyle(T.p.secondText)
      SectionTitle(S.t("ledger.jobs"))
      if app.jobs.isEmpty { Text(S.t("ledger.none")).font(T.body).foregroundStyle(T.p.secondText) }
      ForEach(app.jobs) { j in job(j) }
    }
    .task { await app.refreshJobs() }
  }

  private func featureName(_ id: String) -> String {
    RegisterFeature(rawValue: id).map { S.t($0.label) } ?? S.t("ledger.task")
  }

  private func cell(_ n: Int, _ label: String, row: Bool = false) -> some View {
    let layout = row ? AnyLayout(HStackLayout(alignment: .firstTextBaseline, spacing: T.gap))
                     : AnyLayout(VStackLayout(spacing: T.space.hair))
    return layout {
      Text(String(n)).font(T.moneyTotal).foregroundStyle(T.p.text)
      Text(label).font(T.small).foregroundStyle(T.p.secondText).multilineTextAlignment(row ? .leading : .center)
        .minimumScaleFactor(row ? 1 : 0.8)
    }
    .frame(maxWidth: .infinity, alignment: row ? .leading : .center)
  }

  /// Why Try now is greyed: no signal, or the cloud asked for a wait that is not over.
  private func tryNowWhy(_ j: CloudJob) -> String? {
    if !app.online { return S.t("chip.offline") }
    if j.nextTryAt > Date(), j.status == .waitingQuota { return S.t("ledger.next_try", ["time": Dates.clock(j.nextTryAt)]) }
    return nil
  }

  static func lastErrorText(_ kind: FailureKind) -> String {
    let key: String = switch kind {
    case .rateLimited: "ledger.error_rate_limit"
    case .serverBusy: "ledger.error_server_busy"
    case .offline: "chip.offline"
    case .unauthenticated: "ledger.blocked"
    case .appCheck, .forbidden, .badRequest, .guardrail, .modeForbidden: "err.cloud_refused"
    case .tooLarge, .contextTooLong: "ledger.error_too_large"
    case .deviceMissing: "ledger.error_device_missing"
    case .deviceBusy, .deviceQuota: "ledger.error_device_busy"
    case .background: "ledger.error_background"
    case .badOutput: "gate.no_answer"
    case .timeout: "ledger.error_timeout"
    case .cloudOff: "err.cloud_help_off"
    case .declined: "ledger.error_declined"
    case .other: "ledger.failed"
    }
    return S.t("ledger.last_error", ["error": S.t(key)])
  }

  private func job(_ j: CloudJob) -> some View {
    CardBox {
      VStack(alignment: .leading, spacing: T.pad) {
        HStack {
          Text(featureName(j.feature)).font(T.bodyBold).foregroundStyle(T.p.text)
          Spacer()
          Text(Bytes.text(j.bytes)).font(T.moneyNote).foregroundStyle(T.p.secondText)
        }
        Text(app.jobState(j)).font(T.small).foregroundStyle(j.status == .failed || j.status == .blocked ? T.p.error : T.p.text)
        if let note = app.jobNote(j) { Text(note).font(T.small).foregroundStyle(T.p.error).accessibilityIdentifier("job.uncertain.\(j.id)") }
        if let error = j.lastError { Text(Self.lastErrorText(error)).font(T.small).foregroundStyle(T.p.secondText) }
        if j.deviceId == app.prefs.deviceId {
          if app.canTryNow(j) {
            MainButton(title: S.t("ledger.try_now"), id: "ledger.try_now.\(j.id)", why: tryNowWhy(j)) { Task { await app.tryNow(j.id) } }
          }
          HStack(spacing: T.gap) {
            if j.status == .waiting || j.status == .waitingQuota { Button(S.t("common.cancel")) { Task { await app.cancelJob(j.id) } }.buttonStyle(.sandbagSecond) }
            if j.status == .failed { Button(S.t("ledger.retry")) { Task { await app.tryNow(j.id) } }.buttonStyle(.sandbag) }
          }
        }
      }
    }
  }
}

/// Where data lives and the app version.
struct AboutScreen: View {
  @Environment(Nav.self) private var nav

  private var version: String {
    let info = Bundle.main.infoDictionary
    return S.t("about.build", ["v": AppInfo.version, "n": info?["CFBundleVersion"] as? String ?? "1"])
  }

  var body: some View {
    ScreenFrame(title: S.t("about.title"), close: { nav.close() }, closeLabel: S.t("common.back")) {
      note(S.t("about.data_title"), S.t("about.data"))
      note(S.t("about.appcheck_title"), S.t("about.appcheck"))
      note(nil, S.t("about.licence"))
      note(nil, S.t("about.fonts"))
      note(nil, S.t("about.version", ["v": version]))
    }
  }

  private func note(_ title: String?, _ body: String) -> some View {
    VStack(alignment: .leading, spacing: T.space.tight) {
      if let title { Text(title).font(T.bodyBold).foregroundStyle(T.p.text) }
      Text(body).font(T.body).foregroundStyle(T.p.secondText)
    }
  }
}
