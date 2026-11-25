import SwiftUI

// MARK: Wave

/// The wave used by the top bar and the selected tab.
nonisolated struct WaveShape: Shape {
  var phase: CGFloat = 0
  var amplitude: CGFloat = 3
  var wavelength: CGFloat = 48
  /// When true the path is closed down to the bottom of the rect, to fill the area under the wave.
  var filled = false

  var animatableData: CGFloat {
    get { phase }
    set { phase = newValue }
  }

  func path(in rect: CGRect) -> Path {
    var p = Path()
    let midY = filled ? rect.minY + amplitude : rect.midY
    var x: CGFloat = 0
    p.move(to: CGPoint(x: rect.minX, y: midY + amplitude * sin(phase * 2 * .pi)))
    while x <= rect.width {
      let y = midY + amplitude * sin((x / wavelength + phase) * 2 * .pi)
      p.addLine(to: CGPoint(x: rect.minX + x, y: y))
      x += 2
    }
    if filled {
      p.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY))
      p.addLine(to: CGPoint(x: rect.minX, y: rect.maxY))
      p.closeSubpath()
    }
    return p
  }
}

/// The wave line. It drifts sideways while `moving` (one wave every 1.2 seconds) and is still when the system asks
/// for reduced motion.
struct Waterline: View {
  var color: Color = T.p.main
  var width: CGFloat = 48
  var moving = false
  @Environment(\.accessibilityReduceMotion) private var reduceMotion

  var body: some View {
    if moving && !reduceMotion {
      TimelineView(.animation) { ctx in
        let t = ctx.date.timeIntervalSinceReferenceDate
        WaveShape(phase: CGFloat((t / 1.2).truncatingRemainder(dividingBy: 1)))
          .stroke(color, style: StrokeStyle(lineWidth: T.stroke.edge, lineCap: .round))
          .frame(width: width, height: T.size.waveHeight)
      }
    } else {
      WaveShape().stroke(color, style: StrokeStyle(lineWidth: T.stroke.edge, lineCap: .round)).frame(width: width, height: T.size.waveHeight)
    }
  }
}

/// "Reading" and "Writing": the line drifts while a model works.
struct ReadingMark: View {
  var word = S.t("common.reading")

  var body: some View {
    HStack(spacing: T.pad) {
      Waterline(color: T.p.deviceChip, width: T.size.waveReading, moving: true)
      Text(word).font(T.bodyBold).foregroundStyle(T.p.text)
    }
    .accessibilityElement(children: .combine)
    .accessibilityLabel(word)
  }
}

// MARK: Buttons

enum SandbagKind { case main, second, danger }

/// The app's button: 52 high, corner radius 14. `.main` is the one filled button on a screen; `.second` and
/// `.danger` are outlined. A button that is off is never faded grey: it has a dashed outline, the raised fill and the
/// second text colour, so its shape says "off" as well as its colour.
struct SandbagButtonStyle: ButtonStyle {
  var kind: SandbagKind = .main
  /// Tight side padding, for three buttons in one row.
  var compact = false
  @Environment(\.isEnabled) private var enabled

  func makeBody(configuration: Configuration) -> some View {
    let shape = RoundedRectangle(cornerRadius: T.radius.card)
    let fill: Color = !enabled ? T.p.raised : (kind == .main ? T.p.main : T.p.surface)
    let ink: Color = !enabled ? T.p.secondOnRaised : (kind == .main ? T.p.mainText : (kind == .danger ? T.p.error : T.p.text))
    let edge: Color = !enabled ? T.p.secondOnRaised : (kind == .main ? .clear : (kind == .danger ? T.p.error.opacity(T.fade.dangerEdge) : T.p.line))
    configuration.label
      .font(T.button)
      .foregroundStyle(ink)
      .multilineTextAlignment(.center)
      .padding(.horizontal, compact ? T.space.snug : T.pad * 2)
      .padding(.vertical, T.pad)
      .frame(minHeight: T.buttonHeight)
      .frame(maxWidth: .infinity)
      .background(shape.fill(configuration.isPressed ? fill.opacity(T.fade.pressed) : fill))
      .overlay(shape.strokeBorder(edge, style: StrokeStyle(lineWidth: T.stroke.edge, dash: enabled ? [] : T.stroke.dash)))
  }
}

