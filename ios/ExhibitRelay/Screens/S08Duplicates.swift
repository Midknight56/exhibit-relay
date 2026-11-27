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
    let snapshot = app.registerSnapshot
    RegisterFrame(title: "duplicates.title") {
      let groups = snapshot.numberGroups
      let candidates = app.batchCandidates(in: snapshot)
      let objectsById = Dictionary(snapshot.records.objects.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
      if groups.isEmpty && candidates.isEmpty { Text(S.t("duplicates.empty")).font(T.body) }
      if !groups.isEmpty { SectionTitle(S.t("duplicates.groups")) }
      ForEach(groups, id: \.number) { group in
        let objects = group.objectIds.compactMap { objectsById[$0] }
        if let first = objects.first {
          ForEach(objects.dropFirst(), id: \.id) { other in
            pair(first, other, label: "duplicates.\(group.kind.rawValue)")
          }
        }
      }
      ForEach(Array(candidates.enumerated()), id: \.offset) { _, row in
        if let a = objectsById[row.a], let b = objectsById[row.b] {
          pair(a, b, label: "duplicates.candidate", quotes: [row.quoteA, row.quoteB])
        }
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      RegisterButton("up.feature_f5_pairs") {
        if let request = app.batchSend() { send = request }
        else { issue = "reason.pairs_refused" }
      }
      .disabled(queuing)
      let waitingForCredentials = app.jobs.last { app.jobCredentialWait[$0.id] != nil }
      if let job = waitingForCredentials ?? app.jobs.last(where: { $0.kind == RegisterFeature.pairs.rawValue }) {
        Text(app.jobState(job)).font(T.small).foregroundStyle(T.p.secondText)
        if [.failed, .blocked].contains(job.status) { ErrorLine(text: S.t("reason.pairs_refused")) }
      }
    }
    .sheet(item: $send) { request in
      SendSheet(request: request, pending: $send, onSend: {
        queuing = true
        Task {
          issue = await app.enqueueBatch(approved: request) ? nil : "reason.pairs_refused"
          queuing = false
        }
      }, onNotNow: {})
    }
  }

  private func pair(_ first: ObjectRecord, _ second: ObjectRecord, label: String, quotes: [String] = []) -> some View {
    CardBox {
      VStack(alignment: .leading, spacing: T.gap) {
        HStack(spacing: T.space.cozy) {
          SymbolIcon(T.icon.link).foregroundStyle(T.p.duplicate)
          SectionTitle(S.t(label))
        }
        tags(first, second)
        ForEach(quotes.indices, id: \.self) { i in
          Text(quotes[i]).font(T.body).foregroundStyle(T.p.secondText)
        }
        // The choices: Keep both and Merge side by side, Give new number under them (chosen once it is open).
        ButtonPair {
          RegisterButton("duplicates.keep") {
            if normalise(first.number) == normalise(second.number) {
              editNumber(second.id, keeping: first.id)
            } else {
              issue = app.keepBoth(first.id, second.id) ? nil : "err.save"
            }
          }
        } second: {
          RegisterButton("duplicates.merge", icon: T.icon.merge) {
            issue = app.mergeObjects(keeping: first.id, removing: second.id) ? nil : "err.save"
          }
        }
        let renumbering = renumberPair == second.id
        RegisterButton("duplicates.renumber", icon: renumbering ? T.icon.check : nil) {
          editNumber(second.id)
          renumberPair = second.id
          target = second.id
        }
        .overlay { if renumbering { RoundedRectangle(cornerRadius: T.radius.card).strokeBorder(T.p.text, lineWidth: T.stroke.edge) } }
        if selected == second.id {
          if renumberPair == second.id {
            // Give new number changes the record picked here (web S08Duplicates, Android); the other keeps its own.
            FieldBox(label: S.t("history.record")) {
              Picker(S.t("history.record"), selection: $target) {
                ForEach([first, second], id: \.id) { row in
                  Text(S.t("duplicates.number_pair", ["left": row.number, "right": row.name])).tag(row.id)
                }
              }
              .pickerStyle(.menu)
              .accessibilityIdentifier("duplicates.record")
            }
          }
          RegisterEditor(key: "duplicates.new_number", value: $newNumber)
          Button {
            if app.renumberObject(renumberPair == second.id ? target : second.id, number: newNumber, keeping: keepWith) {
              selected = nil
              keepWith = nil
              renumberPair = nil
              issue = nil
            } else {
              issue = newNumber.isEmpty ? "reason.missing_number" : "err.save"
            }
          } label: { Text(S.t("common.save")) }
          .buttonStyle(.sandbag)
          .accessibilityIdentifier("common.save")
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }

  /// Two tags on one string: the second tag's ring hangs from the first.
  private func tags(_ first: ObjectRecord, _ second: ObjectRecord) -> some View {
    TiedTags(first: first, second: second) { nav.show(.object($0.id)) }
  }

  private func editNumber(_ id: String, keeping: String? = nil) {
    selected = id
    keepWith = keeping
    renumberPair = nil
    newNumber = ""
    issue = nil
  }
}

/// Similar numbers drawn as the plan has them: two tags tied together, each with its object name under it.
struct TiedTags: View {
  var first: ObjectRecord
  var second: ObjectRecord
  var open: (ObjectRecord) -> Void
  @State private var firstHeight: CGFloat = 0

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.cozy) {
      Button { open(first) } label: { TagView(number: first.number, name: first.name, duplicate: true) }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { firstHeight = $0 }
      Button { open(second) } label: {
        TagView(number: second.number, name: second.name, duplicate: true, stringUp: firstHeight + T.space.cozy)
      }
    }
    .buttonStyle(.plain)
  }
}
