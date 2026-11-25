import SwiftUI

/// One line of an index card: its words, with the words a field came from marked, or a donor line (kept on this phone).
struct IndexLine: Identifiable {
  let id: Int
  var words: AttributedString
  var donor = false
}

/// The card text as a manila index card: typewriter lines on ruled lines, each line one rule high. A donor line has the
/// device tint and a lock, so it is clear what stays on the phone.
struct IndexCard: View {
  var lines: [IndexLine]
  @ScaledMetric(relativeTo: .body) private var lineHeight: CGFloat = 17 * 1.7

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.none) {
      ForEach(lines) { line in row(line) }
    }
    .padding(EdgeInsets(top: T.gap, leading: T.space.choice, bottom: T.space.choice, trailing: T.space.choice))
    .frame(maxWidth: .infinity, alignment: .leading)
    .background(RoundedRectangle(cornerRadius: T.radius.tile).fill(T.p.tagPaper))
    .shadow(color: T.p.tagInk.opacity(0.25), radius: 0, x: 0, y: 1)
    // The card reads as one block of words ("2026.14.3. Brass ship compass. ..."), not a bare number on its own.
    .accessibilityElement(children: .ignore)
    .accessibilityLabel(lines.map { String($0.words.characters) }.joined(separator: ". "))
    .accessibilityIdentifier("card_review.index_card")
  }

  private func row(_ line: IndexLine) -> some View {
    HStack(alignment: .center, spacing: T.space.cozy) {
      Text(line.words).font(T.typed).foregroundStyle(T.p.tagInk).textSelection(.enabled)
      if line.donor { SymbolIcon(T.icon.lock, scale: T.iconSize.chip).foregroundStyle(T.p.tagInk) }
      Spacer(minLength: 0)
    }
    .frame(minHeight: lineHeight, alignment: .leading)
    .background(line.donor ? T.p.tagDevice : .clear)
    .overlay(alignment: .bottom) { T.p.tagInk.opacity(0.22).frame(height: T.stroke.hairline) }
    .accessibilityElement(children: .combine)
  }
}
