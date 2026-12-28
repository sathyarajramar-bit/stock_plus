import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

/** The frame shared by the sign-in and registration screens. */
@Component({
  selector: 'sp-auth-card',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="page">
      <section class="card">
        <div class="brand">
          <span class="brand__mark" aria-hidden="true"><mat-icon>candlestick_chart</mat-icon></span>
          <span class="brand__name">StockPulse</span>
        </div>
        <h1>{{ heading() }}</h1>
        <p class="lead">{{ lead() }}</p>
        <ng-content />
      </section>
      <p class="disclaimer">
        StockPulse is a research tool. Its analysis is not investment advice and does not guarantee any return.
      </p>
    </main>
  `,
  styleUrl: './auth-card.scss',
})
export class AuthCard {
  readonly heading = input.required<string>();
  readonly lead = input.required<string>();
}
