import { describe, expect, it } from 'vitest';
import {
  addCondition,
  addGroup,
  allConditions,
  changeField,
  comparableFields,
  emptyDraft,
  fromDefinition,
  patchCondition,
  problems,
  removeCondition,
  removeGroup,
  setMatch,
  toDefinition,
} from './screen-builder';
import { ScreenCatalogue, ScreenNode } from './screener.models';

const CATALOGUE: ScreenCatalogue = {
  fields: [
    { field: 'CLOSE', label: 'Close', family: 'PRICE', description: '' },
    { field: 'EMA_20', label: 'EMA (20)', family: 'PRICE', description: '' },
    { field: 'EMA_50', label: 'EMA (50)', family: 'PRICE', description: '' },
    { field: 'RSI_14', label: 'RSI (14)', family: 'OSCILLATOR', description: '' },
    { field: 'STOCHASTIC_K', label: 'Stochastic %K', family: 'OSCILLATOR', description: '' },
    { field: 'VOLUME', label: 'Volume', family: 'VOLUME', description: '' },
    { field: 'AVG_VOLUME_20', label: 'Average volume (20)', family: 'VOLUME', description: '' },
  ],
  operators: [],
  patterns: [],
  limits: { maxConditions: 4, maxGroupDepth: 2, maxPatternDays: 20, maxMultiplier: 100, maxSavedScreens: 50 },
  examples: [],
};

