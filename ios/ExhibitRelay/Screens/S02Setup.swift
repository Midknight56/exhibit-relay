import SwiftUI

struct SetupScreen: View {
  @Environment(AppModel.self) private var app
  var done: () -> Void
  @State private var name = ""
  @State private var pattern = S.t("register_setup.pattern_example")
  @State private var saveFailed = false

  var body: some View {
    ScreenFrame(title: S.t("setup.title"), close: nil) {
      HintField(label: S.t("setup.name"), hint: S.nameHint, text: $name, error: tooLong)
        .accessibilityIdentifier("setup.name")
        .accessibilityHint(tooLong ?? "")
        .pointTarget("setup.name")
      HintField(label: S.t("register_setup.numbering_pattern"), hint: S.t("register_setup.pattern_example"), text: $pattern,
                capitalization: .never)
        .accessibilityIdentifier("register_setup.numbering_pattern")
      if saveFailed { ErrorLine(text: S.t("setup.save_failed")) }
      // A name that is too long shows its error under the field, so the button is only greyed (held).
      MainButton(title: S.t("register_setup.start"), id: "setup.start", why: missing, held: tooLong != nil) {
        if app.startWorkspace(name: name, numbering: pattern.trimmingCharacters(in: .whitespacesAndNewlines)) { done() } else { saveFailed = true }
      }
    }
  }

  /// The same limit as maxLength on the name in shared/schemas/workspace.schema.json.
  static let nameLimit = 60

  private var trimmed: String { name.trimmingCharacters(in: .whitespacesAndNewlines) }
  private var missing: String? { trimmed.isEmpty ? S.t("setup.name_required") : nil }
  private var tooLong: String? { trimmed.count > Self.nameLimit ? S.t("setup.name_too_long") : nil }
}
