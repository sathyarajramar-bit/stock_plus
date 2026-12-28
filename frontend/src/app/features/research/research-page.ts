import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { Subject, catchError, forkJoin, of, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate } from '../../shared/format/date-range';
import { formatPrice } from '../../shared/format/market-format';
import { classificationView, formatScore } from '../scores/score-view';
import { ResearchApi } from './research.api';
import { AnalysisDay, ResearchWatchlist, Strategy, selectionRule } from './research.models';

const DAYS_PAGE_SIZE = 10;

/** The stocks each strategy singled out on a day, and the days analysed before. */
@Component({
  selector: 'sp-research-page',
  imports: [
    RouterLink,
    MatTableModule,
    MatPaginatorModule,
    MatButtonModule,
    MatFormFieldModule,
    MatSelectModule,
    MatIconModule,
    MatProgressBarModule,
    SampleDataBadge,
  ],
  templateUrl: './research-page.html',
  styleUrl: './research-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ResearchPage {
  private readonly api = inject(ResearchApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly columns = ['rank', 'stock', 'close', 'score', 'reasons'];
  protected readonly dayColumns = ['date', 'analysed', 'met', 'selected', 'open'];
  protected readonly daysPageSize = DAYS_PAGE_SIZE;

  protected readonly strategies = signal<Strategy[] | null>(null);
  protected readonly strategiesError = signal('');
  protected readonly strategyId = signal<number | null>(null);
  /** The day shown (yyyy-MM-dd); an empty string for the latest analysed day. */
  protected readonly asOf = signal('');
  protected readonly watchlist = signal<ResearchWatchlist | null>(null);
  protected readonly days = signal<AnalysisDay[]>([]);
  protected readonly daysTotal = signal(0);
  protected readonly daysPage = signal(0);
  protected readonly loading = signal(false);
  protected readonly errorMessage = signal('');

  protected readonly strategy = computed(
    () => this.strategies()?.find((each) => each.id === this.strategyId()) ?? null,
  );
  protected readonly rule = computed(() => {
    const strategy = this.strategy();
    return strategy ? selectionRule(strategy) : '';
  });
  protected readonly entries = computed(() => this.watchlist()?.entries ?? []);

  protected readonly date = formatDate;
  protected readonly price = formatPrice;
  protected readonly score = formatScore;
  protected readonly view = classificationView;

  private readonly reload = new Subject<void>();

  constructor() {
    this.reload
      .pipe(
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() => {
          const id = this.strategyId();
          if (id === null) {
            return of(null);
          }
          return forkJoin({
            watchlist: this.api.watchlist(id, this.asOf()),
            days: this.api.days(id, this.daysPage(), DAYS_PAGE_SIZE),
          }).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<{ watchlist: ResearchWatchlist; days: Page<AnalysisDay> } | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        this.loading.set(false);
        if (result) {
          this.watchlist.set(result.watchlist);
          this.days.set(result.days.items);
          this.daysTotal.set(result.days.meta.totalElements);
        }
      });

    this.loadStrategies();
  }

  protected loadStrategies(): void {
    this.strategiesError.set('');
    this.api
      .strategies()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (strategies) => {
          this.strategies.set(strategies);
          if (strategies.length) {
            this.strategyId.set(strategies[0].id);
            this.reload.next();
          }
        },
        error: (error: unknown) => this.strategiesError.set(toApiException(error).message),
      });
  }

  protected selectStrategy(id: number): void {
    this.strategyId.set(id);
    this.asOf.set('');
    this.daysPage.set(0);
    this.watchlist.set(null);
    this.reload.next();
  }

  protected showDay(day: string): void {
    this.asOf.set(day);
    this.reload.next();
  }

  protected showLatest(): void {
    this.asOf.set('');
    this.reload.next();
  }

  protected onDaysPage(event: PageEvent): void {
    this.daysPage.set(event.pageIndex);
    this.reload.next();
  }

  protected retry(): void {
    this.reload.next();
  }
}
