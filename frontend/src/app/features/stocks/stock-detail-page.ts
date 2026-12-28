import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { Subject, catchError, combineLatest, filter, forkJoin, map, merge, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { ChartPattern, PriceChart } from '../../shared/components/price-chart/price-chart';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate, monthsBefore } from '../../shared/format/date-range';
import {
  direction,
  formatChange,
  formatChangePercent,
  formatPrice,
  formatRupees,
  formatVolume,
  formatVolumeCompact,
} from '../../shared/format/market-format';
import { PatternList } from '../patterns/pattern-list';
import { StockAnalysisList } from '../research/stock-analysis-list';
import { ScoreCard } from '../scores/score-card';
import { ScoresApi } from '../scores/scores.api';
import { StockScore } from '../scores/scores.models';
import { PatternsApi } from '../patterns/patterns.api';
import { DetectedPattern } from '../patterns/patterns.models';
import { IndicatorSummary } from './indicator-summary';
import { WatchlistMenu } from '../watchlists/watchlist-menu';
import { StocksApi } from './stocks.api';
import { Candle, IndicatorPoint, LatestIndicators, PriceHistory, StockDetail } from './stocks.models';

interface RangeOption {
  label: string;
  /** Spoken name for screen readers. */
  name: string;
  months: number;
}

interface HistoryRow extends Candle {
  /** Close compared with the previous trading day's close; null for the oldest row loaded. */
  changePercent: number | null;
}

const RANGES: RangeOption[] = [
  { label: '1M', name: '1 month', months: 1 },
  { label: '3M', name: '3 months', months: 3 },
  { label: '6M', name: '6 months', months: 6 },
  { label: '1Y', name: '1 year', months: 12 },
  { label: '2Y', name: '2 years', months: 24 },
];
const DEFAULT_RANGE_MONTHS = 6;
const HISTORY_PAGE_SIZE = 10;

