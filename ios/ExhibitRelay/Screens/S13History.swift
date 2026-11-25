import ExhibitRelayLogic
import SwiftUI

struct RegisterHistoryScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  @State private var query = ""

  var body: some View {
    RegisterFrame(title: "history.title") {
      RegisterEditor(key: "history.filter_by_record", value: $query)
      let records = app.registerRecords
      if records.history.isEmpty {
        Text(S.t("history.empty")).font(T.body)
      } else {
        let rows = records.history.filter {
          query.isEmpty || [target($0.target, records: records), $0.old, $0.new].contains {
            $0.localizedCaseInsensitiveContains(query)
          }
        }
        if rows.isEmpty {
          Text(S.t("history.no_matches")).font(T.body)
        } else {
          SectionTitle(S.t("history.list"))
          ForEach(rows, id: \.id) { row in
            entry(row, records: records)
          }
        }
      }
    }
    .onAppear { app.log("history_open") }
  }

  private func entry(_ row: HistoryRecord, records: WorkspaceRecords) -> some View {
    CardBox {
      VStack(alignment: .leading, spacing: T.space.snug) {
        SectionTitle(S.t(action(row.action)))
        line("history.record", target(row.target, records: records))
        if let date = try? Date.ISO8601FormatStyle(includingFractionalSeconds: true).parse(row.at) {
          line("history.when", date.formatted(date: .abbreviated, time: .shortened))
        }
        if !row.old.isEmpty { line("history.before", value(row.old, records: records)) }
        if !row.new.isEmpty { line("history.after", value(row.new, records: records)) }
        if records.objects.contains(where: { $0.id == row.target }) {
          RegisterButton("unknowns.open_record") { nav.show(.object(row.target)) }
        } else if records.cards.contains(where: { $0.id == row.target }) {
          RegisterButton("source.open_card") { nav.show(.review(row.target)) }
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }

  private func line(_ key: String, _ value: String) -> some View {
    VStack(alignment: .leading, spacing: T.space.hair) {
      Text(S.t(key)).font(T.smallBold).foregroundStyle(T.p.secondText)
      Text(value).font(T.body).foregroundStyle(T.p.text)
    }
    // The name and its value read together ("Record, 2025.3.1"), so a bare number is never read alone.
    .accessibilityElement(children: .combine)
  }

  private func action(_ code: String) -> String {
    switch code {
    case "card_add": "capture.title"
    case "donor_line_mark": "card_review.mark_donor_line"
    case "field_approve": "card_review.approve"
    case "approve_card": "card_review.approve_card"
    case "object_approve": "object.approved"
    case "link_card": "object.link_card"
    case "keep": "duplicates.keep"
    case "merge": "duplicates.merge"
    case "renumber": "duplicates.renumber"
    case "move": "locations.move"
    case "place_add": "locations.add_place"
    case "csv_import": "import.title"
    default: "history.action"
    }
  }

  private func label(_ id: String, records: WorkspaceRecords) -> String? {
    if let object = records.objects.first(where: { $0.id == id }) { return object.number }
    if let card = records.cards.first(where: { $0.id == id }) {
      return card.fields.number.value.isEmpty ? S.t("card_review.title") : card.fields.number.value
    }
    return records.places.first { $0.id == id }?.label
  }

  private func target(_ id: String, records: WorkspaceRecords) -> String {
    label(id, records: records) ?? S.t("object.empty")
  }

  private func value(_ value: String, records: WorkspaceRecords) -> String {
    label(value, records: records) ?? value
  }
}
