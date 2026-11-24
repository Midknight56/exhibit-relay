import Foundation

public struct SettingsRecord: Codable, Equatable, Sendable {
  public var id: String
  public var pattern: String
  public var createdAt: String
  public var updatedAt: String
  public var revision: Int

  public init(id: String, pattern: String, createdAt: String, updatedAt: String, revision: Int) {
    self.id = id
    self.pattern = pattern
    self.createdAt = createdAt
    self.updatedAt = updatedAt
    self.revision = revision
  }

  enum CodingKeys: String, CodingKey {
    case id, pattern, revision
    case createdAt = "created_at"
    case updatedAt = "updated_at"
  }
}

public struct CardField: Codable, Equatable, Sendable {
  public var value: String
  public var quote: String

  public init(value: String, quote: String) {
    self.value = value
    self.quote = quote
  }
}

public struct CardFields: Codable, Equatable, Sendable {
  public var number: CardField
  public var objectName: CardField
  public var dateReceived: CardField
  public var description: CardField
  public var locationNote: CardField

  public init(
    number: CardField, objectName: CardField, dateReceived: CardField, description: CardField, locationNote:
    CardField
  ) {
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

  public var all: [CardField] { [number, objectName, dateReceived, description, locationNote] }
}

public struct CardRecord: Codable, Equatable, Sendable {
  public var id: String
  public var transcript: String
  public var fields: CardFields
  public var donorPresent: Bool
  public var state: CardState
  public var side: Side
  public var model: String?
  public var at: String
  public var createdAt: String
  public var updatedAt: String
  public var revision: Int
  public var photoLocalId: String?
  public var image: String?
  public var picture: String?
  public var donorText: String?

  public init(
    id: String, transcript: String, fields: CardFields, donorPresent: Bool, state: CardState, side: Side,
    model: String?, at: String, createdAt: String, updatedAt: String, revision: Int, photoLocalId: String? =
    nil, image: String? = nil, picture: String? = nil, donorText: String? = nil
  ) {
    self.id = id
    self.transcript = transcript
    self.fields = fields
    self.donorPresent = donorPresent
    self.state = state
    self.side = side
    self.model = model
    self.at = at
    self.createdAt = createdAt
    self.updatedAt = updatedAt
    self.revision = revision
    self.photoLocalId = photoLocalId
    self.image = image
    self.picture = picture
    self.donorText = donorText
  }

  enum CodingKeys: String, CodingKey {
    case id, transcript, fields, state, side, model, at, revision, image, picture
    case donorPresent = "donor_present"
    case createdAt = "created_at"
    case updatedAt = "updated_at"
    case photoLocalId = "photo_local_id"
    case donorText = "donor_text"
  }

  public init(from decoder: Decoder) throws {
    let fields = try decoder.container(keyedBy: CodingKeys.self)
    id = try fields.decode(String.self, forKey: .id)
    transcript = try fields.decode(String.self, forKey: .transcript)
    self.fields = try fields.decode(CardFields.self, forKey: .fields)
    donorPresent = try fields.decode(Bool.self, forKey: .donorPresent)
    state = try fields.decode(CardState.self, forKey: .state)
    side = try fields.decode(Side.self, forKey: .side)
    model = try fields.decode(String?.self, forKey: .model)
    at = try fields.decode(String.self, forKey: .at)
    createdAt = try fields.decode(String.self, forKey: .createdAt)
    updatedAt = try fields.decode(String.self, forKey: .updatedAt)
    revision = try fields.decode(Int.self, forKey: .revision)
    photoLocalId = try fields.decodeIfPresent(String.self, forKey: .photoLocalId)
    image = try fields.decodeIfPresent(String.self, forKey: .image)
    picture = try fields.decodeIfPresent(String.self, forKey: .picture)
    donorText = try fields.decodeIfPresent(String.self, forKey: .donorText)
    localNulls = try Set(Self.localKeys.filter { fields.contains($0) ? try fields.decodeNil(forKey: $0) : false })
  }

