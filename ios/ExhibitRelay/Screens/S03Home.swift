import ExhibitRelayLogic
import SwiftUI

struct HomeScreen: View {
  @Environment(AppModel.self) private var app
  @Environment(Nav.self) private var nav

  var body: some View {
    let snapshot = app.registerSnapshot
    ScrollView {
      VStack(alignment: .leading, spacing: T.gap) {
        if let workspace = snapshot.workspace {
          Text(workspace.name).font(T.title).foregroundStyle(T.p.text).accessibilityAddTraits(.isHeader)
        }
        #if DEBUG
        if ShellTestScenario.launched == .tabLayout {
          TabLayoutForm()
        } else {
          work(snapshot)
        }
        #else
        work(snapshot)
        #endif
      }
      .frame(maxWidth: .infinity, alignment: .leading)
      .padding([.horizontal, .bottom], T.edge)
      // The tab shell provides the first part of the top inset.
      .padding(.top, T.edge - T.gap)
    }
    #if DEBUG
    .scrollDismissesKeyboard(ShellTestScenario.launched == .tabLayout ? .never : .automatic)
    .accessibilityIdentifier("test.tabs.form")
    #endif
  }

  private func work(_ snapshot: RegisterSnapshot) -> some View {
    let records = snapshot.records
    let tiles = snapshot.tiles
    return VStack(alignment: .leading, spacing: T.gap) {
      if records.cards.isEmpty && records.objects.isEmpty {
        Text(S.t("workspace.empty")).font(T.body).foregroundStyle(T.p.secondText)
      }
      MainButton(title: S.t("workspace.add_cards"), id: "workspace.add_cards") { nav.show(.capture) }
      tile("workspace.cards_waiting", count: tiles.cardsWaiting, route: .review(nil))
      tile("workspace.records_in_review", count: tiles.recordsInReview, route: .reviewObjects)
      tile("workspace.duplicates_to_check", count: tiles.duplicatesToCheck, route: .duplicates)
      tile("workspace.unknowns", count: tiles.unknowns, route: .unknowns)
      RegisterButton("locations.title") { nav.show(.locations(nil)) }
      RegisterButton("register.title") { nav.show(.register) }
    }
  }

  private func tile(_ key: String, count: Int, route: RegisterRoute) -> some View {
    Button { nav.show(route) } label: {
      CardBox {
        ViewThatFits(in: .horizontal) {
          HStack(spacing: T.gap) { tileWords(key, count) }
          VStack(alignment: .leading, spacing: T.space.tight) { tileWords(key, count) }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
      }
    }
    .buttonStyle(.plain)
    .accessibilityElement(children: .combine)
    .accessibilityIdentifier(key)
  }

  @ViewBuilder private func tileWords(_ key: String, _ count: Int) -> some View {
    Text(S.t(key)).font(T.bodyBold).foregroundStyle(T.p.text)
    Text(S.t("workspace.tile_count", ["count": count])).font(T.moneyBody).foregroundStyle(T.p.secondText)
  }
}
