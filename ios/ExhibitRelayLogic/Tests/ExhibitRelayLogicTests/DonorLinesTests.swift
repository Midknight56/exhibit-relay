import ExhibitRelayLogic
import Testing

@Test func removesMarkedDonorLines() {
  let transcript = "Loop handle\r\nGIVEN  BY  A.Sample!\r\nShelf 8\r\nGiven by A Sample\r\nFROM B.  Sample"
  #expect(removeDonorLines(transcript, donorText: "Given by A. Sample\nFrom B Sample") == "Loop handle\r\nShelf 8")
}

@Test func preservesUnmarkedLines() {
  let transcript = "  Flat top\n\nShelf 8, lower box\n"
  #expect(removeDonorLines(transcript, donorText: "Given by A. Sample\n!!!") == transcript)
  #expect(removeDonorLines(transcript, donorText: nil) == transcript)
}

@Test func removesWholeLineContainingMarkedWords() {
  let transcript = "Flat top\nGiven by A. Sample and a helper, 4 June 1987\nShelf 8"
  #expect(removeDonorLines(transcript, donorText: "given by a sample") == "Flat top\nShelf 8")
}