  public func encode(to encoder: Encoder) throws {
    var fields = encoder.container(keyedBy: CodingKeys.self)
    try fields.encode(id, forKey: .id)
    try fields.encode(transcript, forKey: .transcript)
    try fields.encode(self.fields, forKey: .fields)
    try fields.encode(donorPresent, forKey: .donorPresent)
    try fields.encode(state, forKey: .state)
    try fields.encode(side, forKey: .side)
    try fields.encode(model, forKey: .model)
    try fields.encode(at, forKey: .at)
    try fields.encode(createdAt, forKey: .createdAt)
    try fields.encode(updatedAt, forKey: .updatedAt)
    try fields.encode(revision, forKey: .revision)
    try fields.encodeIfPresent(photoLocalId, forKey: .photoLocalId)
    if photoLocalId == nil && localNulls.contains(.photoLocalId) { try fields.encodeNil(forKey: .photoLocalId) }
    try fields.encodeIfPresent(image, forKey: .image)
    if image == nil && localNulls.contains(.image) { try fields.encodeNil(forKey: .image) }
    try fields.encodeIfPresent(picture, forKey: .picture)
    if picture == nil && localNulls.contains(.picture) { try fields.encodeNil(forKey: .picture) }
    try fields.encodeIfPresent(donorText, forKey: .donorText)
    if donorText == nil && localNulls.contains(.donorText) { try fields.encodeNil(forKey: .donorText) }
  }

  // Preserve explicitly null device fields when decoding local records.
  private static let localKeys: [CodingKeys] = [.photoLocalId, .image, .picture, .donorText]
  private var localNulls: Set<CodingKeys> = []
}

public struct ObjectRecord: Codable, Equatable, Sendable {
  public var id: String
  public var number: String
  public var name: String
  public var description: String
  public var descriptionState: DescriptionState
  public var status: ObjectStatus
  public var cardIds: [String]
  public var placeId: String?
  public var unknowns: [UnknownKind]?
  public var createdAt: String
  public var updatedAt: String
  public var revision: Int

  public init(
    id: String, number: String, name: String, description: String, descriptionState: DescriptionState,
    status: ObjectStatus, cardIds: [String], placeId: String?, unknowns: [UnknownKind]?, createdAt: String,
    updatedAt: String, revision: Int
  ) {
    self.id = id
    self.number = number
    self.name = name
    self.description = description
    self.descriptionState = descriptionState
    self.status = status
    self.cardIds = cardIds
    self.placeId = placeId
    self.unknowns = unknowns
    self.createdAt = createdAt
    self.updatedAt = updatedAt
    self.revision = revision
  }

  enum CodingKeys: String, CodingKey {
    case id, number, name, description, status, unknowns, revision
    case descriptionState = "description_state"
    case cardIds = "card_ids"
    case placeId = "place_id"
    case createdAt = "created_at"
    case updatedAt = "updated_at"
  }

  public init(from decoder: Decoder) throws {
    let fields = try decoder.container(keyedBy: CodingKeys.self)
    id = try fields.decode(String.self, forKey: .id)
    number = try fields.decode(String.self, forKey: .number)
    name = try fields.decode(String.self, forKey: .name)
    description = try fields.decode(String.self, forKey: .description)
    descriptionState = try fields.decode(DescriptionState.self, forKey: .descriptionState)
    status = try fields.decode(ObjectStatus.self, forKey: .status)
    cardIds = try fields.decode([String].self, forKey: .cardIds)
    placeId = try fields.decode(String?.self, forKey: .placeId)
    unknowns = try fields.decode([UnknownKind]?.self, forKey: .unknowns)
    createdAt = try fields.decode(String.self, forKey: .createdAt)
    updatedAt = try fields.decode(String.self, forKey: .updatedAt)
    revision = try fields.decode(Int.self, forKey: .revision)
  }

  public func encode(to encoder: Encoder) throws {
    var fields = encoder.container(keyedBy: CodingKeys.self)
    try fields.encode(id, forKey: .id)
    try fields.encode(number, forKey: .number)
    try fields.encode(name, forKey: .name)
    try fields.encode(description, forKey: .description)
    try fields.encode(descriptionState, forKey: .descriptionState)
    try fields.encode(status, forKey: .status)
    try fields.encode(cardIds, forKey: .cardIds)
    try fields.encode(placeId, forKey: .placeId)
    try fields.encode(unknowns, forKey: .unknowns)
    try fields.encode(createdAt, forKey: .createdAt)
    try fields.encode(updatedAt, forKey: .updatedAt)
    try fields.encode(revision, forKey: .revision)
  }

