import { describe, expect, it } from 'vitest';
import { createMemoryOwnerStore } from '../../src/data/ownerStore';
import { storedPersonalValues } from '../../src/data/schemas';

// Found on the live site (24 Nov 2026): a card that is not approved yet lives on the device as a private draft row,
// and the send scan read the whole row as personal, so its own card text matched itself and Find fields never
// reached the cloud. A draft's donor line stays personal; its card text is what Find fields sends.
describe('stored personal values and card drafts', () => {
  it('keeps the donor line of a draft and leaves its card text out', async () => {
    const store = createMemoryOwnerStore('local/test');
    const card = {
      id: '0b8d3f8e-6c1a-4c2e-9a77-1f2d3c4b5a69', workspace_id: '00000000-0000-4000-8000-000000000001', state: 'draft',
      transcript: '2026.15.1\nPewter tankard\nGiven by Ada Moreau', donor_text: 'Given by Ada Moreau',
    };
    await store.put('private', `draft:workspaces/00000000-0000-4000-8000-000000000001/cards/${card.id}`, card);
    const values = await storedPersonalValues(store);
    expect(values).toContain('Given by Ada Moreau');
    expect(values).not.toContain(card.transcript);
  });

  it('still reads an app private row that is not a draft card as personal', async () => {
    const store = createMemoryOwnerStore('local/test');
    await store.put('private', 'note', { text: 'Shelf of Dana Reyes' });
    expect(await storedPersonalValues(store)).toContain('Shelf of Dana Reyes');
  });
});
