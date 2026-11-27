import { keptPairs, unresolvedDuplicateGroups } from './duplicates';
import type { WorkspaceRecords } from './records';
import { checkObjectProof } from './unknowns';

export function workspaceTiles({ cards, objects, places, history = [] }:
  Pick<WorkspaceRecords, 'cards' | 'objects' | 'places'> & Partial<Pick<WorkspaceRecords, 'history'>>) {
  const missingProof = checkObjectProof(cards, places);
  return {
    cards_waiting: cards.filter(({ state }) => state === 'new' || state === 'read').length,
    records_in_review: objects.filter(({ status }) => status === 'draft' || status === 'reviewed').length,
    duplicates_to_check: unresolvedDuplicateGroups(objects, keptPairs(history)).length,
    unknowns: objects.filter((object) => missingProof(object).length > 0).length,
  };
}
