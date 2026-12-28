import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, model, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatAutocompleteModule } from '@angular/material/autocomplete';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Subject, catchError, debounceTime, distinctUntilChanged, of, switchMap } from 'rxjs';
import { StocksApi } from '../../../features/stocks/stocks.api';
import { StockSummary } from '../../../features/stocks/stocks.models';

const SUGGESTIONS = 8;
const DEBOUNCE_MS = 200;

/**
 * A field for a stock symbol that suggests matching stocks while typing.
 * Its value is the text itself: the server has the final word on whether the symbol exists.
 */
@Component({
  selector: 'sp-stock-picker',
  imports: [MatAutocompleteModule, MatFormFieldModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <mat-form-field appearance="outline" subscriptSizing="dynamic">
      <mat-label>{{ label() }}</mat-label>
      <input
        matInput
        autocomplete="off"
        autocapitalize="characters"
        maxlength="30"
        placeholder="Symbol or name"
        [value]="symbol()"
        [disabled]="disabled()"
        [matAutocomplete]="suggestions"
        (input)="typed($any($event.target).value)"
        (focus)="typed(symbol())"
      />
      <mat-autocomplete #suggestions="matAutocomplete" (optionSelected)="symbol.set($event.option.value)">
        @for (stock of options(); track stock.symbol) {
          <mat-option [value]="stock.symbol">
            <span class="symbol">{{ stock.symbol }}</span>
            <span class="name">{{ stock.name }}</span>
          </mat-option>
        }
      </mat-autocomplete>
    </mat-form-field>
  `,
  styles: `
    :host {
      display: block;
    }

    mat-form-field {
      width: 100%;
    }

    .symbol {
      font-weight: 600;
    }

    .name {
      margin-left: 8px;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-small);
    }
  `,
})
export class StockPicker {
  readonly label = input('Stock');
  readonly disabled = input(false);
  /** The symbol typed or chosen. */
  readonly symbol = model('');

  protected readonly options = signal<StockSummary[]>([]);

  private readonly api = inject(StocksApi);
  private readonly queries = new Subject<string>();

  constructor() {
    this.queries
      .pipe(
        debounceTime(DEBOUNCE_MS),
        distinctUntilChanged(),
        switchMap((query) =>
          this.api.list(query, '', 0, SUGGESTIONS).pipe(
            // Suggestions are a convenience: without them the symbol can still be typed.
            catchError(() => of({ items: [] as StockSummary[] })),
          ),
        ),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe((page) => this.options.set(page.items));
  }

  protected typed(text: string): void {
    this.symbol.set(text);
    this.queries.next(text.trim());
  }
}
