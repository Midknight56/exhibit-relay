import ExhibitRelayLogic
import Foundation

nonisolated enum RegisterFeature: String, CaseIterable, Sendable {
  case picture = "f1_card_text"
  case fields = "f2_fields"
  case description = "f4_description"
  case pairs = "f5_pairs"

  var label: String { "up.feature_\(rawValue)" }
}

extension RegisterFeature {
  nonisolated func answerJSON(_ text: String) -> LogicJSON? {
    var body = text.trimmingCharacters(in: .whitespacesAndNewlines)
    if body.hasPrefix("```") {
      guard body.hasSuffix("```"), let newline = body.firstIndex(where: \.isNewline) else { return nil }
      body = String(body[body.index(after: newline)...].dropLast(3))
        .trimmingCharacters(in: .whitespacesAndNewlines)
    }
    guard let json = try? LogicJSON(json: body) else { return nil }
    guard let items = json.array else { return json }
    if self == .pairs { return .object(["pairs": json]) }
    if items.count == 1, let item = items.first, item.object != nil { return item }

    // Card text can come back as lines and a draft as sentences. Preserve their order and content.
    let strings = items.compactMap(\.text)
    guard !strings.isEmpty, strings.count == items.count else { return nil }
    switch self {
    case .picture: return .object(["text": .string(strings.joined(separator: "\n"))])
    case .description: return .object(["draft": .string(strings.joined(separator: " "))])
    case .fields, .pairs: return nil
    }
  }
}
