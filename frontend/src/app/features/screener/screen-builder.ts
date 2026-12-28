import { GroupMatch, ScreenCatalogue, ScreenNode } from './screener.models';

/**
 * The screen as the editor holds it: every control always has a value, also
 * the ones that do not apply at the moment, so that switching back and forth
 * loses nothing. `toDefinition` keeps only what applies.
 *
 * Every function here returns a new draft and leaves its argument unchanged.
 */

export type ConditionKind = 'COMPARE' | 'PATTERN';
export type Against = 'VALUE' | 'FIELD';

/** Prefix of a pattern choice that stands for "any pattern with this reading". */
export const READING_PREFIX = 'READING:';

export interface ConditionDraft {
  /** Identifies the row while it is edited; not part of the screen. */
  id: number;
  kind: ConditionKind;
  field: string;
  operator: string;
  against: Against;
  value: number | null;
  /** Empty until a field is chosen. */
  compareTo: string;
  /** Null stands for 1: the other field as it is. */
  multiplier: number | null;
  /** A pattern code, or READING: followed by a reading. */
  pattern: string;
  withinDays: number | null;
}

export interface GroupDraft {
  id: number;
  match: GroupMatch;
  conditions: ConditionDraft[];
}

export interface ScreenDraft {
  match: GroupMatch;
  conditions: ConditionDraft[];
  groups: GroupDraft[];
}

let nextId = 1;

export function newCondition(kind: ConditionKind = 'COMPARE'): ConditionDraft {
  return {
    id: nextId++,
    kind,
    field: 'RSI_14',
    operator: 'LESS_THAN',
    against: 'VALUE',
    value: 30,
    compareTo: '',
    multiplier: null,
    pattern: `${READING_PREFIX}BULLISH`,
    withinDays: 3,
  };
}

export function emptyDraft(): ScreenDraft {
  return { match: 'ALL', conditions: [newCondition()], groups: [] };
}

/** @param groupId the group to add to; null for the screen itself */
export function addCondition(draft: ScreenDraft, groupId: number | null, kind: ConditionKind): ScreenDraft {
  const condition = newCondition(kind);
  if (groupId === null) {
    return { ...draft, conditions: [...draft.conditions, condition] };
  }
  return mapGroup(draft, groupId, (group) => ({ ...group, conditions: [...group.conditions, condition] }));
}

export function removeCondition(draft: ScreenDraft, conditionId: number): ScreenDraft {
  const keep = (condition: ConditionDraft) => condition.id !== conditionId;
  return {
    ...draft,
    conditions: draft.conditions.filter(keep),
    groups: draft.groups.map((group) => ({ ...group, conditions: group.conditions.filter(keep) })),
  };
}

export function patchCondition(draft: ScreenDraft, conditionId: number, patch: Partial<ConditionDraft>): ScreenDraft {
  const apply = (condition: ConditionDraft) => (condition.id === conditionId ? { ...condition, ...patch } : condition);
  return {
    ...draft,
    conditions: draft.conditions.map(apply),
    groups: draft.groups.map((group) => ({ ...group, conditions: group.conditions.map(apply) })),
  };
}

/**
 * Changes the left side of a comparison. The field on the right side is
 * dropped when it can no longer be compared with the new one.
 */
export function changeField(
  draft: ScreenDraft,
  conditionId: number,
  field: string,
  catalogue: ScreenCatalogue,
): ScreenDraft {
  const current = allConditions(draft).find((condition) => condition.id === conditionId);
  const stillComparable = comparableFields(catalogue, field).some((info) => info.field === current?.compareTo);
  return patchCondition(draft, conditionId, stillComparable ? { field } : { field, compareTo: '' });
}

export function addGroup(draft: ScreenDraft): ScreenDraft {
  const group: GroupDraft = { id: nextId++, match: 'ANY', conditions: [newCondition()] };
  return { ...draft, groups: [...draft.groups, group] };
}

export function removeGroup(draft: ScreenDraft, groupId: number): ScreenDraft {
  return { ...draft, groups: draft.groups.filter((group) => group.id !== groupId) };
}

/** @param groupId the group to change; null for the screen itself */
export function setMatch(draft: ScreenDraft, groupId: number | null, match: GroupMatch): ScreenDraft {
  return groupId === null ? { ...draft, match } : mapGroup(draft, groupId, (group) => ({ ...group, match }));
}

export function allConditions(draft: ScreenDraft): ConditionDraft[] {
  return [...draft.conditions, ...draft.groups.flatMap((group) => group.conditions)];
}

/** The fields a field can be compared with: the others that measure the same kind of thing. */
export function comparableFields(catalogue: ScreenCatalogue, field: string) {
  const family = catalogue.fields.find((info) => info.field === field)?.family;
  return catalogue.fields.filter((info) => info.family === family && info.field !== field);
}

