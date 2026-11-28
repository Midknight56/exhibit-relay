#if DEBUG
import ExhibitRelayLogic
import HybridKit
import HybridKitTesting
import SwiftUI

/// Launch fixtures for XCUITest. Screens and controls still use the app's views and model actions.
enum ShellTestScenario: String {
  case savedWorkspace, finishTour, cancelledLink, blockedLink, clashCard, accountWorkspace
  case unknownSource, deviceSource, cloudSource, markedAnswer, topBars, imageSend, tabLayout
  /// Two tags on their own screen, for the tag alignment test.
  case tagRows
  /// Two register rows on their own screen, for the status on the tag's line.
  case rowRows
  /// A card, an approved record, a near duplicate and a third record: what the board's four screens show.
  case boardData

  /// The ids `boardData` made, for -screen S05 and S06 to open.
  nonisolated(unsafe) static var boardCard: String?
  nonisolated(unsafe) static var boardObject: String?

  static var launched: Self? {
    guard Launch.fresh else { return nil }
    return Launch.value("-uiTest").flatMap(Self.init(rawValue:))
  }

  /// A register record made only to be drawn.
  static func sampleRow(number: String, name: String, status: ObjectStatus) -> ObjectRecord {
    ObjectRecord(id: number, number: number, name: name, description: "", descriptionState: .none, status: status,
                 cardIds: [], placeId: nil, unknowns: nil, createdAt: "", updatedAt: "", revision: 1)
  }

  func prepare(_ app: AppModel) -> AppModel {
    switch self {
    case .savedWorkspace:
      app.startWorkspace(name: "Studio", fields: WorkspaceSample.fields)
      return AppModel(folder: app.folder, backend: app.ai.backend, online: app.online)
    case .tabLayout:
      app.startWorkspace(name: S.nameHint, fields: WorkspaceSample.fields)
    case .boardData:
      app.startWorkspace(name: "Studio", fields: WorkspaceSample.fields)
      if let card = app.captureCard("2026.14.3\nBrass ship compass\nReceived 20 November 2026\nGiven by Ada Moreau\nShelf B2") {
        Self.boardCard = card
        // The donor line is marked, so the card shows its tint and lock.
        _ = app.markDonorLine("Given by Ada Moreau", on: card)
      }
      if let first = app.addObject(number: "2026.14.3", name: "Brass ship compass") {
        Self.boardObject = first
        _ = app.approveObject(first)
      }
      let missingFields = ProcessInfo.processInfo.arguments.contains("-missingFields")
      if missingFields || ProcessInfo.processInfo.arguments.contains("-dateQuote") {
        // Use a rejected date or the real answer from Chrome's model (25 Nov, shared/fixtures/logic/f2_date_cases.json),
        // which kept the word Received in its quote.
        app.ai.autoScript = false
        let field = { (text: String) -> LogicJSON in .object(["value": .string(text), "quote": .string(text)]) }
        let answer: LogicJSON = .object([
          "number": field("2026.14.3"), "object_name": field("Brass ship compass"),
          "date_received": missingFields ? field("1 January 1900")
            : .object(["value": .string("20 November 2026"), "quote": .string("Received 20 November 2026")]),
          "description": field(""), "location_note": field(""), "donor_present": .bool(false),
        ])
        if let text = try? answer.canonicalJSON(), let backend = app.ai.backend as? FakeBackend {
          backend.push(.answer(text, source: .onDevice))
          if missingFields { backend.push(.answer(text, source: .onDevice)) }
        }
      }
      _ = app.addObject(number: "2026-014-03", name: "Compass in a wooden box")
      if let third = app.addObject(number: "2025.3.1", name: "Tin lantern") { _ = app.approveObject(third) }
    case .cancelledLink:
      app.linker = TestGoogleLinker(result: .cancelled)
    case .blockedLink:
      app.linker = TestGoogleLinker(result: .blocked)
    case .accountWorkspace:
      app.startWorkspace(name: "This device's studio", fields: WorkspaceSample.fields)
      app.linker = TestGoogleLinker(result: .inUse(LinkHandle("ui-test")))
    case .markedAnswer:
      app.ai.autoScript = false
      (app.ai.backend as? FakeBackend)?.push(.answer("1. **Circle**", source: .onDevice))
    case .unknownSource, .deviceSource, .cloudSource:
      app.ai.autoScript = false
      let backend = app.ai.backend as? FakeBackend
      backend?.push(.answer("A short answer from the model.",
                            source: self == .deviceSource ? .onDevice : .inCloud,
                            model: self == .unknownSource ? "" : nil))
    case .imageSend:
      // Cloud help on, so the image tick is the only thing that holds Send.
      app.setSync(true)
      app.remoteFresh = true
      app.answerEligibility(adult: true, country: app.cloudCountries.first)
      app.setCloudHelp(true)
    case .finishTour, .clashCard, .topBars, .tagRows, .rowRows:
      break
    }
    return app
  }

