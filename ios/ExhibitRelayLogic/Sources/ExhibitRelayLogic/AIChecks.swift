import CoreFoundation
import Foundation
import NaturalLanguage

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
    let original = checkCardFields(answer, transcript: transcript, numberSource: transcript)
    func canRecover(_ name: String) -> Bool {
      let submitted = answer[name]
      let wasProposed = submitted?["value"]?.text?.isEmpty == false || submitted?["quote"]?.text?.isEmpty == false
      return original[name]?["value"]?.text?.isEmpty == false || !wasProposed
    }

    let codes = labelledAccessions(in: numberSource)
    let originalNumber = original["number"]
    let number: LogicJSON?
    if codes.count == 1, canRecover("number"), let code = codes.first {
      number = originalNumber?["value"]?.text?.utf16.elementsEqual(code.utf16) == true
        ? originalNumber : quotedField(code, quote: code)
    } else if codes.isEmpty, let quote = originalNumber?["quote"]?.text,
              exactQuote(foldCardWhitespace(datePattern.replacingMatches(in: transcript, with: " ")),
                         quote: foldCardWhitespace(quote)) {
      number = originalNumber
    } else {
      number = nil
    }

    let originalDate = original["date_received"]
    let date: LogicJSON?
    if let quote = originalDate?["quote"]?.text, let written = onlyDate(quote), !isAmbiguousSlashDate(written) {
      date = written.utf16.elementsEqual(quote.utf16) ? originalDate : quotedField(written, quote: written)
    } else if canRecover("date_received"), let received = labelledReceiptDate(in: transcript) {
      date = quotedField(received, quote: received)
    } else {
      date = nil
    }

    var supplied = answer.object ?? [:]
    supplied["number"] = number
    supplied["date_received"] = date
    return checkCardFields(.object(supplied), transcript: transcript, numberSource: numberSource)
  }

  private func checkCardFields(_ answer: LogicJSON, transcript: String, numberSource: String) -> LogicJSON {
    let blank = quotedField("", quote: "")
    let fieldEvidence = foldCardWhitespace(transcript)
    let numberEvidence = foldCardWhitespace(numberSource)
    var checked: [String: LogicJSON] = [:]
    for name in Self.fieldNames {
      checked[name] = blank
      let isNumber = name == "number"
      guard let field = answer[name], schemas.isValid(field, schema: fieldsSchema, definition: "field"),
            let value = field["value"]?.text, let quote = field["quote"]?.text else { continue }
      let foldedValue = foldCardWhitespace(value)
      guard !LogicText.isBlank(foldedValue) else { continue }
      let exact = exactQuote(isNumber ? numberSource : transcript, quote: quote, wholeCode: isNumber)
      let foldedQuote = foldCardWhitespace(quote)
      guard exact || exactQuote(isNumber ? numberEvidence : fieldEvidence, quote: foldedQuote, wholeCode: isNumber)
      else { continue }

      switch name {
      case "date_received":
        guard let date = normalizedDate(value) else { continue }
        if normalizedDate(quote)?.utf16.elementsEqual(date.utf16) == true {
          checked[name] = field
        } else if let written = onlyDate(quote), normalizedDate(written)?.utf16.elementsEqual(date.utf16) == true {
          checked[name] = quotedField(value, quote: written)
        }
      case "number":
        let number = accessionPrefix.replacingMatches(in: LogicText.trim(quote), with: "")
        if value.utf16.elementsEqual(number.utf16) { checked[name] = field }
      default:
        guard foldedValue.utf16.elementsEqual(foldedQuote.utf16) else { continue }
        checked[name] = exact && value.utf16.elementsEqual(quote.utf16)
          ? field : quotedField(foldedValue, quote: quote)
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
    func isUnsupportedCapitalizedWord(_ word: String) -> Bool {
      uppercase.hasMatch(in: word) && !inputWords.contains(Array(word.lowercased().utf16))
    }
    let newName = sentences(in: draft).contains { sentence in
      let words = wordPattern.matchedText(in: sentence)
      if words.dropFirst().contains(where: isUnsupportedCapitalizedWord) { return true }
      guard let first = words.first, isUnsupportedCapitalizedWord(first) else { return false }
      // Regular sentence capitalization is common even when a description starts with a new word.
      let tagger = NLTagger(tagSchemes: [.nameType])
      tagger.string = sentence
      tagger.setLanguage(.english, range: sentence.startIndex..<sentence.endIndex)
      guard let start = sentence.range(of: first)?.lowerBound else { return false }
      let tag = tagger.tag(at: start, unit: .word, scheme: .nameType).0
      return tag == .personalName || tag == .placeName || tag == .organizationName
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

private func quotedField(_ value: String, quote: String) -> LogicJSON {
  .object(["value": .string(value), "quote": .string(quote)])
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
    guard code.utf8.contains(where: { (48...57).contains($0) }), onlyDate(code, pattern: datePattern) == nil,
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

private func normalizedDate(_ input: String) -> String? {
  let text = LogicText.trim(input)
  if let dotted = dottedDateAsISO(text) {
    return validISODate(dotted) ? dotted : nil
  }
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
private let dateParts = [
  "\(yearWord)[-/]\(shortNumber)[-/]\(shortNumber)",
  "\(shortNumber)[-/]\(shortNumber)[-/](?:\(yearWord)|[0-9]{2})",
  "\(dayWord)\(space)+(?:\(monthWord))(?:\\.?[\(LogicText.space),]+\(yearWord))?",
  "(?:\(monthWord))\\.?\(space)+(?:\(yearWord)|\(dayWord)(?:[\(LogicText.space),]+\(yearWord))?)",
]
private func dateRegex(_ parts: [String]) -> NSRegularExpression {
  let alternatives = parts.joined(separator: "|")
  return try! NSRegularExpression(pattern: "(?<!\(asciiWord))(?:\(alternatives))(?!\(asciiWord))",
                                  options: .caseInsensitive)
}
private let datePattern = dateRegex(dateParts)
private let receivedDatePattern = dateRegex(dateParts + ["(?<![0-9]\\.)\(dottedDateText)(?!\\.[0-9])"])

/// The one date a quote holds, as written. A model may keep the words around it: "Received 20 November 2026".
private func onlyDate(_ quote: String, pattern: NSRegularExpression = receivedDatePattern) -> String? {
  let found = pattern.matchedText(in: quote)
  guard found.count == 1, let written = found.first else { return nil }
  if let dotted = dottedDateAsISO(written), !validISODate(dotted) { return nil }
  return written
}

private let receivedLabel = try! NSRegularExpression(
  pattern: #"(?:\A|[|;\r\n]|[ \t]{2,})[ \t]*(?:received|rec['\u2019]?d)[ \t:]+([^\r\n;|]+?)(?=[ \t]{2,}|[|;\r\n]|\z)"#,
  options: .caseInsensitive
)
private let yearFirstSlash = try! NSRegularExpression(
  pattern: "\\A\(yearWord)/\(shortNumber)/\(shortNumber)\\z"
)
private let yearLastSlash = try! NSRegularExpression(
  pattern: "\\A\(shortNumber)/\(shortNumber)/[0-9]{2,4}\\z"
)

private func isAmbiguousSlashDate(_ text: String) -> Bool {
  let parts = text.split(separator: "/")
  if yearFirstSlash.hasMatch(in: text) {
    return parts.suffix(2).compactMap { Int($0) }.allSatisfy { $0 <= calendarMonths.count }
  }
  if yearLastSlash.hasMatch(in: text) {
    return parts.prefix(2).compactMap { Int($0) }.allSatisfy { $0 <= calendarMonths.count }
  }
  return false
}

private func labelledReceiptDate(in transcript: String) -> String? {
  let source = transcript as NSString
  let range = NSRange(location: 0, length: source.length)
  let dates = Set(receivedLabel.matches(in: transcript, range: range).compactMap { match -> String? in
    let text = LogicText.trim(source.substring(with: match.range(at: 1)))
    return onlyDate(text) == text && !isAmbiguousSlashDate(text) ? text : nil
  })
  return dates.count == 1 ? dates.first : nil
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
