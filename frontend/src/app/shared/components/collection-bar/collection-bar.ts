import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';

export interface CollectionItem {
  id: number;
  name: string;
  description?: string | null;
}

export interface CollectionDraft {
  name: string;
  description: string;
}

type Mode = 'idle' | 'creating' | 'renaming' | 'deleting';

/**
 * Chooses one of a user's named collections (watchlists, portfolios) and holds the small forms
 * to create, rename and delete one. The page does the saving and calls {@link done} when it
 * worked; while a form is open, {@link error} shows why it did not.
 */
@Component({
  selector: 'sp-collection-bar',
  imports: [MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule, MatSelectModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @switch (mode()) {
      @case ('idle') {
        <div class="row">
          @if (items().length) {
            <mat-form-field appearance="outline" subscriptSizing="dynamic" class="choose">
              <mat-label>{{ title() }}</mat-label>
              <mat-select [value]="selectedId()" (selectionChange)="selected.emit($event.value)">
                @for (item of items(); track item.id) {
                  <mat-option [value]="item.id">{{ item.name }}</mat-option>
                }
              </mat-select>
            </mat-form-field>
          }
          <span class="actions">
            <button matButton="outlined" [disabled]="busy()" (click)="open('creating')">
              <mat-icon aria-hidden="true">add</mat-icon>
              New {{ noun() }}
            </button>
            @if (current()) {
              <button matButton [disabled]="busy()" (click)="open('renaming')">Rename</button>
              <button matButton [disabled]="busy()" (click)="open('deleting')">Delete</button>
            }
          </span>
        </div>
        @if (current()?.description; as description) {
          <p class="description">{{ description }}</p>
        }
      }
      @case ('deleting') {
        <div class="row" role="alertdialog" [attr.aria-label]="'Delete ' + noun()">
          <span class="question">Delete “{{ current()?.name }}”? {{ deleteWarning() }}</span>
          <span class="actions">
            <button matButton="filled" class="danger" [disabled]="busy()" (click)="removed.emit()">Delete</button>
            <button matButton [disabled]="busy()" (click)="done()">Cancel</button>
          </span>
        </div>
      }
      @default {
        <form class="row" (submit)="submit($event)" novalidate>
          <mat-form-field appearance="outline" subscriptSizing="dynamic" class="name">
            <mat-label>Name</mat-label>
            <input
              matInput
              maxlength="100"
              required
              [value]="name()"
              (input)="name.set($any($event.target).value)"
            />
          </mat-form-field>
          <mat-form-field appearance="outline" subscriptSizing="dynamic" class="describe">
            <mat-label>Description (optional)</mat-label>
            <input
              matInput
              maxlength="500"
              [value]="description()"
              (input)="description.set($any($event.target).value)"
            />
          </mat-form-field>
          <span class="actions">
            <button matButton="filled" type="submit" [disabled]="busy() || !name().trim()">
              {{ mode() === 'creating' ? 'Create' : 'Save' }}
            </button>
            <button matButton type="button" [disabled]="busy()" (click)="done()">Cancel</button>
          </span>
        </form>
      }
    }
    @if (mode() !== 'idle' && error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
  `,
  styles: `
    :host {
      display: block;
    }

    .row {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 12px;
    }

    .choose,
    .name {
      flex: 1 1 220px;
      max-width: 340px;
    }

    .describe {
      flex: 2 1 260px;
    }

    .actions {
      display: inline-flex;
      flex-wrap: wrap;
      gap: 4px 8px;
    }

    .description,
    .error {
      margin: 8px 0 0;
      font: var(--mat-sys-body-small);
    }

    .description {
      color: var(--mat-sys-on-surface-variant);
    }

    .error {
      color: var(--mat-sys-error);
    }

    .danger {
      --mat-button-filled-container-color: var(--mat-sys-error);
      --mat-button-filled-label-text-color: var(--mat-sys-on-error);
    }
  `,
})
export class CollectionBar {
  /** Label of the select, e.g. "Watchlist". */
  readonly title = input.required<string>();
  /** The word used on buttons, e.g. "watchlist". */
  readonly noun = input.required<string>();
  readonly items = input.required<CollectionItem[]>();
  readonly selectedId = input<number | null>(null);
  readonly busy = input(false);
  /** Why the last create, rename or delete failed. */
  readonly error = input('');
  /** What is lost with a deletion, e.g. "Its trades are deleted with it." */
  readonly deleteWarning = input('');

  readonly selected = output<number>();
  readonly created = output<CollectionDraft>();
  readonly renamed = output<CollectionDraft>();
  readonly removed = output<void>();
  /** A form was opened: the page clears its earlier error. */
  readonly opened = output<void>();

  protected readonly mode = signal<Mode>('idle');
  protected readonly name = signal('');
  protected readonly description = signal('');
  protected readonly current = computed(() => this.items().find((item) => item.id === this.selectedId()) ?? null);

  /** Closes the open form. Called by the page after a change was saved. */
  done(): void {
    this.mode.set('idle');
  }

  /** Opens the form for a new collection, e.g. from an empty state. */
  startCreating(): void {
    this.open('creating');
  }

  protected open(mode: Mode): void {
    const current = this.current();
    this.name.set(mode === 'renaming' && current ? current.name : '');
    this.description.set(mode === 'renaming' && current ? (current.description ?? '') : '');
    this.opened.emit();
    this.mode.set(mode);
  }

  protected submit(event: Event): void {
    event.preventDefault();
    const draft = { name: this.name().trim(), description: this.description().trim() };
    if (!draft.name) {
      return;
    }
    if (this.mode() === 'creating') {
      this.created.emit(draft);
    } else {
      this.renamed.emit(draft);
    }
  }
}