@Component({
  selector: 'sp-stock-detail-page',
  imports: [
    RouterLink,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatTableModule,
    PriceChart,
    SampleDataBadge,
    IndicatorSummary,
    PatternList,
    ScoreCard,
    StockAnalysisList,
    WatchlistMenu,
  ],
  templateUrl: './stock-detail-page.html',
  styleUrl: './stock-detail-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockDetailPage {
  /** From the route: /stocks/:symbol */
  readonly symbol = input.required<string>();

  private readonly api = inject(StocksApi);
  private readonly patternsApi = inject(PatternsApi);
  private readonly scoresApi = inject(ScoresApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly ranges = RANGES;
  protected readonly historyColumns = ['date', 'open', 'high', 'low', 'close', 'changePercent', 'volume'];
  protected readonly historyPageSize = HISTORY_PAGE_SIZE;

  protected readonly stock = signal<StockDetail | null>(null);
  protected readonly stockLoading = signal(true);
  protected readonly stockError = signal('');
  protected readonly notFound = signal(false);

  protected readonly rangeMonths = signal(DEFAULT_RANGE_MONTHS);
  protected readonly history = signal<PriceHistory | null>(null);
  protected readonly historyLoading = signal(false);
  protected readonly historyError = signal('');
  protected readonly historyPage = signal(0);
  /** Indicator values for the days on the chart; empty when they could not be loaded. */
  protected readonly indicatorPoints = signal<IndicatorPoint[]>([]);
  protected readonly latestIndicators = signal<LatestIndicators | null>(null);
  /** The latest research score; null when it could not be loaded. */
  protected readonly score = signal<StockScore | null>(null);
  /** Candlestick patterns that completed on the days on the chart; null when they could not be loaded. */
  protected readonly patterns = signal<DetectedPattern[] | null>(null);
  protected readonly chartPatterns = computed<ChartPattern[]>(() =>
    (this.patterns() ?? []).map((p) => ({ date: p.detectedDate, name: p.name, direction: p.direction })),
  );

  protected readonly candles = computed(() => this.history()?.candles ?? []);
  protected readonly sampleData = computed(
    () => !!this.stock()?.quote?.sampleData || !!this.history()?.sampleData,
  );

  /** Newest first, as a statement reads; the chart shows the same days oldest first. */
  private readonly historyRows = computed<HistoryRow[]>(() => {
    const candles = this.candles();
    return candles
      .map((candle, index) => {
        const previous = index > 0 ? candles[index - 1] : null;
        return {
          ...candle,
          changePercent: previous ? ((candle.close - previous.close) / previous.close) * 100 : null,
        };
      })
      .reverse();
  });
  protected readonly historyTotal = computed(() => this.historyRows().length);
  protected readonly historyPageRows = computed(() => {
    const start = this.historyPage() * HISTORY_PAGE_SIZE;
    return this.historyRows().slice(start, start + HISTORY_PAGE_SIZE);
  });

  protected readonly price = formatPrice;
  protected readonly rupees = formatRupees;
  protected readonly change = formatChange;
  protected readonly changePercent = formatChangePercent;
  protected readonly volume = formatVolume;
  protected readonly volumeCompact = formatVolumeCompact;
  protected readonly date = formatDate;
  protected readonly dir = direction;

  private readonly reloadStock = new Subject<void>();
  private readonly reloadHistory = new Subject<void>();

  constructor() {
    const symbol$ = toObservable(this.symbol);

    merge(symbol$, this.reloadStock.pipe(map(() => this.symbol())))
      .pipe(
        tap(() => {
          this.stock.set(null);
          this.history.set(null);
          this.indicatorPoints.set([]);
          this.patterns.set(null);
          this.latestIndicators.set(null);
          this.score.set(null);
          this.stockLoading.set(true);
          this.stockError.set('');
          this.notFound.set(false);
        }),
        switchMap((symbol) =>
          this.api.detail(symbol).pipe(
            catchError((error: unknown) => {
              const exception = toApiException(error);
              if (exception.status === 404) {
                this.notFound.set(true);
              } else {
                this.stockError.set(exception.message);
              }
              return of<StockDetail | null>(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((stock) => {
        this.stockLoading.set(false);
        this.stock.set(stock);
      });

    // The indicator summary is an extra: when it cannot be loaded the page works without it.
    toObservable(this.stock)
      .pipe(
        filter((stock): stock is StockDetail => !!stock?.quote),
        switchMap((stock) => this.api.latestIndicators(stock.symbol).pipe(catchError(() => of(null)))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((latest) => this.latestIndicators.set(latest));

    // So is the score.
    toObservable(this.stock)
      .pipe(
        filter((stock): stock is StockDetail => !!stock?.quote),
        switchMap((stock) => this.scoresApi.latest(stock.symbol).pipe(catchError(() => of(null)))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((score) => this.score.set(score));

    // The range ends on the stock's latest trading day, so it is loaded once the stock is known.
    combineLatest([
      toObservable(this.stock).pipe(filter((stock): stock is StockDetail => !!stock?.quote)),
      toObservable(this.rangeMonths),
      this.reloadHistory.pipe(startWith(undefined)),
    ])
      .pipe(
        tap(() => {
          this.historyLoading.set(true);
          this.historyError.set('');
        }),
        switchMap(([stock, months]) => {
          const to = stock.quote!.tradeDate;
          const from = monthsBefore(to, months);
          // Prices and indicators arrive together, so the chart never shows one range of each.
          return forkJoin({
            history: this.api.prices(stock.symbol, from, to),
            // Without indicators the chart still shows prices and volume.
            indicators: this.api.indicators(stock.symbol, from, to).pipe(
              map((series) => series.points),
              catchError(() => of<IndicatorPoint[]>([])),
            ),
            // The same goes for patterns.
            patterns: this.patternsApi.forStock(stock.symbol, from, to).pipe(
              map((result) => result.patterns),
              catchError(() => of<DetectedPattern[] | null>(null)),
            ),
          }).pipe(
            catchError((error: unknown) => {
              this.historyError.set(toApiException(error).message);
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        this.historyLoading.set(false);
        if (result) {
          this.indicatorPoints.set(result.indicators);
          this.patterns.set(result.patterns);
          this.history.set(result.history);
          this.historyPage.set(0);
        }
      });
  }

  protected selectRange(months: number): void {
    this.rangeMonths.set(months);
  }

  protected onHistoryPage(event: PageEvent): void {
    this.historyPage.set(event.pageIndex);
  }

  protected retryStock(): void {
    this.reloadStock.next();
  }

  protected retryHistory(): void {
    this.reloadHistory.next();
  }
}
