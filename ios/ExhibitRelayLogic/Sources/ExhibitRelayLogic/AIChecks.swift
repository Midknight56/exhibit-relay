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
    checkCardFields(answer, transcript: transcript, numberSource: accessionEvidence(transcript))
  }

  public func checkDeviceF2(_ answer: LogicJSON, transcript: String) -> LogicJSON {
    let numberSource = accessionEvidence(transcript)
    let original = checkCardFields(answer, transcript: transcript, numberSource: transcript)["number"]
    let submitted = answer["number"]
    let wasProposed = submitted?["value"]?.text?.isEmpty == false || submitted?["quote"]?.text?.isEmpty == false
    let canRecover = original?["value"]?.text?.isEmpty == false || !wasProposed
    let codes = labelledAccessions(in: numberSource)
    let number: LogicJSON?
    if codes.count == 1, canRecover, let code = codes.first {
      number = original?["value"]?.text?.utf16.elementsEqual(code.utf16) == true
        ? original : .object(["value": .string(code), "quote": .string(code)])
    } else if codes.isEmpty, let quote = original?["quote"]?.text,
              exactQuote(datePattern.replacingMatches(in: transcript, with: " "), quote: quote) {
      number = original
    } else {
      number = nil
    }
    var supplied = answer.object ?? [:]
    supplied["number"] = number
    return checkCardFields(.object(supplied), transcript: transcript, numberSource: numberSource)
  }

  private func checkCardFields(_ answer: LogicJSON, transcript: String, numberSource: String) -> LogicJSON {
    let blank: LogicJSON = .object(["value": .string(""), "quote": .string("")])
    var checked: [String: LogicJSON] = [:]
    for name in Self.fieldNames {
      let isNumber = name == "number"
      guard let field = answer[name], schemas.isValid(field, schema: fieldsSchema, definition: "field"),
            let value = field["value"]?.text, !LogicText.isBlank(value),
            let quote = field["quote"]?.text,
            exactQuote(isNumber ? numberSource : transcript, quote: quote, wholeCode: isNumber) else {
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
    func words(_ text: String) -> String { wordPattern.matchedText(in: text).joined(separator: " ") }
    guard schemas.isValid(answer, schema: draftSchema),
          let original = answer["draft"]?.text, !LogicText.isBlank(original) else { return refusal("invalid_answer") }

    let pieces = draftPieces(in: original)
    let kept = pieces.filter { !fieldNamesOnly.hasMatch(in: words($0)) }
    let removedFieldName = kept.count != pieces.count
    let draft = removedFieldName ? LogicText.trim(kept.joined()) : original
    let draftWords = words(draft)
    let input = fields.all
    if (removedFieldName && draftWords.isEmpty) || fieldNamesOnly.hasMatch(in: draftWords) || input.allSatisfy(LogicText.isBlank) {
      return refusal("invalid_answer")
    }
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
private let fieldNamesOnly = try! NSRegularExpression(
  pattern: #"\A(?:(?:number|object name|date received|description|location note)(?: |\z))+\z"#,
  options: .caseInsensitive
)
private let uppercase = try! NSRegularExpression(pattern: #"\A[\p{Lu}\p{Lt}]"#)

private func exactQuote(_ source: String, quote: String, wholeCode: Bool = false) -> Bool {
  guard !LogicText.isBlank(quote) else { return false }
  let leftEdge = wholeCode ? "(?<!\(wordEdge))(?<!\(wordEdge)\\|)" : "(?<!\(wordEdge))"
  let rightEdge = wholeCode ? "\(wordEdge)|\\|\(wordEdge)" : wordEdge
  let left = wordStart.hasMatch(in: quote) ? leftEdge : ""
  let right = wordEnd.hasMatch(in: quote) ? "(?!\(rightEdge))" : ""
  let pattern = left + NSRegularExpression.escapedPattern(for: quote) + right
  return (try? NSRegularExpression(pattern: pattern).hasMatch(in: source)) == true
}

private let nonAccession = try! NSRegularExpression(
  pattern: #"(?<!\#(asciiWord))(?:packing[ \t]+slip|not[ \t]+(?:accessioned|(?:an?[ \t]+|the[ \t]+)?accession(?:[ \t]+(?:number|no\.?))?)|crossed[ \t]+out)(?!\#(asciiWord))|(?:\A|[ \t]{2,}|[\u2022|])[ \t]*(?:received|recieved|rec['\u2019]?d|recv\.?|receipt(?:[ \t]+date)?)(?=[ \t:]|\z)"#,
  options: .caseInsensitive
)
private let accessionDivider = try! NSRegularExpression(pattern: #"[;\r\n\u0085\u2028\u2029]|[ \t]+\|[ \t]+"#)
private let accessionLabel = try! NSRegularExpression(
  pattern: #"(?:\A|[|;\r\n]|[ \t]{2,})[ \t]*(?:(?:accession[ \t]+)?no\.|accession(?:[ \t]+number)?[ \t]*:|cat\.|#)[ \t]*((?:[A-Z]{1,8}[ \t]+)?[A-Z0-9]+(?:[./|-][A-Z0-9]+)*)(?![\p{L}\p{M}\p{N}_./-]|\|\#(wordEdge))"#,
  options: .caseInsensitive
)

private func accessionEvidence(_ transcript: String) -> String {
  let source = transcript as NSString
  let range = NSRange(location: 0, length: source.length)
  let dividers = accessionDivider.matches(in: transcript, range: range).map(\.range)
  var start = 0
  var evidence = ""
  for divider in dividers + [NSRange(location: source.length, length: 0)] {
    let part = source.substring(with: NSRange(location: start, length: divider.location - start))
    evidence += nonAccession.hasMatch(in: part) ? "\n" : part
    evidence += source.substring(with: divider)
    start = NSMaxRange(divider)
  }
  return evidence
}

private func labelledAccessions(in evidence: String) -> [String] {
  let source = evidence as NSString
  let range = NSRange(location: 0, length: source.length)
  var seen: Set<[UInt16]> = []
  return accessionLabel.matches(in: evidence, range: range).compactMap { match in
    let code = source.substring(with: match.range(at: 1))
    guard code.utf8.contains(where: { (48...57).contains($0) }), onlyDate(code) == nil,
          seen.insert(Array(code.utf16)).inserted else { return nil }
    return code
  }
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
private let draftSentenceBreak = try! NSRegularExpression(pattern: "(?<=[.!?])(?=\(space))")

private func draftPieces(in draft: String) -> [String] {
  let source = draft as NSString
  let range = NSRange(location: 0, length: source.length)
  let boundaries = draftSentenceBreak.matches(in: draft, range: range).map { $0.range.location }
  return zip([0] + boundaries, boundaries + [source.length]).map { start, end in
    source.substring(with: NSRange(location: start, length: end - start))
  }
}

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
