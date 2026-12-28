import { Classification, ScoreComponentCode, ScoringProfile, ScoringProfileRequest } from './scores.models';

export interface ClassificationView {
  label: string;
  icon: string;
}

/** The label names the classification; the icon repeats it. Neither is a recommendation. */
const VIEWS: Record<Classification, ClassificationView> = {
  STRONG_CANDIDATE: { label: 'Strong Candidate', icon: 'keyboard_double_arrow_up' },
  POTENTIAL_CANDIDATE: { label: 'Potential Candidate', icon: 'keyboard_arrow_up' },
  NEUTRAL: { label: 'Neutral', icon: 'remove' },
  WEAK_CANDIDATE: { label: 'Weak Candidate', icon: 'keyboard_arrow_down' },
};

export const CLASSIFICATIONS: Classification[] = ['STRONG_CANDIDATE', 'POTENTIAL_CANDIDATE', 'NEUTRAL', 'WEAK_CANDIDATE'];

export function classificationView(classification: Classification): ClassificationView {
  return VIEWS[classification];
}

/** A score with two decimals, as stored. */
export function formatScore(score: number | null | undefined): string {
  return score === null || score === undefined ? '–' : score.toFixed(2);
}

/** The score range of each classification in words, highest first: "75 to 100", "60 to under 75", … */
export function classificationRanges(profile: ScoringProfile): { label: string; range: string }[] {
  return profile.classifications.map((entry, index) => {
    const upper = index === 0 ? null : profile.classifications[index - 1].minScore;
    const range = upper === null ? `${entry.minScore} to 100` : `${entry.minScore} to under ${upper}`;
    return { label: entry.label, range };
  });
}

/** The values of the profile form: text as typed, so that an empty box is not read as 0. */
export interface ProfileDraft {
  weights: Record<ScoreComponentCode, string>;
  strongMin: string;
  potentialMin: string;
  neutralMin: string;
}

export function draftOf(profile: ScoringProfile): ProfileDraft {
  const weights = {} as Record<ScoreComponentCode, string>;
  for (const component of profile.components) {
    weights[component.component] = String(component.weight);
  }
  const min = (classification: Classification): string =>
    String(profile.classifications.find((entry) => entry.classification === classification)?.minScore ?? '');
  return {
    weights,
    strongMin: min('STRONG_CANDIDATE'),
    potentialMin: min('POTENTIAL_CANDIDATE'),
    neutralMin: min('NEUTRAL'),
  };
}

function wholeNumber(text: string, min: number, max: number): number | null {
  if (!/^\d{1,3}$/.test(text.trim())) {
    return null;
  }
  const value = Number(text.trim());
  return value >= min && value <= max ? value : null;
}

/** What stops a draft from being saved, in the words shown to the user; empty when nothing does. */
export function draftProblems(draft: ProfileDraft): string[] {
  const problems: string[] = [];
  const weights = Object.values(draft.weights).map((text) => wholeNumber(text, 0, 100));
  if (weights.some((weight) => weight === null)) {
    problems.push('Every weight must be a whole number from 0 to 100.');
  } else if (weights.every((weight) => weight === 0)) {
    problems.push('At least one component needs a weight above 0.');
  }
  const strong = wholeNumber(draft.strongMin, 1, 100);
  const potential = wholeNumber(draft.potentialMin, 1, 100);
  const neutral = wholeNumber(draft.neutralMin, 1, 100);
  if (strong === null || potential === null || neutral === null) {
    problems.push('Every threshold must be a whole number from 1 to 100.');
  } else if (!(neutral < potential && potential < strong)) {
    problems.push('The thresholds must rise from Neutral to Potential Candidate to Strong Candidate.');
  }
  return problems;
}

/** The request for a draft without problems. */
export function toRequest(draft: ProfileDraft): ScoringProfileRequest {
  const weights = {} as Record<ScoreComponentCode, number>;
  for (const [component, text] of Object.entries(draft.weights)) {
    weights[component as ScoreComponentCode] = Number(text.trim());
  }
  return {
    weights,
    strongMin: Number(draft.strongMin.trim()),
    potentialMin: Number(draft.potentialMin.trim()),
    neutralMin: Number(draft.neutralMin.trim()),
  };
}

/** The share of a weight in the total, as a whole percentage; null while the draft cannot be read. */
export function weightShare(draft: ProfileDraft, component: ScoreComponentCode): number | null {
  const weights = Object.values(draft.weights).map((text) => wholeNumber(text, 0, 100));
  const own = wholeNumber(draft.weights[component] ?? '', 0, 100);
  if (own === null || weights.some((weight) => weight === null)) {
    return null;
  }
  const total = (weights as number[]).reduce((sum, weight) => sum + weight, 0);
  return total === 0 ? null : Math.round((own / total) * 100);
}
