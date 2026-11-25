import Foundation
import Testing
@testable import ExhibitRelay

/// Every icon the code names is in the bundled icon font (UI/symbols.txt), and no screen asks for an Apple symbol. A name
/// missing from the font stopped the app in a debug build ("wifi.slash" on the status sheet) and drew a blank in a release.
@MainActor
struct IconNamesTests {
  static let sources = URL(filePath: #filePath).deletingLastPathComponent().deletingLastPathComponent().appending(path: "ExhibitRelay")

  /// Every `.swift` file under the app's folder, as text, with its path from the app folder.
  static func files() throws -> [(String, String)] {
    let walker = FileManager.default.enumerator(at: sources, includingPropertiesForKeys: nil)
    var out: [(String, String)] = []
    while let url = walker?.nextObject() as? URL {
      guard url.pathExtension == "swift" else { continue }
      out.append((String(url.path.dropFirst(sources.path.count + 1)), try String(contentsOf: url, encoding: .utf8)))
    }
    return out
  }

  /// The start of `text` up to the first comma, bracket or brace outside a string: the icon argument and no more.
  static func expression(_ text: String) -> String {
    var out = ""
    var inString = false
    for ch in text {
      if ch == "\"" { inString.toggle() }
      if !inString, ch == "," || ch == ")" || ch == "{" { break }
      out.append(ch)
    }
    return out
  }

  @Test func everyIconNameInTheSourceIsInTheFont() throws {
    let literal = /"([a-z0-9_.]+)"/
    let words = /S\.t\("[^"]*"[^)]*\)/
    var faults: [String] = []
    for (path, text) in try Self.files() where !path.hasSuffix("UI/Symbols.swift") {
      for line in text.split(separator: "\n") where !line.trimmingCharacters(in: .whitespaces).hasPrefix("//") {
        // The icon part of a line: what follows `icon:` (a name, or a choice between names), or what `SymbolIcon(` holds.
        var tails: [String] = []
        if let r = line.range(of: "icon:") { tails.append(String(line[r.upperBound...])) }
        if let r = line.range(of: "SymbolIcon(") { tails.append(String(line[r.upperBound...])) }
        for tail in tails {
          let bare = Self.expression(tail.replacing(words, with: ""))
          for match in bare.matches(of: literal) {
            let name = String(match.1)
            let key = name.hasSuffix(".fill") ? String(name.dropLast(5)) : name
            if Sym.codes[key] == nil { faults.append("\(path): \(name)") }
          }
        }
      }
    }
    #expect(faults == [], "icon names not in the font: \(faults)")
  }

  @Test func noScreenAsksForAnAppleSymbol() throws {
    var faults: [String] = []
    for (path, text) in try Self.files() where text.contains("systemName:") || text.contains("systemImage:") {
      faults.append(path)
    }
    #expect(faults == [], "Apple symbols in: \(faults)")
  }
}
