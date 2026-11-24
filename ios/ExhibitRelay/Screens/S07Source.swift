import ExhibitRelayLogic
import SwiftUI

struct SourceScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  let objectId: String

  var body: some View {
    RegisterFrame(title: "source.title") {
      if let object = app.object(objectId) {
        NumberTag(number: object.number)
        let cards = object.cardIds.compactMap { app.card($0) }
        ForEach(RegisterField.allCases, id: \.self) { field in
          source(field, object: object, cards: cards)
        }
      } else {
        Text(S.t("source.empty")).font(T.body)
      }
    }
  }

  private func source(_ field: RegisterField, object: ObjectRecord, cards: [CardRecord]) -> some View {
    let objectValue: String? = switch field {
    case .number: object.number
    case .objectName: object.name
    case .description: object.description
    case .dateReceived, .locationNote: nil
    }
    let matches = cards.filter {
      let words = $0.fields[keyPath: field.path]
      return !words.quote.isEmpty && (objectValue == nil || words.value == objectValue)
    }
    return CardBox {
      VStack(alignment: .leading, spacing: T.gap) {
        SectionTitle(S.t("field.\(field.rawValue)"))
        if let objectValue, !objectValue.isEmpty { Text(objectValue).font(T.bodyBold) }
        if matches.isEmpty {
          Text(S.t("source.typed_by_hand")).font(T.small).foregroundStyle(T.p.secondText)
        }
        ForEach(matches, id: \.id) { card in
          Text(card.fields[keyPath: field.path].quote).font(T.body).textSelection(.enabled)
          RegisterButton("source.open_card", id: "source.open_card.\(card.id).\(field.rawValue)") {
            nav.show(.review(card.id))
          }
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }
}