  public var numbered: NumberedObject { NumberedObject(id: id, number: number) }
  public var proofLinks: ProofLinks { ProofLinks(cardIds: cardIds, placeId: placeId) }
}

public struct PlaceRecord: Codable, Equatable, Sendable {
  public var id: String
  public var label: String
  public var parentId: String?
  public var createdAt: String
  public var updatedAt: String
  public var revision: Int

  public init(id: String, label: String, parentId: String?, createdAt: String, updatedAt: String, revision: Int) {
    self.id = id
    self.label = label
    self.parentId = parentId
    self.createdAt = createdAt
    self.updatedAt = updatedAt
    self.revision = revision
  }

  enum CodingKeys: String, CodingKey {
    case id, label, revision
    case parentId = "parent_id"
    case createdAt = "created_at"
    case updatedAt = "updated_at"
  }

  public init(from decoder: Decoder) throws {
    let fields = try decoder.container(keyedBy: CodingKeys.self)
    id = try fields.decode(String.self, forKey: .id)
    label = try fields.decode(String.self, forKey: .label)
    parentId = try fields.decode(String?.self, forKey: .parentId)
    createdAt = try fields.decode(String.self, forKey: .createdAt)
    updatedAt = try fields.decode(String.self, forKey: .updatedAt)
    revision = try fields.decode(Int.self, forKey: .revision)
  }

  public func encode(to encoder: Encoder) throws {
    var fields = encoder.container(keyedBy: CodingKeys.self)
    try fields.encode(id, forKey: .id)
    try fields.encode(label, forKey: .label)
    try fields.encode(parentId, forKey: .parentId)
    try fields.encode(createdAt, forKey: .createdAt)
    try fields.encode(updatedAt, forKey: .updatedAt)
    try fields.encode(revision, forKey: .revision)
  }
}

public struct HistoryRecord: Codable, Equatable, Sendable {
  public var id: String
  public var target: String
  public var action: String
  public var old: String
  public var new: String
  public var at: String

  public init(id: String, target: String, action: String, old: String, new: String, at: String) {
    self.id = id
    self.target = target
    self.action = action
    self.old = old
    self.new = new
    self.at = at
  }
}

public struct WorkspaceRecords: Codable, Equatable, Sendable {
  public var settings: [SettingsRecord]
  public var cards: [CardRecord]
  public var objects: [ObjectRecord]
  public var places: [PlaceRecord]
  public var history: [HistoryRecord]

  public init(
    settings: [SettingsRecord], cards: [CardRecord], objects: [ObjectRecord], places: [PlaceRecord],
    history: [HistoryRecord]
  ) {
    self.settings = settings
    self.cards = cards
    self.objects = objects
    self.places = places
    self.history = history
  }
}

public enum CardState: String, Codable, Sendable { case new, read, approved }
public enum Side: String, Codable, Sendable { case device, cloud, typed }
public enum DescriptionState: String, Codable, Sendable { case none, draft, approved }
public enum ObjectStatus: String, Codable, Sendable { case draft, reviewed, approved }

public enum UnknownKind: String, Codable, CaseIterable, Sendable {
  case noCard = "no_card"
  case noDate = "no_date"
  case noPlace = "no_place"
  case noDonorLine = "no_donor_line"
}

/// Register logic reads the same limits, schemas and privacy table as the other platforms.
public struct DomainLogic: Sendable {
  private let rules: [RegisterLimit: Int]
  public let schemas: DomainSchemas
  let deviceOnly: Set<String>
  let historyIdPattern: NSRegularExpression
  let historyStampPattern: NSRegularExpression

  public init(shared: URL) throws {
    let rules = try RuleTable.load(RegisterLimit.self, shared: shared, file: "register_rules")
    self.rules = rules
    var schemas = try DomainSchemas(shared: shared, files: DomainSchemas.registerFiles)
    try Self.applyLimits(rules, to: &schemas)
    self.schemas = schemas
    let privateFields = try LogicJSON(contentsOf: shared.appending(path: "tables/device_only.json"))
    deviceOnly = Set(try privateFields.decode([String].self))
    historyIdPattern = try schemas.pattern(schema: "domain_enums.json", definition: "record_id")
    historyStampPattern = try schemas.pattern(schema: "domain_enums.json", definition: "stamp")
  }

  func limit(_ key: RegisterLimit) -> Int { rules[key]! }
}

func compareText(_ left: String, _ right: String) -> Bool {
  left.utf16.lexicographicallyPrecedes(right.utf16)
}
