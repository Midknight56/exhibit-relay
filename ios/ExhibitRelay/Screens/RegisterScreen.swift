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
    ScreenFrame(title: S.t(title), close: deeper ? nav.back : nav.close, closeLabel: S.t(deeper ? "common.back" : "common.close"),
                titleId: title, closeId: deeper ? "register.back" : "register.close") {
      content()
    }
  }
}

struct RegisterButton: View {
  let key: String
  var id: String?
  var action: () -> Void

  init(_ key: String, id: String? = nil, action: @escaping () -> Void) {
    self.key = key
    self.id = id
    self.action = action
  }

  var body: some View {
    Button(S.t(key), action: action)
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

struct RegisterObjectLink: View {
  @Environment(Nav.self) private var nav
  let object: ObjectRecord

  var body: some View {
    Button { nav.show(.object(object.id)) } label: {
      CardBox {
        ViewThatFits(in: .horizontal) {
          HStack(spacing: T.gap) { words }
          VStack(alignment: .leading, spacing: T.space.tight) { words }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
      }
    }
    .buttonStyle(.plain)
    .accessibilityIdentifier("object.\(object.id)")
  }

  @ViewBuilder private var words: some View {
    TagView(number: object.number, name: object.name)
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
