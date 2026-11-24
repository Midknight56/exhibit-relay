import Foundation

private let lineBreak = try! NSRegularExpression(pattern: #"\r\n|[\r\n\u0085\u2028\u2029]"#)
private let keyPunctuation = try! NSRegularExpression(pattern: "[\(LogicText.space)\\p{P}]+")

private func lineKey(_ line: String) -> String {
  keyPunctuation.replacingMatches(in: line.lowercased(), with: "")
}

public func removeDonorLines(_ transcript: String, donorText: String?) -> String {
  guard let donorText, !donorText.isEmpty else { return transcript }
  let marked = lines(donorText).map { lineKey($0.text) }.filter { !$0.isEmpty }
  guard !marked.isEmpty else { return transcript }

  var kept = ""
  var separator = ""
  for (line, after) in lines(transcript) {
    let key = lineKey(line)
    // A line containing any marked words goes out whole.
    if marked.contains(where: { key.range(of: $0, options: .literal) != nil }) { continue }
    kept += separator + line
    separator = after
  }
  return kept
}

private func lines(_ text: String) -> [(text: String, separator: String)] {
  let source = text as NSString
  var start = 0
  var lines: [(String, String)] = []
  for match in lineBreak.matches(in: text, range: NSRange(location: 0, length: source.length)) {
    let range = match.range
    let line = source.substring(with: NSRange(location: start, length: range.location - start))
    lines.append((line, source.substring(with: range)))
    start = NSMaxRange(range)
  }
  lines.append((source.substring(from: start), ""))
  return lines
}