extension ButtonStyle where Self == SandbagButtonStyle {
  static var sandbag: SandbagButtonStyle { SandbagButtonStyle() }
  static var sandbagSecond: SandbagButtonStyle { SandbagButtonStyle(kind: .second) }
  static var sandbagDanger: SandbagButtonStyle { SandbagButtonStyle(kind: .danger) }
}

/// A text button with no fill, for "Skip", "Cancel" and the like. At least 44 points tall.
struct QuietButtonStyle: ButtonStyle {
  /// Pressed, the words keep their colour and a raised fill shows behind them (as Android's press shade): faded words
  /// were 4.02 to 1 on a card.
  static let pressedFill = T.p.raised

  func makeBody(configuration: Configuration) -> some View {
    configuration.label
      .font(T.bodyBold)
      .foregroundStyle(T.p.text)
      .padding(.horizontal, T.space.cozy)
      .frame(minWidth: T.size.touch, minHeight: T.size.touch)
      .background(RoundedRectangle(cornerRadius: T.radius.field).fill(configuration.isPressed ? Self.pressedFill : .clear))
  }
}

// MARK: Chips

/// Filled chips draw no edge. `.outlined` has no fill and a 2 point edge in the line colour, for a board that draws
/// an unfilled chip.
enum ChipKind { case device, cloud, waiting, error, plain, outlined }

/// A chip: an icon and a word in a pill (radius 14, 28 high at normal text), set in a 44 high tap area. Colour is
/// never the only sign: every chip carries words. Only an unfilled chip has an edge.
struct ChipView: View {
  var text: String
  var kind: ChipKind = .plain
  var icon: String?
  /// A chip in the page (not a header) may wrap its words over lines instead of cutting them.
  var wraps = false

  var body: some View {
    let (bg, fg): (Color, Color) = switch kind {
    case .device: (T.p.deviceChip, T.p.deviceChipText)
    case .cloud: (T.p.cloudChip, T.p.cloudChipText)
    case .waiting: (T.p.waiting, T.p.waitingText)
    case .error: (T.p.error, T.p.background)
    case .plain: (T.p.raised, T.p.text)
    case .outlined: (.clear, T.p.text)
    }
    let pill = RoundedRectangle(cornerRadius: T.radius.chip)
    HStack(spacing: T.space.chipGap) {
      if let icon { SymbolIcon(icon, scale: T.iconSize.chip) }
      Text(text).font(T.chip).lineLimit(wraps ? nil : 1).fixedSize(horizontal: false, vertical: wraps)
    }
    .foregroundStyle(fg)
    .padding(.vertical, T.space.tight)
    .padding(.leading, icon == nil ? T.space.chip : T.space.chipLead)
    .padding(.trailing, T.space.chip)
    .frame(minHeight: T.chipHeight)
    .background(pill.fill(bg))
    .overlay { if kind == .outlined { pill.strokeBorder(T.p.line, lineWidth: T.stroke.edge) } }
    .frame(minHeight: T.size.touch)
    .contentShape(Rectangle())
    .accessibilityElement(children: .combine)
  }
}

/// "On this device" (sea glass) or "In the cloud" (sky). Typed and built in values show none.
struct SourceChip: View {
  enum Side { case device, cloud, unknown }
  var side: Side

  var body: some View {
    switch side {
    case .device: ChipView(text: S.t("chip.device"), kind: .device, icon: T.icon.device)
    case .cloud: ChipView(text: S.t("chip.cloud"), kind: .cloud, icon: T.icon.cloud)
    case .unknown: ChipView(text: S.t("chip.unknown"), kind: .plain)
    }
  }
}

