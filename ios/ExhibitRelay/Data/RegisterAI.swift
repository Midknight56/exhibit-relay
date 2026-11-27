import ExhibitRelayLogic
import Foundation
import HybridKit
import Synchronization
#if DEBUG
import HybridKitTesting
#endif

nonisolated struct PairCandidate: Decodable, Equatable, Sendable {
  let a: String
  let b: String
  let quoteA: String
  let quoteB: String

  enum CodingKeys: String, CodingKey {
    case a, b
    case quoteA = "quote_a", quoteB = "quote_b"
  }
}

nonisolated private struct PairAnswer: Decodable {
  let pairs: [PairCandidate]
}

nonisolated struct FieldProposal: Sendable {
  let fields: CardFields
  let refused: Set<RegisterField>
  let donorPresent: Bool
  let side: Side
  let model: String?
  let transcript: String
}

nonisolated struct RegisterAI: Sendable {
  let checks: AIChecks
  let schemas: DomainSchemas
  let prompts: [RegisterFeature: String]
  let batchLimit: Int

  init(shared: URL) throws {
    checks = try AIChecks(shared: shared)
    schemas = try DomainSchemas(shared: shared)
    let rules = try RuleTable(LogicJSON(json: String(contentsOf: shared.appending(path: "rules/ai_rules.json"), encoding: .utf8)))
    batchLimit = rules["batch_max"] ?? 0
    prompts = try Dictionary(uniqueKeysWithValues: RegisterFeature.allCases.map { feature in
      let url = shared.appending(path: "prompts/\(feature.rawValue).txt")
      return (feature, try String(contentsOf: url, encoding: .utf8).trimmingCharacters(in: .whitespacesAndNewlines))
    })
  }

  func schema(_ feature: RegisterFeature, accepts answer: LogicJSON) -> Bool {
    schemas.isValid(answer, schema: "ai/\(feature.rawValue).schema.json")
  }

  func instructions(_ feature: RegisterFeature, approved: Bool) -> String {
    if feature == .description, !approved { return "Write one draft sentence using only these fields." }  // words-ok: model instruction or log reason, never on screen
    let prompt = prompts[feature, default: ""]
      .replacingOccurrences(of: "{transcript}", with: "")
      .replacingOccurrences(of: "{fields}", with: "the approved input fields")  // words-ok: model instruction or log reason, never on screen
      .replacingOccurrences(of: "{records}", with: "")
    return approved ? "Reply with a JSON object only.\n" + prompt : prompt  // words-ok: model instruction or log reason, never on screen
  }

  func batch(from text: String) -> [BatchRecord]? {
    guard let body = try? LogicJSON(json: text), let rows = body["records"]?.array,
          rows.count >= 2, rows.count <= batchLimit,
          let shaped = try? checks.cloudBody(.f5, input: body), shaped == body else { return nil }
    let batch = rows.compactMap { try? $0.decode(BatchRecord.self) }
    guard batch.count == rows.count, Set(batch.map(\.id)).count == rows.count,
          batch.allSatisfy({ isRecordId($0.id) }) else { return nil }
    return batch
  }

  func fieldProposal(_ raw: LogicJSON, transcript: String, side: Side, model: String?) -> FieldProposal? {
    guard schema(.fields, accepts: raw) else { return nil }
    let checked = side == .device ? checks.checkDeviceF2(raw, transcript: transcript) : checks.checkF2(raw, transcript: transcript)
    guard let fields = try? checked.decode(CardFields.self) else { return nil }
    let refused = RegisterField.allCases.filter { field in
      let supplied = raw[field.rawValue]
      let proposed = supplied?["value"]?.text?.isEmpty == false ||
        (side == .device && supplied?["quote"]?.text?.isEmpty == false)
      return proposed && fields[keyPath: field.path].value.isEmpty
    }
    return FieldProposal(fields: fields, refused: Set(refused), donorPresent: raw["donor_present"] == .bool(true),
                         side: side, model: model, transcript: transcript)
  }
}

