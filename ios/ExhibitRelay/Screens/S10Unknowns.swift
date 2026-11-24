import ExhibitRelayLogic
import SwiftUI

struct UnknownsScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav

  var body: some View {
    RegisterFrame(title: "unknowns.title") {
      let records = app.registerRecords
      let missingProof = checkObjectProof(cards: records.cards, places: records.places)
      let unknown = records.objects.map { ($0, missingProof($0.proofLinks)) }.filter { !$0.1.isEmpty }
      if unknown.isEmpty {
        Text(S.t("unknowns.empty")).font(T.body).foregroundStyle(T.p.secondText)
      } else {
        SectionTitle(S.t("unknowns.list"))
        ForEach(unknown, id: \.0.id) { object, issues in
          CardBox {
            VStack(alignment: .leading, spacing: T.space.snug) {
              NumberTag(number: object.number)
              Text(object.name).font(T.bodyBold).foregroundStyle(T.p.text)
              ForEach(issues, id: \.self) { issue in
                Text(S.t("unknown.kind.\(issue.rawValue)")).font(T.body).foregroundStyle(T.p.secondText)
              }
              RegisterButton("unknowns.open_record") { nav.show(.object(object.id)) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
          }
        }
      }
    }
  }
}