// MARK: Surfaces

struct CardBox<Content: View>: View {
  var raised = false
  @ViewBuilder var content: () -> Content

  var body: some View {
    content()
      .padding(T.gap)
      .frame(maxWidth: .infinity, alignment: .leading)
      .background(RoundedRectangle(cornerRadius: T.radius.surface).fill(raised ? T.p.raised : T.p.surface))
      .overlay(RoundedRectangle(cornerRadius: T.radius.surface).stroke(T.p.hair, lineWidth: T.stroke.hairline))
  }
}

/// A sand card for "Waiting for the cloud" and other waits.
struct WaitCard: View {
  var title: String
  var line: String?

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.tight) {
      Text(title).font(T.bodyBold)
      if let line { Text(line).font(T.small) }
    }
    .foregroundStyle(T.p.waitingText)
    .padding(T.gap)
    .frame(maxWidth: .infinity, alignment: .leading)
    .background(RoundedRectangle(cornerRadius: T.radius.surface).fill(T.p.waiting))
    .accessibilityElement(children: .combine)
  }
}

/// A plain error line at the place it happened, with an icon so colour is not the only sign.
struct ErrorLine: View {
  var text: String

  var body: some View {
    Label { Text(text).font(T.small) } icon: { SymbolIcon(T.icon.warning) }
      .foregroundStyle(T.p.error)
      .frame(maxWidth: .infinity, alignment: .leading)
      .accessibilityAddTraits(.isStaticText)
  }
}

/// How a section label looks: set in capitals as the shell did, or in bold sentence case as the board does.
struct SectionLook: Equatable {
  var uppercased: Bool
  var bold: Bool
}

struct SectionTitle: View {
  var text: String
  static let look = SectionLook(uppercased: false, bold: true)
  init(_ text: String) { self.text = text }

  var body: some View {
    Text(text).font(Self.look.bold ? T.label : T.small).foregroundStyle(T.p.text)
      .textCase(Self.look.uppercased ? .uppercase : nil)
      .frame(maxWidth: .infinity, alignment: .leading).accessibilityAddTraits(.isHeader)
  }
}

// MARK: Fields

struct FieldBox<Content: View>: View {
  var label: String
  var error: String?
  @ViewBuilder var content: () -> Content

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      Text(label).font(T.smallBold).foregroundStyle(T.p.secondText)
      content()
        .font(T.body)
        .foregroundStyle(T.p.text)
        .padding(.horizontal, T.gap)
        .frame(minHeight: T.size.field, alignment: .leading)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: T.radius.field).fill(T.p.surface))
        .overlay(RoundedRectangle(cornerRadius: T.radius.field).stroke(error == nil ? T.p.line : T.p.error, lineWidth: T.stroke.edge))
      if let error { ErrorLine(text: error) }
    }
  }
}

/// A text field with a hint that is never grey: the hint is the second text colour.
struct HintField: View {
  var label: String
  var hint: String
  @Binding var text: String
  var error: String?
  var keyboard: UIKeyboardType = .default
  var capitalization: TextInputAutocapitalization = .sentences

  var body: some View {
    FieldBox(label: label, error: error) {
      TextField("", text: $text, prompt: Text(hint).foregroundStyle(T.p.secondText))
        .keyboardType(keyboard)
        .textInputAutocapitalization(capitalization)
    }
  }
}

