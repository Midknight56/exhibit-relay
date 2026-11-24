import SwiftUI

struct SheetHost: View {
  let sheet: Nav.Sheet

  var body: some View {
    switch sheet {
    case .gate: GateScreen()
    case .preview: PreviewScreen()
    case .ledger: LedgerScreen()
    case .privacy: PrivacyScreen()
    case .about: AboutScreen()
    case .status: StatusSheet()
    case .account: AccountScreen()
    case .saveCopy: SaveCopyScreen()
    case .restore: RestoreScreen()
    case .older: OlderWorkspacesScreen()
    case .register: RegisterScreen()
    }
  }
}

enum Launcher {
  @MainActor static func apply(nav: Nav) {
    switch Launch.screen {
    case "S3", "S03": nav.tab = .home
    case "S04": nav.show(.capture)
    #if DEBUG
    case "S05": nav.show(.review(ShellTestScenario.boardCard))
    case "S06": nav.show(.object(ShellTestScenario.boardObject ?? ""))
    #else
    case "S05": nav.show(.review(nil))
    case "S06": nav.show(.object(""))
    #endif
    case "S07": nav.show(.source(""))
    case "S08": nav.show(.duplicates)
    case "S09": nav.show(.locations(nil))
    case "S10": nav.show(.unknowns)
    case "S11": nav.show(.register)
    case "S12": nav.show(.importRows)
    case "S13": nav.show(.history)
    case "S19": nav.tab = .more
    case "S20": nav.sheet = .gate
    case "S21": nav.sheet = .preview
    case "S22": nav.sheet = .ledger
    case "S23": nav.sheet = .about
    case "status": nav.sheet = .status
    case "account": nav.sheet = .account
    case "restore": nav.sheet = .restore
    case "older": nav.sheet = .older
    #if DEBUG
    case "privacy": nav.sheet = .privacy
    #endif
    default: break
    }
  }
}
