import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { Subject, catchError, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Paged } from '../../core/api/api.models';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate } from '../../shared/format/date-range';
import { ScoreBreakdown } from './score-breakdown';
import { CLASSIFICATIONS, classificationRanges, classificationView, formatScore } from './score-view';
import { ScoresApi } from './scores.api';
import { Classification, ScoreRanking, ScoreRankingItem, ScoringProfile } from './scores.models';

const DEFAULT_PAGE_SIZE = 25;

/** The scores of all stocks on the latest scored day, highest first, and how they are calculated. */
@Component({
  selector: 'sp-scores-page',
  imports: [
    RouterLink,
    MatTableModule,
    MatPaginatorModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatProgressBarModule,
    SampleDataBadge,
    ScoreBreakdown,
  ],
  templateUrl: './scores-page.html',
  styleUrl: './scores-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ScoresPage {
  private readonly api = inject(ScoresApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly columns = ['rank', 'stock', 'score', 'classification', 'details'];
  protected readonly pageSizes = [10, 25, 50];
  protected readonly classifications = CLASSIFICATIONS;

  protected readonly classification = signal<Classification | ''>('');
  protected readonly ranking = signal<ScoreRanking | null>(null);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');
  /** Symbol of the row whose component breakdown is open. */
  protected readonly expanded = signal<string | null>(null);
  protected readonly profile = signal<ScoringProfile | null>(null);

  protected readonly rows = computed<ScoreRankingItem[]>(() => this.ranking()?.scores ?? []);
  protected readonly sampleData = computed(() => this.rows().some((row) => row.sampleData));
  protected readonly allCount = computed(() => {
    const counts = this.ranking()?.stocksByClassification;
    return counts ? CLASSIFICATIONS.reduce((sum, each) => sum + (counts[each] ?? 0), 0) : 0;
  });
  protected readonly ranges = computed(() => {
    const profile = this.profile();
    return profile ? classificationRanges(profile) : [];
  });
  protected readonly totalWeight = computed(() =>
    (this.profile()?.components ?? []).reduce((sum, component) => sum + component.weight, 0),
  );

  protected readonly date = formatDate;
  protected readonly format = formatScore;
  protected readonly view = classificationView;
  protected readonly breakdownColumns = ['breakdown'];

  private readonly reload = new Subject<void>();

  constructor() {
    // The method is an explanation next to the ranking: the ranking works without it.
    this.api
      .methodology()
      .pipe(
        catchError(() => of(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((profile) => this.profile.set(profile));

    this.reload
      .pipe(
        startWith(undefined),
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() =>
          this.api.ranking(this.classification(), this.pageIndex(), this.pageSize()).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Paged<ScoreRanking> | null>(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        this.loading.set(false);
        if (result) {
          this.ranking.set(result.data);
          this.total.set(result.meta.totalElements);
          this.expanded.set(null);
        }
      });
  }

  protected count(classification: Classification): number {
    return this.ranking()?.stocksByClassification[classification] ?? 0;
  }

  /** Position in the whole ranking, not on the page. */
  protected rank(index: number): number {
    return this.pageIndex() * this.pageSize() + index + 1;
  }

  protected selectClassification(classification: Classification | ''): void {
    this.classification.set(classification);
    this.pageIndex.set(0);
    this.reload.next();
  }

  protected toggle(row: ScoreRankingItem): void {
    this.expanded.set(this.expanded() === row.symbol ? null : row.symbol);
  }

  protected onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.pageSize.set(event.pageSize);
    this.reload.next();
  }

  protected retry(): void {
    this.reload.next();
  }
}