/// A horizontal row of choices. Chosen is filled with the main colour and marked with a check.
struct ChoiceRow<Value: Hashable>: View {
  var label: String
  var options: [(Value, String)]
  @Binding var selection: Value?

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      Text(label).font(T.smallBold).foregroundStyle(T.p.secondText)
      FlowLayout(spacing: T.gap) {
        ForEach(options.indices, id: \.self) { i in
          let (value, title) = options[i]
          let chosen = selection == value
          Button { selection = value } label: {
            HStack(spacing: T.space.tight) {
              if chosen { SymbolIcon(T.icon.check, scale: T.iconSize.chip) }
              Text(title).font(T.smallBold)
            }
            .foregroundStyle(chosen ? T.p.mainText : T.p.text)
            .padding(.horizontal, T.space.choice)
            .frame(minHeight: T.size.touch)
            .background(Capsule().fill(chosen ? T.p.main : T.p.surface))
            .overlay(Capsule().stroke(chosen ? Color.clear : T.p.line, lineWidth: T.stroke.hairline))
          }
          .buttonStyle(.plain)
          .accessibilityAddTraits(chosen ? .isSelected : [])
        }
      }
    }
  }
}

/// Lays children left to right and wraps them, so a row of choices never scrolls sideways or clips.
struct FlowLayout: Layout {
  var spacing: CGFloat = 12

  func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
    arrange(proposal.width ?? 320, subviews).size
  }

  func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
    let r = arrange(bounds.width, subviews)
    for (i, frame) in r.frames.enumerated() {
      subviews[i].place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
    }
  }

  private func arrange(_ width: CGFloat, _ subviews: Subviews) -> (size: CGSize, frames: [CGRect]) {
    var frames: [CGRect] = []
    var x: CGFloat = 0
    var y: CGFloat = 0
    var rowH: CGFloat = 0
    var maxW: CGFloat = 0
    for s in subviews {
      let size = s.sizeThatFits(ProposedViewSize(width: width, height: nil))
      if x > 0, x + size.width > width {
        x = 0
        y += rowH + spacing
        rowH = 0
      }
      frames.append(CGRect(origin: CGPoint(x: x, y: y), size: size))
      x += size.width + spacing
      rowH = max(rowH, size.height)
      maxW = max(maxW, min(width, x - spacing))
    }
    return (CGSize(width: maxW, height: y + rowH), frames)
  }
}

// MARK: Screen frame

/// Every screen: the palette background, the two row header (back or close with the status chips, then the large
/// title) and scrolling content. A `bar` stays pinned under the scrolling content in the bottom bar style, for the
/// main button and its reason.
struct ScreenFrame<Content: View, Bar: View>: View {
  var title: String
  var close: (() -> Void)?
  var closeLabel: String
  /// Test ids: the title's (the screen's string key) and the lead button's.
  var titleId: String?
  var closeId: String?
  /// A second way out next to Back: the register's Close, kept on its deeper screens.
  var alsoClose: (() -> Void)?
  var alsoCloseId: String?
  @ViewBuilder var content: () -> Content
  @ViewBuilder var bar: () -> Bar

  init(title: String, close: (() -> Void)? = nil, closeLabel: String = S.t("common.close"), titleId: String? = nil,
       closeId: String? = nil, alsoClose: (() -> Void)? = nil, alsoCloseId: String? = nil,
       @ViewBuilder content: @escaping () -> Content, @ViewBuilder bar: @escaping () -> Bar) {
    self.title = title
    self.close = close
    self.closeLabel = closeLabel
    self.titleId = titleId
    self.closeId = closeId
    self.alsoClose = alsoClose
    self.alsoCloseId = alsoCloseId
    self.content = content
    self.bar = bar
  }

  var body: some View {
    VStack(spacing: T.space.none) {
      Header(title: title, titleId: titleId) {
        HStack(spacing: T.space.tight) {
          if let close {
            Button(action: close) { BackLabel(text: closeLabel) }.buttonStyle(QuietButtonStyle()).accessibilityLabel(closeLabel)
              .accessibilityIdentifier(closeId ?? closeLabel)
          }
          if let alsoClose {
            Button(S.t("common.close"), action: alsoClose).buttonStyle(QuietButtonStyle())
              .accessibilityIdentifier(alsoCloseId ?? "common.close")
          }
        }
      }
      PointingScroll {
        VStack(alignment: .leading, spacing: T.gap, content: content)
          .padding(.horizontal, T.edge)
          .padding(.bottom, T.edge)
      } bar: {
        bar()
      }
    }
    .background(T.p.background.ignoresSafeArea())
  }
}

