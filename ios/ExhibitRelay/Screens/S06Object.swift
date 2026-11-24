import ExhibitRelayLogic
import SwiftUI

struct ObjectScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav
  let objectId: String
  @State private var number = ""
  @State private var name = ""
  @State private var description = ""
  @State private var issue: String?
  @State private var reading = false
  @State private var send: AppModel.SendRequest?

  var body: some View {
    RegisterFrame(title: "object.title") {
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
        description = object.description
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
      NumberTag(number: object.number)
      FieldBox(label: S.t("object.status")) {
        ChipView(text: S.t("object.\(object.status.rawValue)"), kind: object.status == .approved ? .device : .plain)
      }
      RegisterEditor(key: "field.number", value: $number)
      RegisterEditor(key: "field.object_name", value: $name)
      RegisterEditor(key: "field.description", value: $description)
      if object.descriptionState == .draft {
        ChipView(text: S.t("object.draft"), kind: .waiting)
      }
      if object.status != .draft {
        RegisterButton("object.draft_description") {
          if let request = app.descriptionSend(objectId) { send = request }
          else { Task { await draft() } }
        }
        .disabled(reading)
      }
      if reading { ProgressView(S.t("common.reading")) }
      SectionTitle(S.t("object.links"))
      if object.cardIds.isEmpty { Text(S.t("object.no_links")).font(T.body) }
      ForEach(cards.filter { object.cardIds.contains($0.id) }, id: \.id) { card in
        Button { nav.show(.review(card.id)) } label: {
          Text(card.fields.objectName.value.isEmpty ? S.t("source.open_card") : card.fields.objectName.value)
        }
        .buttonStyle(.sandbagSecond)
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
      RegisterButton("object.view_source") { nav.show(.source(objectId)) }
      SectionTitle(S.t("object.location"))
      Text(places.first { $0.id == object.placeId }?.label ?? S.t("object.no_location")).font(T.body)
      RegisterButton("locations.move") { nav.show(.locations(objectId)) }
      if let issue { ErrorLine(text: S.t(issue)) }
      MainButton(title: S.t("object.approve"), id: "object.approve", held: reading) {
        let fields = ApprovedFields(number: number, objectName: name, dateReceived: "", description: description, locationNote: "")
        issue = app.approveObject(objectId, fields: fields) ? nil : "err.save"
      }
    }
  }

  private func draft(approved: AppModel.SendRequest? = nil) async {
    reading = true
    defer { reading = false }
    if await app.draftDescription(objectId, approved: approved), let object = app.object(objectId) {
      description = object.description
      issue = nil
    } else {
      issue = "reason.invalid_answer"
    }
  }
}
