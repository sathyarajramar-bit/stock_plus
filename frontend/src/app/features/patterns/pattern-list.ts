import { ChangeDetectionStrategy, Component, computed, effect, input, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatTableModule } from '@angular/material/table';
import { formatDate } from '../../shared/format/date-range';
import { readingOf, spansSeveralDays } from './pattern-reading';
import { DetectedPattern } from './patterns.models';

const PAGE_SIZE = 5;

/** The candlestick patterns of one stock in the period shown, newest first. */
@Component({
  selector: 'sp-pattern-list',
  imports: [MatTableModule, MatPaginatorModule, MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="panel__head">
      <h2 id="patterns-title">Candlestick patterns</h2>
      <span class="panel__note">{{ countLabel() }}</span>
    </div>

    @if (rows().length) {
      <div class="table-scroll">
        <table mat-table [dataSource]="pageRows()" aria-labelledby="patterns-title">
          <ng-container matColumnDef="date">
            <th mat-header-cell *matHeaderCellDef>Completed</th>
            <td mat-cell *matCellDef="let row" class="tabular nowrap">
              {{ date(row.detectedDate) }}
              @if (several(row.startDate, row.detectedDate)) {
                <span class="sub">from {{ date(row.startDate) }}</span>
              }
            </td>
          </ng-container>
          <ng-container matColumnDef="pattern">
            <th mat-header-cell *matHeaderCellDef>Pattern</th>
            <td mat-cell *matCellDef="let row" class="nowrap">
              <span class="name">{{ row.name }}</span>
              <span class="sub">{{ row.candles }} {{ row.candles === 1 ? 'candle' : 'candles' }}</span>
            </td>
          </ng-container>
          <ng-container matColumnDef="reading">
            <th mat-header-cell *matHeaderCellDef>Traditional reading</th>
            <td mat-cell *matCellDef="let row" class="nowrap">
              <span class="reading">
                <mat-icon aria-hidden="true">{{ reading(row.direction).icon }}</mat-icon>
                {{ reading(row.direction).label }}
              </span>
            </td>
          </ng-container>
          <ng-container matColumnDef="explanation">
            <th mat-header-cell *matHeaderCellDef>What was observed</th>
            <td mat-cell *matCellDef="let row" class="explanation">{{ row.explanation }}</td>
          </ng-container>

          <tr mat-header-row *matHeaderRowDef="columns"></tr>
          <tr mat-row *matRowDef="let row; columns: columns"></tr>
        </table>
      </div>
      @if (rows().length > pageSize) {
        <mat-paginator
          [length]="rows().length"
          [pageIndex]="page()"
          [pageSize]="pageSize"
          hidePageSize
          showFirstLastButtons
          aria-label="Pattern pages"
          (page)="onPage($event)"
        />
      }
    } @else {
      <p class="none">No pattern completed in this period.</p>
    }
    <p class="disclaimer">
      A pattern describes the shape of past candles, and its reading is a convention. It does not predict what the
      price does next and is not a recommendation.
    </p>
  `,
  styleUrl: './pattern-table.scss',
})
export class PatternList {
  /** Oldest first, as the API returns them. */
  readonly patterns = input.required<DetectedPattern[]>();

  protected readonly columns = ['date', 'pattern', 'reading', 'explanation'];
  protected readonly pageSize = PAGE_SIZE;
  protected readonly page = signal(0);

  protected readonly rows = computed(() => [...this.patterns()].reverse());
  protected readonly pageRows = computed(() => {
    const start = this.page() * PAGE_SIZE;
    return this.rows().slice(start, start + PAGE_SIZE);
  });
  protected readonly countLabel = computed(() => {
    const count = this.rows().length;
    return count === 1 ? '1 in the period shown' : `${count} in the period shown`;
  });

  protected readonly date = formatDate;
  protected readonly reading = readingOf;
  protected readonly several = spansSeveralDays;

  constructor() {
    // A new period starts on its first page.
    effect(() => {
      this.patterns();
      this.page.set(0);
    });
  }

  protected onPage(event: PageEvent): void {
    this.page.set(event.pageIndex);
  }
}