extension AppModel {
  /// Bind the router's wait notice to this call's status line.
  func withCredentialWait<T>(onStatus: @escaping @MainActor @Sendable (String?) -> Void,
                             operation: () async throws -> T) async rethrows -> T {
    defer { onStatus(nil) }
    return try await AIService.$reportCredentialWait.withValue({
      let text = self.linker?.currentUID == nil ? S.t("wait.sign_in") : S.t("wait.cloud_pending")
      onStatus(text)
    }, operation: operation)
  }

  private func spec(_ feature: RegisterFeature, approved: Bool = false, models: [String]? = nil) -> FeatureSpec {
    // Device reads are pinned for privacy. A later cloud attempt gets its own preview and approval.
    let mode: InferenceMode
    switch feature {
    case .picture: mode = .onlyOnDevice
    case .pairs: mode = .onlyInCloud
    case .fields: mode = approved ? .onlyInCloud : .onlyOnDevice
    case .description: mode = approved ? .preferInCloud : .onlyOnDevice
    }
    let names = models ?? config.modelList(feature == .fields ? ModelLists.lightKey : ModelLists.heavyKey)
    return FeatureSpec(id: feature.rawValue, mode: mode, cloudModels: approved ? names : [],
                       instructions: registerAI.instructions(feature, approved: approved),
                       deviceAnswerTokens: feature == .description ? 180 : nil,
                       deviceAfterCloud: false)
  }

  private func send(_ feature: RegisterFeature, text: String, offline: Bool = false,
                    fieldRead: FieldReadSource? = nil) -> SendRequest? {
    let key = feature == .fields ? ModelLists.lightKey : ModelLists.heavyKey
    guard (online || offline), !config.modelList(key).isEmpty else { return nil }
    if fieldRead == nil {
      guard registerSendBlock(feature.rawValue, text: text) == nil else { return nil }
    } else {
      guard !hasPersonalCloudText(text, personalFields: markedDonorLines) else { return nil }
    }
    return SendRequest(feature: feature.rawValue, title: S.t(feature.label), modelName: "", text: text,
                       allowOffline: offline, fieldRead: fieldRead)
  }

  func registerSendBlock(_ feature: String, text: String) -> String? {
    let privateLines = markedDonorLines
    if feature == RegisterFeature.pairs.rawValue {
      guard let batch = registerAI.batch(from: text) else { return S.t("reason.pairs_refused") }
      // Record identifiers are generated metadata. Scan each actual catalogue value for private text.
      for record in batch {
        for field in [record.number, record.name, record.description] {
          if let reason = cloudBlock(text: field, personalFields: privateLines) { return reason }
        }
      }
      return nil
    }
    return cloudBlock(text: text, personalFields: privateLines)
  }

  /// The person pressed Send on this exact text: the payload log holds its feature and hash.
  private func confirm(_ feature: String, text: String) -> Bool {
    let hash = Self.sha(text)
    return payloads.contains { $0.feature == feature && $0.payloadSha256 == hash && $0.displayText == text }
  }

  /// iOS picture capture has a device text recognition step. The kit's iOS model can only take text.
  func readCardPicture(_ recognizedText: String) async -> String? {
    guard canEditRegister, !recognizedText.isEmpty else { return nil }
    let feature = RegisterFeature.picture
    let rules = registerAI
    let result = await feature.read(using: ai.router, spec: spec(.picture), prompt: recognizedText,
                                    generating: CardTextAnswer.self) { json in
      if let json, rules.checks.checkF1(json) != .null { return .pass }
      return .fail(rule: "Return nonempty card text in the text field.")  // words-ok: model instruction or log reason, never on screen
    }
    let read = result.json
      .flatMap { rules.checks.checkF1($0)["proposal"]?["text"]?.text }
    log("card_read", ["side": .word("device"), "outcome": .word(read == nil ? "refused" : "read")])
    return read
  }