describe('screen builder', () => {
  it('starts with one complete condition that all stocks must meet', () => {
    const draft = emptyDraft();

    expect(problems(draft, CATALOGUE)).toEqual([]);
    expect(toDefinition(draft)).toEqual({
      type: 'GROUP',
      match: 'ALL',
      children: [{ type: 'COMPARE', field: 'RSI_14', operator: 'LESS_THAN', value: 30 }],
    });
  });

  it('sends only the properties that apply to each condition', () => {
    let draft = emptyDraft();
    const first = draft.conditions[0].id;
    draft = patchCondition(draft, first, {
      field: 'VOLUME',
      operator: 'GREATER_THAN',
      against: 'FIELD',
      compareTo: 'AVG_VOLUME_20',
      multiplier: 1.5,
    });
    draft = addCondition(draft, null, 'PATTERN');
    draft = addCondition(draft, null, 'PATTERN');
    draft = patchCondition(draft, draft.conditions[2].id, { pattern: 'HAMMER', withinDays: 1 });

    expect(toDefinition(draft).children).toEqual([
      // The number 30 the row still remembers is not sent with a field comparison.
      { type: 'COMPARE', field: 'VOLUME', operator: 'GREATER_THAN', compareTo: 'AVG_VOLUME_20', multiplier: 1.5 },
      { type: 'PATTERN', direction: 'BULLISH', withinDays: 3 },
      { type: 'PATTERN', pattern: 'HAMMER', withinDays: 1 },
    ]);
  });

  it('leaves a multiplier of 1 out', () => {
    let draft = emptyDraft();
    draft = patchCondition(draft, draft.conditions[0].id, {
      field: 'EMA_20',
      against: 'FIELD',
      compareTo: 'EMA_50',
      multiplier: 1,
    });

    expect(toDefinition(draft).children![0]).toEqual({
      type: 'COMPARE',
      field: 'EMA_20',
      operator: 'LESS_THAN',
      compareTo: 'EMA_50',
    });
  });

  it('adds, changes and removes groups without touching the draft it was given', () => {
    const start = emptyDraft();
    let draft = addGroup(start);
    const groupId = draft.groups[0].id;
    draft = addCondition(draft, groupId, 'PATTERN');
    draft = setMatch(draft, null, 'ANY');
    draft = setMatch(draft, groupId, 'ALL');

    expect(start.groups).toEqual([]);
    expect(start.match).toBe('ALL');
    expect(allConditions(draft)).toHaveLength(3);
    expect(toDefinition(draft)).toMatchObject({
      match: 'ANY',
      children: [{ type: 'COMPARE' }, { type: 'GROUP', match: 'ALL', children: [{ type: 'COMPARE' }, { type: 'PATTERN' }] }],
    });

    draft = removeCondition(draft, draft.groups[0].conditions[0].id);
    expect(draft.groups[0].conditions).toHaveLength(1);
    expect(removeGroup(draft, groupId).groups).toEqual([]);
  });

  it('offers only fields of the same kind for a comparison, and never the field itself', () => {
    expect(comparableFields(CATALOGUE, 'EMA_20').map((field) => field.field)).toEqual(['CLOSE', 'EMA_50']);
    expect(comparableFields(CATALOGUE, 'RSI_14').map((field) => field.field)).toEqual(['STOCHASTIC_K']);
  });

  it('drops the other field when the left side changes to a different kind', () => {
    let draft = emptyDraft();
    const id = draft.conditions[0].id;
    draft = patchCondition(draft, id, { field: 'EMA_20', against: 'FIELD', compareTo: 'EMA_50' });

    expect(changeField(draft, id, 'CLOSE', CATALOGUE).conditions[0].compareTo).toBe('EMA_50');
    expect(changeField(draft, id, 'RSI_14', CATALOGUE).conditions[0]).toMatchObject({ field: 'RSI_14', compareTo: '' });
    // A field cannot stay on both sides.
    expect(changeField(draft, id, 'EMA_50', CATALOGUE).conditions[0].compareTo).toBe('');
  });

  it('says what is still missing before a screen can run', () => {
    let draft = emptyDraft();
    const id = draft.conditions[0].id;

    expect(problems(patchCondition(draft, id, { value: null }), CATALOGUE)).toEqual([
      'Enter the number to compare RSI (14) with.',
    ]);
    expect(problems(patchCondition(draft, id, { against: 'FIELD' }), CATALOGUE)).toEqual([
      'Choose the field to compare RSI (14) with.',
    ]);
    expect(
      problems(patchCondition(draft, id, { against: 'FIELD', compareTo: 'STOCHASTIC_K', multiplier: 0 }), CATALOGUE),
    ).toEqual(['A multiplier must be above 0 and at most 100.']);
    for (const withinDays of [null, 0, 2.5, 21]) {
      expect(problems(patchCondition(draft, id, { kind: 'PATTERN', withinDays }), CATALOGUE)).toEqual([
        'A pattern condition looks back 1 to 20 trading days.',
      ]);
    }
    expect(problems(removeCondition(draft, id), CATALOGUE)).toEqual(['Add at least one condition.']);

    draft = addGroup(draft);
    draft = removeCondition(draft, draft.groups[0].conditions[0].id);
    expect(problems(draft, CATALOGUE)).toEqual(['A group needs at least one condition. Add one, or remove the group.']);
  });

  it('reports the limit on conditions once, however many are over it', () => {
    let draft = emptyDraft();
    for (let i = 0; i < 5; i++) {
      draft = addCondition(draft, null, 'COMPARE');
    }

    expect(problems(draft, CATALOGUE)).toEqual(['A screen can have at most 4 conditions.']);
  });

  it('reads a screen from the API back into the same screen', () => {
    const definition: ScreenNode = {
      type: 'GROUP',
      match: 'ALL',
      children: [
        { type: 'COMPARE', field: 'EMA_20', operator: 'GREATER_THAN', compareTo: 'EMA_50' },
        { type: 'COMPARE', field: 'CLOSE', operator: 'CROSSES_ABOVE', value: 0 },
        {
          type: 'GROUP',
          match: 'ANY',
          children: [
            { type: 'COMPARE', field: 'VOLUME', operator: 'GREATER_THAN', compareTo: 'AVG_VOLUME_20', multiplier: 2 },
            { type: 'PATTERN', direction: 'BEARISH', withinDays: 5 },
            { type: 'PATTERN', pattern: 'DOJI', withinDays: 1 },
          ],
        },
      ],
    };

    const draft = fromDefinition(definition);

    expect(draft.conditions.map((condition) => condition.against)).toEqual(['FIELD', 'VALUE']);
    // Zero is a number to compare with, not a missing one.
    expect(draft.conditions[1].value).toBe(0);
    expect(problems(draft, { ...CATALOGUE, limits: { ...CATALOGUE.limits, maxConditions: 20 } })).toEqual([]);
    expect(toDefinition(draft)).toEqual(definition);
    const ids = allConditions(draft).map((condition) => condition.id);
    expect(new Set(ids).size).toBe(ids.length);
  });
});
