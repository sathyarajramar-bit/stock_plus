import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { formatDate } from '../../shared/format/date-range';
import { describeIndicators } from './indicator-facts';
import { LatestIndicators } from './stocks.models';

/** The latest indicator values of a stock, each with a plain statement of where it stands. */
@Component({
  selector: 'sp-indicator-summary',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="head">
      <h2 id="indicators-title">Technical indicators</h2>
      @if (latest().indicators; as point) {
        <span class="note">Daily, as of {{ date(point.date) }}</span>
      }
    </div>

    @if (groups().length) {
      <div class="groups">
        @for (group of groups(); track group.title) {
          <section [attr.aria-label]="group.title">
            <h3>{{ group.title }}</h3>
            <dl>
              @for (fact of group.facts; track fact.label) {
                <div class="fact">
                  <dt>{{ fact.label }}</dt>
                  <dd class="tabular">{{ fact.value }}</dd>
                  @if (fact.note) {
                    <dd class="fact__note">{{ fact.note }}</dd>
                  }
                </div>
              }
            </dl>
          </section>
        }
      </div>
      <p class="disclaimer">
        Indicators summarise past prices. They do not predict future prices and are not a recommendation.
      </p>
    } @else {
      <p class="empty">Indicators have not been calculated for this stock yet.</p>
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
      margin-bottom: 12px;
    }

    h2 {
      margin: 0;
      font: var(--mat-sys-title-medium);
    }

    .note,
    .disclaimer,
    .empty {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .groups {
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(230px, 1fr));
      gap: 20px 32px;
    }

    h3 {
      margin: 0 0 6px;
      padding-bottom: 6px;
      border-bottom: 1px solid var(--mat-sys-outline-variant);
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-large);
    }

    dl {
      margin: 0;
    }

    .fact {
      display: grid;
      grid-template-columns: 1fr auto;
      gap: 0 12px;
      padding: 6px 0;
    }

    dt {
      color: var(--mat-sys-on-surface);
      font: var(--mat-sys-body-medium);
    }

    dd {
      margin: 0;
      font: var(--mat-sys-title-small);
      text-align: right;
    }

    .fact__note {
      grid-column: 1 / -1;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
      text-align: left;
    }

    .disclaimer {
      margin: 14px 0 0;
    }

    .empty {
      margin: 0;
    }
  `,
})
export class IndicatorSummary {
  readonly latest = input.required<LatestIndicators>();

  protected readonly groups = computed(() => describeIndicators(this.latest()));
  protected readonly date = formatDate;
}