extension ScreenFrame where Bar == EmptyView {
  init(title: String, close: (() -> Void)? = nil, closeLabel: String = S.t("common.close"), titleId: String? = nil,
       closeId: String? = nil, alsoClose: (() -> Void)? = nil, alsoCloseId: String? = nil,
       @ViewBuilder content: @escaping () -> Content) {
    self.init(title: title, close: close, closeLabel: closeLabel, titleId: titleId, closeId: closeId, alsoClose: alsoClose,
              alsoCloseId: alsoCloseId, content: content, bar: { EmptyView() })
  }
}

// MARK: Bottom bar and lists

extension View {
  /// The bottom bar of a task screen: the surface colour to the bottom edge, a 1 point rule on top, 12 above and
  /// below its buttons and 16 at the sides.
  func pinnedBar() -> some View {
    padding(.horizontal, T.edge)
      .padding(.vertical, T.size.pinnedPad)
      .frame(maxWidth: .infinity)
      .background { T.p.surface.ignoresSafeArea(.container, edges: .bottom) }
      .overlay(alignment: .top) { Rectangle().fill(T.p.hair).frame(height: T.size.hairline).allowsHitTesting(false) }
  }
}

/// Rows in one card, divided by a 1 point line. Put `ListRow`s (or any rows) inside.
struct ListCard<Content: View>: View {
  @ViewBuilder var content: () -> Content

  var body: some View {
    VStack(spacing: T.space.none) {
      Group(subviews: content()) { rows in
        ForEach(Array(rows.enumerated()), id: \.offset) { index, row in
          if index > 0 { Rectangle().fill(T.p.hair).frame(height: T.size.hairline).accessibilityHidden(true) }
          row
        }
      }
    }
    .background(RoundedRectangle(cornerRadius: T.radius.surface).fill(T.p.surface))
    .overlay(RoundedRectangle(cornerRadius: T.radius.surface).strokeBorder(T.p.hair, lineWidth: T.stroke.hairline))
    .clipShape(RoundedRectangle(cornerRadius: T.radius.surface))
  }
}

/// A list row: an optional icon, the name, an optional value and a chevron. 52 high, or 64 with a detail line. The
/// value sits at the right and drops under the name when the row has no space for both.
struct ListRow: View {
  var name: String
  var value: String = ""
  var detail: String = ""
  var icon: String?
  /// The chevron that says a row opens something; an action row (an export) has none.
  var chevron = true
  var action: () -> Void

  var body: some View {
    Button(action: action) {
      HStack(spacing: T.gap) {
        if let icon { SymbolIcon(icon).foregroundStyle(T.p.text).frame(minWidth: T.size.iconColumn) }
        ViewThatFits(in: .horizontal) {
          HStack(spacing: T.gap) {
            words
            Spacer(minLength: 0)
            if !value.isEmpty { Text(value).font(T.small).foregroundStyle(T.p.secondText).fixedSize() }
          }
          VStack(alignment: .leading, spacing: T.space.hair) {
            words
            if !value.isEmpty { Text(value).font(T.small).foregroundStyle(T.p.secondText) }
          }
          .frame(maxWidth: .infinity, alignment: .leading)
        }
        if chevron { SymbolIcon(T.icon.chevronRight).foregroundStyle(T.p.secondText) }
      }
      .padding(.leading, T.space.choice)
      .padding(.trailing, T.space.menu)
      .padding(.vertical, T.space.menu)
      .frame(minHeight: detail.isEmpty ? T.size.cardRow : T.size.cardRowTall)
      .contentShape(Rectangle())
    }
    .buttonStyle(.plain)
  }

