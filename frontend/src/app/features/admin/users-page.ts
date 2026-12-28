import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Subject, catchError, debounceTime, distinctUntilChanged, map, merge, of, startWith, switchMap, tap } from 'rxjs';
import { toApiException } from '../../core/api/api-error.interceptor';
import { Page } from '../../core/api/api.models';
import { User } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { AdminUsersApi } from './admin-users.api';

const DEFAULT_PAGE_SIZE = 20;
const SEARCH_DEBOUNCE_MS = 300;

@Component({
  selector: 'sp-users-page',
  imports: [
    DatePipe,
    ReactiveFormsModule,
    MatTableModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatButtonModule,
    MatProgressBarModule,
    MatTooltipModule,
  ],
  templateUrl: './users-page.html',
  styleUrl: './users-page.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class UsersPage {
  private readonly api = inject(AdminUsersApi);
  private readonly snackBar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly currentUserId = inject(AuthService).user()?.id;
  protected readonly columns = ['email', 'fullName', 'role', 'lastLoginAt', 'status', 'actions'];
  protected readonly pageSizes = [10, 20, 50];
  protected readonly search = new FormControl('', { nonNullable: true });

  protected readonly users = signal<User[]>([]);
  protected readonly total = signal(0);
  protected readonly pageIndex = signal(0);
  protected readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');
  /** Id of the user whose status change is being saved. */
  protected readonly updatingId = signal<number | null>(null);

  private readonly reload = new Subject<void>();

  constructor() {
    const searchChanged = this.search.valueChanges.pipe(
      map((value) => value.trim()),
      debounceTime(SEARCH_DEBOUNCE_MS),
      distinctUntilChanged(),
      tap(() => this.pageIndex.set(0)),
    );
    // switchMap drops the answer to an older request when a newer one was made meanwhile.
    merge(searchChanged, this.reload.pipe(startWith(undefined)))
      .pipe(
        tap(() => {
          this.loading.set(true);
          this.errorMessage.set('');
        }),
        switchMap(() =>
          this.api.list(this.search.value.trim(), this.pageIndex(), this.pageSize()).pipe(
            catchError((error: unknown) => {
              this.errorMessage.set(toApiException(error).message);
              return of<Page<User> | null>(null);
            }),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) {
          this.users.set(page.items);
          this.total.set(page.meta.totalElements);
        }
      });
  }

  protected onPage(event: PageEvent): void {
    this.pageIndex.set(event.pageIndex);
    this.pageSize.set(event.pageSize);
    this.reload.next();
  }

  protected retry(): void {
    this.reload.next();
  }

  protected setEnabled(user: User, enabled: boolean): void {
    this.updatingId.set(user.id);
    this.api.setEnabled(user.id, enabled).subscribe({
      next: (updated) => {
        this.users.update((users) => users.map((u) => (u.id === updated.id ? updated : u)));
        this.updatingId.set(null);
        this.snackBar.open(`${updated.email} ${enabled ? 'enabled' : 'disabled'}`, undefined, { duration: 3000 });
      },
      error: (error: unknown) => {
        this.updatingId.set(null);
        this.snackBar.open(toApiException(error).message, 'Dismiss', { duration: 6000 });
      },
    });
  }
}
