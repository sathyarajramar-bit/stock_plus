import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { toApiException } from '../../core/api/api-error.interceptor';
import { WatchlistsApi } from './watchlists.api';
import { WatchlistSummary } from './watchlists.models';

/** A button on a stock's page that puts the stock on, or takes it off, the user's watchlists. */
@Component({
  selector: 'sp-watchlist-menu',
  imports: [RouterLink, MatButtonModule, MatIconModule, MatMenuModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <button matButton="outlined" [matMenuTriggerFor]="menu" (menuOpened)="load()">
      <mat-icon aria-hidden="true">bookmark_add</mat-icon>
      Watchlist
    </button>
    <mat-menu #menu="matMenu">
      @if (errorMessage()) {
        <p class="hint" role="alert">{{ errorMessage() }}</p>
      } @else if (lists() === null) {
        <p class="hint">Loading…</p>
      } @else {
        @for (list of lists(); track list.id) {
          <button
            mat-menu-item
            role="menuitemcheckbox"
            [attr.aria-checked]="list.containsSymbol === true"
            [disabled]="saving()"
            (click)="toggle(list, $event)"
          >
            <mat-icon aria-hidden="true">{{ list.containsSymbol ? 'check_box' : 'check_box_outline_blank' }}</mat-icon>
            <span>{{ list.name }}</span>
          </button>
        } @empty {
          <p class="hint">You have no watchlist yet.</p>
        }
        <a mat-menu-item routerLink="/watchlists">
          <mat-icon aria-hidden="true">list</mat-icon>
          <span>{{ lists()?.length ? 'Open my watchlists' : 'Create a watchlist' }}</span>
        </a>
      }
    </mat-menu>
  `,
  styles: `
    .hint {
      max-width: 260px;
      margin: 0;
      padding: 8px 16px;
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-body-medium);
    }
  `,
})
export class WatchlistMenu {
  readonly symbol = input.required<string>();

  /** Null until the menu was opened and the lists arrived. */
  protected readonly lists = signal<WatchlistSummary[] | null>(null);
  protected readonly errorMessage = signal('');
  protected readonly saving = signal(false);

  private readonly api = inject(WatchlistsApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);

  /** Read each time the menu opens: the lists may have changed on another page. */
  protected load(): void {
    this.errorMessage.set('');
    this.api
      .list(this.symbol())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (lists) => this.lists.set(lists),
        error: (error: unknown) => this.errorMessage.set(toApiException(error).message),
      });
  }

  protected toggle(list: WatchlistSummary, event: Event): void {
    // The menu stays open, so that the tick is seen to change and several lists can be set.
    event.stopPropagation();
    const symbol = this.symbol();
    const holds = list.containsSymbol === true;
    const request = holds ? this.api.removeStock(list.id, symbol) : this.api.addStock(list.id, symbol);
    this.saving.set(true);
    request.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving.set(false);
        this.lists.update(
          (lists) => lists?.map((each) => (each.id === list.id ? { ...each, containsSymbol: !holds } : each)) ?? null,
        );
        this.snackBar.open(
          holds ? `${symbol} removed from “${list.name}”.` : `${symbol} added to “${list.name}”.`,
          undefined,
          { duration: 3000 },
        );
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.snackBar.open(toApiException(error).message, 'Dismiss', { duration: 6000 });
        this.load();
      },
    });
  }
}
