import ExhibitRelayLogic
import SwiftUI

struct DuplicatesScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  @State private var send: AppModel.SendRequest?
  @State private var selected: String?
  @State private var newNumber = ""
  @State private var keepWith: String?
  /// Give new number: the pair being renumbered (by its second record) and the record picked to change.
  @State private var renumberPair: String?
  @State private var target = ""
  @State private var issue: String?
  @State private var queuing = false

  var body: some View {
    RegisterFrame(title: "duplicates.title") {
      let groups = app.numberGroups
      let candidates = app.batchCandidates
      if groups.isEmpty && candidates.isEmpty { Text(S.t("duplicates.empty")).font(T.body) }
      if !groups.isEmpty { SectionTitle(S.t("duplicates.groups")) }
      ForEach(groups, id: \.number) { group in
        let objects = group.objectIds.compactMap { app.object($0) }
        if let first = objects.first {
          ForEach(objects.dropFirst(), id: \.id) { other in
            pair(first, other, label: "duplicates.\(group.kind.rawValue)")
          }
        }
      }
      ForEach(Array(candidates.enumerated()), id: \.offset) { _, row in
        if let a = app.object(row.a), let b = app.object(row.b) {
          pair(a, b, label: "duplicates.candidate", quotes: [row.quoteA, row.quoteB])
        }
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      RegisterButton("up.feature_f5_pairs") {
        if let request = app.batchSend() { send = request }
        else { issue = "reason.pairs_refused" }
      }
      .disabled(queuing)
      if let latest = app.jobs.last(where: { $0.kind == RegisterFeature.pairs.rawValue }) {
        Text(app.jobState(latest)).font(T.small).foregroundStyle(T.p.secondText)
        if [.failed, .blocked].contains(latest.status) { ErrorLine(text: S.t("reason.pairs_refused")) }
      }
    }
    .sheet(item: $send) { request in
      SendSheet(request: request, onSend: {
        send = nil
        queuing = true
        Task {
          issue = await app.enqueueBatch(approved: request) ? nil : "reason.pairs_refused"
          queuing = false
        }
      }, onNotNow: { send = nil })
    }
  }

  private func pair(_ first: ObjectRecord, _ second: ObjectRecord, label: String, quotes: [String] = []) -> some View {
    CardBox {
      VStack(alignment: .leading, spacing: T.gap) {
        SectionTitle(S.t(label))
        Label { Text(S.t("duplicates.number_pair", ["left": first.number, "right": second.number])) } icon: { SymbolIcon(T.icon.link) }
          .font(T.moneyBody).foregroundStyle(T.p.error)
        ViewThatFits(in: .horizontal) {
          HStack(spacing: T.gap) { tags(first, second) }
          VStack(alignment: .leading, spacing: T.space.snug) { tags(first, second) }
        }
        ForEach(quotes.indices, id: \.self) { i in
          Text(quotes[i]).font(T.body).foregroundStyle(T.p.secondText)
        }
        RegisterButton("duplicates.keep") {
          if normalise(first.number) == normalise(second.number) {
            editNumber(second.id, keeping: first.id)
          } else {
            issue = app.keepBoth(first.id, second.id) ? nil : "err.save"
          }
        }
        RegisterButton("duplicates.merge") {
          issue = app.mergeObjects(keeping: first.id, removing: second.id) ? nil : "err.save"
        }
        RegisterButton("duplicates.renumber") {
          editNumber(second.id)
          renumberPair = second.id
          target = second.id
        }
        if selected == second.id {
          if renumberPair == second.id {
            // Give new number changes the record picked here (web S08Duplicates, Android); the other keeps its own.
            Picker(S.t("history.record"), selection: $target) {
              ForEach([first, second], id: \.id) { row in
                Text(S.t("duplicates.number_pair", ["left": row.number, "right": row.name])).tag(row.id)
              }
            }
            .pickerStyle(.menu)
            .accessibilityIdentifier("duplicates.record")
          }
          RegisterEditor(key: "duplicates.new_number", value: $newNumber)
          RegisterButton("common.save") {
            if app.renumberObject(renumberPair == second.id ? target : second.id, number: newNumber, keeping: keepWith) {
              selected = nil
              keepWith = nil
              renumberPair = nil
              issue = nil
            } else {
              issue = newNumber.isEmpty ? "reason.missing_number" : "err.save"
            }
          }
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }

  @ViewBuilder private func tags(_ first: ObjectRecord, _ second: ObjectRecord) -> some View {
    Button { nav.show(.object(first.id)) } label: { TagView(number: first.number, duplicate: true) }
      .accessibilityHint(first.name)
    Button { nav.show(.object(second.id)) } label: { TagView(number: second.number, duplicate: true) }
      .accessibilityHint(second.name)
  }

  private func editNumber(_ id: String, keeping: String? = nil) {
    selected = id
    keepWith = keeping
    renumberPair = nil
    newNumber = ""
    issue = nil
  }
}
