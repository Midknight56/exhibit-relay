import Foundation

private let spaces = try! NSRegularExpression(pattern: "[\(LogicText.space)]+")
private let leadingZeros = try! NSRegularExpression(pattern: #"^0+(?=[\s\S])"#)

public func normalise(_ number: String) -> String {
  let compact = spaces.replacingMatches(in: number.lowercased(), with: "")
    .replacingOccurrences(of: "o", with: "0", options: .literal)
    .replacingOccurrences(of: "i", with: "1", options: .literal)
    .replacingOccurrences(of: "l", with: "1", options: .literal)
  let separators = CharacterSet(charactersIn: "./-")
  return compact.components(separatedBy: separators)
    .map { leadingZeros.replacingMatches(in: $0, with: "") }
    .joined(separator: ".")
}
