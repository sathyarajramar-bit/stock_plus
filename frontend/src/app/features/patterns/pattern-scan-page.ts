import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { Subject, catchError, merge, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Paged } from '../../core/api/api.models';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { daysBefore, formatDate, todayIso } from '../../shared/format/date-range';
import { readingOf, spansSeveralDays } from './pattern-reading';
import { PatternsApi } from './patterns.api';
import { PatternCatalogue, PatternScan, PatternScanItem } from './patterns.models';

interface PeriodOption {
  days: number;
  label: string;
  name: string;
}

const PERIODS: PeriodOption[] = [
  { days: 7, label: '7 days', name: 'Last 7 days' },
  { days: 30, label: '30 days', name: 'Last 30 days' },
  { days: 90, label: '90 days', name: 'Last 90 days' },
];
const DEFAULT_PERIOD_DAYS = 7;
const DEFAULT_PAGE_SIZE = 25;

/** Candlestick patterns across all stocks, newest first. */
@Component({
  selector: 'sp-pattern-scan-page',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatTableModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatSelectModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatProgressBarModule,
    SampleDataBadge,
  ],
  templateUrl: './pattern-scan-page.html',
  styleUrls: ['./pattern-table.scss', './pattern-scan-page.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PatternScanPage {
  private readonly api = inject(PatternsApi);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly periods = PERIODS;
  protected readonly columns = ['date', 'stock', 'pattern', 'reading', 'explanation'];
  protected readonly pageSizes = [10, 25, 50];
  protected readonly pattern = new FormControl('', { nonNullable: true });

  protected readonly periodDays = signal(DEFAULT_PERIOD_DAYS);
  protected readonly catalogue = signal<PatternCatalogue | null>(null);
  protected readonly scan = signal<PatternScan | null>(null);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');

  protected readonly rows = computed<PatternScanItem[]>(() => this.scan()?.detections ?? []);
  protected readonly sampleData = computed(() => this.rows().some((row) => row.sampleData));

  protected readonly date = formatDate;
  protected readonly reading = readingOf;
  protected readonly several = spansSeveralDays;

  private readonly reload = new Subject<void>();
  private readonly periodChanged = new Subject<void>();

  constructor() {
    // The definitions are an explanation next to the results: the scan works without them.
    this.api
      .catalogue()
      .pipe(
        catchError(() => of(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((catalogue) => this.catalogue.set(catalogue));

    const filterChanged = merge(this.pattern.valueChanges, this.periodChanged).pipe(tap(() => this.pageIndex.set(0)));

    // switchMap drops the answer to an older request when a newer one was made meanwhile.
    merge(filterChanged, this.reload.pipe(startWith(undefined)))
      .pipe(
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() => {
          const to = todayIso();
          const from = daysBefore(to, this.periodDays() - 1);
          return this.api.scan(this.pattern.value, from, to, this.pageIndex(), this.pageSize()).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Paged<PatternScan> | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        this.loading.set(false);
        if (result) {
          this.scan.set(result.data);
          this.total.set(result.meta.totalElements);
        }
      });
  }

  protected selectPeriod(days: number): void {
    this.periodDays.set(days);
    this.periodChanged.next();
  }

  protected onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.pageSize.set(event.pageSize);
    this.reload.next();
  }

  protected retry(): void {
    this.reload.next();
  }

  protected showAllPatterns(): void {
    this.pattern.setValue('');
  }
}
