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
  @State private var credentialWait: String?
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
    #if DEBUG
    .task {
      // A test launch can run Find fields on the open card, so the proposed state is on screen. An approved card has
      // nothing to find.
      if ProcessInfo.processInfo.arguments.contains("-findFields"), let cardId, app.card(cardId)?.state != .approved {
        await propose(cardId)
      }
    }
    #endif
    .sheet(item: $send) { request in
      SendSheet(request: request, pending: $send, onSend: {
        if let id = request.fieldRead?.cardId { Task { await propose(id, approved: request) } }
      }, onNotNow: {}, onStale: { issue = "reason.fields_refused" })
    }
  }

  private func review(_ card: CardRecord) -> some View {
    let layout = width == .regular && !textSize.isAccessibilitySize
      ? AnyLayout(HStackLayout(alignment: .top, spacing: T.gap))
      : AnyLayout(VStackLayout(alignment: .leading, spacing: T.gap))
    return VStack(alignment: .leading, spacing: T.gap) {
      if card.state == .approved {
        ChipView(text: S.t("card_review.approved"), kind: .device)
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      // The board's order: the picture, the card text, then the Fields heading with Find fields under it.
      layout {
        VStack(alignment: .leading, spacing: T.gap) {
          picture(card)
          transcript(card)
        }
        VStack(alignment: .leading, spacing: T.gap) {
          HStack(spacing: T.gap) {
            // "Fields" is a heading in the serif, as the board draws it, not a small label.
            Text(S.t("card_review.fields")).font(T.name(20)).foregroundStyle(T.p.text)
              .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
            if let side = proposal?.side, side != .typed { SourceChip(side: side == .device ? .device : .cloud) }
          }
          if card.state != .approved {
            RegisterButton("up.feature_f2_fields", icon: T.icon.search) { Task { await propose(card.id) } }
              .disabled(working || send != nil)
            if working { ProgressView(credentialWait ?? S.t("capture.reading")) }
            if proposal != nil {
              Text(S.t("card_review.proposal")).font(T.bodyBold).accessibilityIdentifier("card_review.proposal")
            }
          }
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
          .accessibilityIdentifier("card_review.picture_box")
      } else {
        // No picture: a dashed box with its icon and the words.
        HStack(alignment: .top, spacing: T.space.cozy) {
          SymbolIcon(T.icon.image)
          Text(S.t("card_review.no_picture")).font(T.small).fixedSize(horizontal: false, vertical: true)
        }
          .foregroundStyle(T.p.secondText)
          .padding(T.gap)
          .frame(maxWidth: .infinity, alignment: .leading)
          .background(RoundedRectangle(cornerRadius: T.radius.field).fill(T.p.surface))
          .overlay(RoundedRectangle(cornerRadius: T.radius.field).strokeBorder(T.p.line, style: StrokeStyle(lineWidth: T.stroke.hairline, dash: T.stroke.dash)))
          .accessibilityElement(children: .combine)
          .accessibilityIdentifier("card_review.picture_box")
      }
    }
  }

  private func transcript(_ card: CardRecord) -> some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      SectionTitle(S.t("card_review.transcript"))
      IndexCard(lines: indexLines(card))
      if card.state != .approved, !card.transcript.isEmpty {
        RegisterButton("card_review.mark_donor_line", icon: T.icon.lock) { markDonor.toggle() }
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

  /// The card's lines, with the words each field came from marked, then the donor lines (kept on this phone).
  private func indexLines(_ card: CardRecord) -> [IndexLine] {
    var out: [IndexLine] = []
    for line in card.transcript.split(separator: "\n", omittingEmptySubsequences: false).map(String.init) {
      var text = AttributedString(line)
      for field in RegisterField.allCases {
        let words = fieldValue(field, card: card).quote
        if !words.isEmpty, let range = text.range(of: words) { text[range].backgroundColor = T.p.tagInk.opacity(0.14) }
      }
      out.append(IndexLine(id: out.count, words: text))
    }
    for line in (card.donorText ?? "").split(whereSeparator: \.isNewline) {
      out.append(IndexLine(id: out.count, words: AttributedString(String(line)), donor: true))
    }
    return out
  }

  private func fieldValue(_ key: RegisterField, card: CardRecord) -> CardField {
    let saved = card.fields[keyPath: key.path]
    if edited.contains(key) || !saved.value.isEmpty { return saved }
    return proposal?.fields[keyPath: key.path] ?? saved
  }

  private func fieldRow(_ key: RegisterField, card: CardRecord) -> some View {
    let field = fieldValue(key, card: card)
    let label = "field.\(key.rawValue)"
    // A value the model proposed and nobody has saved yet is Proposed; one a person typed in this review is Edited.
    let proposed = card.state != .approved && proposal != nil && card.fields[keyPath: key.path].value.isEmpty
      && !edited.contains(key) && !field.value.isEmpty
    return CardBox {
      VStack(alignment: .leading, spacing: T.space.snug) {
        HStack(spacing: T.gap) {
          SectionTitle(S.t(label))
          if proposed { ChipView(text: S.t("card_review.proposal"), kind: .waiting, icon: T.icon.pending) }
          else if edited.contains(key) { ChipView(text: S.t("card_review.edited"), kind: .plain, icon: T.icon.edit) }
        }
        if edit == key {
          RegisterEditor(key: label, value: $value)
            // A typed value keeps the card words it came from: each box follows the other while it is empty or the
            // same text (Android ScreensReview, web S05Review), so a hand typed card can be approved.
            .onChange(of: value) { old, new in if quote.isEmpty || quote == old { quote = new } }
          RegisterEditor(key: "card_review.source_words", value: $quote)
            .onChange(of: quote) { old, new in if value.isEmpty || value == old { value = new } }
          Button {
            if app.reviewField(key, value: value, quote: quote, on: card.id) {
              edited.insert(key)
              refused.remove(key)
              edit = nil
            } else {
              refused.insert(key)
            }
          } label: { Label { Text(S.t("card_review.approve")) } icon: { SymbolIcon(T.icon.check) } }
          .buttonStyle(.sandbag)
          .accessibilityIdentifier("card_review.approve")
        } else {
          if !field.value.isEmpty {
            switch key {
            case .number: TagView(number: field.value)
            case .objectName: Text(field.value).font(T.objectName).foregroundStyle(T.p.text)
            default: Text(field.value).font(T.bodyBold).foregroundStyle(T.p.text)
            }
          }
          if !field.quote.isEmpty {
            Text(S.t("card_review.source_words")).font(T.smallBold).foregroundStyle(T.p.secondText)
            Text(field.quote).font(T.typed).foregroundStyle(T.p.secondText)
          }
          if card.state != .approved {
            let editButton = RegisterButton("card_review.edit", id: "card_review.edit.\(key.rawValue)", icon: T.icon.edit) {
              value = field.value
              quote = field.quote
              edit = key
            }
            if proposed {
              // Approve does what Edit then Approve does with the words unchanged: it saves the field as proposed.
              ButtonPair {
                editButton
              } second: {
                Button {
                  if app.reviewField(key, value: field.value, quote: field.quote, on: card.id) {
                    edited.insert(key)
                    refused.remove(key)
                  } else {
                    refused.insert(key)
                  }
                } label: { Label { Text(S.t("card_review.approve")) } icon: { SymbolIcon(T.icon.check) } }
                .buttonStyle(.sandbag)
                .accessibilityIdentifier("card_review.approve.\(key.rawValue)")
              }
            } else {
              editButton
            }
          }
        }
        let currentValue = edit == key ? value : field.value
        if card.state != .approved, proposal != nil,
           currentValue.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
          Text(S.t(key == .dateReceived ? "card_review.no_date" : "card_review.no_value"))
            .font(T.small).foregroundStyle(T.p.secondText)
        } else if refused.contains(key) {
          ErrorLine(text: S.t("reason.value_refused"))
        }
      }
      .frame(maxWidth: .infinity, alignment: .leading)
    }
  }

  private func propose(_ id: String, approved: AppModel.SendRequest? = nil) async {
    guard !working, send == nil else { return }
    working = true
    defer { working = false }
    issue = nil
    let result = await app.withCredentialWait(onStatus: { credentialWait = $0 }) {
      await app.proposeCardFields(id, approved: approved)
    }
    if let result {
      proposal = result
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
