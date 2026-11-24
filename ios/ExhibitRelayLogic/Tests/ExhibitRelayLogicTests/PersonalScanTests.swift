import ExhibitRelayLogic
import Testing

@Test func checksOnlySuppliedLiteralValues() {
  #expect(personalReason("Reference A.14", denyList: [" a.14 "]) == .value)
  #expect(!personalHit("Reference AB14", denyList: ["A.14", " "]))
  #expect(!personalHit("Reference A.14", denyList: []))
}

@Test func checksEmailAndPhoneWithEmptyList() {
  #expect(personalReason("Write to person@example.com", denyList: []) == .email)
  #expect(personalReason("Call +1 (902) 555 0100", denyList: []) == .phone)
}
