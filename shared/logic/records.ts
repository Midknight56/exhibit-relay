export interface VersionedRecord {
  id: string;
  created_at: string;
  updated_at: string;
  revision: number;
}

export interface SettingsRecord extends VersionedRecord {
  id: 'numbering';
  pattern: string;
}

export interface CardField {
  value: string;
  quote: string;
}

export interface CardRecord extends VersionedRecord {
  transcript: string;
  fields: {
    number: CardField;
    object_name: CardField;
    date_received: CardField;
    description: CardField;
    location_note: CardField;
  };
  donor_present: boolean;
  state: 'new' | 'read' | 'approved';
  side: 'device' | 'cloud' | 'typed';
  model: string | null;
  at: string;
  photo_local_id?: string | null;
  image?: string | null;
  picture?: string | null;
  donor_text?: string | null;
}

export type UnknownKind = 'no_card' | 'no_date' | 'no_place' | 'no_donor_line';

export interface ObjectRecord extends VersionedRecord {
  number: string;
  name: string;
  description: string;
  description_state: 'none' | 'draft' | 'approved';
  status: 'draft' | 'reviewed' | 'approved';
  card_ids: string[];
  place_id: string | null;
  unknowns: UnknownKind[] | null;
}

export interface PlaceRecord extends VersionedRecord {
  label: string;
  parent_id: string | null;
}

export interface HistoryRecord {
  id: string;
  target: string;
  action: string;
  old: string;
  new: string;
  at: string;
}

export interface WorkspaceRecords {
  settings: readonly SettingsRecord[];
  cards: readonly CardRecord[];
  objects: readonly ObjectRecord[];
  places: readonly PlaceRecord[];
  history: readonly HistoryRecord[];
}

export function compareText(left: string, right: string): number {
  if (left < right) return -1;
  return left === right ? 0 : 1;
}
