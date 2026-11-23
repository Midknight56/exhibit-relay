import { expect, it } from 'vitest';
import records from '../fixtures/logic/domain_records.json';
import cases from '../fixtures/logic/round_trip_cases.json';
import { exportJson, importJson } from './roundTrip';
import type { WorkspaceRecords } from './records';

const workspace = {
  settings: [records.settings],
  cards: [{ ...records.cards, ...cases.device_only }],
  objects: [
    { ...records.objects, id: 'obj-z', unknowns: cases.unknowns },
    records.objects,
  ],
  places: [records.places],
  history: [
    { ...records.history, id: 'hist-z', new: 'approved', at: '2026-11-20T15:01:00.000Z' },
    records.history,
  ],
} as WorkspaceRecords;

it('produces the same canonical bytes, with records sorted and links and history intact', () => {
  const exported = exportJson(workspace);
  const imported = importJson(exported);
  expect(exported).toBe(cases.canonical);
  expect(exportJson(imported)).toBe(exported);
  expect(imported).toEqual({
    settings: workspace.settings,
    cards: [records.cards],
    objects: [records.objects, { ...records.objects, id: 'obj-z' }],
    places: workspace.places,
    history: [...workspace.history].reverse(),
  });
  expect(workspace.cards[0].photo_local_id).toBe(cases.device_only.photo_local_id);
  expect(workspace.objects[0].unknowns).toEqual(cases.unknowns);
});

it('refuses malformed JSON and invalid record data', () => {
  const data = JSON.parse(cases.canonical);
  data.objects[0].name = '';
  expect(() => importJson('{')).toThrow();
  expect(() => importJson(JSON.stringify(data))).toThrow(/object/i);
  expect(() => importJson('{}')).toThrow();
});