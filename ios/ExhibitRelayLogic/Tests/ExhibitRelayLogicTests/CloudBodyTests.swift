import ExhibitRelayLogic
import Testing

private let donor = "Given by A. Sample"
private let secondDonor = "From B. Sample"
private let privateFields: [String: LogicJSON] = [
  "donor_text": .string("\(donor)\n\(secondDonor)"), "donor_present": .bool(true),
  "photo_local_id": .string("local-file"), "image": .string("private-bitmap"), "picture": .string("private-scan"),
]

private func expectNoPrivateData(_ body: LogicJSON) throws {
  let deviceOnly: [String] = try Fixtures.load("tables/device_only.json")
  let encoded = try body.canonicalJSON()
  for fragment in deviceOnly + [donor, secondDonor, "GIVEN  BY A.Sample!", "donor_present", "local-file", "private-bitmap", "private-scan"] {
    #expect(!encoded.contains(fragment))
  }
}

@Test func sendsOnlyRedactedTranscriptWithConsent() throws {
  let input = try LogicJSON.object(privateFields).changed([
    "transcript": .string("Loop handle\nGIVEN  BY A.Sample!\nShelf 8\n\(secondDonor)"), "consent": .bool(true),
  ])
  let body = try Fixtures.ai().cloudBody(.f2, input: input)
  #expect(body == .object(["transcript": .string("Loop handle\nShelf 8")]))
  try expectNoPrivateData(body)
}

@Test func refusesCloudTranscriptWithoutExplicitConsent() throws {
  let ai = try Fixtures.ai()
  let input = LogicJSON.object(["transcript": .string("Loop handle"), "donor_text": .null])
  #expect(throws: LogicError.consentRequired) { try ai.cloudBody(.f2, input: input) }
  #expect(throws: LogicError.consentRequired) { try ai.cloudBody(.f2, input: input.changed(["consent": .bool(false)])) }
}

@Test func keepsCardPhotoOnDevice() throws {
  let ai = try Fixtures.ai()
  #expect(throws: LogicError.onlyOnDevice) { try ai.cloudBody(.f1, input: LogicJSON.object(privateFields).changed(["consent": .bool(true)])) }
}

@Test func sendsOnlyApprovedDescriptionFields() throws {
  let fields: [String: LogicJSON] = [
    "number": .string("1987.4.8"), "object_name": .string("Loop handle"), "date_received": .string("1987-06-04"),
    "description": .string("Flat top"), "location_note": .string("Shelf 8"),
  ]
  let body = try Fixtures.ai().cloudBody(.f4, input: LogicJSON.object(privateFields).changed(fields))
  #expect(body == .object(fields))
  try expectNoPrivateData(body)
}

@Test func sendsOnlySixtyBatchRecordsAndApprovedFields() throws {
  let rows: [LogicJSON] = (0..<61).map { index in
    .object(["id": .string("handle-\(index)"), "number": .string("1987.4.\(index)"),
             "name": .string("Loop handle"), "description": .string("Flat top")])
  }
  let input = try rows.map { try $0.changed(privateFields) }
  let body = try Fixtures.ai().cloudBody(.f5, input: .object(["records": .array(input)]))
  #expect(body == .object(["records": .array(Array(rows.prefix(60)))]))
  try expectNoPrivateData(body)
}
