import CoreFoundation
import Foundation

public enum Feature: String, Sendable { case f1 = "F1", f2 = "F2", f4 = "F4", f5 = "F5" }

public struct ApprovedFields: Codable, Equatable, Sendable {
  public var number: String
  public var objectName: String
  public var dateReceived: String
  public var description: String
  public var locationNote: String

  public init(number: String, objectName: String, dateReceived: String, description: String, locationNote: String) {
    self.number = number
    self.objectName = objectName
    self.dateReceived = dateReceived
    self.description = description
    self.locationNote = locationNote
  }

  enum CodingKeys: String, CodingKey {
    case number, description
    case objectName = "object_name"
    case dateReceived = "date_received"
    case locationNote = "location_note"
  }

  var all: [String] { [number, objectName, dateReceived, description, locationNote] }
}

public struct BatchRecord: Codable, Equatable, Sendable {
  public var id: String
  public var number: String
  public var name: String
  public var description: String

  public init(id: String, number: String, name: String, description: String) {
    self.id = id
    self.number = number
    self.name = name
    self.description = description
  }

  func containsQuote(_ quote: String) -> Bool {
    [number, name, description].contains { exactQuote($0, quote: quote) }
  }
}

private enum AnswerLimit: String, CaseIterable, Sendable {
  case batchMax = "batch_max"
  case cardTextMax = "card_text_max_length"
  case fieldValueMax = "field_value_max_length"
  case fieldQuoteMax = "field_quote_max_length"
  case descriptionMax = "description_max_length"
}

private let cardTextSchema = "ai/f1_card_text.schema.json"
private let fieldsSchema = "ai/f2_fields.schema.json"
private let draftSchema = "ai/f4_description.schema.json"
private let pairsSchema = "ai/f5_pairs.schema.json"

public struct AIChecks: Sendable {
  static let fieldNames = ["number", "object_name", "date_received", "description", "location_note"]
  let batchMax: Int
  private let schemas: DomainSchemas

  public init(shared: URL) throws {
    let rules = try RuleTable.load(AnswerLimit.self, shared: shared, file: "ai_rules")
    batchMax = rules[.batchMax]!
    var schemas = try DomainSchemas(shared: shared, files: DomainSchemas.answerFiles)
    let limits: [(AnswerLimit, String, [String])] = [
      (.cardTextMax, cardTextSchema, ["properties", "text", "maxLength"]),
      (.fieldValueMax, fieldsSchema, ["$defs", "field", "properties", "value", "maxLength"]),
      (.fieldQuoteMax, fieldsSchema, ["$defs", "field", "properties", "quote", "maxLength"]),
      (.descriptionMax, draftSchema, ["properties", "draft", "maxLength"]),
      (.descriptionMax, pairsSchema, ["$defs", "quote", "maxLength"]),
    ]
    for (rule, schema, path) in limits {
      try schemas.replaceLimit(rules[rule]!, file: schema, path: path)
    }
    self.schemas = schemas
  }

  public func checkF1(_ answer: LogicJSON) -> LogicJSON {
    guard schemas.isValid(answer, schema: cardTextSchema),
          let text = answer["text"]?.text, !LogicText.isBlank(text) else { return .null }
    return .object(["proposal": .object(["text": .string(text)])])
  }

  public func checkF2(_ answer: LogicJSON, transcript: String) -> LogicJSON {
    let blank: LogicJSON = .object(["value": .string(""), "quote": .string("")])
    var checked: [String: LogicJSON] = [:]
    for name in Self.fieldNames {
      guard let field = answer[name], schemas.isValid(field, schema: fieldsSchema, definition: "field"),
            let value = field["value"]?.text, !LogicText.isBlank(value),
            let quote = field["quote"]?.text, exactQuote(transcript, quote: quote) else {
        checked[name] = blank
        continue
      }
      let matches: Bool
      switch name {
      case "date_received":
        matches = normalizedDate(value).utf16.elementsEqual(normalizedDate(quote).utf16)
      case "number":
        let number = accessionPrefix.replacingMatches(in: LogicText.trim(quote), with: "")
        matches = value.utf16.elementsEqual(number.utf16)
      default:
        matches = value.utf16.elementsEqual(quote.utf16)
      }
      if matches {
        checked[name] = field
      } else if name == "date_received", let written = onlyDate(quote),
                normalizedDate(value).utf16.elementsEqual(normalizedDate(written).utf16) {
        checked[name] = .object(["value": .string(value), "quote": .string(written)])
      } else {
        checked[name] = blank
      }
    }
    checked["donor_present"] = .bool(answer["donor_present"] == .bool(true) && !LogicText.isBlank(transcript))
    return .object(checked)
  }

