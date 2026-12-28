import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { ScoreComponent } from './scores.models';

/** What each component of a score found: its points out of 100, its weight, and the figures behind it. */
@Component({
  selector: 'sp-score-breakdown',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <ul>
      @for (component of components(); track component.component) {
        <li>
          <div class="line">
            <span class="name">{{ component.label }}</span>
            <span class="weight">weight {{ component.weight }}</span>
            @if (rated(component)) {
              <span class="points tabular">{{ component.points }} / 100</span>
            } @else {
              <span class="points points--none">Not rated</span>
            }
          </div>
          @if (rated(component)) {
            <div class="meter" aria-hidden="true"><span [style.width.%]="component.points"></span></div>
          }
          <p>{{ component.explanation }}</p>
        </li>
      }
    </ul>
  `,
  styles: `
    :host {
      display: block;
    }

    ul {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(min(100%, 300px), 1fr));
      gap: 14px 32px;
      margin: 0;
      padding: 0;
      list-style: none;
    }

    .line {
      display: flex;
      align-items: baseline;
      gap: 8px;
    }

    .name {
      font: var(--mat-sys-title-small);
    }

    .weight {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .points {
      margin-left: auto;
      font: var(--mat-sys-label-large);
      white-space: nowrap;
    }

    .points--none {
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }

    .meter {
      height: 4px;
      margin-top: 4px;
      border-radius: 2px;
      background: var(--mat-sys-surface-container-highest);
      overflow: hidden;

      span {
        display: block;
        height: 100%;
        border-radius: 2px;
        background: var(--mat-sys-primary);
      }
    }

    p {
      margin: 6px 0 0;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
      line-height: 1.5;
    }
  `,
})
export class ScoreBreakdown {
  readonly components = input.required<ScoreComponent[]>();

  protected rated(component: ScoreComponent): boolean {
    return component.points !== null && component.points !== undefined;
  }
}
