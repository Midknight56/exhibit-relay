import ExhibitRelayLogic
import SwiftUI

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
  @ViewBuilder var content: () -> Content

  var body: some View {
    // The lead button is Back inside the register and Close on its first screen, as the board's header row.
    let deeper = nav.registerPath.count > 1
    let lead: () -> Void = deeper ? { nav.back() } : { nav.close() }
    let extra: (() -> Void)? = deeper ? { nav.close() } : nil
    ScreenFrame(title: S.t(title), close: lead, closeLabel: S.t(deeper ? "common.back" : "common.close"), titleId: title,
                closeId: deeper ? "register.back" : "register.close", alsoClose: extra, alsoCloseId: "register.close") {
      content()
    }
  }
}

struct RegisterButton: View {
  let key: String
  var id: String?
  var icon: String?
  var action: () -> Void

  init(_ key: String, id: String? = nil, icon: String? = nil, action: @escaping () -> Void) {
    self.key = key
    self.id = id
    self.icon = icon
    self.action = action
  }

  var body: some View {
    Button(action: action) {
      if let icon { Label { Text(S.t(key)) } icon: { SymbolIcon(icon) } } else { Text(S.t(key)) }
    }
      .buttonStyle(.sandbagSecond)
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

/// A register row: the number on its tag, the status as a chip with a word and an icon, the object name, and the
/// description. Rows sit in one ruled list.
struct RegisterObjectLink: View {
  @Environment(Nav.self) private var nav
  let object: ObjectRecord

  var body: some View {
    Button { nav.show(.object(object.id)) } label: {
      VStack(alignment: .leading, spacing: T.space.snug) {
        ViewThatFits(in: .horizontal) {
          HStack(spacing: T.gap) { TagView(number: object.number, name: object.name); Spacer(minLength: 0); status(stacked: false) }
          VStack(alignment: .leading, spacing: T.space.snug) { TagView(number: object.number, name: object.name); status(stacked: false) }
          VStack(alignment: .leading, spacing: T.space.snug) { TagView(number: object.number, name: object.name); status(stacked: true) }
        }
        if !object.description.isEmpty {
          Text(S.t("field.description")).font(T.smallBold).foregroundStyle(T.p.secondText)
          Text(object.description).font(T.body).foregroundStyle(T.p.text).multilineTextAlignment(.leading)
            .padding(.leading, TagMetrics.numberInset)
        }
      }
      .padding(.horizontal, T.edge)
      .padding(.vertical, T.gap)
      .frame(maxWidth: .infinity, alignment: .leading)
      .contentShape(Rectangle())
    }
    .buttonStyle(.plain)
    .accessibilityElement(children: .ignore)
    .accessibilityAddTraits(.isButton)
    .accessibilityLabel(label)
    .accessibilityIdentifier("object.\(object.id)")
  }

  private var statusWord: String { S.t("object.\(object.status.rawValue)") }

  /// The number, the status, the name and the description, in the order the board lists them.
  private var label: String {
    var parts = [S.t("object.number_tag", ["number": object.number]), S.t("object.status"), statusWord, object.name]
    if !object.description.isEmpty { parts += [S.t("field.description"), object.description] }
    return parts.joined(separator: " · ")
  }

  /// "Status" and the status as a chip: green and a check circle when approved, sky and an eye when reviewed. At the
  /// largest text the word goes over the chip.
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
