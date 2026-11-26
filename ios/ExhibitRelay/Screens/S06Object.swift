import ExhibitRelayLogic
import SwiftUI

struct ObjectScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  let objectId: String
  @State private var number = ""
  @State private var name = ""
  @State private var description = ""
  @State private var draftDisplay: String?
  @State private var issue: String?
  @State private var reading = false
  @State private var credentialWait: String?
  @State private var send: AppModel.SendRequest?

  var body: some View {
    RegisterFrame(title: "object.title", tabBar: true) {
      if let object = app.object(objectId) {
        record(object)
      } else {
        Text(S.t("object.empty")).font(T.body)
      }
    }
    .onAppear {
      if let object = app.object(objectId) {
        number = object.number
        name = object.name
        loadDescription(object)
      }
    }
    .sheet(item: $send) { request in
      SendSheet(request: request, onSend: {
        send = nil
        Task { await draft(approved: request) }
      }, onNotNow: { send = nil; Task { await draft() } })
    }
  }

  private func record(_ object: ObjectRecord) -> some View {
    let places = app.registerRecords.places
    let cards = app.registerRecords.cards
    return VStack(alignment: .leading, spacing: T.gap) {
      // The record's head: its tag and name, its status as a chip, and its place.
      CardBox {
        VStack(alignment: .leading, spacing: T.gap) {
          TagView(number: object.number, name: object.name)
          Rectangle().fill(T.p.hair).frame(height: T.stroke.hairline).accessibilityHidden(true)
          ViewThatFits(in: .horizontal) {
            HStack(spacing: T.gap) { Text(S.t("object.status")).font(T.smallBold).foregroundStyle(T.p.secondText); Spacer(minLength: 0); statusChip(object) }
            VStack(alignment: .leading, spacing: T.space.tight) { Text(S.t("object.status")).font(T.smallBold).foregroundStyle(T.p.secondText); statusChip(object) }
          }
          Rectangle().fill(T.p.hair).frame(height: T.stroke.hairline).accessibilityHidden(true)
          HStack(alignment: .firstTextBaseline, spacing: T.gap) {
            Text(S.t("object.location")).font(T.smallBold).foregroundStyle(T.p.secondText)
            Spacer(minLength: 0)
            Text(places.first { $0.id == object.placeId }?.label ?? S.t("object.no_location")).font(T.body)
              .multilineTextAlignment(.trailing)
          }
        }
      }
      ButtonPair {
        RegisterButton("object.view_source") { nav.show(.source(objectId)) }
      } second: {
        RegisterButton("locations.move", icon: T.icon.place) { nav.show(.locations(objectId)) }
      }
      RegisterEditor(key: "field.number", value: $number)
      RegisterEditor(key: "field.object_name", value: $name)
      RegisterEditor(key: "field.description", value: descriptionEditor)
      if object.descriptionState == .draft {
        ChipView(text: S.t("object.draft"), kind: .waiting, icon: T.icon.edit)
      }
      if object.status != .draft {
        RegisterButton("object.draft_description", icon: T.icon.editNote) {
          if let request = app.descriptionSend(objectId) { send = request }
          else { Task { await draft() } }
        }
        .disabled(reading)
      }
      if reading { ProgressView(credentialWait ?? S.t("common.reading")) }
      SectionTitle(S.t("object.links"))
      if object.cardIds.isEmpty { Text(S.t("object.no_links")).font(T.body) }
      let linked = cards.filter { object.cardIds.contains($0.id) }
      if !linked.isEmpty {
        ListCard {
          ForEach(linked, id: \.id) { card in
            ListRow(name: card.fields.objectName.value.isEmpty ? S.t("source.open_card") : card.fields.objectName.value,
                    icon: T.icon.linkedCard) { nav.show(.review(card.id)) }
          }
        }
      }
      let choices = cards.filter { $0.state == .approved && !object.cardIds.contains($0.id) }
      if !choices.isEmpty {
        Menu(S.t("object.link_card")) {
          ForEach(choices, id: \.id) { card in
            Button(card.fields.number.value + " " + card.fields.objectName.value) {
              if !app.linkCard(card.id, to: objectId) { issue = "err.save" }
            }
          }
        }
        .buttonStyle(.sandbagSecond)
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      MainButton(title: S.t("object.approve"), icon: T.icon.check, id: "object.approve", held: reading) {
        let fields = ApprovedFields(number: number, objectName: name, dateReceived: "", description: description, locationNote: "")
        issue = app.approveObject(objectId, fields: fields) ? nil : "err.save"
      }
    }
  }

  @ViewBuilder private func statusChip(_ object: ObjectRecord) -> some View {
    switch object.status {
    case .approved: ChipView(text: S.t("object.approved"), kind: .device, icon: T.icon.checked)
    case .reviewed: ChipView(text: S.t("object.reviewed"), kind: .cloud, icon: T.icon.visibility)
    case .draft: ChipView(text: S.t("object.draft"), kind: .waiting, icon: T.icon.edit)
    }
  }

  private var descriptionEditor: Binding<String> {
    Binding(get: { draftDisplay ?? description }, set: { value in
      // Keep the original draft until the user edits the displayed text.
      guard value != (draftDisplay ?? description) else { return }
      draftDisplay = nil
      description = value
    })
  }

  private func loadDescription(_ object: ObjectRecord) {
    description = object.description
    draftDisplay = object.descriptionState == .draft ? object.displayedDescription : nil
  }

  private func draft(approved: AppModel.SendRequest? = nil) async {
    reading = true
    defer { reading = false }
    let saved = await app.withCredentialWait(onStatus: { credentialWait = $0 }) {
      await app.draftDescription(objectId, approved: approved)
    }
    if saved, let object = app.object(objectId) {
      loadDescription(object)
      issue = nil
    } else {
      issue = "reason.invalid_answer"
    }
  }
}
