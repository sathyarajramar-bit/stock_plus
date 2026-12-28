import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { Observable, Subject, catchError, of, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Paged } from '../../core/api/api.models';
import { SampleDataBadge } from '../../shared/components/sample-data-badge/sample-data-badge';
import { formatDate } from '../../shared/format/date-range';
import { direction, formatChangePercent, formatPrice, formatVolumeCompact } from '../../shared/format/market-format';
import { StocksApi } from '../stocks/stocks.api';
import {
  ConditionDraft,
  ConditionKind,
  READING_PREFIX,
  ScreenDraft,
  addCondition,
  addGroup,
  allConditions,
  changeField,
  comparableFields,
  emptyDraft,
  fromDefinition,
  patchCondition,
  problems,
  removeCondition,
  removeGroup,
  setMatch,
  toDefinition,
} from './screen-builder';
import { ScreenerApi } from './screener.api';
import {
  FieldInfo,
  GroupMatch,
  SavedScreen,
  ScreenCatalogue,
  ScreenExample,
  ScreenMatch,
  ScreenRun,
  ScreenRunRequest,
} from './screener.models';

const DEFAULT_PAGE_SIZE = 25;

/** Headings under which the fields are offered, in this order. */
const FAMILY_LABELS: [string, string][] = [
  ['PRICE', 'Price, averages and levels'],
  ['PERCENT', 'Change'],
  ['VOLUME', 'Volume'],
  ['OSCILLATOR', 'Oscillators (0 to 100)'],
  ['MACD', 'MACD'],
  ['RANGE', 'Volatility'],
];

/** Fields every result can be ordered by, whatever the screen uses. */
const ALWAYS_SORTABLE = ['CLOSE', 'CHANGE_PERCENT', 'VOLUME'];

interface FieldGroup {
  label: string;
  fields: FieldInfo[];
}

interface SortOption {
  value: string;
  label: string;
}