  public func checkF4(_ answer: LogicJSON, fields: ApprovedFields) -> LogicJSON {
    func refusal(_ reason: String) -> LogicJSON { .object(["reason": .string(reason)]) }
    guard schemas.isValid(answer, schema: draftSchema),
          let draft = answer["draft"]?.text, !LogicText.isBlank(draft) else { return refusal("invalid_answer") }

    let input = fields.all
    let dateSources = input.map(factKey)
    let dates = facts([draft], patterns: [datePattern])
    if dates.contains(where: { date in !dateSources.contains { exactQuote($0, quote: String(decoding: date, as: UTF16.self)) } }) {
      return refusal("new_date")
    }

    let numbers = [numberPattern, writtenNumberPattern]
    if !facts(input, patterns: numbers).isSuperset(of: facts([draft], patterns: numbers)) {
      return refusal("new_number")
    }

    let inputWords = facts(input, patterns: [wordPattern])
    let newName = sentences(in: draft).contains { sentence in
      wordPattern.matchedText(in: sentence).dropFirst().contains {
        uppercase.hasMatch(in: $0) && !inputWords.contains(Array($0.lowercased().utf16))
      }
    }
    return newName ? refusal("new_name") : .object(["draft": .string(draft), "state": .string("draft")])
  }

  public func checkF5(_ answer: LogicJSON, batch: [BatchRecord]) -> LogicJSON {
    let byId = Dictionary(batch.prefix(batchMax).map { ($0.id, $0) }, uniquingKeysWith: { _, last in last })
    let pairs: [LogicJSON] = (answer["pairs"]?.array ?? []).compactMap { pair in
      guard schemas.isValid(pair, schema: pairsSchema, definition: "pair"),
            let a = pair["a"]?.text, let b = pair["b"]?.text, a != b,
            let first = byId[a], let second = byId[b],
            let quoteA = pair["quote_a"]?.text, let quoteB = pair["quote_b"]?.text,
            first.containsQuote(quoteA), second.containsQuote(quoteB),
            var candidate = pair.object else { return nil }
      candidate["kind"] = .string("candidate")
      return .object(candidate)
    }
    return .object(["pairs": .array(pairs)])
  }
}

