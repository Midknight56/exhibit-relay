import type { CardRecord, ObjectRecord, PlaceRecord, UnknownKind } from './records';

type ProofLinks = Pick<ObjectRecord, 'card_ids' | 'place_id'>;

export function checkObjectProof(cards: readonly CardRecord[], places: readonly Pick<PlaceRecord, 'id'>[]) {
  const cardsById = new Map(cards.map((card) => [card.id, card]));
  const placeIds = new Set(places.map(({ id }) => id));

  return ({ card_ids, place_id }: ProofLinks): UnknownKind[] => {
    const linked = card_ids.map((id) => cardsById.get(id)).filter((card) => card !== undefined);
    const missing: UnknownKind[] = [];
    if (linked.length === 0) missing.push('no_card');
    if (!linked.some((card) => card.fields.date_received.value.length > 0)) missing.push('no_date');
    if (place_id === null || !placeIds.has(place_id)) missing.push('no_place');
    if (!linked.some((card) => card.donor_present)) missing.push('no_donor_line');
    return missing;
  };
}

export function objectUnknowns(object: ProofLinks, cards: readonly CardRecord[], places: readonly Pick<PlaceRecord, 'id'>[]): UnknownKind[] {
  return checkObjectProof(cards, places)(object);
}
