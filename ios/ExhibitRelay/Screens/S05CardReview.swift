import ExhibitRelayLogic
import SwiftUI
import UIKit

struct CardReviewScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  @Environment(\.dynamicTypeSize) private var textSize
  @Environment(\.horizontalSizeClass) private var width
  let cardId: String?
  @State private var proposal: FieldProposal?
  @State private var edit: RegisterField?
  @State private var value = ""
  @State private var quote = ""
  @State private var edited: Set<RegisterField> = []
  @State private var refused: Set<RegisterField> = []
  @State private var working = false
  @State private var markDonor = false
  @State private var issue: String?
  @State private var send: AppModel.SendRequest?

  var body: some View {
    RegisterFrame(title: "card_review.title") {
      if let cardId, let card = app.card(cardId) {
        review(card)
      } else {
        let waiting = app.registerRecords.cards.filter { $0.state != .approved }
        if waiting.isEmpty { Text(S.t("card_review.empty")).font(T.body) }
        ForEach(waiting, id: \.id) { card in
          Button { nav.show(.review(card.id)) } label: {
            Text(card.transcript).font(T.body).foregroundStyle(T.p.text).lineLimit(3)
          }
          .buttonStyle(.sandbagSecond)
        }
      }
    }
    .sheet(item: $send) { request in
      SendSheet(request: request, onSend: {
        send = nil
        if let cardId { Task { await propose(cardId, approved: request) } }
      }, onNotNow: { send = nil })
    }
  }

  private func review(_ card: CardRecord) -> some View {
    let layout = width == .regular && !textSize.isAccessibilitySize
      ? AnyLayout(HStackLayout(alignment: .top, spacing: T.gap))
      : AnyLayout(VStackLayout(alignment: .leading, spacing: T.gap))
    return VStack(alignment: .leading, spacing: T.gap) {
      if card.state == .approved {
        ChipView(text: S.t("card_review.approved"), kind: .device)
      } else {
        RegisterButton("up.feature_f2_fields") { Task { await propose(card.id) } }
          .disabled(working)
        if working { ProgressView(S.t("capture.reading")) }
        if proposal != nil {
          Text(S.t("card_review.proposal")).font(T.bodyBold).accessibilityIdentifier("card_review.proposal")
        }
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      layout {
        picture(card)
        VStack(alignment: .leading, spacing: T.gap) {
          transcript(card)
          SectionTitle(S.t("card_review.fields"))
          ForEach(RegisterField.allCases, id: \.self) { field in
            fieldRow(field, card: card)
          }
        }
      }
      if card.state != .approved {
        MainButton(title: S.t("card_review.approve_card"), id: "card_review.approve_card", held: working) {
          approve(card)
        }
      }
    }
  }

  private func picture(_ card: CardRecord) -> some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      SectionTitle(S.t("card_review.picture"))
      if let data = app.cardPhoto(card), let photo = UIImage(data: data) {
        Image(uiImage: photo).resizable().scaledToFit()
          .frame(maxHeight: T.size.photoPreview)
          .accessibilityLabel(S.t("card_review.picture"))
      } else {
        Text(S.t("card_review.no_picture")).font(T.small).foregroundStyle(T.p.secondText)
      }
    }
  }

  private func transcript(_ card: CardRecord) -> some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      SectionTitle(S.t("card_review.transcript"))
      Text(highlighted(card)).font(T.body).textSelection(.enabled)
      if card.state != .approved, !card.transcript.isEmpty {
        RegisterButton("card_review.mark_donor_line") { markDonor.toggle() }
        if markDonor {
          let lines = card.transcript.split(whereSeparator: \.isNewline)
          ForEach(Array(lines.indices), id: \.self) { index in
            let line = String(lines[index])
            Button {
              if app.markDonorLine(line, on: card.id) {
                proposal = nil
                refused = []
                markDonor = false
                issue = nil
              }
            } label: { Text(line).font(T.body) }
            .buttonStyle(.sandbagSecond)
          }
        }
      }
    }
  }

  private func highlighted(_ card: CardRecord) -> AttributedString {
    var text = AttributedString(card.transcript)
    for field in RegisterField.allCases {
      let words = fieldValue(field, card: card).quote
      if !words.isEmpty, let range = text.range(of: words) {
        text[range].backgroundColor = T.p.waiting
        text[range].foregroundColor = T.p.waitingText
      }
    }
    return text
  }

  private func fieldValue(_ key: RegisterField, card: CardRecord) -> CardField {
    let saved = card.fields[keyPath: key.path]
    if edited.contains(key) || !saved.value.isEmpty { return saved }
    return proposal?.fields[keyPath: key.path] ?? saved
  }

  private func fieldRow(_ key: RegisterField, card: CardRecord) -> some View {
    let field = fieldValue(key, card: card)
    let label = "field.\(key.rawValue)"
    return CardBox {
      VStack(alignment: .leading, spacing: T.space.snug) {
        SectionTitle(S.t(label))
        if edit == key {
          RegisterEditor(key: label, value: $value)
            // A typed value keeps the card words it came from: each box follows the other while it is empty or the
            // same text (Android ScreensReview, web S05Review), so a hand typed card can be approved.
            .onChange(of: value) { old, new in if quote.isEmpty || quote == old { quote = new } }
          RegisterEditor(key: "card_review.source_words", value: $quote)
            .onChange(of: quote) { old, new in if value.isEmpty || value == old { value = new } }
          RegisterButton("card_review.approve") {
            if app.reviewField(key, value: value, quote: quote, on: card.id) {
              edited.insert(key)
              refused.remove(key)
              edit = nil
            } else {
              refused.insert(key)
            }
          }
        } else {
          if !field.value.isEmpty { Text(field.value).font(T.bodyBold).foregroundStyle(T.p.text) }
          if !field.quote.isEmpty {
            Text(S.t("card_review.source_words")).font(T.smallBold).foregroundStyle(T.p.secondText)
            Text(field.quote).font(T.body).foregroundStyle(T.p.secondText)
          }
          if edited.contains(key) { Text(S.t("card_review.edited")).font(T.small) }
          if card.state != .approved {
            RegisterButton("card_review.edit", id: "card_review.edit.\(key.rawValue)") {
              value = field.value
              quote = field.quote
              edit = key
            }
          }
        }
        if refused.contains(key) { ErrorLine(text: S.t("reason.value_refused")) }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }

  private func propose(_ id: String, approved: AppModel.SendRequest? = nil) async {
    working = true
    defer { working = false }
    issue = nil
    if let result = await app.proposeCardFields(id, approved: approved) {
      proposal = result
      refused = result.refused
      if result.donorPresent && app.card(id)?.donorPresent != true {
        markDonor = true
      }
    } else if approved == nil, let request = app.fieldSend(id) {
      send = request
    } else {
      issue = "reason.fields_refused"
    }
  }

  private func approve(_ card: CardRecord) {
    if proposal?.donorPresent == true && !card.donorPresent {
      markDonor = true
      issue = "card_review.mark_donor_line"
      return
    }
    let required: [(RegisterField, String)] = [(.number, "reason.missing_number"), (.objectName, "reason.name_missing")]
    for (field, reason) in required where fieldValue(field, card: card).value.isEmpty {
      issue = reason
      return
    }
    if let proposal {
      var fields = proposal.fields
      for key in RegisterField.allCases where edited.contains(key) || !card.fields[keyPath: key.path].value.isEmpty {
        fields[keyPath: key.path] = RegisterField.blank
      }
      let kept = FieldProposal(fields: fields, refused: proposal.refused, donorPresent: proposal.donorPresent,
                               side: proposal.side, model: proposal.model, transcript: proposal.transcript)
      guard app.applyFieldProposal(kept, to: card.id) else { issue = "err.save"; return }
    }
    if let id = app.approveCard(card.id) {
      nav.show(.object(id))
    } else {
      issue = "err.save"
    }
  }
}
