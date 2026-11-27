import ExhibitRelayLogic
import SwiftUI

struct SourceScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  let objectId: String

  var body: some View {
    RegisterFrame(title: "source.title") {
      if let object = app.object(objectId) {
        TagView(number: object.number)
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
    let sources = cards.filter {
      let words = $0.fields[keyPath: field.path]
      return !words.value.isEmpty && (objectValue == nil || words.value == objectValue)
    }
    let hasValue = objectValue.map { !$0.isEmpty } ?? !sources.isEmpty
    return CardBox {
      VStack(alignment: .leading, spacing: T.gap) {
        SectionTitle(S.t("field.\(field.rawValue)"))
        if let objectValue, !objectValue.isEmpty { Text(objectValue).font(T.bodyBold) }
        if let note = Self.note(hasValue: hasValue, hasQuote: sources.contains { !$0.fields[keyPath: field.path].quote.isEmpty },
                                modelDraft: field == .description && app.descriptionWasDrafted(object)) {
          Text(note).font(T.small).foregroundStyle(T.p.secondText)
        }
        ForEach(sources, id: \.id) { card in
          let words = card.fields[keyPath: field.path]
          Text(words.quote.isEmpty ? words.value : words.quote).font(T.body).textSelection(.enabled)
          RegisterButton("source.open_card", id: "source.open_card.\(card.id).\(field.rawValue)") {
            nav.show(.review(card.id))
          }
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }

  static func note(hasValue: Bool, hasQuote: Bool, modelDraft: Bool) -> String? {
    if !hasValue { return S.t("source.no_value") }
    if modelDraft { return S.t("source.model_draft") }
    return hasQuote ? nil : S.t("chip.unknown")
  }
}
