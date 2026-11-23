import { expect, it } from 'vitest';
import deviceOnly from '../tables/device_only.json';
import { cloudBody } from './cloudBody';

const donorLine = 'Given by A. Sample';
const secondDonorLine = 'From B. Sample';
const privateFields = {
  donor_text: `${donorLine}\n${secondDonorLine}`,
  donor_present: true,
  photo_local_id: 'local-file',
  image: 'private-bitmap',
  picture: 'private-scan',
};

function expectNoPrivateData(body: unknown) {
  const encoded = JSON.stringify(body);
  for (const text of [...deviceOnly, donorLine, secondDonorLine, 'GIVEN  BY A.Sample!', 'donor_present',
    'local-file', 'private-bitmap', 'private-scan']) expect(encoded).not.toContain(text);
}

it('sends only the F2 transcript after removing every marked donor line', () => {
  const body = cloudBody('F2', {
    ...privateFields,
    transcript: `Loop handle\nGIVEN  BY A.Sample!\nShelf 8\n${secondDonorLine}`,
    consent: true,
  });
  expect(body).toEqual({ transcript: 'Loop handle\nShelf 8' });
  expectNoPrivateData(body);
});

it('throws without explicit F2 consent', () => {
  const input = { transcript: 'Loop handle', donor_text: null };
  expect(() => cloudBody('F2', input)).toThrow();
  expect(() => cloudBody('F2', { ...input, consent: false })).toThrow();
});

it('throws for F1 even if given consent', () => {
  expect(() => cloudBody('F1', { ...privateFields, consent: true })).toThrow();
});

it('sends only the five approved F4 fields', () => {
  const fields = {
    number: '1987.4.8', object_name: 'Loop handle', date_received: '1987-06-04',
    description: 'Flat top', location_note: 'Shelf 8',
  };
  const body = cloudBody('F4', { ...fields, ...privateFields });
  expect(body).toEqual(fields);
  expectNoPrivateData(body);
});

it('sends at most 60 F5 records with only id, number, name and description', () => {
  const records = Array.from({ length: 61 }, (_, i) => ({
    id: `handle-${i}`, number: `1987.4.${i}`, name: 'Loop handle', description: 'Flat top',
  }));
  const body = cloudBody('F5', { records: records.map(record => ({ ...record, ...privateFields })) });
  expect(body).toEqual({ records: records.slice(0, 60) });
  expectNoPrivateData(body);
});
