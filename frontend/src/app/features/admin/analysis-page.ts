import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { Subject, catchError, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { formatDate } from '../../shared/format/date-range';
import { ResearchApi } from '../research/research.api';
import { AnalysisRun, AnalysisStatus, Strategy, selectionRule } from '../research/research.models';

const PAGE_SIZE = 10;

interface StatusView {
  label: string;
  icon: string;
}

const STATUS_VIEWS: Record<AnalysisStatus, StatusView> = {
  RUNNING: { label: 'Running', icon: 'sync' },
  SUCCESS: { label: 'Completed', icon: 'check_circle' },
  PARTIAL: { label: 'Partly failed', icon: 'warning' },
  FAILED: { label: 'Failed', icon: 'error' },
};

const TRIGGER_LABELS: Record<AnalysisRun['trigger'], string> = {
  SCHEDULED: 'Daily schedule',
  AFTER_SYNC: 'After a sync',
  MANUAL: 'Manual',
};

/** Where an administrator sees every analysis run, starts one, and switches strategies on and off. */
@Component({
  selector: 'sp-analysis-page',
  imports: [
    DatePipe,
    MatTableModule,
    MatPaginatorModule,
    MatIconModule,
    MatButtonModule,
    MatProgressBarModule,
    MatSlideToggleModule,
  ],
  templateUrl: './analysis-page.html',
  styleUrl: './analysis-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AnalysisPage {
  private readonly api = inject(ResearchApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly columns = ['startedAt', 'tradeDate', 'trigger', 'status', 'strategies', 'results'];
  protected readonly pageSize = PAGE_SIZE;

  protected readonly strategies = signal<Strategy[]>([]);
  /** Id of the strategy whose switch is being saved. */
  protected readonly saving = signal<number | null>(null);
  protected readonly runs = signal<AnalysisRun[]>([]);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly loading = signal(true);
  protected readonly loaded = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly running = signal(false);

  protected readonly date = formatDate;
  protected readonly rule = selectionRule;

  private readonly reload = new Subject<void>();

  constructor() {
    this.loadStrategies();
    this.reload
      .pipe(
        startWith(undefined),
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() =>
          this.api.runs(this.pageIndex(), PAGE_SIZE).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Page<AnalysisRun> | null>(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) {
          this.loaded.set(true);
          this.runs.set(page.items);
          this.total.set(page.meta.totalElements);
        }
      });
  }

  protected status(run: AnalysisRun): StatusView {
    return STATUS_VIEWS[run.status];
  }

  protected trigger(run: AnalysisRun): string {
    return TRIGGER_LABELS[run.trigger];
  }

  protected runNow(): void {
    this.running.set(true);
    this.api
      .runAnalysis()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (run) => {
          this.running.set(false);
          this.pageIndex.set(0);
          this.reload.next();
          const message =
            run.status === 'FAILED'
              ? `The analysis failed: ${run.errorMessage ?? 'no details'}`
              : `Analysed ${formatDate(run.tradeDate)}: ${run.rowsInserted} results added, ${run.rowsUpdated} changed, ` +
                `${run.rowsUnchanged} unchanged`;
          this.snackBar.open(message, 'Dismiss', { duration: 8000 });
        },
        error: (error: unknown) => {
          this.running.set(false);
          this.snackBar.open(toApiException(error).message, 'Dismiss', { duration: 6000 });
        },
      });
  }

  protected setActive(strategy: Strategy, active: boolean): void {
    this.saving.set(strategy.id);
    this.api
      .setActive(strategy, active)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (saved) => {
          this.saving.set(null);
          this.strategies.update((all) => all.map((each) => (each.id === saved.id ? saved : each)));
        },
        error: (error: unknown) => {
          this.saving.set(null);
          // Puts the switch back where the server has it.
          this.strategies.update((all) => [...all]);
          this.loadStrategies();
          this.snackBar.open(toApiException(error).message, 'Dismiss', { duration: 6000 });
        },
      });
  }

  protected onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.reload.next();
  }

  protected retry(): void {
    this.reload.next();
  }

  private loadStrategies(): void {
    this.api
      .allStrategies()
      .pipe(
        catchError(() => of<Strategy[]>([])),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((strategies) => this.strategies.set(strategies));
  }
}
