import { duplicateGroups } from './duplicates';
import type { WorkspaceRecords } from './records';
import { checkObjectProof } from './unknowns';

export function workspaceTiles({ cards, objects, places }: Pick<WorkspaceRecords, 'cards' | 'objects' | 'places'>) {
  const missingProof = checkObjectProof(cards, places);
  return {
    cards_waiting: cards.filter(({ state }) => state === 'new' || state === 'read').length,
    records_in_review: objects.filter(({ status }) => status === 'draft' || status === 'reviewed').length,
    duplicates_to_check: duplicateGroups(objects).length,
    unknowns: objects.filter((object) => missingProof(object).length > 0).length,
  };
}
