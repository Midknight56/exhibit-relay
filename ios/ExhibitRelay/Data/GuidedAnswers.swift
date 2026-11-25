import ExhibitRelayLogic
import FoundationModels
import HybridKit

// Match the shared answer schemas so the existing rules can check the generated JSON.
@Generable nonisolated struct CardTextAnswer {
  var text: String
}

@Generable nonisolated struct QuotedFieldAnswer {
  var value: String
  var quote: String
}

@Generable nonisolated struct CardFieldsAnswer {
  var number: QuotedFieldAnswer
  var object_name: QuotedFieldAnswer
  var date_received: QuotedFieldAnswer
  var description: QuotedFieldAnswer
  var location_note: QuotedFieldAnswer
  var donor_present: Bool
}

@Generable nonisolated struct DescriptionAnswer {
  var draft: String
}

extension RegisterFeature {
  /// Both routes run the same check on the answer JSON and retain the router's retry outcome.
  func read<T: Generable>(
    using router: HybridRouter, spec: FeatureSpec, prompt: String,
    generating type: T.Type, check: @escaping @Sendable (LogicJSON?) -> CheckResult
  ) async -> (json: LogicJSON?, model: String?, failure: FailureKind?) {
    if spec.mode != .onlyOnDevice {
      let outcome = await router.run(spec, prompt: prompt) { check(answerJSON($0)) }
      return (outcome.answer.flatMap { answerJSON($0.value) }, outcome.answer?.modelName, outcome.failure)
    }
    let json: @Sendable (T) -> LogicJSON? = { answerJSON($0.generatedContent.jsonString) }
    let outcome = await router.run(spec, prompt: prompt, generating: type) { check(json($0)) }
    return (outcome.answer.flatMap { json($0.value) }, outcome.answer?.modelName, outcome.failure)
  }
}