private let wordEdge = #"[\p{L}\p{M}\p{N}]"#
private let wordStart = try! NSRegularExpression(pattern: "\\A" + wordEdge)
private let wordEnd = try! NSRegularExpression(pattern: wordEdge + "\\z")
private let wordPattern = try! NSRegularExpression(pattern: #"[\p{L}\p{N}][\p{L}\p{M}\p{N}]*"#)
private let uppercase = try! NSRegularExpression(pattern: #"\A[\p{Lu}\p{Lt}]"#)

private func exactQuote(_ source: String, quote: String) -> Bool {
  guard !LogicText.isBlank(quote) else { return false }
  let left = wordStart.hasMatch(in: quote) ? "(?<!\(wordEdge))" : ""
  let right = wordEnd.hasMatch(in: quote) ? "(?!\(wordEdge))" : ""
  let pattern = left + NSRegularExpression.escapedPattern(for: quote) + right
  return (try? NSRegularExpression(pattern: pattern).hasMatch(in: source)) == true
}

private func sentences(in text: String) -> [String] {
  let source = text as NSString
  let language = CFLocaleCreateCanonicalLanguageIdentifierFromString(nil, "en" as CFString)
  let locale = CFLocaleCreate(nil, language)
  let tokenizer = CFStringTokenizerCreate(
    nil, text as CFString, CFRange(location: 0, length: source.length),
    kCFStringTokenizerUnitSentence, locale
  )
  var sentences: [String] = []
  while CFStringTokenizerAdvanceToNextToken(tokenizer).rawValue != 0 {
    let range = CFStringTokenizerGetCurrentTokenRange(tokenizer)
    sentences.append(source.substring(with: NSRange(location: range.location, length: range.length)))
  }
  return sentences
}

private let space = "[\(LogicText.space)]"
private let monthWord = (calendarMonths + calendarMonths.map { String($0.prefix(3)) } + ["Sept"]).joined(separator: "|")
private let dayWord = "[0-9]+(?:st|nd|rd|th)?"
private let yearWord = "[0-9]{4}"
private let shortNumber = "[0-9]{1,2}"
private let dayFirst = try! NSRegularExpression(
  pattern: "\\A(?<day>\(dayWord))\(space)+(?<month>\(monthWord))\\.?\(space)+(?<year>\(yearWord))\\z",
  options: .caseInsensitive
)
private let monthFirst = try! NSRegularExpression(
  pattern: "\\A(?<month>\(monthWord))\\.?\(space)+(?<day>\(dayWord))[\(LogicText.space),]+(?<year>\(yearWord))\\z",
  options: .caseInsensitive
)
private let numericDate = try! NSRegularExpression(
  pattern: "\\A(?<year>\(yearWord))-(?<month>\(shortNumber))-(?<day>\(shortNumber))\\z"
)
private let ordinal = try! NSRegularExpression(pattern: #"(?:st|nd|rd|th)\z"#, options: .caseInsensitive)

private func normalizedDate(_ input: String) -> String {
  let text = LogicText.trim(input)
  let range = NSRange(text.startIndex..., in: text)
  guard let match = dayFirst.firstMatch(in: text, range: range)
          ?? monthFirst.firstMatch(in: text, range: range)
          ?? numericDate.firstMatch(in: text, range: range) else { return text }
  let source = text as NSString
  let month = source.substring(with: match.range(withName: "month"))
  let day = ordinal.replacingMatches(in: source.substring(with: match.range(withName: "day")), with: "")
  let year = source.substring(with: match.range(withName: "year"))
  let monthNumber = Int(month) ?? (calendarMonths.firstIndex { $0.lowercased().hasPrefix(month.lowercased()) }.map { $0 + 1 } ?? 0)
  let normalized = "\(year)-\(padDatePart(String(monthNumber)))-\(padDatePart(day))"
  return validISODate(normalized) ? normalized : text
}

private let asciiWord = "[A-Za-z0-9_]"
private let datePattern = try! NSRegularExpression(pattern: "(?<!\(asciiWord))(?:" + [
  "\(yearWord)[-/]\(shortNumber)[-/]\(shortNumber)",
  "\(shortNumber)[-/]\(shortNumber)[-/](?:\(yearWord)|[0-9]{2})",
  "\(dayWord)\(space)+(?:\(monthWord))(?:\\.?[\(LogicText.space),]+\(yearWord))?",
  "(?:\(monthWord))\\.?\(space)+(?:\(yearWord)|\(dayWord)(?:[\(LogicText.space),]+\(yearWord))?)",
].joined(separator: "|") + ")(?!\(asciiWord))", options: .caseInsensitive)
/// The one date a quote holds, as written. A model may keep the words around it: "Received 20 November 2026".
private func onlyDate(_ quote: String) -> String? {
  let found = datePattern.matchedText(in: quote)
  return found.count == 1 ? found[0] : nil
}
private let numberPattern = try! NSRegularExpression(
  pattern: #"[+\-−]?(?:\p{N}+(?:[.,/:-]\p{N}+)*|[.,]\p{N}+)(?:e[+\-]?[0-9]+)?"#, options: .caseInsensitive
)
private let numberWords = [
  "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
  "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
  "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety",
  "hundred", "thousand", "million", "billion",
  "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth",
  "tenth", "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth",
  "seventeenth", "eighteenth", "nineteenth", "twentieth", "thirtieth", "fortieth", "fiftieth",
  "sixtieth", "seventieth", "eightieth", "ninetieth",
]
private let numberWord = "(?:\(numberWords.joined(separator: "|")))"
private let writtenNumberPattern = try! NSRegularExpression(
  pattern: "(?<!\(asciiWord))\(numberWord)(?:[\(LogicText.space)-]+\(numberWord))*(?!\(asciiWord))",
  options: .caseInsensitive
)
private let factSpace = try! NSRegularExpression(pattern: space + "+")

private func factKey(_ value: String) -> String {
  factSpace.replacingMatches(in: value.lowercased(), with: " ")
}

private func facts(_ input: [String], patterns: [NSRegularExpression]) -> Set<[UInt16]> {
  var found: Set<[UInt16]> = []
  for text in input {
    for pattern in patterns {
      found.formUnion(pattern.matchedText(in: text).map { Array(factKey($0).utf16) })
    }
  }
  return found
}