  func fieldSend(_ id: String) -> SendRequest? {
    guard canEditRegister, let workspace, let card = card(id), card.state != .approved,
          let clean = fieldCloudText(card), !clean.isEmpty else { return nil }
    let source = FieldReadSource(cardId: id, transcriptHash: Self.sha(card.transcript), donorHash: card.donorText.map(Self.sha),
                                 workspaceCreatedAt: workspace.createdAt, owner: defaults.string(forKey: Self.ownerKey))
    return send(.fields, text: clean, fieldRead: source)
  }

  private func fieldCloudText(_ card: CardRecord) -> String? {
    let body = try? registerAI.checks.cloudBody(.f2, input: .object([
      "transcript": .string(card.transcript), "donor_text": card.donorText.map(LogicJSON.string) ?? .null,
      "consent": .bool(true),
    ]))
    return body?["transcript"]?.text
  }

  func isCurrentFieldSend(_ request: SendRequest) -> Bool {
    guard canEditRegister, request.feature == RegisterFeature.fields.rawValue, let source = request.fieldRead,
          source.workspaceCreatedAt == workspace?.createdAt, let card = card(source.cardId), card.state != .approved,
          Self.sha(card.transcript) == source.transcriptHash, card.donorText.map(Self.sha) == source.donorHash else { return false }
    // The first account sign-in keeps the local workspace. Switching an existing owner invalidates its preview.
    guard source.owner == nil || source.owner == defaults.string(forKey: Self.ownerKey),
          let clean = fieldCloudText(card) else { return false }
    return request.text.utf8.elementsEqual(clean.utf8)
  }

  func proposeCardFields(_ id: String, approved request: SendRequest? = nil) async -> FieldProposal? {
    guard canEditRegister, let card = card(id), card.state != .approved else { return nil }
    let feature = RegisterFeature.fields
    let rules = registerAI
    let clean = removeDonorLines(card.transcript, donorText: card.donorText)
    guard !clean.isEmpty else { return nil }
    let prompt = clean
    if let request {
      guard request.fieldRead?.cardId == id, isCurrentFieldSend(request), sendBlock(request) == nil,
            !config.modelList(ModelLists.lightKey).isEmpty,
            confirm(request.feature, text: prompt) else { return nil }
    }

    #if DEBUG
    if ai.autoScript, let fake = ai.backend as? FakeBackend {
      let lines = clean.split(whereSeparator: \.isNewline).map(String.init)
      let number = lines.first ?? ""
      let name = lines.dropFirst().first ?? ""
      let fields = CardFields(number: .init(value: number, quote: number),
                              objectName: .init(value: name, quote: name),
                              dateReceived: RegisterField.blank, description: RegisterField.blank, locationNote: RegisterField.blank)
      if var answer = (try? LogicJSON(encoding: fields))?.object {
        answer["donor_present"] = .bool(false)
        if let text = try? LogicJSON.object(answer).canonicalJSON() {
          fake.push(.answer(text, source: request == nil ? .onDevice : .inCloud))
        }
      }
    }
    #endif

    let side: Side = request == nil ? .device : .cloud
    let partial = Mutex<FieldProposal?>(nil)
    let result = await feature.read(using: ai.router, spec: spec(.fields, approved: request != nil), prompt: prompt,
                                    generating: CardFieldsAnswer.self) { json in
      guard let json,
            let proposal = rules.fieldProposal(json, transcript: clean, side: side, model: nil) else {
        partial.withLock { $0 = nil }
        return .fail(rule: "Return all five fields with value and quote, and donor_present.")  // words-ok: model instruction or log reason, never on screen
      }
      guard proposal.refused.isEmpty else {
        partial.withLock { $0 = proposal }
        return .fail(rule: "Every filled value must match its exact quote from the card.")  // words-ok: model instruction or log reason, never on screen
      }
      return .pass
    }
    guard canEditRegister, self.card(id) == card else { return nil }
    if let request, !isCurrentFieldSend(request) { return nil }
    log("card_read", ["side": .word(side.rawValue), "outcome": .word(result.json == nil ? "refused" : "read")])
    if let json = result.json {
      return rules.fieldProposal(json, transcript: clean, side: side, model: result.model)
    }
    // Only checked fields are kept when the second answer still contains a refused value.
    return result.failure == .badOutput ? partial.withLock { $0 } : nil
  }

