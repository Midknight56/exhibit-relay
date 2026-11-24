import Observation
import SwiftUI

@MainActor @Observable
final class Nav {
  enum Sheet: String, Identifiable {
    case gate, preview, ledger, privacy, about, status, account, saveCopy, restore, older, register
    var id: String { rawValue }
  }

  var tab: MainTab = .home
  var sheet: Sheet?

  var registerPath: [RegisterRoute] = []

  func show(_ route: RegisterRoute) {
    if sheet == .register { registerPath.append(route) }
    else {
      registerPath = [route]
      sheet = .register
    }
  }

  func back() {
    if registerPath.count > 1 { registerPath.removeLast() }
    else { close() }
  }

  func close() {
    sheet = nil
    registerPath = []
  }
}