  @ViewBuilder func root(app: AppModel) -> some View {
    switch self {
    case .imageSend:
      // A send with one picture: the sheet must show it and hold Send until the image tick.
      let request = AppModel.SendRequest(feature: "f_test", title: "Read a label", modelName: "test-model-with-a-long-name",
                                         text: S.t("up.exact_picture"), files: [Self.testPicture])
      SendSheet(request: request, pending: .constant(request), onSend: {}, onNotNow: {})
    case .clashCard:
      // The card sits in a scroll, as on More: at accessibility text sizes it is taller than a 568 point screen.
      ScrollView {
        ClashCard(mine: 120, mineSaved: "2026-11-20T09:00:00.000Z", theirs: 4_321,
                  theirSaved: "2026-11-18T14:05:00.000Z", busy: false, use: {}, keep: {})
          .padding(.horizontal, T.edge)
      }
        .frame(width: 320, height: 568)
        .background(T.p.background)
        .clipped()
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("test.clash.viewport")
    case .topBars:
      // The header with a long app name at 360 pt (a small Android width), iPhone SE and iPhone 17 Pro widths, a title
      // too long for any row at 360 pt, and each chip alone at its ideal width.
      VStack(alignment: .leading, spacing: T.gap) {
        ForEach([360, 375, 402], id: \.self) { width in
          TopBar(title: "Exhibit Relay", showStatus: {}, openLedger: {})
            .frame(width: CGFloat(width))
            .clipped()
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("test.bar.\(width)")
        }
        TopBar(title: "Exhibit Relay for the Night Shift Team", showStatus: {}, openLedger: {})
          .frame(width: 360)
          .clipped()
          .accessibilityElement(children: .contain)
          .accessibilityIdentifier("test.bar.longTitle")
        HStack(spacing: T.gap) {
          StatusChips.signal(app).accessibilityIdentifier("test.ideal.signal")
          StatusChips.sync(app).accessibilityIdentifier("test.ideal.sync")
        }
      }
      .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
      .background(T.p.background)
    case .finishTour:
      RootView().safeAreaInset(edge: .bottom) {
        if !app.prefs.tourDone {
          Button("Finish tour as workspace arrives") {
            // Deliver both model events in one turn, before SwiftUI removes the tour.
            guard app.startWorkspace(name: "Studio", fields: WorkspaceSample.fields) else { return }
            app.finishTour()
          }
          .accessibilityIdentifier("test.finish-tour")
        }
      }
    case .tabLayout:
      RootView()
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("test.tabs.viewport")
    case .rowRows:
      ListCard {
        RegisterRowContent(object: Self.sampleRow(number: "2026.14.3", name: "Brass ship compass", status: .approved))
        RegisterRowContent(object: Self.sampleRow(number: "2025.3.1", name: "Tin lantern", status: .reviewed))
      }
      .padding(T.edge)
      .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
      .background(T.p.background)
    case .tagRows:
      // The content edge is the left of an empty marker; the tags sit at it, as on a screen.
      VStack(alignment: .leading, spacing: T.gap) {
        Color.clear.frame(width: 1, height: 1).accessibilityElement().accessibilityIdentifier("tag.edge")
        TagView(number: "2026.14.3", name: "Brass ship compass")
        TagView(number: "2026-014-03", name: "Compass in a wooden box", duplicate: true)
      }
      .padding(T.edge)
      .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
      .background(T.p.background)
    default:
      RootView()
    }
  }
}

/// A long form in the Home scroll view that can keep the keyboard up while its last button is used.
struct TabLayoutForm: View {
  @State private var name = ""
  @State private var on = false
  @FocusState private var editing: Bool

  var body: some View {
    VStack(alignment: .leading, spacing: T.gap) {
      TextField(S.t("setup.name"), text: $name)
        .textFieldStyle(.roundedBorder)
        .font(T.body)
        .focused($editing)
        .submitLabel(.done)
        .onSubmit { editing = false }
        .accessibilityIdentifier("test.tabs.name")
      ForEach(0..<6) { _ in
        Text(S.t("privacy.local")).font(T.body).foregroundStyle(T.p.secondText)
      }
      Button(S.t("common.next")) { on.toggle() }
        .buttonStyle(.sandbag)
        .accessibilityValue(S.t(on ? "common.on" : "common.off"))
        .accessibilityIdentifier("test.tabs.last")
    }
  }
}

private final class TestGoogleLinker: GoogleLinker {
  let result: LinkOut
  private(set) var isGoogle = false

  init(result: LinkOut) { self.result = result }

  func link() async -> LinkOut { result }

  func peekWorkspace(_ handle: LinkHandle, workspacePath: String) async -> OtherWorkspace? {
    OtherWorkspace(count: 1, savedAt: "2026-11-18T14:05:00.000Z")
  }

  func useAccount(_ handle: LinkHandle) async -> Bool {
    isGoogle = true
    return true
  }

  func readWorkspace(workspacePath: String) async -> JSONValue? {
    let stamp = "2026-11-18T14:05:00.000Z"
    return WorkspaceSample.record([
      "id": .string(AppModel.workspaceId), "name": .string("Account studio"),
      "created_at": .string(stamp), "updated_at": .string(stamp),
      "schema_version": .number(1), "revision": .number(1),
    ])
  }

  func signOut() async { isGoogle = false }
}

extension ShellTestScenario {
  /// A 120 x 80 PNG for the image send test.
  static var testPicture: FilePart {
    let image = UIGraphicsImageRenderer(size: CGSize(width: 120, height: 80), format: {
      let format = UIGraphicsImageRendererFormat()
      format.scale = 1
      return format
    }()).image { context in
      UIColor.systemTeal.setFill()
      context.fill(CGRect(x: 0, y: 0, width: 120, height: 80))
    }
    return FilePart(mimeType: "image/png", data: image.pngData() ?? Data())
  }
}
#endif
