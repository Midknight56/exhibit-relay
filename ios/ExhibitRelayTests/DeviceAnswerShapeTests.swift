import ExhibitRelayLogic
import Testing
@testable import ExhibitRelay

@MainActor
struct DeviceAnswerShapeTests {
  nonisolated static let fields = #"{"number":{"value":"2026.14.3","quote":"2026.14.3"},"object_name":{"value":"Blue bowl","quote":"Blue bowl"},"date_received":{"value":"","quote":""},"description":{"value":"","quote":""},"location_note":{"value":"","quote":""},"donor_present":false}"#

  @Test(arguments: [
    "  ```json\r\n{\"text\":\"2026.14.3\\nBlue bowl\"}\r\n```\n",
    #"["2026.14.3","Blue bowl"]"#,
    #"[{"text":"2026.14.3\nBlue bowl"}]"#,
  ])
  func cardText(_ answer: String) throws {
    let checks = try AIChecks(shared: Rig.sharedURL)
    let json = try #require(RegisterFeature.picture.answerJSON(answer))
    #expect(checks.checkF1(json)["proposal"]?["text"]?.text == "2026.14.3\nBlue bowl")
  }

  @Test(arguments: ["[\(fields)]", "```\n[\(fields)]\n```"])
  func cardFields(_ answer: String) throws {
    let json = try #require(RegisterFeature.fields.answerJSON(answer))
    let schemas = try DomainSchemas(shared: Rig.sharedURL)
    let checks = try AIChecks(shared: Rig.sharedURL)
    #expect(schemas.isValid(json, schema: "ai/f2_fields.schema.json"))
    #expect(checks.checkF2(json, transcript: "2026.14.3\nBlue bowl")["object_name"]?["value"]?.text == "Blue bowl")
  }

  @Test(arguments: [
    "```json\n{\"draft\":\"Blue bowl.\"}\n```",
    #"["Blue bowl."]"#,
    #"[{"draft":"Blue bowl."}]"#,
  ])
  func description(_ answer: String) throws {
    let checks = try AIChecks(shared: Rig.sharedURL)
    let fields = ApprovedFields(number: "2026.14.3", objectName: "Blue bowl", dateReceived: "",
                                description: "", locationNote: "")
    let json = try #require(RegisterFeature.description.answerJSON(answer))
    #expect(checks.checkF4(json, fields: fields)["draft"]?.text == "Blue bowl.")
  }

  @Test(arguments: ["[]", "```json\n[]\n```"])
  func duplicateCandidates(_ answer: String) throws {
    let schemas = try DomainSchemas(shared: Rig.sharedURL)
    let json = try #require(RegisterFeature.pairs.answerJSON(answer))
    #expect(schemas.isValid(json, schema: "ai/f5_pairs.schema.json"))
    #expect(json["pairs"]?.array == [])
  }
}
