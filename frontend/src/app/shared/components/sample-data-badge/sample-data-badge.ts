import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';

/**
 * Marks a screen or widget whose prices are generated sample data. It must be
 * shown wherever such data is displayed, so it is never mistaken for the market.
 */
@Component({
  selector: 'sp-sample-data-badge',
  imports: [MatIconModule, MatTooltipModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <span class="badge" matTooltip="Prices are generated sample data, not real market data.">
      <mat-icon aria-hidden="true">science</mat-icon>
      Sample data
    </span>
  `,
  styles: `
    .badge {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 2px 10px 2px 6px;
      border-radius: 999px;
      font: var(--mat-sys-label-medium);
      white-space: nowrap;
      color: var(--sp-notice-text);
      background: var(--sp-notice-surface);
      border: 1px solid var(--sp-notice-border);
    }

    mat-icon {
      width: 16px;
      height: 16px;
      font-size: 16px;
    }
  `,
})
export class SampleDataBadge {}
