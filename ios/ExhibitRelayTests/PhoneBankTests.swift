import ExhibitRelayLogic
import Foundation
import HybridKit
import Testing
@testable import ExhibitRelay

@MainActor
struct PhoneBankTests {
  nonisolated private static let bankURL = Bundle.main.bundleURL.appending(path: "shared/fixtures/phone-replay-bank.json")

  @Test func deviceReadsTheWholeLabelledAccessionWhenTheAnswerLeavesItBlank() throws {
    let rules = try RegisterAI(shared: Rig.sharedURL)
    let transcript = "Accession: Rn/1|I\nName: [smudged]\nArrivd: 31-03-2024"
    let proposal = try #require(rules.fieldProposal(Self.guidedFields(.object([:])), transcript: transcript,
                                                    side: .device, model: nil))
    #expect(proposal.fields.number == CardField(value: "Rn/1|I", quote: "Rn/1|I"))
  }

  @Test(.enabled(if: FileManager.default.fileExists(atPath: PhoneBankTests.bankURL.path),
                 "The shared phone bank is absent"))
  func replaysThePhoneBankCasesForTheseChecks() throws {
    let bank = try JSONDecoder().decode([LogicJSON].self, from: Data(contentsOf: Self.bankURL))
    let rules = try RegisterAI(shared: Rig.sharedURL)

    for id in ["fields-05", "new-fields-02", "new-fields-04", "new-fields-06", "new-fields-10", "s3-fields-misspelled-count"] {
      let row = try #require(bank.first { $0["id"]?.text == id })
      let transcript = try #require(row["input"]?.text)
      let raw = try #require(row["raw"]?.array?.first?.text)
      let answer = try #require(RegisterFeature.fields.answerJSON(raw))
      let proposal = try #require(rules.fieldProposal(Self.guidedFields(answer), transcript: transcript,
                                                      side: .device, model: nil))
      let shownFields = try #require(row["shown"]?["fields"]).decode(CardFields.self)
      let refused = try #require(row["shown"]?["refused"]).decode(Set<String>.self)
      #expect(proposal.fields == shownFields, Comment(rawValue: id))
      #expect(Set(proposal.refused.map(\.rawValue)) == refused, Comment(rawValue: id))
    }

    let row = try #require(bank.first { $0["id"]?.text == "new-draft-10" })
    let fields = try #require(row["approved"]).decode(ApprovedFields.self)
    let raw = try #require(row["raw"]?.array?.first?.text)
    let answer = try #require(RegisterFeature.description.answerJSON(raw))
    let checked = rules.checks.checkF4(answer, fields: fields)
    #expect((checked["draft"] ?? .null) == row["shown"])
    #expect(checked["reason"] == .string("invalid_answer"))

    for id in ["s3-draft-one-word", "s3-draft-field-name-in-sentence"] {
      let row = try #require(bank.first { $0["id"]?.text == id })
      let fields = try #require(row["approved"]).decode(ApprovedFields.self)
      let raw = try #require(row["raw"]?.array?.first?.text)
      let answer = try #require(RegisterFeature.description.answerJSON(raw))
      let checked = rules.checks.checkF4(answer, fields: fields)
      #expect(checked["draft"] == row["shown"]?["draft"], Comment(rawValue: id))
      #expect(checked["state"] == .string("draft"), Comment(rawValue: id))
    }
  }

  // The iPhone's guided output always includes the five fields and the donor flag.
  private static func guidedFields(_ answer: LogicJSON) -> LogicJSON {
    let blank: LogicJSON = .object(["value": .string(""), "quote": .string("")])
    var shaped = Dictionary(uniqueKeysWithValues: RegisterField.allCases.map { ($0.rawValue, answer[$0.rawValue] ?? blank) })
    shaped["donor_present"] = answer["donor_present"] ?? .bool(false)
    return .object(shaped)
  }
}