  private var words: some View {
    VStack(alignment: .leading, spacing: T.space.hair) {
      Text(name).font(T.row).foregroundStyle(T.p.text).multilineTextAlignment(.leading)
      if !detail.isEmpty { Text(detail).font(T.small).foregroundStyle(T.p.secondText).multilineTextAlignment(.leading) }
    }
  }
}

// MARK: Greyed main buttons

/// Where a greyed main button points. A screen tags a field with `.pointTarget("id")`; `go("id")` scrolls to it and
/// outlines it for a few seconds. Every `ScreenFrame` holds one, so a button reaches it through the environment.
@MainActor @Observable final class Pointer {
  var target: String?
  var tick = 0
  private var clearing: Task<Void, Never>?

  func go(_ id: String) {
    target = id
    tick += 1
    clearing?.cancel()
    clearing = Task {
      try? await Task.sleep(for: .seconds(T.pointSeconds))
      if !Task.isCancelled { target = nil }
    }
  }
}

/// A scrolling column that owns a `Pointer`, so a greyed button inside it can scroll to a field and outline it. A `bar`
/// stays pinned under the column, so a main button and its reason are in view without scrolling.
struct PointingScroll<Content: View, Bar: View>: View {
  @State private var pointer = Pointer()
  @ViewBuilder var content: () -> Content
  @ViewBuilder var bar: () -> Bar

  init(@ViewBuilder content: @escaping () -> Content, @ViewBuilder bar: @escaping () -> Bar) {
    self.content = content
    self.bar = bar
  }

  var body: some View {
    VStack(spacing: T.space.none) {
      ScrollViewReader { proxy in
        ScrollView(content: content)
          .scrollDismissesKeyboard(.interactively)
          .onChange(of: pointer.tick) { _, _ in
            if let id = pointer.target { withAnimation { proxy.scrollTo(id, anchor: .center) } }
          }
      }
      if Bar.self != EmptyView.self { bar().pinnedBar() }
    }
    .environment(pointer)
  }
}

extension PointingScroll where Bar == EmptyView {
  init(@ViewBuilder content: @escaping () -> Content) { self.init(content: content, bar: { EmptyView() }) }
}

/// The field or row a greyed button points to: it can be scrolled to and, once pointed at, wears an outline.
struct PointTarget: ViewModifier {
  let id: String
  @Environment(Pointer.self) private var pointer: Pointer?

  func body(content: Content) -> some View {
    content
      .id(id)
      .overlay {
        if pointer?.target == id {
          RoundedRectangle(cornerRadius: T.radius.field).stroke(T.p.focus, lineWidth: T.stroke.edge)
            .padding(-T.space.snug).allowsHitTesting(false)
            .accessibilityElement().accessibilityLabel(id).accessibilityIdentifier("\(id).outline")
        }
      }
  }
}

extension View {
  func pointTarget(_ id: String) -> some View { modifier(PointTarget(id: id)) }
}

/// What a tap on a greyed main button, or on its reason, does: scroll to and outline a field, or open another screen.
enum Fix {
  case point(String)
  case open(() -> Void)
}

/// A main button that is never greyed without a word. `why` names what is missing and sits right under the button; with
/// a `fix`, a tap on the greyed button or on the reason goes to that place. `busy` is for an app that is working: labelled
/// progress words and no tap target.
struct MainButton: View {
  var title: String
  var icon: String?
  var id: String
  var why: String?
  var fix: Fix?
  var busy: String?
  /// Greyed without words of its own because another control on the screen already shows the progress words.
  var held = false
  var kind: SandbagKind = .main
  var action: () -> Void
  @Environment(Pointer.self) private var pointer: Pointer?

  private func go() {
    switch fix {
    case let .point(target): pointer?.go(target)
    case let .open(open): open()
    case nil: break
    }
  }

