import SwiftUI

/// The accession tag's measures, in points, as the board draws it: a string ring, a manila paper with a pointed end
/// that runs under the ring, a dot and the number. The object name under it starts where the number does.
nonisolated enum TagMetrics {
  static let ring: CGFloat = 14
  /// How far the paper runs under the ring (the paper starts `ring - underRing` = 4 in).
  static let underRing: CGFloat = 10
  static let point: CGFloat = 10
  static let dot: CGFloat = 7
  static let dotGap: CGFloat = 8
  static let padTop: CGFloat = 6
  static let padLead: CGFloat = 16
  static let padTrail: CGFloat = 12
  static let padBottom: CGFloat = 4
  static let ringLine: CGFloat = 1.5
  static let ringLineDuplicate: CGFloat = 2

  /// The role behind the ring's stroke where the ring overlaps the paper. The paper itself, or a punched hole in the
  /// colour of the surface.
  static let ringBackingRole = "surface"

  /// Where the number starts, from the ring's left edge: 4 + 16 + 7 + 8 = 35.
  static var numberInset: CGFloat { ring - underRing + padLead + dot + dotGap }
}

/// The paper's outline: a pointed left end (the string hole's side), square on the right.
nonisolated struct TagShape: Shape {
  func path(in rect: CGRect) -> Path {
    var p = Path()
    p.move(to: CGPoint(x: TagMetrics.point, y: 0))
    p.addLine(to: CGPoint(x: rect.maxX, y: 0))
    p.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY))
    p.addLine(to: CGPoint(x: TagMetrics.point, y: rect.maxY))
    p.addLine(to: CGPoint(x: 0, y: rect.midY))
    p.closeSubpath()
    return p
  }
}

/// A record's number on its string tag, with the object name under it. A duplicate has an oxblood ring.
struct TagView: View {
  var number: String
  var name: String?
  var duplicate = false
  /// A second tag on the same string: the string comes down from the tag above, this many points above this ring.
  var stringUp: CGFloat?

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.tight) {
      ZStack(alignment: .leading) {
        paper.padding(.leading, TagMetrics.ring - TagMetrics.underRing)
        ring
      }
      .background { string }
      if let name {
        Text(name).font(T.objectName).foregroundStyle(T.p.text)
          .padding(.leading, TagMetrics.numberInset)
          .modifier(TagProbe(id: "tag.name"))
      }
    }
    .accessibilityElement(children: .combine)
    .accessibilityLabel([S.t("field.number"), S.t("object.number_tag", ["number": number]), name].compactMap { $0 }.joined(separator: ", "))
  }

  /// The string from the tag above to this ring's centre; the ring covers its end.
  @ViewBuilder private var string: some View {
    if let up = stringUp {
      GeometryReader { g in
        Rectangle().fill(T.p.duplicate)
          .frame(width: TagMetrics.ringLineDuplicate, height: up + g.size.height / 2)
          .position(x: TagMetrics.ring / 2, y: g.size.height / 2 - (up + g.size.height / 2) / 2)
      }
      .accessibilityHidden(true)
    }
  }

  private var ring: some View {
    Circle()
      .strokeBorder(duplicate ? T.p.duplicate : T.p.line, lineWidth: duplicate ? TagMetrics.ringLineDuplicate : TagMetrics.ringLine)
      .background(Circle().fill(T.p.surface))
      .frame(width: TagMetrics.ring, height: TagMetrics.ring)
      .modifier(TagProbe(id: "tag.ring"))
      .accessibilityHidden(true)
  }

  private var paper: some View {
    HStack(spacing: TagMetrics.dotGap) {
      Circle().fill(T.p.tagInk).opacity(0.5).frame(width: TagMetrics.dot, height: TagMetrics.dot)
      Text(number).font(T.tag).foregroundStyle(T.p.tagInk).fixedSize(horizontal: false, vertical: true)
        .modifier(TagProbe(id: "tag.number"))
    }
    .padding(EdgeInsets(top: TagMetrics.padTop, leading: TagMetrics.padLead, bottom: TagMetrics.padBottom, trailing: TagMetrics.padTrail))
    .background(TagShape().fill(T.p.tagPaper).modifier(TagProbe(id: "tag.paper")))
  }
}

/// The tag and row test screens read each part's frame by id; no other screen exposes them.
struct TagProbe: ViewModifier {
  let id: String

  func body(content: Content) -> some View {
    #if DEBUG
    if ShellTestScenario.launched == .tagRows || ShellTestScenario.launched == .rowRows {
      content.accessibilityElement(children: .ignore).accessibilityIdentifier(id).accessibilityLabel(id)
    } else {
      content
    }
    #else
    content
    #endif
  }
}
