import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { toApiException } from '../../core/api/api-error.interceptor';
import { ProfileDraft, draftOf, draftProblems, toRequest, weightShare } from '../scores/score-view';
import { ScoresApi } from '../scores/scores.api';
import { ScoreComponentCode, ScoreRun, ScoringProfile } from '../scores/scores.models';

type Threshold = 'strongMin' | 'potentialMin' | 'neutralMin';

/** Where an administrator sets how much each component counts and where each classification starts. */
@Component({
  selector: 'sp-scoring-page',
  imports: [MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatProgressBarModule],
  templateUrl: './scoring-page.html',
  styleUrl: './scoring-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ScoringPage {
  private readonly api = inject(ScoresApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly thresholds: { key: Threshold; label: string }[] = [
    { key: 'strongMin', label: 'Strong Candidate from' },
    { key: 'potentialMin', label: 'Potential Candidate from' },
    { key: 'neutralMin', label: 'Neutral from' },
  ];

  protected readonly profile = signal<ScoringProfile | null>(null);
  protected readonly draft = signal<ProfileDraft | null>(null);
  protected readonly loading = signal(true);
  protected readonly loadError = signal('');
  protected readonly saving = signal(false);
  protected readonly saveError = signal('');
  /** What the last save recalculated. */
  protected readonly lastRun = signal<ScoreRun | null>(null);

  protected readonly problems = computed(() => {
    const draft = this.draft();
    return draft ? draftProblems(draft) : [];
  });
  protected readonly changed = computed(() => {
    const profile = this.profile();
    const draft = this.draft();
    return !!profile && !!draft && JSON.stringify(draftOf(profile)) !== JSON.stringify(draft);
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set('');
    this.api
      .methodology()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (profile) => {
          this.loading.set(false);
          this.apply(profile);
        },
        error: (error: unknown) => {
          this.loading.set(false);
          this.loadError.set(toApiException(error).message);
        },
      });
  }

  protected share(component: ScoreComponentCode): string {
    const draft = this.draft();
    const share = draft ? weightShare(draft, component) : null;
    return share === null ? '' : `${share}% of the score`;
  }

  protected setWeight(component: ScoreComponentCode, value: string): void {
    const draft = this.draft();
    if (draft) {
      this.draft.set({ ...draft, weights: { ...draft.weights, [component]: value } });
    }
  }

  protected setThreshold(key: Threshold, value: string): void {
    const draft = this.draft();
    if (draft) {
      this.draft.set({ ...draft, [key]: value });
    }
  }

  protected reset(): void {
    const profile = this.profile();
    if (profile) {
      this.draft.set(draftOf(profile));
      this.saveError.set('');
    }
  }

  protected save(): void {
    const draft = this.draft();
    if (!draft || this.problems().length || this.saving()) {
      return;
    }
    this.saving.set(true);
    this.saveError.set('');
    this.lastRun.set(null);
    this.api
      .updateProfile(toRequest(draft))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.saving.set(false);
          this.apply(result.profile);
          this.lastRun.set(result.recalculation);
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.saveError.set(toApiException(error).message);
        },
      });
  }

  private apply(profile: ScoringProfile): void {
    this.profile.set(profile);
    this.draft.set(draftOf(profile));
  }
}
