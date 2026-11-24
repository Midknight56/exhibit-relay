import ExhibitRelayLogic
import Testing

@Test func ordersDuplicateGroupsAndDeduplicatesMembers() throws {
  let entries = [
    ("f", "2026.2.9"), ("e", "2026.2.9"), ("d", "2026.1.1"),
    ("c", "2026.1.1"), ("b", "2026-01-01"), ("a", "2026.1.10"),
  ].map { NumberedObject(id: $0.0, number: $0.1) }
  let expected = [
    DuplicateGroup(number: "2026.1.1", kind: .near, objectIds: ["b", "c", "d"]),
    DuplicateGroup(number: "2026.2.9", kind: .exact, objectIds: ["e", "f"]),
  ]
  #expect(duplicateGroups(entries) == expected)
  #expect(duplicateGroups(Array(entries.reversed())) == expected)
  #expect(duplicateGroups(Array(entries.suffix(1))).isEmpty)
}