  func applyFieldProposal(_ proposal: FieldProposal, to id: String) -> Bool {
    guard canEditRegister, var card = card(id), card.state != .approved, card.transcript == proposal.transcript else { return false }
    for key in RegisterField.allCases where !proposal.fields[keyPath: key.path].value.isEmpty {
      card.fields[keyPath: key.path] = proposal.fields[keyPath: key.path]
    }
    card.side = proposal.side
    card.model = proposal.model
    card.updatedAt = Dates.stamp()
    let history = historyRow(target: id, action: "field_approve")
    guard appendRegisterHistory(history, with: [("cards", id, card)]) else { return false }
    log("field_approve")
    return true
  }

  private func approvedFields(_ object: ObjectRecord) -> ApprovedFields? {
    guard object.status != .draft else { return nil }
    let cards = object.cardIds.compactMap(card).filter { $0.state == .approved }
    let date = cards.first { !$0.fields.dateReceived.value.isEmpty }?.fields.dateReceived.value ?? ""
    let location = cards.first { !$0.fields.locationNote.value.isEmpty }?.fields.locationNote.value ?? ""
    let description = object.descriptionState == .approved ? object.description : ""
    return ApprovedFields(number: object.number, objectName: object.name, dateReceived: date,
                          description: description, locationNote: location)
  }

  private func descriptionText(_ fields: ApprovedFields) -> String? {
    guard let input = try? LogicJSON(encoding: fields),
          let body = try? registerAI.checks.cloudBody(.f4, input: input) else { return nil }
    return try? body.canonicalJSON()
  }

  func descriptionSend(_ id: String) -> SendRequest? {
    guard let object = savedObject(id), let fields = approvedFields(object),
          let prompt = descriptionText(fields) else { return nil }
    return send(.description, text: prompt)
  }

  func draftDescription(_ id: String, approved request: SendRequest? = nil) async -> Bool {
    guard canEditRegister, let object = savedObject(id), let fields = approvedFields(object),
          let prompt = descriptionText(fields) else { return false }
    let feature = RegisterFeature.description
    if let request {
      guard descriptionSend(id)?.text == request.text, request.feature == feature.rawValue,
            confirm(request.feature, text: prompt) else { return false }
    } else if personalScan.hit(prompt, values: markedDonorLines) {
      return false
    }
    let rules = registerAI
    let result = await feature.read(using: ai.router, spec: spec(.description, approved: request != nil), prompt: prompt,
                                    generating: DescriptionAnswer.self) { json in
      guard let json, rules.checks.checkF4(json, fields: fields)["draft"] != nil else {
        return .fail(rule: "Use only facts, dates, names and numbers from the approved fields.")  // words-ok: model instruction or log reason, never on screen
      }
      return .pass
    }
    if request != nil, let failure = result.failure, [.offline, .cloudOff, .rateLimited].contains(failure) {
      return await draftDescription(id)
    }
    let draft = result.json
      .flatMap { rules.checks.checkF4($0, fields: fields)["draft"]?.text }
    guard canEditRegister, savedObject(id) == object else { return false }
    let saved = draft.map { commit([("description_draft", id, $0)]) } ?? false
    log("description_draft", ["outcome": .word(saved ? "kept" : "refused")])
    return saved
  }

