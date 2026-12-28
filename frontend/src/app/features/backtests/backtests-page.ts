import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate, todayIso } from '../../shared/format/date-range';
import {
  direction,
  formatChange,
  formatChangePercent,
  formatPrice,
  formatRupees,
  formatVolume,
} from '../../shared/format/market-format';
import { ResearchApi } from '../research/research.api';
import { Strategy } from '../research/research.models';
import { BacktestsApi } from './backtests.api';
import {
  Backtest,
  BacktestDefaults,
  BacktestDraft,
  BacktestSummary,
  BacktestTrade,
  DraftField,
  draftFrom,
  draftOf,
  draftProblems,
  exitRule,
  toRequest,
} from './backtests.models';
import { EquityChart } from './equity-chart';

const TRADES_PAGE_SIZE = 25;
const RESULTS_PAGE_SIZE = 10;
const NO_VALUE = '—';

/**
 * Backtesting: what trading a strategy's signals would have come to over a past period.
 * A simulation on stored history. Nothing on this page is a forecast.
 */
@Component({
  selector: 'sp-backtests-page',
  imports: [
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatSelectModule,
    MatTooltipModule,
    SampleDataBadge,
    EquityChart,
  ],
  templateUrl: './backtests-page.html',
  styleUrl: './backtests-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BacktestsPage {
  private readonly api = inject(BacktestsApi);
  private readonly researchApi = inject(ResearchApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly today = todayIso();
  protected readonly tradesPageSize = TRADES_PAGE_SIZE;
  protected readonly resultsPageSize = RESULTS_PAGE_SIZE;

  /** Null until loaded. */
  protected readonly defaults = signal<BacktestDefaults | null>(null);
  protected readonly strategies = signal<Strategy[]>([]);
  protected readonly setupError = signal('');

  protected readonly draft = signal<BacktestDraft | null>(null);
  /** Problems are shown once the form was submitted, not while it is first being filled in. */
  protected readonly submitted = signal(false);
  protected readonly running = signal(false);
  protected readonly runError = signal('');
  protected readonly problems = computed(() => {
    const draft = this.draft();
    const defaults = this.defaults();
    return this.submitted() && draft && defaults ? draftProblems(draft, defaults, this.today) : {};
  });

  protected readonly result = signal<Backtest | null>(null);
  protected readonly resultLoading = signal(false);
  protected readonly resultError = signal('');
  protected readonly trades = signal<Page<BacktestTrade> | null>(null);
  protected readonly tradesError = signal('');

  protected readonly results = signal<Page<BacktestSummary> | null>(null);
  protected readonly resultsError = signal('');
  /** Id of the result whose deletion is being confirmed. */
  protected readonly removing = signal<number | null>(null);

  protected readonly exits = computed(() => {
    const result = this.result();
    return result ? exitRule(result.parameters) : '';
  });

  protected readonly date = formatDate;
  protected readonly price = formatPrice;
  protected readonly rupees = formatRupees;
  protected readonly signed = formatChange;
  protected readonly signedPercent = formatChangePercent;
  protected readonly whole = formatVolume;
  protected readonly dir = direction;

  constructor() {
    this.loadSetup();
    this.loadResults(0);
  }

  /** 54.5 → "54.50%"; a figure that could not be worked out → "—". */
  protected percent(value: number | null | undefined): string {
    return value === null || value === undefined ? NO_VALUE : `${formatPrice(value)}%`;
  }

  protected ratio(value: number | null | undefined): string {
    return value === null || value === undefined ? NO_VALUE : formatPrice(value);
  }

  protected loadSetup(): void {
    this.setupError.set('');
    forkJoin({ defaults: this.api.defaults(), strategies: this.researchApi.strategies() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ defaults, strategies }) => {
          this.defaults.set(defaults);
          this.strategies.set(strategies);
          if (this.draft() === null) {
            this.draft.set(draftOf(defaults, strategies[0]?.id ?? null));
          }
        },
        error: (error: unknown) => this.setupError.set(toApiException(error).message),
      });
  }

  protected set<K extends DraftField>(field: K, value: BacktestDraft[K]): void {
    this.draft.update((draft) => (draft ? { ...draft, [field]: value } : draft));
    this.runError.set('');
  }

  protected problem(field: DraftField): string {
    return this.problems()[field] ?? '';
  }

  protected strategy(id: number | null): Strategy | undefined {
    return this.strategies().find((each) => each.id === id);
  }

  protected run(event: Event): void {
    event.preventDefault();
    const draft = this.draft();
    const defaults = this.defaults();
    if (!draft || !defaults || this.running()) {
      return;
    }
    this.submitted.set(true);
    if (Object.keys(draftProblems(draft, defaults, this.today)).length > 0) {
      return;
    }
    this.running.set(true);
    this.runError.set('');
    this.api
      .run(toRequest(draft))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.running.set(false);
          this.submitted.set(false);
          this.show(result);
          this.loadResults(0);
        },
        error: (error: unknown) => {
          this.running.set(false);
          this.runError.set(toApiException(error).message);
        },
      });
  }

  /** Opens a stored result. */
  protected open(id: number): void {
    this.resultLoading.set(true);
    this.resultError.set('');
    this.api
      .get(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.resultLoading.set(false);
          this.show(result);
        },
        error: (error: unknown) => {
          this.resultLoading.set(false);
          this.resultError.set(toApiException(error).message);
        },
      });
  }

  /** Puts the settings of the shown result back into the form, to change them and run again. */
  protected reuse(): void {
    const result = this.result();
    if (!result) {
      return;
    }
    const draft = draftFrom(result);
    // A strategy that no longer exists cannot be run again; the first one stands in.
    if (!this.strategy(draft.strategyId)) {
      draft.strategyId = this.strategies()[0]?.id ?? null;
    }
    this.draft.set(draft);
    this.submitted.set(false);
    this.runError.set('');
    this.snackBar.open('The settings are in the form.', undefined, { duration: 3000 });
  }

  protected loadTrades(page: number): void {
    const result = this.result();
    if (!result) {
      return;
    }
    this.tradesError.set('');
    this.api
      .trades(result.id, page, TRADES_PAGE_SIZE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (trades) => {
          // A slow answer for a result that is no longer shown is dropped.
          if (this.result()?.id === result.id) {
            this.trades.set(trades);
          }
        },
        error: (error: unknown) => this.tradesError.set(toApiException(error).message),
      });
  }

  protected changeTradesPage(event: PageEvent): void {
    this.loadTrades(event.pageIndex);
  }

  protected loadResults(page: number): void {
    this.resultsError.set('');
    this.api
      .list(page, RESULTS_PAGE_SIZE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (results) => {
          // Deleting the only result of the last page leaves that page empty: step back.
          if (results.items.length === 0 && page > 0) {
            this.loadResults(page - 1);
            return;
          }
          this.results.set(results);
        },
        error: (error: unknown) => this.resultsError.set(toApiException(error).message),
      });
  }

  protected changeResultsPage(event: PageEvent): void {
    this.removing.set(null);
    this.loadResults(event.pageIndex);
  }

  protected remove(id: number): void {
    this.api
      .delete(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.removing.set(null);
          if (this.result()?.id === id) {
            this.result.set(null);
            this.trades.set(null);
          }
          this.loadResults(this.results()?.meta.page ?? 0);
          this.snackBar.open('Result deleted.', undefined, { duration: 3000 });
        },
        error: (error: unknown) => {
          this.removing.set(null);
          this.snackBar.open(toApiException(error).message, 'Close', { duration: 6000 });
        },
      });
  }

  private show(result: Backtest): void {
    this.result.set(result);
    this.resultError.set('');
    this.trades.set(null);
    this.loadTrades(0);
  }
}
