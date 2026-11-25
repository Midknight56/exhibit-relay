import ExhibitRelayLogic
import HybridKit
import SwiftUI
import UIKit

enum RegisterRoute: Hashable {
  case capture, review(String?), object(String), source(String)
  case duplicates, locations(String?), unknowns, register, reviewObjects, importRows, history

}

struct RegisterScreen: View {
  @Environment(Nav.self) private var nav

  var body: some View {
    if let route = nav.registerPath.last {
      screen(route).id(route)
    }
  }

  @ViewBuilder private func screen(_ route: RegisterRoute) -> some View {
    switch route {
    case .capture: CaptureScreen()
    case let .review(id): CardReviewScreen(cardId: id)
    case let .object(id): ObjectScreen(objectId: id)
    case let .source(id): SourceScreen(objectId: id)
    case .duplicates: DuplicatesScreen()
    case let .locations(id): LocationsScreen(objectId: id)
    case .unknowns: UnknownsScreen()
    case .register: RegisterListScreen()
    case .reviewObjects: RegisterListScreen(reviewOnly: true)
    case .importRows: RegisterImportScreen()
    case .history: RegisterHistoryScreen()
    }
  }
}

struct RegisterFrame<Content: View>: View {
  @Environment(Nav.self) private var nav
  let title: String
  /// The tab bar under the screen, as the board shows on the Object record and the Register.
  var tabBar = false
  @State private var keyboardUp = false
  @ViewBuilder var content: () -> Content

  var body: some View {
    // The lead button is Back inside the register and Close on its first screen, as the board's header row.
    let deeper = nav.registerPath.count > 1
    let lead: () -> Void = deeper ? { nav.back() } : { nav.close() }
    let extra: (() -> Void)? = deeper ? { nav.close() } : nil
    ScreenFrame(title: S.t(title), close: lead, closeLabel: S.t("common.back"), titleId: title,
                closeId: deeper ? "register.back" : "register.close", alsoClose: extra, alsoCloseId: "register.close") {
      content()
    }
    .safeAreaInset(edge: .bottom, spacing: T.space.none) {
      // The bar steps aside while the keyboard is up, so it does not ride on top of it and take the screen.
      if tabBar && !keyboardUp {
        // A tap on a tab leaves the register for that tab.
        BottomBar(tab: Binding(get: { nav.tab }, set: { nav.tab = $0; nav.close() }))
      }
    }
    .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillShowNotification)) { _ in keyboardUp = true }
    .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in keyboardUp = false }
  }
}

struct RegisterButton: View {
  let key: String
  var id: String?
  var icon: String?
  /// Tight padding and a small gap after the icon, for three buttons in one row.
  var compact = false
  var action: () -> Void

  init(_ key: String, id: String? = nil, icon: String? = nil, compact: Bool = false, action: @escaping () -> Void) {
    self.key = key
    self.id = id
    self.icon = icon
    self.compact = compact
    self.action = action
  }

  var body: some View {
    Button(action: action) {
      if let icon {
        HStack(spacing: compact ? T.space.tight : T.space.cozy) {
          SymbolIcon(icon, scale: compact ? T.iconSize.chip : 1)
          Text(S.t(key))
        }
      } else { Text(S.t(key)) }
    }
      .buttonStyle(SandbagButtonStyle(kind: .second, compact: compact))
      .accessibilityIdentifier(id ?? key)
  }
}

struct RegisterEditor: View {
  let key: String
  @Binding var value: String

  var body: some View {
    FieldBox(label: S.t(key)) {
      TextField(S.t(key), text: $value, axis: .vertical)
        .textInputAutocapitalization(.never)
        .accessibilityIdentifier(key)
    }
  }
}

struct RegisterObjectLink: View {
  @Environment(Nav.self) private var nav
  let object: ObjectRecord

  var body: some View {
    Button { nav.show(.object(object.id)) } label: { RegisterRowContent(object: object) }
      .buttonStyle(.plain)
      .accessibilityElement(children: .ignore)
      .accessibilityAddTraits(.isButton)
      .accessibilityLabel(RegisterRowContent.label(object))
      .accessibilityIdentifier("object.\(object.id)")
  }
}

extension ObjectRecord {
  var displayedDescription: String {
    descriptionState == .draft ? plainAnswer(description) : description
  }
}

/// A register row: the number on its tag with the status on the same line, the object name, and the description.
/// Rows sit in one ruled list.
struct RegisterRowContent: View {
  let object: ObjectRecord

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      // The tag and the status share a line; at the largest text the status drops under the tag, and its word over it.
      ViewThatFits(in: .horizontal) {
        HStack(spacing: T.gap) { TagView(number: object.number); Spacer(minLength: 0); status(stacked: false) }
        VStack(alignment: .leading, spacing: T.space.snug) { TagView(number: object.number); status(stacked: false) }
        VStack(alignment: .leading, spacing: T.space.snug) { TagView(number: object.number); status(stacked: true) }
      }
      Text(object.name).font(T.objectName).foregroundStyle(T.p.text).multilineTextAlignment(.leading)
        .padding(.leading, TagMetrics.numberInset)
      let description = object.displayedDescription
      if !description.isEmpty {
        Text(S.t("field.description")).font(T.label).foregroundStyle(T.p.text)
        Text(description).font(T.body).foregroundStyle(T.p.text).multilineTextAlignment(.leading)
          .padding(.leading, TagMetrics.numberInset)
      }
    }
    .padding(.horizontal, T.edge)
    .padding(.vertical, T.gap)
    .frame(maxWidth: .infinity, alignment: .leading)
    .contentShape(Rectangle())
  }

  private var statusWord: String { S.t("object.\(object.status.rawValue)") }

  /// The number, the status, the name and the description, in the order the board lists them.
  static func label(_ object: ObjectRecord) -> String {
    var parts = [S.t("object.number_tag", ["number": object.number]), S.t("object.status"), S.t("object.\(object.status.rawValue)"), object.name]
    let description = object.displayedDescription
    if !description.isEmpty { parts += [S.t("field.description"), description] }
    return parts.joined(separator: " · ")
  }

  /// "Status" and the status as a chip: green and a check circle when approved, sky and an eye when reviewed.
  @ViewBuilder private func status(stacked: Bool) -> some View {
    let layout = stacked ? AnyLayout(VStackLayout(alignment: .leading, spacing: T.space.tight))
                         : AnyLayout(HStackLayout(spacing: T.space.tight))
    layout {
      Text(S.t("object.status")).font(T.small).foregroundStyle(T.p.secondText)
      switch object.status {
      case .approved: ChipView(text: statusWord, kind: .device, icon: T.icon.checked)
      case .reviewed: ChipView(text: statusWord, kind: .cloud, icon: T.icon.visibility)
      case .draft: ChipView(text: statusWord, kind: .waiting, icon: T.icon.edit)
      }
    }
    .fixedSize(horizontal: !stacked, vertical: false)
    .modifier(TagProbe(id: "row.status"))
  }
}

struct RegisterPlacePicker: View {
  let key: String
  let places: [PlaceRecord]
  @Binding var place: String?

  var body: some View {
    FieldBox(label: S.t(key)) {
      Menu {
        Button(S.t("object.no_location")) { place = nil }
        ForEach(places, id: \.id) { row in Button(row.label) { place = row.id } }
      } label: {
        Label { Text(places.first { $0.id == place }?.label ?? S.t("object.no_location")) } icon: { SymbolIcon(T.icon.chevronDown, scale: T.iconSize.chip) }
          .fixedSize(horizontal: false, vertical: true)
      }
      .accessibilityIdentifier(key)
    }
  }
}