  func batchSend() -> SendRequest? {
    let limit = config.number("batch_max").flatMap { Int(exactly: $0.rounded(.towardZero)) } ?? registerAI.batchLimit
    let approved = registerSnapshot.savedObjects.filter { $0.status == .approved }.prefix(max(0, min(limit, registerAI.batchLimit)))
    let records = approved.map { object in
      BatchRecord(id: object.id, number: object.number, name: object.name,
                  description: object.descriptionState == .approved ? object.description : "")
    }
    guard records.count >= 2, let input = try? LogicJSON(encoding: records),
          let body = try? registerAI.checks.cloudBody(.f5, input: .object(["records": input])),
          let text = try? body.canonicalJSON() else { return nil }
    return send(.pairs, text: text, offline: true)
  }

  func enqueueBatch(approved request: SendRequest) async -> Bool {
    let feature = RegisterFeature.pairs.rawValue
    guard batchSend()?.text == request.text, request.feature == feature,
          confirm(feature, text: request.text) else { return false }
    do {
      guard try await enqueue(kind: feature, feature: feature, payload: request.text) else { return false }
      await runQueue()
      return true
    } catch {
      return false
    }
  }

  func registerBatchHandler() async {
    await registerJob(kind: RegisterFeature.pairs.rawValue) { [weak self] job, model in
      guard let self else { throw HybridError(.cloudOff) }
      return try await self.runBatch(job, model: model)
    }
  }

  private func runBatch(_ job: CloudJob, model: String) async throws -> String {
    let feature = RegisterFeature.pairs
    let rules = registerAI
    guard job.isApproved, job.feature == feature.rawValue, confirm(job.feature, text: job.payload),
          registerSendBlock(job.feature, text: job.payload) == nil,
          let batch = rules.batch(from: job.payload) else { throw HybridError(.cloudOff) }
    let result = await withCredentialWait(onStatus: { self.jobCredentialWait[job.id] = $0 }) {
      await ai.router.run(spec(.pairs, approved: true, models: [model]), prompt: job.payload) { text in
        guard let json = feature.answerJSON(text), rules.schema(.pairs, accepts: json),
              rules.checks.checkF5(json, batch: batch)["pairs"]?.array?.count == json["pairs"]?.array?.count else {
          return .fail(rule: "Use existing record IDs and exact quotes from both records.")  // words-ok: model instruction or log reason, never on screen
        }
        return .pass
      }
    }
    guard let answer = result.answer, let json = feature.answerJSON(answer.value) else {
      throw HybridError(result.failure ?? .badOutput)
    }
    return try rules.checks.checkF5(json, batch: batch).canonicalJSON()
  }

  var batchCandidates: [PairCandidate] { batchCandidates(in: registerSnapshot) }

  func batchCandidates(in snapshot: RegisterSnapshot) -> [PairCandidate] {
    let feature = RegisterFeature.pairs.rawValue
    var pairs: Set<Set<String>> = []
    let history = snapshot.records.history
    let objects = Dictionary(snapshot.savedObjects.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
    return jobs.reversed().filter { $0.kind == feature && $0.status == .done }.flatMap { job -> [PairCandidate] in
      guard let result = job.result, let batch = registerAI.batch(from: job.payload) else { return [] }
      let current = batch.filter { row in
        guard let object = objects[row.id], object.status == .approved else { return false }
        return row.number == object.number && row.name == object.name &&
          row.description == (object.descriptionState == .approved ? object.description : "")
      }
      let old = try? JSONDecoder().decode(PairAnswer.self, from: Data(result.utf8))
      return (old?.pairs ?? []).filter { pair in
        current.contains { $0.id == pair.a } && current.contains { $0.id == pair.b } &&
          !history.contains { $0.action == "keep" && Set([$0.target, $0.new]) == Set([pair.a, pair.b]) } &&
          pairs.insert(Set([pair.a, pair.b])).inserted
      }
    }
  }
}
