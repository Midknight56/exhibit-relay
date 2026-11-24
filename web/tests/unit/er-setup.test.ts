import { expect, it } from 'vitest';
import { createMemoryOwnerStore } from '../../src/data/ownerStore';
import { createRepo, WorkspaceExistsError, workspacePath } from '../../src/data/repo';
import { replay } from '../../src/data/journal';
import { createMemoryRemote } from '../../src/data/syncRemote';

it('saves the numbering settings in the same first run as the workspace', async () => {
  const store = createMemoryOwnerStore('local/exhibit-relay-setup');
  const repo = createRepo({ store });
  const [first, second] = await Promise.allSettled([
    repo.createWorkspace({ name: 'East gallery' }, { pattern: 'year.item' }),
    repo.createWorkspace({ name: 'West gallery' }, { pattern: 'lot.item' }),
  ]);
  expect(first.status).toBe('fulfilled');
  expect(second).toEqual({ status: 'rejected', reason: expect.any(WorkspaceExistsError) });
  const workspace = repo.snap().workspace!;
  const path = `${workspacePath(workspace.id)}/settings/numbering`;
  const remote = createMemoryRemote();
  expect(await replay(store, remote, { canSync: () => true })).toMatchObject({ sent: 2, denied: 0 });
  expect(await remote.read(path)).toMatchObject({ id: 'numbering', pattern: 'year.item', revision: 1 });
});
