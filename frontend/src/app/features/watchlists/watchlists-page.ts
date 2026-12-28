import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { CollectionBar, CollectionDraft } from '../../shared/components/collection-bar/collection-bar';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { StockPicker } from '../../shared/components/stock-picker/stock-picker';
import { formatDate } from '../../shared/format/date-range';
import { direction, formatChangePercent, formatPrice } from '../../shared/format/market-format';
import { classificationView, formatScore } from '../scores/score-view';
import { WatchlistsApi } from './watchlists.api';
import { Watchlist, WatchlistSummary } from './watchlists.models';

/** The user's own watchlists: one is shown at a time, with the latest quote and score of its stocks. */
@Component({
  selector: 'sp-watchlists-page',
  imports: [
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressBarModule,
    MatTooltipModule,
    CollectionBar,
    SampleDataBadge,
    StockPicker,
  ],
  templateUrl: './watchlists-page.html',
  styleUrl: './watchlists-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WatchlistsPage {
  private readonly api = inject(WatchlistsApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);
  private readonly bar = viewChild(CollectionBar);

  /** Null until loaded. */
  protected readonly lists = signal<WatchlistSummary[] | null>(null);
  protected readonly listsError = signal('');
  protected readonly selectedId = signal<number | null>(null);
  protected readonly watchlist = signal<Watchlist | null>(null);
  protected readonly loading = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly saving = signal(false);
  protected readonly barError = signal('');

  protected readonly addSymbol = signal('');
  protected readonly addNote = signal('');
  protected readonly addError = signal('');

  /** Symbol of the stock whose note is being edited. */
  protected readonly editing = signal<string | null>(null);
  protected readonly noteDraft = signal('');

  protected readonly date = formatDate;
  protected readonly price = formatPrice;
  protected readonly percent = formatChangePercent;
  protected readonly dir = direction;
  protected readonly score = formatScore;
  protected readonly view = classificationView;

  constructor() {
    this.loadLists();
  }

  protected loadLists(): void {
    this.listsError.set('');
    this.api
      .list()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (lists) => {
          this.lists.set(lists);
          const selected = this.selectedId();
          if (lists.length && !lists.some((list) => list.id === selected)) {
            this.select(lists[0].id);
          }
        },
        error: (error: unknown) => this.listsError.set(toApiException(error).message),
      });
  }

  protected select(id: number): void {
    this.selectedId.set(id);
    this.watchlist.set(null);
    this.editing.set(null);
    this.addError.set('');
    this.loadWatchlist();
  }

  protected loadWatchlist(): void {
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
        next: (watchlist) => {
          this.loading.set(false);
          // A slow answer for a list the user has already left is dropped.
          if (this.selectedId() === watchlist.id) {
            this.watchlist.set(watchlist);
          }
        },
        error: (error: unknown) => {
          this.loading.set(false);
          this.errorMessage.set(toApiException(error).message);
        },
      });
  }

  protected create(draft: CollectionDraft): void {
    this.saveCollection(this.api.create(draft), (created) => {
      this.selectedId.set(created.id);
      this.watchlist.set(created);
      this.snackBar.open(`Watchlist “${created.name}” created.`, undefined, { duration: 4000 });
    });
  }

  protected rename(draft: CollectionDraft): void {
    const id = this.selectedId();
    if (id !== null) {
      this.saveCollection(this.api.update(id, draft), (updated) => this.watchlist.set(updated));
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
          this.watchlist.set(null);
          this.loadLists();
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.barError.set(toApiException(error).message);
        },
      });
  }

  protected addStock(event: Event): void {
    event.preventDefault();
    const id = this.selectedId();
    const symbol = this.addSymbol().trim();
    if (id === null || !symbol) {
      return;
    }
    this.addError.set('');
    this.change(this.api.addStock(id, symbol, this.addNote().trim()), (message) => this.addError.set(message), () => {
      this.addSymbol.set('');
      this.addNote.set('');
    });
  }

  protected removeStock(symbol: string): void {
    const id = this.selectedId();
    if (id !== null) {
      this.change(this.api.removeStock(id, symbol), (message) => this.notify(message));
    }
  }

  protected editNote(symbol: string, note: string | null | undefined): void {
    this.noteDraft.set(note ?? '');
    this.editing.set(symbol);
  }

  protected saveNote(event: Event, symbol: string): void {
    event.preventDefault();
    const id = this.selectedId();
    if (id !== null) {
      this.change(this.api.updateNote(id, symbol, this.noteDraft().trim()), (message) => this.notify(message), () =>
        this.editing.set(null),
      );
    }
  }

  /** Runs a change to the stocks of the open list and shows the list the server answers with. */
  private change(request: Observable<Watchlist>, onError: (message: string) => void, onDone?: () => void): void {
    this.saving.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (watchlist) => {
        this.saving.set(false);
        this.watchlist.set(watchlist);
        this.lists.update(
          (lists) =>
            lists?.map((list) => (list.id === watchlist.id ? { ...list, stockCount: watchlist.stocks.length } : list)) ??
            null,
        );
        onDone?.();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        onError(toApiException(error).message);
      },
    });
  }

  private saveCollection(request: Observable<Watchlist>, onSaved: (watchlist: Watchlist) => void): void {
    this.saving.set(true);
    this.barError.set('');
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (watchlist) => {
        this.saving.set(false);
        this.bar()?.done();
        onSaved(watchlist);
        this.loadLists();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.barError.set(toApiException(error).message);
      },
    });
  }

  private notify(message: string): void {
    this.snackBar.open(message, 'Dismiss', { duration: 6000 });
  }
}
