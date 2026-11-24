import ExhibitRelayLogic
import SwiftUI
import UniformTypeIdentifiers

struct RegisterImportScreen: View {
  @Environment(AppModel.self) private var app
  @State private var picking = false
  @State private var readingJSON = false
  @State private var csv: String?
  @State private var json: String?
  @State private var columns: [String] = []
  @State private var mapping: [String: Int] = [:]
  @State private var preview: CsvResult?
  @State private var copy: (key: String, date: String, count: Int)?
  @State private var imported = false
  @State private var issue: String?
  private let fields = ["number", "name", "description", "place"]

  var body: some View {
    RegisterFrame(title: "import.title") {
      RegisterButton("import.choose_csv") { readingJSON = false; picking = true }
      RegisterButton("register.open_copy") { readingJSON = true; picking = true }
      if let copy {
        Text(S.t("restore.ready", ["date": Dates.medium(copy.date), "n": copy.count])).font(T.body)
        OpenOlderButtons(key: copy.key, cancel: S.t("restore.keep")) { self.copy = nil }
      } else if json != nil {
        MainButton(title: S.t("import.run"), id: "import.json", held: imported) {
          if let json, app.importRegisterJSON(json) {
            imported = true
            issue = nil
          } else {
            issue = "restore.bad"
          }
        }
      } else if let csv {
        SectionTitle(S.t("import.column_map"))
        ForEach(fields, id: \.self) { name in
          column(name)
        }
        RegisterButton("import.preview") {
          preview = app.previewRegister(csv, columns: CsvColumns(number: mapping["number"] ?? -1, name: mapping["name"] ?? -1,
                                                                 description: mapping["description"], place: mapping["place"]))
          imported = false
        }
        .disabled(mapping["number"] == nil || mapping["name"] == nil || imported)
        if let preview { results(preview) }
      } else {
        Text(S.t("import.empty")).font(T.body).foregroundStyle(T.p.secondText)
      }
      if imported { Text(S.t("common.done")).font(T.bodyBold).foregroundStyle(T.p.deviceChipText) }
      if let issue { ErrorLine(text: S.t(issue)) }
    }
    .fileImporter(isPresented: $picking, allowedContentTypes: readingJSON ? [.json] : [.commaSeparatedText, .plainText]) { result in
      guard case let .success(url) = result else { return }
      load(url)
    }
  }

  private func column(_ name: String) -> some View {
    let key = "csv.column.\(name)"
    let selected = mapping[name].map(columnName) ?? S.t("import.no_column")
    return FieldBox(label: S.t(key)) {
      Menu {
        Button(S.t("import.no_column")) { setColumn(nil, for: name) }
        ForEach(columns.indices, id: \.self) { index in
          Button(columnName(index)) { setColumn(index, for: name) }
        }
      } label: {
        Label { Text(selected) } icon: { SymbolIcon(T.icon.chevronDown, scale: T.iconSize.chip) }.fixedSize(horizontal: false, vertical: true)
      }
      .accessibilityIdentifier(key)
      .disabled(imported)
    }
  }

  private func columnName(_ index: Int) -> String {
    columns[index].isEmpty ? (index + 1).formatted() : columns[index]
  }

  private func setColumn(_ index: Int?, for name: String) {
    mapping[name] = index
    preview = nil
  }

  private func results(_ rows: CsvResult) -> some View {
    LazyVStack(alignment: .leading, spacing: T.gap) {
      Text(S.t("import.ready_count", ["count": rows.good.count])).font(T.bodyBold)
      Text(S.t("import.bad_count", ["count": rows.bad.count])).font(T.bodyBold)
      ForEach(rows.bad, id: \.line) { row in
        CardBox {
          VStack(alignment: .leading, spacing: T.space.snug) {
            SectionTitle(S.t("import.row", ["row": row.line]))
            Text(S.t("reason.\(row.reason.rawValue)")).font(T.body)
          }
          .frame(maxWidth: .infinity, alignment: .leading)
        }
      }
      ForEach(Array(rows.good.enumerated()), id: \.offset) { _, row in
        ViewThatFits(in: .horizontal) {
          HStack(spacing: T.gap) { previewRow(row) }
          VStack(alignment: .leading, spacing: T.space.snug) { previewRow(row) }
        }
      }
      MainButton(title: S.t("import.run"), id: "import.run", held: rows.good.isEmpty || imported) {
        imported = app.importRegister(rows)
        issue = imported ? nil : "err.save"
      }
    }
  }

  @ViewBuilder private func previewRow(_ row: RegisterRow) -> some View {
    TagView(number: row.number)
    Text(row.name).font(T.body).foregroundStyle(T.p.text)
  }

  private func load(_ url: URL) {
    csv = nil
    json = nil
    preview = nil
    copy = nil
    imported = false
    issue = nil
    let scoped = url.startAccessingSecurityScopedResource()
    defer { if scoped { url.stopAccessingSecurityScopedResource() } }
    do {
      let file = try FileHandle(forReadingFrom: url)
      defer { try? file.close() }
      guard try file.seekToEnd() <= UInt64(Exporter.maxBytes) else { issue = "restore.too_big"; return }
      try file.seek(toOffset: 0)
      guard let bytes = try file.readToEnd(), let text = String(data: bytes, encoding: .utf8) else {
        issue = readingJSON ? "restore.bad" : "reason.malformed_csv"
        return
      }
      if readingJSON {
        if app.canImportRegisterJSON(text) {
          json = text
        } else {
          switch app.restore(from: url) {
          case let .ready(key, date, _, count): copy = (key, date, count)
          case .failed(.bad): issue = "restore.bad"
          case .failed(.tooBig): issue = "restore.too_big"
          }
        }
      } else {
        csv = text
        columns = app.registerCSVHeader(text)
        mapping = Dictionary(uniqueKeysWithValues: fields.compactMap { key in
          columns.firstIndex { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() == key }.map { (key, $0) }
        })
        if columns.isEmpty { issue = "reason.malformed_csv" }
      }
    } catch {
      issue = readingJSON ? "restore.bad" : "reason.malformed_csv"
    }
  }
}