  var body: some View {
    VStack(alignment: .leading, spacing: T.space.snug) {
      Button(action: action) {
        if let icon { Label { Text(title) } icon: { SymbolIcon(icon) } } else { Text(title) }
      }
        .buttonStyle(SandbagButtonStyle(kind: kind))
        .disabled(why != nil || busy != nil || held)
        .accessibilityIdentifier(id)
        .overlay {
          if busy == nil, why != nil, fix != nil { Color.clear.contentShape(Rectangle()).onTapGesture(perform: go).accessibilityHidden(true) }
        }
      if let busy {
        ReadingMark(word: busy).accessibilityIdentifier("\(id).busy")
      } else if let why {
        if fix != nil {
          Button(action: go) {
            HStack(spacing: T.pad) {
              Text(why).multilineTextAlignment(.leading)
              SymbolIcon(T.icon.chevronRight)
            }
            .font(T.small).foregroundStyle(T.p.text)
            .frame(maxWidth: .infinity, minHeight: T.size.touch, alignment: .leading)
            .contentShape(Rectangle())
          }
          .buttonStyle(.plain).accessibilityIdentifier("\(id).why")
        } else {
          Text(why).font(T.small).foregroundStyle(T.p.text).accessibilityIdentifier("\(id).why")
        }
      }
    }
  }
}

/// Two controls side by side, in equal halves, when each one's words fit in its half; else one above the other.
/// A label is never broken inside a word to make them fit.
struct ButtonPair<A: View, B: View>: View {
  @ViewBuilder var first: A
  @ViewBuilder var second: B

  var body: some View {
    EqualPair(gap: T.gap) { first; second }
  }
}

/// Controls in equal shares of the row when the widest one's words fit in its share; else one above the other.
struct ButtonRow<Content: View>: View {
  var gap: CGFloat = T.gap
  @ViewBuilder var content: () -> Content

  var body: some View { EqualPair(gap: gap) { content() } }
}

struct EqualPair: Layout {
  var gap: CGFloat

  private func sideBySide(_ width: CGFloat, _ views: Subviews) -> Bool {
    guard views.count >= 2 else { return false }
    let widest = views.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
    return widest * CGFloat(views.count) + gap * CGFloat(views.count - 1) <= width
  }

  func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
    guard subviews.count >= 2 else { return subviews.first?.sizeThatFits(proposal) ?? .zero }
    let ideal = subviews.map { $0.sizeThatFits(.unspecified).width }
    let width = proposal.width ?? (ideal.reduce(0, +) + gap * CGFloat(subviews.count - 1))
    if sideBySide(width, subviews) {
      let each = (width - gap * CGFloat(subviews.count - 1)) / CGFloat(subviews.count)
      let height = subviews.map { $0.sizeThatFits(ProposedViewSize(width: each, height: nil)).height }.max() ?? 0
      return CGSize(width: width, height: height)
    }
    let heights = subviews.map { $0.sizeThatFits(ProposedViewSize(width: width, height: nil)).height }
    return CGSize(width: width, height: heights.reduce(0, +) + gap * CGFloat(subviews.count - 1))
  }

  func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
    guard subviews.count >= 2 else { subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size)); return }
    if sideBySide(bounds.width, subviews) {
      let each = (bounds.width - gap * CGFloat(subviews.count - 1)) / CGFloat(subviews.count)
      for (index, view) in subviews.enumerated() {
        view.place(at: CGPoint(x: bounds.minX + CGFloat(index) * (each + gap), y: bounds.minY),
                   proposal: ProposedViewSize(width: each, height: bounds.height))
      }
    } else {
      var y = bounds.minY
      for view in subviews {
        let h = view.sizeThatFits(ProposedViewSize(width: bounds.width, height: nil)).height
        view.place(at: CGPoint(x: bounds.minX, y: y), proposal: ProposedViewSize(width: bounds.width, height: h))
        y += h + gap
      }
    }
  }
}
