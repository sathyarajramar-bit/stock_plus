import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { formatDate } from '../../shared/format/date-range';
import { ScoreBreakdown } from './score-breakdown';
import { classificationView, formatScore } from './score-view';
import { StockScore } from './scores.models';

/** The latest score of one stock with what each component found. */
@Component({
  selector: 'sp-score-card',
  imports: [MatIconModule, RouterLink, ScoreBreakdown],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="head">
      <h2 id="score-title">Research score</h2>
      @if (score().tradeDate) {
        <span class="note">Daily, as of {{ date(score().tradeDate) }}</span>
      }
    </div>

    @if (view(); as v) {
      <div class="headline">
        <span class="value tabular">{{ format(score().score) }}</span>
        <span class="of">out of 100</span>
        <span class="classification">
          <mat-icon aria-hidden="true">{{ v.icon }}</mat-icon>
          {{ v.label }}
        </span>
      </div>
      <div class="meter" aria-hidden="true"><span [style.width.%]="score().score"></span></div>
      @if ((score().coveragePercent ?? 100) < 100) {
        <p class="coverage">
          Based on components carrying {{ score().coveragePercent }}% of the total weight; the others could not be
          rated on this day.
        </p>
      }
      <sp-score-breakdown [components]="score().components" />
      <p class="disclaimer">
        The score counts technical conditions met by past prices, and the classification is a research label for
        that count. It is not a forecast and not a recommendation to buy or sell.
        <a routerLink="/scores" fragment="method">How the score is calculated</a>
      </p>
    } @else {
      <p class="empty">
        This stock has no score yet: too little of its history is stored for enough components to be rated.
      </p>
    }
  `,
  styles: `
    :host {
      display: block;
      padding: 14px 16px 16px;
    }

    .head {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      justify-content: space-between;
      gap: 4px 16px;
      margin-bottom: 8px;
    }

    h2 {
      margin: 0;
      font: var(--mat-sys-title-medium);
    }

    .note,
    .of {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .headline {
      display: flex;
      flex-wrap: wrap;
      align-items: baseline;
      gap: 4px 10px;
    }

    .value {
      font: var(--mat-sys-headline-medium);
      font-weight: 600;
    }

    .classification {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      margin-left: 8px;
      font: var(--mat-sys-title-small);

      mat-icon {
        width: 18px;
        height: 18px;
        font-size: 18px;
      }
    }

    .meter {
      max-width: 420px;
      height: 6px;
      margin: 8px 0 4px;
      border-radius: 3px;
      background: var(--mat-sys-surface-container-highest);
      overflow: hidden;

      span {
        display: block;
        height: 100%;
        border-radius: 3px;
        background: var(--mat-sys-primary);
      }
    }

    .coverage {
      margin: 6px 0 0;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    sp-score-breakdown {
      margin-top: 16px;
      padding-top: 14px;
      border-top: 1px solid var(--mat-sys-outline-variant);
    }

    .disclaimer {
      max-width: 78ch;
      margin: 16px 0 0;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);

      a {
        color: var(--mat-sys-primary);
        white-space: nowrap;
      }
    }

    .empty {
      margin: 0;
    }
  `,
})
export class ScoreCard {
  readonly score = input.required<StockScore>();

  protected readonly view = computed(() => {
    const classification = this.score().classification;
    return classification ? classificationView(classification) : null;
  });

  protected readonly date = formatDate;
  protected readonly format = formatScore;
}
