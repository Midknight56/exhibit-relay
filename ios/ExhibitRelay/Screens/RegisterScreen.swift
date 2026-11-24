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
    ScreenFrame(title: S.t(title), titleId: title) {
      HStack {
        if nav.registerPath.count > 1 {
          RegisterButton("common.back", id: "register.back", action: nav.back)
        }
        Spacer(minLength: 0)
        RegisterButton("common.close", id: "register.close", action: nav.close)
      }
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

struct NumberTag: View {
  let number: String
  var duplicate = false

  var body: some View {
    Label {
      Text(S.t("object.number_tag", ["number": number]))
        .font(T.moneyBody)
        .fixedSize(horizontal: false, vertical: true)
    } icon: {
      Image(systemName: "tag").accessibilityHidden(true)
    }
    .foregroundStyle(duplicate ? T.p.error : T.p.text)
    .padding(.vertical, T.space.tight)
    .padding(.horizontal, T.space.snug)
    .background(T.p.raised, in: RoundedRectangle(cornerRadius: T.radius.tile))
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
    NumberTag(number: object.number)
    Text(object.name).font(T.bodyBold).foregroundStyle(T.p.text)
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
        Label(places.first { $0.id == place }?.label ?? S.t("object.no_location"), systemImage: "chevron.down")
          .fixedSize(horizontal: false, vertical: true)
      }
      .accessibilityIdentifier(key)
    }
  }
}
