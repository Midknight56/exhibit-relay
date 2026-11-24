import ExhibitRelayLogic
import SwiftUI

struct LocationsScreen: View {
  @Environment(AppModel.self) private var app
  let objectId: String?
  @State private var adding = false
  @State private var label = ""
  @State private var parent: String?
  @State private var destination: String?
  @State private var issue: String?

  var body: some View {
    RegisterFrame(title: "locations.title") {
      let places = app.registerRecords.places
      if let objectId, let object = app.object(objectId) {
        TagView(number: object.number)
        RegisterPlacePicker(key: "locations.move_to", places: places, place: $destination)
        RegisterButton("locations.move") { issue = app.moveObject(objectId, to: destination) }
      }
      if places.isEmpty {
        Text(S.t("locations.empty")).font(T.body).foregroundStyle(T.p.secondText)
      } else {
        SectionTitle(S.t("locations.tree"))
        let ids = Set(places.map(\.id))
        ForEach(places.filter { $0.parentId.map { !ids.contains($0) } ?? true }, id: \.id) { place in
          PlaceBranch(place: place, all: places, path: [place.id])
        }
      }
      if let issue { ErrorLine(text: S.t(issue)) }
      if adding {
        RegisterEditor(key: "locations.place_name", value: $label)
        RegisterPlacePicker(key: "locations.parent_place", places: places, place: $parent)
        RegisterButton("common.save") {
          if app.addPlace(label: label, parent: parent) != nil {
            adding = false
            label = ""
            parent = nil
            issue = nil
          } else {
            issue = label.isEmpty ? "reason.invalid_label" : "err.save"
          }
        }
      } else {
        RegisterButton("locations.add_place") { adding = true }
      }
    }
    .onAppear {
      if let objectId { destination = app.object(objectId)?.placeId }
    }
  }
}

private struct PlaceBranch: View {
  let place: PlaceRecord
  let all: [PlaceRecord]
  let path: Set<String>

  var body: some View {
    let children = all.filter { $0.parentId == place.id && !path.contains($0.id) }
    if children.isEmpty {
      Label { Text(place.label) } icon: { SymbolIcon(T.icon.archive) }
        .font(T.body).foregroundStyle(T.p.text)
    } else {
      DisclosureGroup {
        ForEach(children, id: \.id) { child in
          PlaceBranch(place: child, all: all, path: path.union([child.id]))
        }
      } label: {
        Text(place.label).font(T.bodyBold).foregroundStyle(T.p.text)
      }
    }
  }
}