/** Builds a screen from conditions, runs it over all stocks and keeps screens the user saved. */
@Component({
  selector: 'sp-screener-page',
  imports: [
    NgTemplateOutlet,
    RouterLink,
    MatTableModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatMenuModule,
    MatProgressBarModule,
    MatTooltipModule,
    SampleDataBadge,
  ],
  templateUrl: './screener-page.html',
  styleUrl: './screener-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ScreenerPage {
  private readonly api = inject(ScreenerApi);
  private readonly stocksApi = inject(StocksApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly columns = ['stock', 'sector', 'close', 'changePercent', 'volume', 'reasons'];
  protected readonly pageSizes = [10, 25, 50];
  protected readonly readingPrefix = READING_PREFIX;

  // --- what the screen is built from ---
  protected readonly catalogue = signal<ScreenCatalogue | null>(null);
  protected readonly catalogueError = signal('');
  protected readonly sectors = signal<string[]>([]);
  protected readonly saved = signal<SavedScreen[]>([]);

  // --- the screen being edited ---
  protected readonly draft = signal<ScreenDraft>(emptyDraft());
  protected readonly chosenSectors = signal<string[]>([]);
  protected readonly asOf = signal('');
  protected readonly currentId = signal<number | null>(null);
  protected readonly name = signal('');
  protected readonly problems = signal<string[]>([]);
  protected readonly saving = signal(false);
  protected readonly confirmingDelete = signal(false);

  // --- the result on screen ---
  /** The request whose result is shown; null until a screen was run. */
  protected readonly ran = signal<ScreenRunRequest | null>(null);
  protected readonly result = signal<ScreenRun | null>(null);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  protected readonly sortBy = signal('');
  protected readonly descending = signal(false);
  protected readonly loading = signal(false);
  protected readonly errorMessage = signal('');

  protected readonly fieldGroups = computed<FieldGroup[]>(() => groupByFamily(this.catalogue()?.fields ?? []));
  protected readonly conditionCount = computed(() => allConditions(this.draft()).length);
  protected readonly canAdd = computed(
    () => this.conditionCount() < (this.catalogue()?.limits.maxConditions ?? 0),
  );
  protected readonly rows = computed<ScreenMatch[]>(() => this.result()?.matches ?? []);

  /** True when the conditions were edited after the result on screen was produced. */
  protected readonly outdated = computed(() => {
    const ran = this.ran();
    return ran !== null && JSON.stringify(this.request()) !== JSON.stringify(scope(ran));
  });

  protected readonly sortOptions = computed<SortOption[]>(() => {
    const catalogue = this.catalogue();
    const ran = this.ran();
    if (!catalogue || !ran) {
      return [];
    }
    const used = allConditions(fromDefinition(ran.definition))
      .filter((condition) => condition.kind === 'COMPARE')
      .map((condition) => condition.field);
    const codes = [...new Set([...ALWAYS_SORTABLE, ...used])];
    return [
      { value: '', label: 'Symbol' },
      ...codes.map((code) => ({ value: code, label: fieldLabel(catalogue, code) })),
    ];
  });

  protected readonly date = formatDate;
  protected readonly price = formatPrice;
  protected readonly changePercent = formatChangePercent;
  protected readonly volume = formatVolumeCompact;
  protected readonly dir = direction;

  private readonly runs = new Subject<void>();

  constructor() {
    this.loadCatalogue();
    // Sectors and saved screens add to the page; the screener works without them.
    this.stocksApi
      .sectors()
      .pipe(
        catchError(() => of<string[]>([])),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((sectors) => this.sectors.set(sectors));
    this.reloadSaved().subscribe();

    // switchMap drops the answer to an older run when a newer one was started meanwhile.
    this.runs
      .pipe(
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() => {
          const request: ScreenRunRequest = { ...this.ran()! };
          if (this.sortBy()) {
            request.sortBy = this.sortBy();
            request.descending = this.descending();
          }
          return this.api.run(request, this.pageIndex(), this.pageSize()).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Paged<ScreenRun> | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        this.loading.set(false);
        if (result) {
          this.result.set(result.data);
          this.total.set(result.meta.totalElements);
        }
      });
  }

  // --- editing -----------------------------------------------------------------------------------

  protected add(groupId: number | null, kind: ConditionKind): void {
    this.edit(addCondition(this.draft(), groupId, kind));
  }

  protected remove(conditionId: number): void {
    this.edit(removeCondition(this.draft(), conditionId));
  }

  protected patch(conditionId: number, patch: Partial<ConditionDraft>): void {
    this.edit(patchCondition(this.draft(), conditionId, patch));
  }

  protected setField(conditionId: number, field: string): void {
    this.edit(changeField(this.draft(), conditionId, field, this.catalogue()!));
  }

  protected addGroup(): void {
    this.edit(addGroup(this.draft()));
  }

  protected removeGroup(groupId: number): void {
    this.edit(removeGroup(this.draft(), groupId));
  }

  protected match(groupId: number | null, match: GroupMatch): void {
    this.edit(setMatch(this.draft(), groupId, match));
  }

  protected comparable(field: string): FieldInfo[] {
    return comparableFields(this.catalogue()!, field);
  }

  /** The number typed into an input, or null when it is empty. */
  protected numberOf(event: Event): number | null {
    const text = (event.target as HTMLInputElement).value.trim();
    const value = Number(text);
    return text === '' || !Number.isFinite(value) ? null : value;
  }

  protected textOf(event: Event): string {
    return (event.target as HTMLInputElement).value;
  }

  // --- starting points ---------------------------------------------------------------------------

  protected newScreen(): void {
    this.open(emptyDraft(), null, '');
  }

  protected openExample(example: ScreenExample): void {
    this.open(fromDefinition(example.definition), null, '');
    this.run();
  }

  protected openSaved(id: number): void {
    const screen = this.saved().find((candidate) => candidate.id === id);
    if (screen) {
      this.open(fromDefinition(screen.definition), screen.id, screen.name);
      this.run();
    }
  }

  // --- running -----------------------------------------------------------------------------------

  protected run(): void {
    if (!this.complete()) {
      return;
    }
    this.ran.set(this.request());
    this.pageIndex.set(0);
    // An order by a field the new screen does not offer falls back to the symbol.
    if (!this.sortOptions().some((option) => option.value === this.sortBy())) {
      this.sortBy.set('');
    }
    this.runs.next();
  }

  protected retry(): void {
    this.runs.next();
  }

  protected onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.pageSize.set(event.pageSize);
    this.runs.next();
  }

  protected sort(field: string): void {
    this.sortBy.set(field);
    this.pageIndex.set(0);
    this.runs.next();
  }

  protected toggleDirection(): void {
    this.descending.update((descending) => !descending);
    this.pageIndex.set(0);
    this.runs.next();
  }

  // --- saving ------------------------------------------------------------------------------------

  /** @param asNew true to keep the opened screen as it is and store a second one */
  protected save(asNew: boolean): void {
    const name = this.name().trim();
    if (!this.complete()) {
      return;
    }
    if (!name) {
      this.problems.set(['Give the screen a name to save it.']);
      return;
    }
    const body = { name, definition: toDefinition(this.draft()) };
    const id = asNew ? null : this.currentId();
    this.saving.set(true);
    (id === null ? this.api.create(body) : this.api.update(id, body))
      .pipe(
        switchMap((screen) => this.reloadSaved().pipe(tap(() => this.currentId.set(screen.id)))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.name.set(name);
          this.snackBar.open(`Screen “${name}” saved.`, undefined, { duration: 4000 });
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.problems.set([toApiException(error).message]);
        },
      });
  }

  protected deleteCurrent(): void {
    const id = this.currentId();
    if (id === null) {
      return;
    }
    const name = this.name();
    this.saving.set(true);
    this.api
      .remove(id)
      .pipe(
        switchMap(() => this.reloadSaved()),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.saving.set(false);
          this.confirmingDelete.set(false);
          this.currentId.set(null);
          this.name.set('');
          this.snackBar.open(`Screen “${name}” deleted.`, undefined, { duration: 4000 });
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.confirmingDelete.set(false);
          this.problems.set([toApiException(error).message]);
        },
      });
  }

  protected loadCatalogue(): void {
    this.catalogueError.set('');
    this.api
      .catalogue()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (catalogue) => this.catalogue.set(catalogue),
        error: (error: unknown) => this.catalogueError.set(toApiException(error).message),
      });
  }

  // --- internals ---------------------------------------------------------------------------------

  private edit(draft: ScreenDraft): void {
    this.draft.set(draft);
    this.problems.set([]);
  }

  private open(draft: ScreenDraft, id: number | null, name: string): void {
    this.edit(draft);
    this.currentId.set(id);
    this.name.set(name);
    this.confirmingDelete.set(false);
  }

  /** Checks the draft and shows what is missing. */
  private complete(): boolean {
    const catalogue = this.catalogue();
    if (!catalogue) {
      return false;
    }
    const found = problems(this.draft(), catalogue);
    this.problems.set(found);
    return found.length === 0;
  }

  /** What the editor currently asks for, without order and page. */
  private request(): ScreenRunRequest {
    const request: ScreenRunRequest = { definition: toDefinition(this.draft()) };
    if (this.asOf()) {
      request.asOf = this.asOf();
    }
    if (this.chosenSectors().length > 0) {
      request.sectors = this.chosenSectors();
    }
    return request;
  }

  private reloadSaved(): Observable<SavedScreen[]> {
    return this.api.saved().pipe(
      catchError(() => of(this.saved())),
      tap((screens) => this.saved.set(screens)),
      takeUntilDestroyed(this.destroyRef),
    );
  }
}

function scope(request: ScreenRunRequest): ScreenRunRequest {
  const { definition, asOf, sectors } = request;
  return { definition, ...(asOf ? { asOf } : {}), ...(sectors ? { sectors } : {}) };
}

function groupByFamily(fields: FieldInfo[]): FieldGroup[] {
  return FAMILY_LABELS.map(([family, label]) => ({
    label,
    fields: fields.filter((field) => field.family === family),
  })).filter((group) => group.fields.length > 0);
}

function fieldLabel(catalogue: ScreenCatalogue, code: string): string {
  return catalogue.fields.find((field) => field.field === code)?.label ?? code;
}
