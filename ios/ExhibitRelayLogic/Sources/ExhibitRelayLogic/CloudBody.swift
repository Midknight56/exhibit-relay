extension AIChecks {
  public func cloudBody(_ feature: Feature, input: LogicJSON) throws -> LogicJSON {
    switch feature {
    case .f1:
      throw LogicError.onlyOnDevice
    case .f2:
      guard input["consent"] == .bool(true) else { throw LogicError.consentRequired }
      guard let donor = input["donor_text"], donor == .null || donor.text != nil,
            let transcript = input["transcript"]?.text else {
        throw LogicError.invalidCloudBody
      }
      return .object(["transcript": .string(removeDonorLines(transcript, donorText: donor.text))])
    case .f4:
      return try cloudFields(input, keys: Self.fieldNames)
    case .f5:
      guard let batch = input["records"]?.array else { throw LogicError.invalidCloudBody }
      let records = try batch.prefix(batchMax).map {
        try cloudFields($0, keys: ["id", "number", "name", "description"])
      }
      return .object(["records": .array(records)])
    }
  }

  private func cloudFields(_ input: LogicJSON, keys: [String]) throws -> LogicJSON {
    var fields: [String: LogicJSON] = [:]
    for key in keys {
      guard let value = input[key]?.text else { throw LogicError.invalidCloudBody }
      fields[key] = .string(value)
    }
    return .object(fields)
  }
}
