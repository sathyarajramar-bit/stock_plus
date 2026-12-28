import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Subject, catchError, merge, of, startWith, switchMap, tap, timer } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate } from '../../shared/format/date-range';
import { formatVolume } from '../../shared/format/market-format';
import { MarketDataApi, ProviderInfo, SyncRun, SyncStatus } from './market-data.api';

const DEFAULT_PAGE_SIZE = 10;
/** How often the list is refreshed while a sync is running. */
export const POLL_INTERVAL_MS = 2000;

interface StatusView {
  label: string;
  icon: string;
}

const STATUS_VIEWS: Record<SyncStatus, StatusView> = {
  RUNNING: { label: 'Running', icon: 'sync' },
  SUCCESS: { label: 'Completed', icon: 'check_circle' },
  PARTIAL: { label: 'Partly failed', icon: 'warning' },
  FAILED: { label: 'Failed', icon: 'error' },
};

const TRIGGER_LABELS: Record<SyncRun['trigger'], string> = {
  MANUAL: 'Manual',
  STARTUP: 'At start-up',
  SCHEDULED: 'Scheduled',
};

@Component({
  selector: 'sp-market-data-page',
  imports: [
    DatePipe,
    MatTableModule,
    MatPaginatorModule,
    MatIconModule,
    MatButtonModule,
    MatProgressBarModule,
    MatTooltipModule,
    SampleDataBadge,
  ],
  templateUrl: './market-data-page.html',
  styleUrl: './market-data-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MarketDataPage {
  private readonly api = inject(MarketDataApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly columns = ['startedAt', 'trigger', 'range', 'status', 'stocks', 'rows', 'issues'];
  protected readonly pageSizes = [10, 20, 50];

  protected readonly provider = signal<ProviderInfo | null>(null);
  protected readonly runs = signal<SyncRun[]>([]);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  protected readonly loading = signal(true);
  protected readonly loaded = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly starting = signal(false);

  /** A sync is in progress; only the first page can show it, as runs are listed newest first. */
  protected readonly syncRunning = computed(() => this.runs().some((run) => run.status === 'RUNNING'));

  protected readonly date = formatDate;
  protected readonly count = formatVolume;

  private readonly reload = new Subject<void>();

  constructor() {
    this.api
      .provider()
      .pipe(
        catchError(() => of<ProviderInfo | null>(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((provider) => this.provider.set(provider));

    this.reload
      .pipe(
        startWith(undefined),
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() =>
          this.api.runs(this.pageIndex(), this.pageSize()).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Page<SyncRun> | null>(null);
            }),
          ),
        ),
        tap((page) => {
          this.loading.set(false);
          if (page) {
            this.loaded.set(true);
            this.runs.set(page.items);
            this.total.set(page.meta.totalElements);
          }
        }),
        // While a run is in progress, look again shortly; a newer reload cancels the wait.
        switchMap((page) =>
          page?.items.some((run) => run.status === 'RUNNING') ? timer(POLL_INTERVAL_MS) : of(null),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((tick) => {
        if (tick !== null) {
          this.reload.next();
        }
      });
  }

  protected startSync(): void {
    this.starting.set(true);
    this.api.startSync().subscribe({
      next: () => {
        this.starting.set(false);
        this.pageIndex.set(0);
        this.reload.next();
        this.snackBar.open('Sync started', undefined, { duration: 3000 });
      },
      error: (error: unknown) => {
        this.starting.set(false);
        this.snackBar.open(toApiException(error).message, 'Dismiss', { duration: 6000 });
        this.reload.next();
      },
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

  protected status(run: SyncRun): StatusView {
    return STATUS_VIEWS[run.status];
  }

  protected trigger(run: SyncRun): string {
    return TRIGGER_LABELS[run.trigger];
  }

  protected range(run: SyncRun): string {
    return run.fromDate ? `${formatDate(run.fromDate)} to ${formatDate(run.toDate)}` : `Up to ${formatDate(run.toDate)}`;
  }

  /** Whole seconds a finished run took. */
  protected duration(run: SyncRun): string {
    if (!run.finishedAt) {
      return '';
    }
    const seconds = Math.max(0, Math.round((Date.parse(run.finishedAt) - Date.parse(run.startedAt)) / 1000));
    if (seconds < 1) {
      return 'under 1 s';
    }
    return seconds < 60 ? `${seconds} s` : `${Math.floor(seconds / 60)} min ${seconds % 60} s`;
  }

  protected capabilities(provider: ProviderInfo): string {
    const parts = ['Daily prices'];
    parts.push(provider.intraday ? 'intraday prices' : 'no intraday prices');
    parts.push(provider.liveQuotes ? 'quotes during the session' : 'no quotes during the session');
    return parts.join(', ');
  }
}
