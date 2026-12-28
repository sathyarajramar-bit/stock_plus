import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, map, merge, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { AuthService } from '../../core/auth/auth.service';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import {
  direction,
  formatChange,
  formatChangePercent,
  formatPrice,
  formatVolumeCompact,
} from '../../shared/format/market-format';
import { StocksApi } from './stocks.api';
import { StockSummary } from './stocks.models';

const DEFAULT_PAGE_SIZE = 20;
const SEARCH_DEBOUNCE_MS = 300;
const DATE_FORMAT = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });

@Component({
  selector: 'sp-stock-list-page',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatTableModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatIconModule,
    MatButtonModule,
    MatProgressBarModule,
    SampleDataBadge,
  ],
  templateUrl: './stock-list-page.html',
  styleUrl: './stock-list-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockListPage {
  private readonly api = inject(StocksApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly isAdmin = inject(AuthService).isAdmin;
  protected readonly columns = ['symbol', 'sector', 'close', 'change', 'changePercent', 'volume'];
  protected readonly pageSizes = [10, 20, 50];
  protected readonly search = new FormControl('', { nonNullable: true });
  protected readonly sector = new FormControl('', { nonNullable: true });

  protected readonly stocks = signal<StockSummary[]>([]);
  protected readonly sectors = signal<string[]>([]);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  protected readonly loading = signal(true);
  protected readonly loaded = signal(false);
  protected readonly errorMessage = signal('');

  protected readonly sampleData = computed(() => this.stocks().some((stock) => stock.quote?.sampleData));
  /** The trading day the prices belong to; stocks are synced together, so the newest one stands for all. */
  protected readonly pricesAsOf = computed(() => {
    const dates = this.stocks()
      .map((stock) => stock.quote?.tradeDate)
      .filter((date): date is string => !!date)
      .sort();
    return dates.length ? DATE_FORMAT.format(new Date(`${dates[dates.length - 1]}T00:00:00Z`)) : '';
  });

  protected readonly price = formatPrice;
  protected readonly change = formatChange;
  protected readonly changePercent = formatChangePercent;
  protected readonly volume = formatVolumeCompact;
  protected readonly dir = direction;

  private readonly reload = new Subject<void>();

  constructor() {
    this.api
      .sectors()
      .pipe(
        catchError(() => of<string[]>([])),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((sectors) => this.sectors.set(sectors));

    const searchChanged = this.search.valueChanges.pipe(
      map((value) => value.trim()),
      debounceTime(SEARCH_DEBOUNCE_MS),
      distinctUntilChanged(),
    );
    const filterChanged = merge(searchChanged, this.sector.valueChanges).pipe(tap(() => this.pageIndex.set(0)));

    // switchMap drops the answer to an older request when a newer one was made meanwhile.
    merge(filterChanged, this.reload.pipe(startWith(undefined)))
      .pipe(
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() =>
          this.api.list(this.search.value.trim(), this.sector.value, this.pageIndex(), this.pageSize()).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Page<StockSummary> | null>(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) {
          this.loaded.set(true);
          this.stocks.set(page.items);
          this.total.set(page.meta.totalElements);
        }
      });
  }

  protected onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.pageSize.set(event.pageSize);
    this.reload.next();
  }

  protected retry(): void {
    this.reload.next();
  }

  /** A method, not a computed signal: form controls are not signals. */
  protected filtered(): boolean {
    return this.search.value.trim() !== '' || this.sector.value !== '';
  }

  protected clearFilters(): void {
    this.search.setValue('');
    this.sector.setValue('');
  }
}
