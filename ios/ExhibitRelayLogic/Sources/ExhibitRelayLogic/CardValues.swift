import Foundation

private let writtenDate = try! NSRegularExpression(
  pattern: "\\A([0-9]{1,2})[\(LogicText.space)]+([A-Za-z]+)[\(LogicText.space)]+([0-9]{4})\\z"
)
private let receivedPrefix = try! NSRegularExpression(
  pattern: "\\AReceived[\(LogicText.space)]+", options: .caseInsensitive
)
let accessionPrefix = try! NSRegularExpression(
  pattern: "\\A(?:No\\.|#)[\(LogicText.space)]*", options: .caseInsensitive
)
private let accession = try! NSRegularExpression(pattern: #"\A[A-Za-z0-9]+(?:[./-][A-Za-z0-9]+)*\z"#)
private let digit = try! NSRegularExpression(pattern: "[0-9]")
private let isoDate = try! NSRegularExpression(pattern: #"\A[0-9]{4}-[0-9]{2}-[0-9]{2}\z"#)
let dottedDateText = #"[0-9]{4}\.[0-9]{2}\.[0-9]{2}"#
private let dottedDate = try! NSRegularExpression(pattern: "\\A\(dottedDateText)\\z")
private let whitespace = try! NSRegularExpression(pattern: "[\(LogicText.space)]")
private let cardWhitespace = try! NSRegularExpression(pattern: "[\(LogicText.space)\\u0085]+")
private let cardWord = try! NSRegularExpression(pattern: #"[\p{L}\p{M}\p{N}_]"#)

let calendarMonths = [
  "January", "February", "March", "April", "May", "June", "July", "August", "September",
  "October", "November", "December",
]

func validISODate(_ text: String) -> Bool {
  guard isoDate.hasMatch(in: text) else { return false }
  let parts = text.split(separator: "-").compactMap { Int($0) }
  let year = parts[0], month = parts[1], day = parts[2]
  guard (1...12).contains(month), day >= 1 else { return false }
  let leap = year.isMultiple(of: 4) && (!year.isMultiple(of: 100) || year.isMultiple(of: 400))
  let days = [31, leap ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]
  return day <= days[month - 1]
}

func padDatePart(_ part: String) -> String {
  part.utf8.count == 1 ? "0" + part : part
}

func dottedDateAsISO(_ text: String) -> String? {
  guard dottedDate.hasMatch(in: text) else { return nil }
  return text.replacingOccurrences(of: ".", with: "-")
}

func foldCardWhitespace(_ text: String) -> String {
  cardWhitespace.replacingMatches(in: text, with: " ")
}

private func dateText(_ text: String) -> String? {
  let date = receivedPrefix.replacingMatches(in: text, with: "")
  if isoDate.hasMatch(in: date) { return date }
  if let dotted = dottedDateAsISO(date) { return dotted }
  guard let match = writtenDate.firstMatch(in: date, range: NSRange(date.startIndex..., in: date)) else { return nil }
  let source = date as NSString
  let name = source.substring(with: match.range(at: 2))
  guard let index = calendarMonths.firstIndex(where: { $0.lowercased() == name.lowercased() }) else { return nil }
  let day = source.substring(with: match.range(at: 1))
  let year = source.substring(with: match.range(at: 3))
  return "\(year)-\(padDatePart(String(index + 1)))-\(padDatePart(day))"
}

private func sameNumber(_ value: String, _ quote: String) -> Bool {
  let withoutPrefix = accessionPrefix.replacingMatches(in: quote, with: "")
  let compactValue = whitespace.replacingMatches(in: value, with: "")
  let compactQuote = whitespace.replacingMatches(in: withoutPrefix, with: "")
  guard accession.hasMatch(in: compactValue), accession.hasMatch(in: compactQuote) else { return false }
  // Unprefixed words are not evidence for an accession number.
  if withoutPrefix == quote, !digit.hasMatch(in: compactValue + compactQuote) { return false }
  return normalise(value) == normalise(withoutPrefix)
}

private func containsCardQuote(_ transcript: String, _ quote: String) -> Bool {
  let source = transcript as NSString
  let wanted = quote as NSString
  // The register checks the UTF16 code units next to the literal quote.
  func word(_ text: NSString, _ index: Int) -> Bool {
    guard let scalar = UnicodeScalar(text.character(at: index)) else { return false }
    return cardWord.hasMatch(in: String(scalar))
  }
  let startsWithWord = word(wanted, 0)
  let endsWithWord = word(wanted, wanted.length - 1)
  var start = 0
  while start <= source.length - wanted.length {
    let match = source.range(of: quote, options: .literal, range: NSRange(location: start, length: source.length - start))
    guard match.location != NSNotFound else { return false }
    let end = NSMaxRange(match)
    let cutsStart = startsWithWord && match.location > 0 && word(source, match.location - 1)
    let cutsEnd = endsWithWord && end < source.length && word(source, end)
    if !cutsStart && !cutsEnd { return true }
    start = match.location + 1
  }
  return false
}

extension DomainLogic {
  public func checkField(_ transcript: String, field: CardField) -> CardField {
    let blank = CardField(value: "", quote: "")
    let (value, quote) = (field.value, field.quote)
    guard !LogicText.isBlank(value), !LogicText.isBlank(quote),
          value.unicodeScalars.count <= limit(.cardFieldValueMax),
          quote.unicodeScalars.count <= limit(.cardFieldQuoteMax) else { return blank }

    let exact = containsCardQuote(transcript, quote)
    let foldedQuote = foldCardWhitespace(quote)
    guard exact || (!LogicText.isBlank(foldedQuote) && containsCardQuote(foldCardWhitespace(transcript), foldedQuote))
    else { return blank }
    if exact && value.utf16.elementsEqual(quote.utf16) { return field }
    let foldedValue = foldCardWhitespace(value)
    if !LogicText.isBlank(foldedValue), foldedValue.utf16.elementsEqual(foldedQuote.utf16) {
      return CardField(value: foldedValue, quote: quote)
    }
    if accessionPrefix.hasMatch(in: quote) { return sameNumber(value, quote) ? field : blank }
    let quotedDate = dateText(quote)
    let valueDate = dateText(value)
    if quotedDate != nil || valueDate != nil {
      guard let quotedDate, quotedDate == valueDate, validISODate(quotedDate) else { return blank }
      return field
    }
    return sameNumber(value, quote) ? field : blank
  }
}
