import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, merge, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { LiveEventsService } from '../../core/live/live-events.service';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate } from '../../shared/format/date-range';
import { direction, formatChangePercent, formatPrice, formatVolumeCompact } from '../../shared/format/market-format';
import { CLASSIFICATIONS, classificationView, formatScore } from '../scores/score-view';
import { DashboardApi } from './dashboard.api';
import { Dashboard, Mover, breadthShares, sectorBars } from './dashboard.models';

interface MoverList {
  id: string;
  title: string;
  empty: string;
  rows: Mover[];
  /** The figure the list is ordered by: the change, or the volume. */
  byVolume: boolean;
}

/** How long to wait after a "data changed" event before reloading, so that a burst of events loads once. */
export const RELOAD_DEBOUNCE_MS = 1000;

/** The latest trading day at a glance. Reloads itself when the server reports new data. */
@Component({
  selector: 'sp-dashboard-page',
  imports: [
    DatePipe,
    RouterLink,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    MatTooltipModule,
    SampleDataBadge,
  ],
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DashboardPage {
  private readonly api = inject(DashboardApi);
  private readonly live = inject(LiveEventsService);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly classifications = CLASSIFICATIONS;

  protected readonly dashboard = signal<Dashboard | null>(null);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');
  /** When the data shown was last replaced because the server reported a change. */
  protected readonly refreshedAt = signal<Date | null>(null);
  protected readonly liveConnected = this.live.connected;

  protected readonly shares = computed(() => {
    const dashboard = this.dashboard();
    return dashboard ? breadthShares(dashboard.breadth) : null;
  });
  protected readonly bars = computed(() => sectorBars(this.dashboard()?.sectors ?? []));
  protected readonly scored = computed(() => {
    const counts = this.dashboard()?.scores.stocksByClassification;
    return counts ? CLASSIFICATIONS.reduce((sum, each) => sum + (counts[each] ?? 0), 0) : 0;
  });
  protected readonly patternsTotal = computed(() => {
    const patterns = this.dashboard()?.patterns;
    return patterns ? patterns.bullish + patterns.bearish + patterns.neutral : 0;
  });
  protected readonly listed = computed(() =>
    (this.dashboard()?.watchlists ?? []).reduce((sum, each) => sum + each.stocksSelected, 0),
  );
  protected readonly moverLists = computed<MoverList[]>(() => {
    const dashboard = this.dashboard();
    if (!dashboard) {
      return [];
    }
    return [
      { id: 'gainers', title: 'Largest gains', empty: 'No stock closed higher.', rows: dashboard.gainers, byVolume: false },
      { id: 'losers', title: 'Largest losses', empty: 'No stock closed lower.', rows: dashboard.losers, byVolume: false },
      { id: 'active', title: 'Most traded', empty: 'No volume was recorded.', rows: dashboard.mostActive, byVolume: true },
    ];
  });

  protected readonly date = formatDate;
  protected readonly price = formatPrice;
  protected readonly percent = formatChangePercent;
  protected readonly volume = formatVolumeCompact;
  protected readonly dir = direction;
  protected readonly score = formatScore;
  protected readonly view = classificationView;

  private readonly reload = new Subject<void>();

  constructor() {
    // Several events arrive close together when a sync finishes; one reload covers them.
    const changed = this.live.events.pipe(
      debounceTime(RELOAD_DEBOUNCE_MS),
      tap(() => this.refreshedAt.set(new Date())),
    );

    merge(this.reload, changed)
      .pipe(
        startWith(undefined),
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() =>
          this.api.get().pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Dashboard | null>(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((dashboard) => {
        this.loading.set(false);
        if (dashboard) {
          this.dashboard.set(dashboard);
        }
      });
  }

  protected count(classification: (typeof CLASSIFICATIONS)[number]): number {
    return this.dashboard()?.scores.stocksByClassification[classification] ?? 0;
  }

  /** The share of a classification among the scored stocks, for its bar. */
  protected share(classification: (typeof CLASSIFICATIONS)[number]): number {
    const scored = this.scored();
    return scored === 0 ? 0 : (this.count(classification) / scored) * 100;
  }

  protected retry(): void {
    this.reload.next();
  }
}
