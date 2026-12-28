import { ChangeDetectionStrategy, Component, DestroyRef, effect, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatTableModule } from '@angular/material/table';
import { RouterLink } from '@angular/router';
import { Subject, catchError, of, switchMap } from 'rxjs';
import { Page } from '../../core/api/api.models';
import { formatDate } from '../../shared/format/date-range';
import { formatScore } from '../scores/score-view';
import { ResearchApi } from './research.api';
import { StockAnalysis, outcomeOf } from './research.models';

const PAGE_SIZE = 8;

/** What the daily analysis stored about one stock, newest day first. Shows nothing until there is something. */
@Component({
  selector: 'sp-stock-analysis-list',
  imports: [MatTableModule, MatPaginatorModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (total() > 0) {
      <section class="panel" aria-labelledby="analysis-title">
        <div class="panel__head">
          <h2 id="analysis-title">Analysis history</h2>
          <a class="panel__note" routerLink="/research">Research watchlists</a>
        </div>
        <div class="table-scroll">
          <table mat-table [dataSource]="rows()" aria-labelledby="analysis-title">
            <ng-container matColumnDef="date">
              <th mat-header-cell *matHeaderCellDef>Trading day</th>
              <td mat-cell *matCellDef="let row" class="tabular nowrap">{{ date(row.tradeDate) }}</td>
            </ng-container>
            <ng-container matColumnDef="strategy">
              <th mat-header-cell *matHeaderCellDef>Strategy</th>
              <td mat-cell *matCellDef="let row">{{ row.strategyName }}</td>
            </ng-container>
            <ng-container matColumnDef="outcome">
              <th mat-header-cell *matHeaderCellDef>Result</th>
              <td mat-cell *matCellDef="let row" [class.listed]="row.selected">{{ outcome(row) }}</td>
            </ng-container>
            <ng-container matColumnDef="score">
              <th mat-header-cell *matHeaderCellDef class="number">Score</th>
              <td mat-cell *matCellDef="let row" class="number tabular">{{ score(row.score) }}</td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns"></tr>
          </table>
        </div>
        @if (total() > pageSize) {
          <mat-paginator
            [length]="total()"
            [pageIndex]="page()"
            [pageSize]="pageSize"
            hidePageSize
            showFirstLastButtons
            aria-label="Analysis history pages"
            (page)="onPage($event)"
          />
        }
      </section>
    }
  `,
  styles: `
    @use '../../shared/styles/data-panel';

    :host {
      display: block;
    }

    .panel {
      margin-bottom: 16px;
    }

    .panel__head {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      justify-content: space-between;
      gap: 4px 16px;
      padding: 14px 16px 10px;

      h2 {
        margin: 0;
        font: var(--mat-sys-title-medium);
      }
    }

    .panel__note {
      color: var(--mat-sys-primary);
      font: var(--mat-sys-body-small);
    }

    table {
      min-width: 620px;
    }

    .nowrap {
      white-space: nowrap;
    }

    td:not(.listed):nth-child(3) {
      color: var(--mat-sys-on-surface-variant);
    }

    .listed {
      font-weight: 600;
    }
  `,
})
export class StockAnalysisList {
  readonly symbol = input.required<string>();

  private readonly api = inject(ResearchApi);

  protected readonly columns = ['date', 'strategy', 'outcome', 'score'];
  protected readonly pageSize = PAGE_SIZE;
  protected readonly rows = signal<StockAnalysis[]>([]);
  protected readonly total = signal(0);
  protected readonly page = signal(0);

  protected readonly date = formatDate;
  protected readonly score = formatScore;
  protected readonly outcome = outcomeOf;

  private readonly reload = new Subject<void>();

  constructor() {
    // The history is an extra: when it cannot be loaded the stock page works without it.
    this.reload
      .pipe(
        switchMap(() =>
          this.api
            .ofStock(this.symbol(), this.page(), PAGE_SIZE)
            .pipe(catchError(() => of<Page<StockAnalysis> | null>(null))),
        ),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((result) => {
        this.rows.set(result?.items ?? []);
        this.total.set(result?.meta.totalElements ?? 0);
      });

    effect(() => {
      this.symbol();
      this.page.set(0);
      this.reload.next();
    });
  }

  protected onPage(event: PageEvent): void {
    this.page.set(event.pageIndex);
    this.reload.next();
  }
}
