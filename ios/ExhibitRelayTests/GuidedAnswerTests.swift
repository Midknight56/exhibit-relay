import ExhibitRelayLogic
import HybridKit
import HybridKitTesting
import Testing
@testable import ExhibitRelay

@MainActor
struct GuidedAnswerTests {
  @Test func guidedDeviceAnswersPassTheRegisterChecks() async throws {
    let checks = try AIChecks(shared: Rig.sharedURL)
    let schemas = try DomainSchemas(shared: Rig.sharedURL)
    let transcript = "2026.14.3\nBlue bowl"
    let fields = ApprovedFields(number: "2026.14.3", objectName: "Blue bowl", dateReceived: "",
                                description: "", locationNote: "")
    // The fake decodes these JSON strings as GeneratedContent on the generating route.
    let fake = FakeBackend([
      .answer(#"{"text":"2026.14.3\nBlue bowl"}"#, source: .onDevice),
      .answer(DeviceAnswerShapeTests.fields, source: .onDevice),
      .answer(#"{"draft":"Blue bowl made in 1901."}"#, source: .onDevice),
      .answer(#"{"draft":"Blue bowl."}"#, source: .onDevice),
    ])
    let signal = FakeSignal()
    let router = HybridRouter(backend: fake, signal: signal, cloudSwitch: signal)

    let picture = RegisterFeature.picture
    let read = await picture.read(using: router, spec: FeatureSpec(id: picture.rawValue, mode: .onlyOnDevice),
                                  prompt: transcript, generating: CardTextAnswer.self) { json in
      guard let json, checks.checkF1(json) != .null else { return .fail(rule: "Return nonempty card text.") }
      return .pass
    }
    #expect(read.json?["text"]?.text == transcript)

    let cardFields = RegisterFeature.fields
    let proposal = await cardFields.read(using: router, spec: FeatureSpec(id: cardFields.rawValue, mode: .onlyOnDevice),
                                         prompt: transcript, generating: CardFieldsAnswer.self) { json in
      guard let json, schemas.isValid(json, schema: "ai/f2_fields.schema.json"),
            checks.checkF2(json, transcript: transcript) == json else { return .fail(rule: "Copy exact quotes.") }
      return .pass
    }
    #expect(proposal.json?["object_name"]?["quote"]?.text == "Blue bowl")

    let description = RegisterFeature.description
    let draft = await description.read(using: router, spec: FeatureSpec(id: description.rawValue, mode: .onlyOnDevice),
                                       prompt: "Blue bowl", generating: DescriptionAnswer.self) { json in
      guard let json, checks.checkF4(json, fields: fields)["draft"] != nil else {
        return .fail(rule: "Use only approved facts.")
      }
      return .pass
    }
    #expect(draft.json?["draft"]?.text == "Blue bowl.")
    #expect(fake.requests.count == 4)
    #expect(fake.requests.allSatisfy { $0.route == .device })
  }
}
