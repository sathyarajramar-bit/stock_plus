import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { CollectionBar, CollectionDraft } from '../../shared/components/collection-bar/collection-bar';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { StockPicker } from '../../shared/components/stock-picker/stock-picker';
import { formatDate, todayIso } from '../../shared/format/date-range';
import {
  direction,
  formatChange,
  formatChangePercent,
  formatPrice,
  formatRupees,
  formatVolume,
} from '../../shared/format/market-format';
import { PortfolioApi } from './portfolio.api';
import {
  Portfolio,
  PortfolioSummary,
  TradeDraft,
  TradeField,
  Transaction,
  draftAmount,
  emptyDraft,
  toRequest,
  tradeProblems,
} from './portfolio.models';

const TRADES_PAGE_SIZE = 10;

/** The user's portfolios: one is shown at a time, valued at the latest stored closing prices. */
@Component({
  selector: 'sp-portfolio-page',
  imports: [
    RouterLink,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatPaginatorModule,
    MatProgressBarModule,
    MatTooltipModule,
    CollectionBar,
    SampleDataBadge,
    StockPicker,
  ],
  templateUrl: './portfolio-page.html',
  styleUrl: './portfolio-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PortfolioPage {
  private readonly api = inject(PortfolioApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);
  private readonly bar = viewChild(CollectionBar);

  protected readonly today = todayIso();
  protected readonly pageSize = TRADES_PAGE_SIZE;

  /** Null until loaded. */
  protected readonly portfolios = signal<PortfolioSummary[] | null>(null);
  protected readonly listError = signal('');
  protected readonly selectedId = signal<number | null>(null);
  protected readonly portfolio = signal<Portfolio | null>(null);
  protected readonly loading = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly saving = signal(false);
  protected readonly barError = signal('');

  protected readonly trades = signal<Page<Transaction> | null>(null);
  protected readonly tradesPage = signal(0);
  protected readonly tradesError = signal('');
  /** Id of the trade whose removal is being confirmed. */
  protected readonly removing = signal<number | null>(null);

  protected readonly draft = signal<TradeDraft>(emptyDraft(this.today));
  /** Problems are shown once the form was submitted, not while it is first being filled in. */
  protected readonly submitted = signal(false);
  protected readonly tradeError = signal('');
  protected readonly problems = computed(() => (this.submitted() ? tradeProblems(this.draft(), this.today) : {}));
  protected readonly amount = computed(() => draftAmount(this.draft()));

  protected readonly date = formatDate;
  protected readonly price = formatPrice;
  protected readonly rupees = formatRupees;
  protected readonly signed = formatChange;
  protected readonly percent = formatChangePercent;
  protected readonly whole = formatVolume;
  protected readonly dir = direction;

  constructor() {
    this.loadPortfolios();
  }

  protected loadPortfolios(): void {
    this.listError.set('');
    this.api
      .list()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (portfolios) => {
          this.portfolios.set(portfolios);
          const selected = this.selectedId();
          if (portfolios.length && !portfolios.some((each) => each.id === selected)) {
            this.select(portfolios[0].id);
          }
        },
        error: (error: unknown) => this.listError.set(toApiException(error).message),
      });
  }

  protected select(id: number): void {
    this.selectedId.set(id);
    this.portfolio.set(null);
    this.trades.set(null);
    this.tradesPage.set(0);
    this.removing.set(null);
    this.resetTradeForm();
    this.loadPortfolio();
    this.loadTrades();
  }

  protected loadPortfolio(): void {
    const id = this.selectedId();
    if (id === null) {
      return;
    }
    this.loading.set(true);
    this.errorMessage.set('');
    this.api
      .get(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (portfolio) => {
          this.loading.set(false);
          // A slow answer for a portfolio the user has already left is dropped.
          if (this.selectedId() === portfolio.id) {
            this.portfolio.set(portfolio);
          }
        },
        error: (error: unknown) => {
          this.loading.set(false);
          this.errorMessage.set(toApiException(error).message);
        },
      });
  }

  protected loadTrades(): void {
    const id = this.selectedId();
    if (id === null) {
      return;
    }
    this.tradesError.set('');
    this.api
      .transactions(id, this.tradesPage(), TRADES_PAGE_SIZE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (page) => {
          if (this.selectedId() !== id) {
            return;
          }
          // Removing the last trade of the last page leaves that page empty: step back.
          if (page.items.length === 0 && this.tradesPage() > 0) {
            this.tradesPage.update((current) => current - 1);
            this.loadTrades();
            return;
          }
          this.trades.set(page);
        },
        error: (error: unknown) => this.tradesError.set(toApiException(error).message),
      });
  }

  protected changeTradesPage(event: PageEvent): void {
    this.tradesPage.set(event.pageIndex);
    this.loadTrades();
  }

  protected create(draft: CollectionDraft): void {
    this.saveCollection(this.api.create(draft), (created) => {
      this.selectedId.set(created.id);
      this.portfolio.set(created);
      this.trades.set(null);
      this.tradesPage.set(0);
      this.resetTradeForm();
      this.loadTrades();
      this.snackBar.open(`Portfolio “${created.name}” created.`, undefined, { duration: 4000 });
    });
  }

  protected rename(draft: CollectionDraft): void {
    const id = this.selectedId();
    if (id !== null) {
      this.saveCollection(this.api.update(id, draft), (updated) => this.portfolio.set(updated));
    }
  }

  protected remove(): void {
    const id = this.selectedId();
    if (id === null) {
      return;
    }
    this.saving.set(true);
    this.barError.set('');
    this.api
      .delete(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.bar()?.done();
          this.selectedId.set(null);
          this.portfolio.set(null);
          this.trades.set(null);
          this.loadPortfolios();
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.barError.set(toApiException(error).message);
        },
      });
  }

  protected set<K extends keyof TradeDraft>(field: K, value: TradeDraft[K]): void {
    this.draft.update((draft) => ({ ...draft, [field]: value }));
  }

  protected problem(field: TradeField): string {
    return this.problems()[field] ?? '';
  }

  protected recordTrade(event: Event): void {
    event.preventDefault();
    const id = this.selectedId();
    this.submitted.set(true);
    this.tradeError.set('');
    if (id === null || Object.keys(tradeProblems(this.draft(), this.today)).length > 0) {
      return;
    }
    const request = toRequest(this.draft());
    this.saving.set(true);
    this.api
      .addTransaction(id, request)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (trade) => {
          this.saving.set(false);
          // The kind of trade and the day stay: several trades of one day are often entered in a row.
          this.draft.update((draft) => ({ ...emptyDraft(this.today), type: draft.type, tradeDate: draft.tradeDate }));
          this.submitted.set(false);
          this.snackBar.open(
            `${trade.type === 'BUY' ? 'Purchase' : 'Sale'} of ${this.whole(trade.quantity)} ${trade.symbol} recorded.`,
            undefined,
            { duration: 4000 },
          );
          this.afterTradesChanged();
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.tradeError.set(toApiException(error).message);
        },
      });
  }

  protected removeTrade(trade: Transaction): void {
    const id = this.selectedId();
    if (id === null) {
      return;
    }
    this.saving.set(true);
    this.api
      .deleteTransaction(id, trade.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.removing.set(null);
          this.afterTradesChanged();
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.removing.set(null);
          this.snackBar.open(toApiException(error).message, 'Dismiss', { duration: 10000 });
        },
      });
  }

  private afterTradesChanged(): void {
    this.tradesPage.set(0);
    this.loadPortfolio();
    this.loadTrades();
    this.loadPortfolios();
  }

  private resetTradeForm(): void {
    this.draft.set(emptyDraft(this.today));
    this.submitted.set(false);
    this.tradeError.set('');
  }

  private saveCollection(request: Observable<Portfolio>, onSaved: (portfolio: Portfolio) => void): void {
    this.saving.set(true);
    this.barError.set('');
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (portfolio) => {
        this.saving.set(false);
        this.bar()?.done();
        onSaved(portfolio);
        this.loadPortfolios();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.barError.set(toApiException(error).message);
      },
    });
  }
}