/** The screen in the form the API accepts. Call `problems` first: an incomplete draft gives an incomplete screen. */
export function toDefinition(draft: ScreenDraft): ScreenNode {
  return {
    type: 'GROUP',
    match: draft.match,
    children: [
      ...draft.conditions.map(toNode),
      ...draft.groups.map(
        (group): ScreenNode => ({ type: 'GROUP', match: group.match, children: group.conditions.map(toNode) }),
      ),
    ],
  };
}

/** The editor's form of a screen received from the API (a saved screen or an example). */
export function fromDefinition(definition: ScreenNode): ScreenDraft {
  const children = definition.children ?? [];
  return {
    match: definition.match ?? 'ALL',
    conditions: children.filter((child) => child.type !== 'GROUP').map(toCondition),
    groups: children
      .filter((child) => child.type === 'GROUP')
      .map((group) => ({
        id: nextId++,
        match: group.match ?? 'ALL',
        conditions: (group.children ?? []).filter((child) => child.type !== 'GROUP').map(toCondition),
      })),
  };
}

/**
 * What still has to be filled in before the screen can run, in words for the
 * user. Empty when the draft is complete. Rules about which values make sense
 * are the server's; this only catches what the server could not even read.
 */
export function problems(draft: ScreenDraft, catalogue: ScreenCatalogue): string[] {
  const found: string[] = [];
  const conditions = allConditions(draft);
  const label = (field: string) => catalogue.fields.find((info) => info.field === field)?.label ?? field;

  if (conditions.length === 0) {
    found.push('Add at least one condition.');
  }
  if (draft.groups.some((group) => group.conditions.length === 0)) {
    found.push('A group needs at least one condition. Add one, or remove the group.');
  }
  if (conditions.length > catalogue.limits.maxConditions) {
    found.push(`A screen can have at most ${catalogue.limits.maxConditions} conditions.`);
  }
  for (const condition of conditions) {
    if (condition.kind === 'PATTERN') {
      const days = condition.withinDays;
      if (days === null || !Number.isInteger(days) || days < 1 || days > catalogue.limits.maxPatternDays) {
        found.push(`A pattern condition looks back 1 to ${catalogue.limits.maxPatternDays} trading days.`);
      }
    } else if (condition.against === 'VALUE') {
      if (condition.value === null) {
        found.push(`Enter the number to compare ${label(condition.field)} with.`);
      }
    } else {
      if (!condition.compareTo) {
        found.push(`Choose the field to compare ${label(condition.field)} with.`);
      }
      const multiplier = condition.multiplier;
      if (multiplier !== null && (multiplier <= 0 || multiplier > catalogue.limits.maxMultiplier)) {
        found.push(`A multiplier must be above 0 and at most ${catalogue.limits.maxMultiplier}.`);
      }
    }
  }
  return [...new Set(found)];
}

function toNode(condition: ConditionDraft): ScreenNode {
  if (condition.kind === 'PATTERN') {
    const node: ScreenNode = { type: 'PATTERN', withinDays: condition.withinDays ?? undefined };
    if (condition.pattern.startsWith(READING_PREFIX)) {
      node.direction = condition.pattern.slice(READING_PREFIX.length) as ScreenNode['direction'];
    } else {
      node.pattern = condition.pattern;
    }
    return node;
  }
  const node: ScreenNode = { type: 'COMPARE', field: condition.field, operator: condition.operator };
  if (condition.against === 'VALUE') {
    node.value = condition.value ?? undefined;
  } else {
    node.compareTo = condition.compareTo || undefined;
    if (condition.multiplier !== null && condition.multiplier !== 1) {
      node.multiplier = condition.multiplier;
    }
  }
  return node;
}

function toCondition(node: ScreenNode): ConditionDraft {
  const base = newCondition(node.type === 'PATTERN' ? 'PATTERN' : 'COMPARE');
  if (node.type === 'PATTERN') {
    return {
      ...base,
      pattern: node.pattern ?? `${READING_PREFIX}${node.direction ?? 'BULLISH'}`,
      withinDays: node.withinDays ?? null,
    };
  }
  const againstField = node.compareTo !== undefined;
  return {
    ...base,
    field: node.field ?? base.field,
    operator: node.operator ?? base.operator,
    against: againstField ? 'FIELD' : 'VALUE',
    value: againstField ? null : (node.value ?? null),
    compareTo: node.compareTo ?? '',
    multiplier: againstField && node.multiplier !== undefined && node.multiplier !== 1 ? node.multiplier : null,
  };
}

function mapGroup(draft: ScreenDraft, groupId: number, change: (group: GroupDraft) => GroupDraft): ScreenDraft {
  return { ...draft, groups: draft.groups.map((group) => (group.id === groupId ? change(group) : group)) };
}
