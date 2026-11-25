import ExhibitRelayLogic
import SwiftUI
import UIKit

struct RegisterListScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  var reviewOnly = false
  @State private var filter = ""
  @State private var issue: String?
  @State private var export: RegisterShare?

  var body: some View {
    RegisterFrame(title: "register.title", tabBar: true) {
      // The board puts Import, Locations and History above Filter.
      navigation
      RegisterEditor(key: "register.filter", value: $filter)
      let objects = app.registerRecords.objects.filter { !reviewOnly || $0.status != .approved }
      let rows = objects.filter { row in
        filter.isEmpty || [row.number, row.name, row.description].contains { $0.localizedCaseInsensitiveContains(filter) }
      }
      if rows.isEmpty {
        Text(S.t(objects.isEmpty ? "register.empty" : "register.no_matches")).font(T.body)
      } else {
        SectionTitle(S.t("register.rows"))
        ListCard { ForEach(rows, id: \.id) { row in RegisterObjectLink(object: row) } }
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      // File actions are list rows, not five equal buttons: the three exports, then Save a copy.
      ListCard {
        if !objects.isEmpty {
          ListRow(name: S.t("register.export_csv"), icon: T.icon.download, chevron: false) {
            share(Data(app.registerCSV().utf8), format: "csv")
          }
          ListRow(name: S.t("register.export_json"), icon: T.icon.download, chevron: false) {
            share(app.registerJSON().map { Data($0.utf8) }, format: "json")
          }
          ListRow(name: S.t("register.export_pdf"), icon: T.icon.pdf, chevron: false) { share(pdf(app.registerRecords), format: "pdf") }
        }
        ListRow(name: S.t("register.save_copy"), icon: T.icon.saveCopy, chevron: false) {
          if let url = app.makeArchive() {
            export = RegisterShare(url: url)
            issue = nil
          } else {
            issue = "export.failed"
          }
        }
      }
    }
    .sheet(item: $export) { item in
      ScreenFrame(title: S.t("export.ready"), close: { export = nil }) {
        ShareLink(item: item.url) { Label { Text(S.t("export.ready")) } icon: { SymbolIcon(T.icon.share) } }
          .buttonStyle(.sandbagSecond)
        Text(S.t("export.leaves")).font(T.body).foregroundStyle(T.p.secondText)
      }
    }
  }

  private var navigation: some View {
    ButtonRow(gap: T.pad) {
      RegisterButton("import.title", icon: T.icon.importFile, compact: true) { nav.show(.importRows) }
      RegisterButton("locations.title", icon: T.icon.place, compact: true) { nav.show(.locations(nil)) }
      RegisterButton("history.title", icon: T.icon.older, compact: true) { nav.show(.history) }
    }
  }

  private func share(_ data: Data?, format: String) {
    if let data, let url = app.writeRegisterExport(data, format: format) {
      export = RegisterShare(url: url)
      issue = nil
    } else {
      issue = "err.save"
    }
  }

  private func pdf(_ records: WorkspaceRecords) -> Data {
    let lines = records.objects.map { object in
      let place = records.places.first { $0.id == object.placeId }?.label
      return [object.number, object.name, object.displayedDescription, place].compactMap { $0 }.filter { !$0.isEmpty }
        .joined(separator: "\n")
    }
    let text = ([S.t("register.title")] + lines).joined(separator: "\n\n")
    let formatter = UISimpleTextPrintFormatter(text: text)
    formatter.font = .preferredFont(forTextStyle: .body)
    let pages = RegisterPrintPages()
    pages.addPrintFormatter(formatter, startingAtPageAt: 0)
    return UIGraphicsPDFRenderer(bounds: pages.paperRect).pdfData { context in
      let count = pages.numberOfPages
      pages.prepare(forDrawingPages: NSRange(location: 0, length: count))
      for page in 0..<count {
        context.beginPage()
        pages.drawPage(at: page, in: pages.paperRect)
      }
    }
  }
}

private struct RegisterShare: Identifiable {
  let url: URL
  var id: URL { url }
}

nonisolated private final class RegisterPrintPages: UIPrintPageRenderer {
  nonisolated override var paperRect: CGRect { CGRect(x: 0, y: 0, width: 612, height: 792) }
  nonisolated override var printableRect: CGRect { paperRect.insetBy(dx: 36, dy: 36) }
}
